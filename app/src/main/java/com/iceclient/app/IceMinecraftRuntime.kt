package com.iceclient.app

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import java.io.File
import java.util.ArrayList

/**
 * Ice's launcher-facing Minecraft discovery and launch entry.
 * The installed package remains untouched; no Play Store or installer-source checks are used.
 */
object IceMinecraftRuntime {
    const val GAME_PACKAGE = "com.mojang.minecraftpe"
    const val PREVIEW_PACKAGE = "com.mojang.minecraftpreview"

    @JvmStatic
    fun launch(context: Context, installation: MinecraftAppLauncher.Installation) {
        check(installation.packageName == GAME_PACKAGE) {
            "Ice's Levi-compatible in-client host currently supports Minecraft Bedrock Release, not Preview."
        }

        val packageManager = context.packageManager
        val appInfo = try {
            packageManager.getApplicationInfo(GAME_PACKAGE, 0)
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            throw IllegalStateException("Minecraft Bedrock is not installed.")
        }
        @Suppress("DEPRECATION")
        val packageInfo = packageManager.getPackageInfo(GAME_PACKAGE, 0)
        val versionName = packageInfo.versionName?.takeIf { it.isNotBlank() }
            ?: installation.versionName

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

        val intent = Intent(context, IceMinecraftActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("IS_INSTALLED", true)
            putExtra("VERSION_ISOLATION", false)
            putExtra("org.levimc.launcher.extra.STORAGE_PROFILE_ID", "ice-default")
            putExtra("org.levimc.launcher.extra.STORAGE_FILES_DIR", filesDir.absolutePath)
            putExtra("org.levimc.launcher.extra.STORAGE_EXTERNAL_FILES_DIR", externalFilesDir.absolutePath)
            putExtra("org.levimc.launcher.extra.STORAGE_DATA_DIR", dataDir.absolutePath)
            putExtra("org.levimc.launcher.extra.STORAGE_CACHE_DIR", cacheDir.absolutePath)
            putExtra("MC_SRC", appInfo.sourceDir)
            putExtra("MINECRAFT_VERSION", versionName)
            putExtra("MINECRAFT_VERSION_DIR", versionName.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            putExtra("LAUNCH_VERTICALLY", false)
            putExtra(
                "ICE_MINECRAFT_VERSION_CODE",
                if (Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode else packageInfo.versionCode.toLong()
            )
            putStringArrayListExtra("MC_SPLIT_SRC", ArrayList(appInfo.splitSourceDirs?.toList().orEmpty()))
        }
        IceHostApplication.recordHostStage("launcher.start_ice_minecraft_activity")
        context.startActivity(intent)
    }

    @JvmStatic
    fun getInstalledApplicationInfo(context: Context): ApplicationInfo =
        context.packageManager.getApplicationInfo(GAME_PACKAGE, 0)
}
