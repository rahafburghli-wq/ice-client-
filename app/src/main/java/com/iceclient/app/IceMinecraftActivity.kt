package com.iceclient.app

import android.content.res.AssetManager
import android.os.Bundle
import java.io.File
import com.mojang.minecraftpe.MainActivity as LeviMinecraftMainActivity
import org.levimc.launcher.preloader.PreloaderInput

/**
 * Ice-owned Activity based on LeviLauncher's Java GameActivity bridge.
 * The official Minecraft APK contributes assets and native libraries only;
 * its original DEX MainActivity is not instantiated by Ice.
 */
class IceMinecraftActivity : LeviMinecraftMainActivity() {
    private var preparedRuntime: IceMinecraftGameRuntime.Prepared? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        IceHostApplication.recordHostStage("activity.onCreate.prepare_runtime.begin")
        val runtime = try {
            IceMinecraftGameRuntime.prepare(this, intent)
        } catch (error: Throwable) {
            IceHostApplication.recordHostFailure("activity.runtime_prepare_failed", error)
            throw IllegalStateException(
                "Ice could not prepare Minecraft's Levi-compatible runtime: ${error.message}",
                error
            )
        }

        preparedRuntime = runtime
        IceHostApplication.installMinecraftAssets(runtime.assetManager)
        configureMinecraftFirebase(runtime)
        setTheme(R.style.IceMinecraftHostTheme)
        PreloaderInput.prepareRuntime()

        IceHostApplication.recordHostStage("activity.super_onCreate.begin")
        try {
            super.onCreate(savedInstanceState)
            PreloaderInput.setActivity(this)
            IceHostApplication.recordHostStage("activity.super_onCreate.complete")
        } catch (error: Throwable) {
            IceHostApplication.recordHostFailure("activity.super_onCreate_failed", error)
            throw error
        }
    }

    private fun configureMinecraftFirebase(runtime: IceMinecraftGameRuntime.Prepared) {
        val appId = IceMinecraftGameRuntime.getGameStringResource(runtime.gameResources, "google_app_id")
            ?: "1:486187589451:android:b2331110821fe2304bd2ce"
        val apiKey = IceMinecraftGameRuntime.getGameStringResource(runtime.gameResources, "google_api_key")
            ?: IceMinecraftGameRuntime.getGameStringResource(runtime.gameResources, "google_crash_reporting_api_key")
            ?: ""
        val projectId = IceMinecraftGameRuntime.getGameStringResource(runtime.gameResources, "project_id")
            ?: "minecraft-bedrock-57580"
        val senderId = IceMinecraftGameRuntime.getGameStringResource(runtime.gameResources, "gcm_defaultSenderId")
            ?: "486187589451"
        intent.putExtra("MINECRAFT_FIREBASE_APP_ID", appId)
        intent.putExtra("MINECRAFT_FIREBASE_API_KEY", apiKey)
        intent.putExtra("MINECRAFT_FIREBASE_PROJECT_ID", projectId)
        intent.putExtra("MINECRAFT_FIREBASE_SENDER_ID", senderId)
    }

    override fun getAssets(): AssetManager = preparedRuntime?.assetManager ?: super.getAssets()

    override fun getFilesDir(): File = preparedRuntime?.filesDir ?: super.getFilesDir()
    override fun getDataDir(): File = preparedRuntime?.dataDir ?: super.getDataDir()
    override fun getCacheDir(): File = preparedRuntime?.cacheDir ?: super.getCacheDir()

    override fun getExternalFilesDir(type: String?): File? {
        val base = preparedRuntime?.externalFilesDir ?: return super.getExternalFilesDir(type)
        if (type.isNullOrBlank()) return base
        return File(base, type).apply { mkdirs() }
    }

    override fun getDatabasePath(name: String): File {
        val directory = File(getDataDir(), "databases")
        if (!directory.isDirectory) directory.mkdirs()
        return File(directory, name)
    }

    override fun getInternalStoragePath(): String = getFilesDir().absolutePath

    override fun getExternalStoragePath(): String =
        (getExternalFilesDir(null) ?: getFilesDir()).absolutePath

    override fun onStart() {
        IceHostApplication.recordHostStage("activity.onStart.begin")
        try {
            super.onStart()
            IceHostApplication.recordHostStage("activity.onStart.complete")
        } catch (error: Throwable) {
            IceHostApplication.recordHostFailure("activity.onStart_failed", error)
            throw error
        }
    }

    override fun onResume() {
        IceHostApplication.recordHostStage("activity.onResume.begin")
        super.onResume()
        IceHostApplication.recordHostStage("activity.onResume.complete")
    }

    override fun onDestroy() {
        PreloaderInput.clearActivity()
        super.onDestroy()
        preparedRuntime = null
        IceHostApplication.clearMinecraftAssets()
        IceHostApplication.recordHostStage("activity.onDestroy")
    }
}
