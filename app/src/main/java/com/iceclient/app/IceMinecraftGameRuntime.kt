package com.iceclient.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import android.content.res.Resources
import android.os.Build
import android.util.Log
import org.levimc.launcher.util.NativeBridgeHelper
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

/**
 * Prepares installed Minecraft assets and native libraries using the runtime order
 * used by LeviLauncher's Android GameActivity bridge.
 */
internal object IceMinecraftGameRuntime {
    private const val TAG = "IceMinecraftRuntime"
    private const val MEDIA_DECODER = "libMediaDecoders_Android.so"
    private const val TELEMETRY = "libmaesdk.so"

    data class Prepared(
        val assetManager: AssetManager,
        val gameResources: Resources,
        val filesDir: File,
        val dataDir: File,
        val cacheDir: File,
        val externalFilesDir: File,
        val versionName: String
    )

    fun prepare(context: Context, intent: android.content.Intent?): Prepared {
        IceHostApplication.recordHostStage("runtime.inspect_installed_game")
        val applicationInfo = try {
            context.packageManager.getApplicationInfo(IceMinecraftRuntime.GAME_PACKAGE, 0)
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            throw IllegalStateException("Minecraft Bedrock is not installed.")
        }
        @Suppress("DEPRECATION")
        val packageInfo = context.packageManager.getPackageInfo(IceMinecraftRuntime.GAME_PACKAGE, 0)
        val versionName = packageInfo.versionName?.takeIf { it.isNotBlank() }
            ?: intent?.getStringExtra("MINECRAFT_VERSION")
            ?: "Unknown"

        val assetManager = createAssetManager(applicationInfo)
        val gameResources = Resources(
            assetManager,
            context.resources.displayMetrics,
            context.resources.configuration
        )
        val root = File(context.filesDir, "minecraft-host")
        val filesDir = File(root, "files")
        val dataDir = File(root, "data")
        val cacheDir = File(context.cacheDir, "minecraft-host/cache")
        val externalFilesDir = File(context.getExternalFilesDir(null) ?: root, "minecraft-host")
        listOf(filesDir, dataDir, cacheDir, externalFilesDir).forEach { directory ->
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                throw IllegalStateException("Could not create Minecraft storage directory: ${directory.absolutePath}")
            }
        }

        IceHostApplication.recordHostStage("runtime.prepare_native_libraries")
        prepareNativeLibraries(context, applicationInfo, versionName)
        IceHostApplication.recordHostStage("runtime.native_libraries_ready")

        return Prepared(
            assetManager,
            gameResources,
            filesDir,
            dataDir,
            cacheDir,
            externalFilesDir,
            versionName
        )
    }

    private fun createAssetManager(applicationInfo: ApplicationInfo): AssetManager {
        @Suppress("DEPRECATION")
        val assets = AssetManager::class.java.newInstance()
        val addAssetPath = AssetManager::class.java.getMethod("addAssetPath", String::class.java)
        val apkPaths = mutableListOf<String>()
        applicationInfo.sourceDir?.takeIf { it.isNotBlank() }?.let { apkPaths.add(it) }
        applicationInfo.splitSourceDirs?.filter { it.isNotBlank() }?.let { apkPaths.addAll(it) }
        check(apkPaths.isNotEmpty()) { "Android did not provide Minecraft APK paths." }

        var baseCookie = 0
        apkPaths.distinct().forEachIndexed { index, path ->
            val cookie = (addAssetPath.invoke(assets, path) as? Int) ?: 0
            if (index == 0) baseCookie = cookie
            Log.i(TAG, "Added Minecraft asset path (cookie=$cookie): $path")
        }
        check(baseCookie != 0) { "Could not attach Minecraft's base APK assets." }
        return assets
    }

    private fun prepareNativeLibraries(
        context: Context,
        applicationInfo: ApplicationInfo,
        versionName: String
    ) {
        val abi = Build.SUPPORTED_ABIS.firstOrNull()
            ?: throw IllegalStateException("Android did not report a supported ABI.")
        if (abi != "arm64-v8a") {
            throw IllegalStateException(
                "The pinned Levi gxcore/PlayFab runtime is bundled for ARM64 only. " +
                    "This device reports $abi; Ice's launcher remains available, but this game-host path cannot run it."
            )
        }

        val versionDir = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outputDir = File(context.codeCacheDir, "minecraft-runtime/$versionDir")
        if (!outputDir.isDirectory && !outputDir.mkdirs() && !outputDir.isDirectory) {
            throw IllegalStateException("Could not create Minecraft native runtime cache.")
        }

        val sourceApks = mutableListOf<String>()
        applicationInfo.sourceDir?.takeIf { it.isNotBlank() }?.let { sourceApks.add(it) }
        applicationInfo.splitSourceDirs?.filter { it.isNotBlank() }?.let { sourceApks.addAll(it) }
        val nativeDir = File(applicationInfo.nativeLibraryDir.orEmpty())
        val initializeBundledSdk = isVersionAtLeast(versionName, "1.26.70.00")
        val hasHttpClient = isVersionAtLeast(versionName, "1.21.130")
        val bundledMediaDecoder = isVersionAtLeast(versionName, "1.27.0")
        val useNativeLibraryBundle = isVersionAtLeast(versionName, "1.21.110")
        val shouldLoadPlayFab = isVersionAtLeast(versionName, "1.21.130")

        val libcxx = if (!initializeBundledSdk) {
            stageLibrary(nativeDir, sourceApks, abi, "libc++_shared.so", outputDir)
        } else null
        val httpClient = if (hasHttpClient) {
            stageLibrary(nativeDir, sourceApks, abi, "libHttpClient.Android.so", outputDir)
        } else null
        val fmod = stageLibrary(nativeDir, sourceApks, abi, "libfmod.so", outputDir)
        val mediaDecoder = if (!bundledMediaDecoder) {
            stageLibrary(nativeDir, sourceApks, abi, MEDIA_DECODER, outputDir)
        } else null
        val mallocRedirect = if (initializeBundledSdk) {
            stageLibrary(nativeDir, sourceApks, abi, "libMallocRedirect.so", outputDir)
        } else null
        // Keep the engine at the exact installed-package path that GameActivity's
        // Minecraft class loader will resolve from its native library search path.
        val installedMinecraft = File(nativeDir, "libminecraftpe.so")
        val minecraft = if (installedMinecraft.isFile && installedMinecraft.canRead() && installedMinecraft.length() > 0L) {
            installedMinecraft.canonicalFile
        } else {
            stageLibrary(nativeDir, sourceApks, abi, "libminecraftpe.so", outputDir)
        }

        val gxcore = File(context.applicationInfo.nativeLibraryDir, "libgxcore.so")
        if (useNativeLibraryBundle && (!gxcore.isFile || gxcore.length() <= 0L)) {
            throw IllegalStateException("Ice's pinned libgxcore.so runtime bundle is missing.")
        }
        val telemetry = if (useNativeLibraryBundle && !bundledMediaDecoder) {
            val output = File(outputDir, TELEMETRY)
            if (!output.isFile || output.length() <= 0L) {
                GxCoreLibraryBundle.extract(gxcore, TELEMETRY, output)
            }
            output
        } else null

        // Levi initializes the Minecraft dependency graph through gxcore first on 1.26.70+.
        if (initializeBundledSdk) {
            IceHostApplication.recordHostStage("runtime.load_gxcore_dependency_graph")
            NativeBridgeHelper.loadMinecraftRuntime(minecraft.absolutePath, telemetry?.absolutePath)
        }

        // This is the native library named in IceMinecraftActivity's android.app.lib_name metadata.
        System.loadLibrary("preloader")
        IceHostApplication.recordHostStage("runtime.preloader_loaded")

        if (httpClient != null) {
            if (libcxx != null) System.load(libcxx.absolutePath)
            System.load(httpClient.absolutePath)
        } else if (libcxx != null) {
            System.load(libcxx.absolutePath)
        }

        if (shouldLoadPlayFab && initializeBundledSdk) {
            System.loadLibrary("PlayFabMultiplayer")
        }
        if (telemetry != null && initializeBundledSdk) {
            System.load(telemetry.absolutePath)
        }

        System.load(fmod.absolutePath)
        if (mediaDecoder != null) System.load(mediaDecoder.absolutePath)
        if (mallocRedirect != null) System.load(mallocRedirect.absolutePath)

        // Do not attach libminecraftpe.so to Ice's class loader. The official
        // Minecraft MainActivity is instantiated from Minecraft's package class
        // loader, and GameActivity resolves android.app.lib_name from that loader.
        // The manifest names "minecraftpe", so GameActivity will load the engine
        // from Minecraft's installed nativeLibraryDir under the correct loader.
        if (shouldLoadPlayFab && !initializeBundledSdk) {
            System.loadLibrary("PlayFabMultiplayer")
        }
        if (telemetry != null && !initializeBundledSdk) {
            System.load(telemetry.absolutePath)
        }
        if (useNativeLibraryBundle) {
            NativeBridgeHelper.bootstrapGxCore()
        }
        org.levimc.launcher.preloader.PreloaderInput.prepareRuntime()
        IceHostApplication.recordHostStage("runtime.native_libraries_loaded")
    }

    private fun stageLibrary(
        nativeDir: File,
        sourceApks: List<String>,
        abi: String,
        fileName: String,
        outputDir: File
    ): File {
        val output = File(outputDir, fileName)
        if (output.isFile && output.length() > 0L && output.canRead()) return output

        output.parentFile?.mkdirs()
        val direct = File(nativeDir, fileName)
        if (direct.isFile && direct.length() > 0L) {
            direct.inputStream().use { input ->
                FileOutputStream(output).use { out -> input.copyTo(out, 256 * 1024) }
            }
        } else {
            var extracted = false
            for (apkPath in sourceApks) {
                val apk = File(apkPath)
                if (!apk.isFile) continue
                try {
                    ZipFile(apk).use { zip ->
                        val entry = zip.getEntry("lib/$abi/$fileName") ?: return@use
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(output).use { out -> input.copyTo(out, 256 * 1024) }
                        }
                        extracted = output.isFile && output.length() > 0L
                    }
                } catch (error: Exception) {
                    Log.w(TAG, "Could not extract $fileName from ${apk.absolutePath}: ${error.message}")
                }
                if (extracted) break
            }
            if (!extracted) {
                throw IllegalStateException("$fileName was not found in Minecraft's installed APKs.")
            }
        }

        if (!output.isFile || output.length() <= 0L || !output.canRead()) {
            throw IllegalStateException("Could not stage a readable $fileName.")
        }
        output.setReadable(true, true)
        output.setReadOnly()
        Log.i(TAG, "Prepared native library: ${output.absolutePath}")
        return output
    }

    fun getGameStringResource(resources: Resources, name: String): String? {
        return try {
            val identifier = resources.getIdentifier(name, "string", IceMinecraftRuntime.GAME_PACKAGE)
            if (identifier == 0) null else resources.getString(identifier).takeIf { it.isNotBlank() }
        } catch (error: Exception) {
            Log.w(TAG, "Minecraft string resource $name unavailable: ${error.message}")
            null
        }
    }

    private fun isVersionAtLeast(current: String, target: String): Boolean {
        val left = versionParts(current)
        val right = versionParts(target)
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return true
    }

    private fun versionParts(value: String): List<Int> =
        Regex("\\d+").findAll(value).take(4).mapNotNull { it.value.toIntOrNull() }.toList()
}
