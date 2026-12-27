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
            installCrashRecorder()
            initializeGameProcess()
            registerActivityLifecycleCallbacks(this)
            getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                .edit()
                .putLong("last_host_started_at", System.currentTimeMillis())
                .apply()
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

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val report = buildString {
                    append("Ice Minecraft host Java crash\n")
                    append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                    append("Android: ").append(Build.VERSION.RELEASE)
                        .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    append("Thread: ").append(thread.name).append('\n')
                    append("Time: ").append(System.currentTimeMillis()).append("\n\n")
                    append(Log.getStackTraceString(error))
                }
                getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_host_crash_report", report)
                    .putString("last_host_error", error.message ?: error.javaClass.simpleName)
                    .putLong("last_host_crash_time", System.currentTimeMillis())
                    .apply()
                Log.e(TAG, "Captured Minecraft host Java crash report", error)
            } catch (recordError: Throwable) {
                Log.e(TAG, "Could not persist Minecraft host crash report", recordError)
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
            }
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
            uid = hostInfo.uid
        }

        // Load Ice's small JNI context bridge. GameActivity/NativeActivity resolves
        // Minecraft's native library through the installed game's class loader.
        IceMinecraftNative.ensureLoaded()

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

    override fun getPackageManager(): android.content.pm.PackageManager {
        return if (isGameProcess) hostRuntime?.gameContext?.packageManager ?: super.getPackageManager()
        else super.getPackageManager()
    }

    override fun getContentResolver(): android.content.ContentResolver {
        return if (isGameProcess) hostRuntime?.gameContext?.contentResolver ?: super.getContentResolver()
        else super.getContentResolver()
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
                base = activity.baseContext,
                hostApplication = this,
                gameContext = runtime.gameContext
            )
            if (!IceMinecraftNative.bindActivityContext(activity, activityContext)) {
                throw IllegalStateException("Android did not allow Ice to attach the Minecraft resource context.")
            }
            val gameActivityInfo = runtime.gameContext.packageManager.getActivityInfo(
                android.content.ComponentName(
                    IceMinecraftRuntime.GAME_PACKAGE,
                    IceMinecraftRuntime.MAIN_ACTIVITY_CLASS
                ),
                PackageManagerFlags.activityMetaData()
            )
            // If the game Activity has no explicit theme, it inherits the game's
            // application theme. Do not leave GameActivity on Ice's launcher theme.
            val themeId = gameActivityInfo.theme.takeIf { it != 0 }
                ?: runtime.gameContext.applicationInfo.theme
            if (themeId != 0) {
                activity.setTheme(themeId)
                Log.i(TAG, "Applied Minecraft theme resource 0x${themeId.toString(16)}")
            } else {
                Log.w(TAG, "Minecraft does not declare an Activity or application theme.")
            }
            Log.i(TAG, "Preparing game Activity classLoader=${runtime.classLoader} nativeLibrary=${runtime.nativeLibraryPath}")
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
