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
        @Volatile
        private var hostApplication: IceHostApplication? = null

        @JvmStatic
        fun recordHostStage(stage: String) {
            val app = hostApplication ?: return
            try {
                app.getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_host_stage", stage)
                    .putLong("last_host_stage_time", System.currentTimeMillis())
                    .commit()
            } catch (error: Throwable) {
                Log.e(TAG, "Could not persist host stage: $stage", error)
            }
        }

        @JvmStatic
        fun recordHostFailure(stage: String, error: Throwable) {
            val app = hostApplication ?: return
            try {
                val report = buildString {
                    append("Ice Minecraft host failure\n")
                    append("Stage: ").append(stage).append('\n')
                    append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                    append("Android: ").append(Build.VERSION.RELEASE)
                        .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    append("Process: ").append(Application.getProcessName()).append('\n')
                    append("Time: ").append(System.currentTimeMillis()).append("\n\n")
                    append(Log.getStackTraceString(error))
                }
                val saved = app.getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_host_stage", stage)
                    .putString("last_host_error", error.message ?: error.javaClass.name)
                    .putString("last_host_crash_report", report)
                    .putLong("last_host_crash_time", System.currentTimeMillis())
                    .commit()
                if (!saved) Log.e(TAG, "SharedPreferences commit failed while recording $stage")
            } catch (recordError: Throwable) {
                Log.e(TAG, "Could not persist host failure from $stage", recordError)
            }
        }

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

        hostApplication = this
        recordHostStage("application.onCreate")
        try {
            installCrashRecorder()
            recordHostStage("application.crash_recorder_installed")
            initializeGameProcess()
            registerActivityLifecycleCallbacks(this)
            recordHostStage("application.lifecycle_callbacks_registered")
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
                val saved = getSharedPreferences("ice_host_state", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_host_crash_report", report)
                    .putString("last_host_error", error.message ?: error.javaClass.name)
                    .putString("last_host_stage", "uncaught_exception:" + thread.name)
                    .putLong("last_host_crash_time", System.currentTimeMillis())
                    .commit()
                if (!saved) Log.e(TAG, "Crash report SharedPreferences commit failed")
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
        recordHostStage("runtime.inspect_installed_game")
        val prepared = IceMinecraftRuntime.inspectInstalledGame(this, IceMinecraftRuntime.GAME_PACKAGE)
        recordHostStage("runtime.game_preflight_complete")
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
        recordHostStage("runtime.load_ice_jni_bridge")
        IceMinecraftNative.ensureLoaded()
        recordHostStage("runtime.ice_jni_bridge_loaded")

        hostRuntime = HostRuntime(
            gameContext = prepared.packageContext,
            classLoader = prepared.activityClassLoader,
            gameApplicationInfo = gameInfo,
            nativeLibraryPath = prepared.nativeLibrary.absolutePath,
            versionName = prepared.versionName
        )
        Thread.currentThread().contextClassLoader = prepared.activityClassLoader
        recordHostStage("runtime.class_loader_ready")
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

        recordHostStage("activity.on_pre_created")
        try {
            val activityContext = IceMinecraftActivityContext(
                base = activity.baseContext,
                hostApplication = this,
                gameContext = runtime.gameContext
            )
            if (!IceMinecraftNative.bindActivityContext(activity, activityContext)) {
                throw IllegalStateException("Android did not allow Ice to attach the Minecraft resource context.")
            }
            recordHostStage("activity.context_bound")
            // The installed Minecraft Activity is backed by GameActivity, which calls
            // AppCompatActivity.setContentView(). Its theme must descend from
            // Theme.AppCompat; Minecraft's normal manifest theme is a platform Material
            // theme and causes AppCompatDelegate to abort during onCreate().
            //
            // Android resource entry names preserve dots. The underscores are only used
            // in generated R.style field names, not in Resources.getIdentifier().
            val gameResources = runtime.gameContext.resources
            val gamePackage = IceMinecraftRuntime.GAME_PACKAGE
            val appCompatThemeNames = listOf(
                "Theme.AppCompat.NoActionBar",
                "Theme.AppCompat.Light.NoActionBar",
                "Theme.AppCompat.DayNight.NoActionBar",
                "Theme.AppCompat"
            )
            val resolvedTheme = appCompatThemeNames.firstNotNullOfOrNull { themeName ->
                val id = gameResources.getIdentifier(themeName, "style", gamePackage)
                if (id != 0) themeName to id else null
            } ?: throw IllegalStateException(
                "Minecraft's installed resources do not expose an AppCompat theme. " +
                    "Checked: ${appCompatThemeNames.joinToString()}"
            )

            // Check the exact AppCompat attribute that AppCompatDelegate uses to reject
            // non-AppCompat themes. This turns another bad theme selection into a useful
            // preflight error instead of the generic crash from GameActivity.onCreate().
            val appCompatWindowActionBarAttr = gameResources.getIdentifier(
                "windowActionBar",
                "attr",
                gamePackage
            )
            if (appCompatWindowActionBarAttr == 0) {
                throw IllegalStateException(
                    "Minecraft's resource table does not expose androidx.appcompat.R.attr.windowActionBar."
                )
            }

            activity.setTheme(resolvedTheme.second)
            val themeCheck = activity.obtainStyledAttributes(
                intArrayOf(appCompatWindowActionBarAttr)
            )
            val hasAppCompatWindowActionBar = try {
                themeCheck.hasValue(0)
            } finally {
                themeCheck.recycle()
            }
            if (!hasAppCompatWindowActionBar) {
                throw IllegalStateException(
                    "Resolved ${resolvedTheme.first} (0x${resolvedTheme.second.toString(16)}), " +
                        "but it did not provide AppCompat's windowActionBar attribute."
                )
            }

            Log.i(
                TAG,
                "Applied verified AppCompat theme ${resolvedTheme.first} " +
                    "(0x${resolvedTheme.second.toString(16)}) from $gamePackage"
            )
            recordHostStage("activity.appcompat_theme_verified")
            Log.i(TAG, "Preparing game Activity classLoader=${runtime.classLoader} nativeLibrary=${runtime.nativeLibraryPath}")
        } catch (error: Throwable) {
            Log.e(TAG, "Could not prepare Minecraft Activity context", error)
            recordHostFailure("activity.on_pre_created", error)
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
