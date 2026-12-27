package com.iceclient.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log

/**
 * Application used by both Ice's launcher process and its dedicated :minecraft process.
 * The game process receives the official installed game's class loader/resources, while
 * all writable app-private files remain in Ice's own sandbox.
 */
class IceHostApplication : Application(), Application.ActivityLifecycleCallbacks {
    data class HostRuntime(
        val gameContext: Context,
        val classLoader: ClassLoader,
        val gameApplicationInfo: ApplicationInfo,
        val nativeLibraryPath: String,
        val versionName: String
    )

    companion object {
        private const val TAG = "IceMinecraftHost"
        @Volatile
        private var hostRuntime: HostRuntime? = null

        @JvmStatic
        fun requireGameClassLoader(): ClassLoader {
            return hostRuntime?.classLoader
                ?: throw IllegalStateException("Ice's Minecraft host process is not initialized.")
        }
    }

    private val isGameProcess: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            Application.getProcessName().endsWith(":minecraft")

    override fun onCreate() {
        super.onCreate()
        if (!isGameProcess) return

        try {
            initializeGameProcess()
            registerActivityLifecycleCallbacks(this)
            Log.i(TAG, "In-process Minecraft host initialized for ${hostRuntime?.versionName}")
        } catch (error: Throwable) {
            Log.e(TAG, "In-process Minecraft host initialization failed", error)
            getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                .edit()
                .putString("last_host_error", error.message ?: error.javaClass.simpleName)
                .apply()
            throw IllegalStateException("Ice could not initialize the Minecraft host: ${error.message}", error)
        }
    }

    private fun initializeGameProcess() {
        val prepared = IceMinecraftRuntime.inspectInstalledGame(this, IceMinecraftRuntime.GAME_PACKAGE)
        val hostInfo = super.getApplicationInfo()
        val gameInfo = ApplicationInfo(prepared.applicationInfo).apply {
            // The Activity belongs to Ice's process, so writable files are stored in
            // Ice's sandbox. We do not read or alter Minecraft's private app data.
            dataDir = hostInfo.dataDir
            deviceProtectedDataDir = hostInfo.deviceProtectedDataDir
            credentialProtectedDataDir = hostInfo.credentialProtectedDataDir
            uid = hostInfo.uid
        }

        // The forwarder is built by Ice. It loads the real library from the official
        // installed package and forwards the standard native Activity startup call.
        IceMinecraftNative.loadForwarder()
        if (!IceMinecraftNative.setRealLibraryPath(prepared.nativeLibrary.absolutePath)) {
            throw IllegalStateException("Ice's native game-entry forwarder rejected Minecraft's library path.")
        }

        hostRuntime = HostRuntime(
            gameContext = prepared.packageContext,
            classLoader = prepared.activityClassLoader,
            gameApplicationInfo = gameInfo,
            nativeLibraryPath = prepared.nativeLibrary.absolutePath,
            versionName = prepared.versionName
        )
        Thread.currentThread().contextClassLoader = prepared.activityClassLoader
    }

    override fun getClassLoader(): ClassLoader {
        return if (isGameProcess) hostRuntime?.classLoader ?: super.getClassLoader()
        else super.getClassLoader()
    }

    override fun getAssets(): android.content.res.AssetManager {
        return if (isGameProcess) hostRuntime?.gameContext?.assets ?: super.getAssets()
        else super.getAssets()
    }

    override fun getResources(): android.content.res.Resources {
        return if (isGameProcess) hostRuntime?.gameContext?.resources ?: super.getResources()
        else super.getResources()
    }

    override fun getApplicationInfo(): ApplicationInfo {
        return if (isGameProcess) hostRuntime?.gameApplicationInfo ?: super.getApplicationInfo()
        else super.getApplicationInfo()
    }

    override fun getPackageName(): String {
        return if (isGameProcess) IceMinecraftRuntime.GAME_PACKAGE else super.getPackageName()
    }

    override fun createPackageContext(packageName: String, flags: Int): Context {
        val runtime = hostRuntime
        if (isGameProcess && packageName == IceMinecraftRuntime.GAME_PACKAGE && runtime != null) {
            return runtime.gameContext
        }
        return super.createPackageContext(packageName, flags)
    }

    override fun getPackageCodePath(): String {
        return if (isGameProcess) hostRuntime?.gameContext?.packageCodePath ?: super.getPackageCodePath()
        else super.getPackageCodePath()
    }

    override fun getPackageResourcePath(): String {
        return if (isGameProcess) hostRuntime?.gameContext?.packageResourcePath ?: super.getPackageResourcePath()
        else super.getPackageResourcePath()
    }

    override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity.javaClass.name != IceMinecraftRuntime.MAIN_ACTIVITY_CLASS) return
        val runtime = hostRuntime ?: run {
            activity.finish()
            return
        }

        try {
            val activityContext = IceMinecraftActivityContext(
                base = runtime.gameContext,
                hostApplication = this,
                gameApplicationInfo = runtime.gameApplicationInfo
            )
            if (!IceMinecraftNative.bindActivityContext(activity, activityContext)) {
                throw IllegalStateException("Android did not allow Ice to attach the Minecraft resource context.")
            }
            val themeId = runtime.gameContext.packageManager.getActivityInfo(
                android.content.ComponentName(
                    IceMinecraftRuntime.GAME_PACKAGE,
                    IceMinecraftRuntime.MAIN_ACTIVITY_CLASS
                ),
                PackageManagerFlags.activityMetaData()
            ).theme
            if (themeId != 0) activity.setTheme(themeId)
        } catch (error: Throwable) {
            Log.e(TAG, "Could not prepare Minecraft Activity context", error)
            getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                .edit()
                .putString("last_host_error", error.message ?: error.javaClass.simpleName)
                .apply()
            activity.finish()
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (activity.javaClass.name == IceMinecraftRuntime.MAIN_ACTIVITY_CLASS && activity.isFinishing) {
            // This process contains the game engine. Restart it cleanly on the next Play.
            Handler(Looper.getMainLooper()).postDelayed(
                { Process.killProcess(Process.myPid()) },
                250L
            )
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityPreStarted(activity: Activity) = Unit
    override fun onActivityPreResumed(activity: Activity) = Unit
    override fun onActivityPrePaused(activity: Activity) = Unit
    override fun onActivityPreStopped(activity: Activity) = Unit
    override fun onActivityPreSaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityPostStarted(activity: Activity) = Unit
    override fun onActivityPostResumed(activity: Activity) = Unit
    override fun onActivityPostPaused(activity: Activity) = Unit
    override fun onActivityPostStopped(activity: Activity) = Unit
    override fun onActivityPostSaveInstanceState(activity: Activity, outState: Bundle) = Unit
}

private object PackageManagerFlags {
    fun activityMetaData(): Int {
        @Suppress("DEPRECATION")
        return android.content.pm.PackageManager.GET_META_DATA
    }
}
