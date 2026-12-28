package com.iceclient.app

import android.app.Application
import android.content.Context
import android.content.res.AssetManager
import android.os.Build
import android.os.Process
import android.util.Log

/**
 * Ice application context shared by the launcher and the embedded GameActivity bridge.
 * During game launch, getAssets() exposes Minecraft's AssetManager while Ice keeps its
 * own Resources table, package identity, UI and private app data.
 */
class IceHostApplication : Application() {
    companion object {
        private const val TAG = "IceMinecraftHost"

        @Volatile
        private var instance: IceHostApplication? = null

        @Volatile
        private var minecraftAssets: AssetManager? = null

        @JvmStatic
        fun installMinecraftAssets(assets: AssetManager) {
            minecraftAssets = assets
            recordHostStage("runtime.minecraft_assets_attached")
        }

        @JvmStatic
        fun clearMinecraftAssets() {
            minecraftAssets = null
        }

        @JvmStatic
        fun recordHostStage(stage: String) {
            val app = instance ?: return
            try {
                Log.i(TAG, "Stage: $stage")
                app.getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_host_stage", stage)
                    .putLong("last_host_stage_time", System.currentTimeMillis())
                    .apply()
            } catch (error: Throwable) {
                Log.e(TAG, "Could not persist host stage: $stage", error)
            }
        }

        @JvmStatic
        fun recordHostFailure(stage: String, error: Throwable) {
            val app = instance ?: return
            try {
                val report = buildString {
                    append("Ice Minecraft host Java crash\n")
                    append("Stage: ").append(stage).append('\n')
                    append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                    append("Android: ").append(Build.VERSION.RELEASE)
                        .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    append("Process: ").append(Application.getProcessName()).append('\n')
                    append("Time: ").append(System.currentTimeMillis()).append("\n\n")
                    append(Log.getStackTraceString(error))
                }
                app.getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_host_stage", stage)
                    .putString("last_host_error", error.message ?: error.javaClass.name)
                    .putString("last_host_crash_report", report)
                    .putLong("last_host_crash_time", System.currentTimeMillis())
                    .commit()
            } catch (recordError: Throwable) {
                Log.e(TAG, "Could not save host failure from $stage", recordError)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        installCrashRecorder()
        recordHostStage("application.onCreate")
    }

    override fun getAssets(): AssetManager = minecraftAssets ?: super.getAssets()

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            recordHostFailure("uncaught_exception:${thread.name}", error)
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
            }
        }
    }
}
