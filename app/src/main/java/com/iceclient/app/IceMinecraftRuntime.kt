package com.iceclient.app

import android.app.NativeActivity
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.os.Build
import java.io.File

/**
 * Discovery and preflight checks for Ice's in-process Bedrock host.
 *
 * The game package remains installed and unmodified. Ice only accepts the
 * official release package; the game's own purchase and account checks remain
 * responsible for licensing.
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw IllegalStateException("In-client Minecraft hosting requires Android 10 or newer.")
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

        // On Android 11+, make sure the installed copy came from Google Play when
        // the installer identity is available. We never patch package identity,
        // skip licensing, or replace the game's own verification.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val installer = try {
                packageManager.getInstallSourceInfo(packageName).installingPackageName
            } catch (_: Exception) {
                null
            }
            if (installer != null && installer != "com.android.vending") {
                throw SecurityException(
                    "Ice's in-client host requires the official Google Play Minecraft installation."
                )
            }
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

        if (!NativeActivity::class.java.isAssignableFrom(gameActivityClass)) {
            throw IllegalStateException(
                "The installed Minecraft Activity is not compatible with Ice's NativeActivity host."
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

        val nativeLibrary = File(appInfo.nativeLibraryDir.orEmpty(), NATIVE_LIBRARY_NAME)
        if (!nativeLibrary.isFile || !nativeLibrary.canRead()) {
            throw IllegalStateException(
                "Minecraft's native library is not available in its installed native-library directory. " +
                    "This package layout is not supported by the first Ice host build."
            )
        }

        @Suppress("DEPRECATION")
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName ?: "Unknown"

        return PreparedGame(
            packageContext = packageContext,
            applicationInfo = appInfo,
            activityInfo = activityInfo,
            activityClassLoader = classLoader,
            nativeLibrary = nativeLibrary.canonicalFile,
            versionName = versionName
        )
    }

    @JvmStatic
    fun launch(context: Context, installation: MinecraftAppLauncher.Installation) {
        val prepared = inspectInstalledGame(context, installation.packageName)

        // This component belongs to the Ice APK and is declared in its manifest.
        // Its class is provided at runtime by the installed game's class loader.
        val intent = android.content.Intent().apply {
            component = ComponentName(context.packageName, MAIN_ACTIVITY_CLASS)
            addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("ice.minecraft.package", GAME_PACKAGE)
            putExtra("ice.minecraft.version", prepared.versionName)
        }
        context.startActivity(intent)
    }
}
