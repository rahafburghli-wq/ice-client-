package com.iceclient.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.os.Build
import java.io.File

/**
 * Discovery and preflight checks for Ice's in-process Bedrock host.
 *
 * The game package remains installed and unmodified. Ice does not inspect the
 * installer source or add any Google Play Store verification of its own.
 * Minecraft's own in-game licensing/account behavior is left untouched.
 */
object IceMinecraftRuntime {
    const val GAME_PACKAGE = "com.mojang.minecraftpe"
    const val MAIN_ACTIVITY_CLASS = "com.mojang.minecraftpe.MainActivity"
    const val NATIVE_LIBRARY_NAME = "libminecraftpe.so"
    const val NATIVE_ACTIVITY_LIBRARY_METADATA = "android.app.lib_name"

    data class PreparedGame(
        val packageContext: Context,
        val applicationInfo: ApplicationInfo,
        val activityInfo: ActivityInfo,
        val activityClassLoader: ClassLoader,
        val nativeLibrary: File,
        val versionName: String
    )

    @JvmStatic
    fun inspectInstalledGame(context: Context, packageName: String): PreparedGame {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            throw IllegalStateException(
                "In-client Minecraft hosting currently requires Android 11 or newer " +
                    "for public resource-table merging."
            )
        }
        if (packageName != GAME_PACKAGE) {
            throw IllegalArgumentException(
                "In-client hosting currently supports Minecraft Bedrock Release only. Preview is not supported yet."
            )
        }

        val packageManager = context.packageManager
        val appInfo = try {
            packageManager.getApplicationInfo(packageName, 0)
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            throw IllegalStateException("The official Minecraft Bedrock app is not installed.")
        }

        val packageContext = try {
            context.createPackageContext(
                packageName,
                Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY
            )
        } catch (error: Exception) {
            throw IllegalStateException(
                "Android would not make the installed Minecraft code available to Ice: ${error.message}",
                error
            )
        }

        val classLoader = packageContext.classLoader
        val gameActivityClass = try {
            Class.forName(MAIN_ACTIVITY_CLASS, false, classLoader)
        } catch (error: ClassNotFoundException) {
            throw IllegalStateException(
                "This Minecraft version does not expose the expected Android game Activity.",
                error
            )
        }

        // Current Bedrock releases use Android GameActivity; older builds used
        // NativeActivity. GameActivity extends AppCompatActivity rather than
        // NativeActivity, so checking only NativeActivity rejects valid versions.
        val hierarchy = generateSequence(gameActivityClass as Class<*>?) { it.superclass }
            .map { it.name }
            .toList()
        val supportsNativeHost = hierarchy.any {
            it == "android.app.NativeActivity" ||
                it == "com.google.androidgamesdk.GameActivity"
        }
        if (!supportsNativeHost) {
            throw IllegalStateException(
                "The installed Minecraft Activity uses an unsupported Android host base. " +
                    "Detected class hierarchy: " + hierarchy.joinToString(" -> ")
            )
        }

        val activityInfo = try {
            @Suppress("DEPRECATION")
            packageManager.getActivityInfo(
                ComponentName(packageName, MAIN_ACTIVITY_CLASS),
                android.content.pm.PackageManager.GET_META_DATA
            )
        } catch (error: Exception) {
            throw IllegalStateException(
                "Ice could not inspect Minecraft's Activity metadata: ${error.message}",
                error
            )
        }

        val nativeEntryName = activityInfo.metaData
            ?.getString(NATIVE_ACTIVITY_LIBRARY_METADATA)
        if (nativeEntryName != "minecraftpe") {
            throw IllegalStateException(
                "This Minecraft build uses an unsupported native Activity entry point."
            )
        }

        @Suppress("DEPRECATION")
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName ?: "Unknown"
        val nativeDirectory = File(appInfo.nativeLibraryDir.orEmpty())
        val nativeLibrary = File(nativeDirectory, NATIVE_LIBRARY_NAME)
        val requiredLibraries = requiredNativeLibraries(versionName)
        val missingLibraries = requiredLibraries.filter { name ->
            val file = File(nativeDirectory, name)
            !file.isFile || !file.canRead() || file.length() <= 0L
        }
        // Android package installs can distribute native dependencies through split
        // APKs or GameActivity's class-loader search path. Only the main Bedrock
        // library must be visible at this path; other misses are diagnostic warnings.
        if (!nativeLibrary.isFile || !nativeLibrary.canRead() || nativeLibrary.length() <= 0L) {
            throw IllegalStateException(
                "Minecraft's main native game library is not readable at " + nativeLibrary.absolutePath
            )
        }
        if (missingLibraries.isNotEmpty()) {
            android.util.Log.w(
                "IceMinecraftHost",
                "Some native dependencies are not directly visible in nativeLibraryDir: " +
                    missingLibraries.joinToString() +
                    ". Android may resolve these from split APKs or the game's native search path."
            )
        }

        return PreparedGame(
            packageContext = packageContext,
            applicationInfo = appInfo,
            activityInfo = activityInfo,
            activityClassLoader = classLoader,
            nativeLibrary = nativeLibrary.canonicalFile,
            versionName = versionName
        )
    }

    private fun requiredNativeLibraries(versionName: String): List<String> {
        val libraries = mutableListOf(
            "libc++_shared.so",
            "libfmod.so",
            "libminecraftpe.so"
        )
        if (!isVersionAtLeast(versionName, "1.27.0")) {
            libraries.add("libMediaDecoders_Android.so")
        }
        if (isVersionAtLeast(versionName, "1.26.70")) {
            libraries.add("libMallocRedirect.so")
        }
        if (isVersionAtLeast(versionName, "1.21.130")) {
            libraries.add("libHttpClient.Android.so")
        }
        return libraries
    }

    private fun isVersionAtLeast(current: String, target: String): Boolean {
        fun parts(value: String): List<Int> = Regex("\\d+")
            .findAll(value)
            .take(4)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
        val a = parts(current)
        val b = parts(target)
        for (index in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return true
    }

    @JvmStatic
    fun launch(context: Context, installation: MinecraftAppLauncher.Installation) {
        val prepared = inspectInstalledGame(context, installation.packageName)

        // This component belongs to the Ice APK and is declared in its manifest.
        // Its class is provided at runtime by the installed game's class loader.
        val gameRoot = File(context.filesDir, "minecraft-host")
        val filesDir = File(gameRoot, "files").apply { mkdirs() }
        val dataDir = File(gameRoot, "data").apply { mkdirs() }
        val cacheDir = File(context.cacheDir, "minecraft-host/cache").apply { mkdirs() }
        val externalFilesDir = File(context.getExternalFilesDir(null) ?: gameRoot, "minecraft-host").apply { mkdirs() }
        val intent = android.content.Intent().apply {
            component = ComponentName(context.packageName, MAIN_ACTIVITY_CLASS)
            addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("ice.minecraft.package", GAME_PACKAGE)
            putExtra("ice.minecraft.version", prepared.versionName)
            putExtra("MC_PATH", "")
            putExtra("IS_INSTALLED", true)
            putExtra("VERSION_ISOLATION", false)
            putExtra("org.levimc.launcher.extra.STORAGE_PROFILE_ID", "ice-default")
            putExtra("org.levimc.launcher.extra.STORAGE_FILES_DIR", filesDir.absolutePath)
            putExtra("org.levimc.launcher.extra.STORAGE_EXTERNAL_FILES_DIR", externalFilesDir.absolutePath)
            putExtra("org.levimc.launcher.extra.STORAGE_DATA_DIR", dataDir.absolutePath)
            putExtra("org.levimc.launcher.extra.STORAGE_CACHE_DIR", cacheDir.absolutePath)
            putExtra("MC_SRC", prepared.applicationInfo.sourceDir)
            putExtra("MINECRAFT_VERSION", prepared.versionName)
            putExtra("MINECRAFT_VERSION_DIR", prepared.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            putExtra("LAUNCH_VERTICALLY", false)
            putStringArrayListExtra(
                "MC_SPLIT_SRC",
                java.util.ArrayList(prepared.applicationInfo.splitSourceDirs?.toList().orEmpty())
            )
        }
        context.startActivity(intent)
    }
}
