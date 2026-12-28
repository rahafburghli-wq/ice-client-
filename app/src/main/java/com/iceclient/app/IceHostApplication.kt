package com.iceclient.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File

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
        val gameActivityInfo: ActivityInfo,
        val mergedResources: Resources,
        // Retain the loader so its ResourcesProviders stay alive for the game process.
        val resourcesLoader: ResourcesLoader,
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
        val hostResources = super.getResources()
        val (mergedResources, resourcesLoader) = mergeGameResources(
            hostResources = hostResources,
            gameApplicationInfo = prepared.applicationInfo
        )
        verifyMergedResourceTable(mergedResources, prepared)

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
            gameActivityInfo = prepared.activityInfo,
            mergedResources = mergedResources,
            resourcesLoader = resourcesLoader,
            nativeLibraryPath = prepared.nativeLibrary.absolutePath,
            versionName = prepared.versionName
        )
        Thread.currentThread().contextClassLoader = prepared.activityClassLoader
        recordHostStage("runtime.class_loader_ready")
    }

    /**
     * Builds one public Resources table containing both packages:
     * Ice/AppCompat is linked at package ID 0x80, while Minecraft keeps
     * its normal package ID (usually 0x7f). This avoids numeric resource
     * ID collisions while preserving Minecraft's own resources and assets.
     */
    private fun mergeGameResources(
        hostResources: Resources,
        gameApplicationInfo: ApplicationInfo
    ): Pair<Resources, ResourcesLoader> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            throw IllegalStateException(
                "Minecraft in-client hosting requires Android 11 or newer " +
                    "for the public ResourcesLoader API."
            )
        }

        val baseApk = gameApplicationInfo.sourceDir
        if (baseApk.isNullOrBlank() || !File(baseApk).isFile) {
            throw IllegalStateException("Android did not provide Minecraft's base APK path.")
        }

        val apkPaths = buildList {
            add(baseApk)
            gameApplicationInfo.splitSourceDirs
                ?.filter { it.isNotBlank() }
                ?.forEach { add(it) }
        }.distinct()

        val loader = ResourcesLoader()
        var loadedBaseApk = false
        apkPaths.forEachIndexed { index, apkPath ->
            try {
                val provider = ParcelFileDescriptor.open(
                    File(apkPath),
                    ParcelFileDescriptor.MODE_READ_ONLY
                ).use { descriptor ->
                    ResourcesProvider.loadFromApk(descriptor)
                }
                loader.addProvider(provider)
                if (index == 0) loadedBaseApk = true
                Log.i(TAG, "Added Minecraft resource provider: $apkPath")
            } catch (error: Throwable) {
                if (index == 0) {
                    throw IllegalStateException(
                        "Ice could not load Minecraft's base resource table: $apkPath",
                        error
                    )
                }
                // Some ABI/config splits contain no resources. The base APK remains required.
                Log.w(TAG, "Skipping Minecraft split without a loadable resource table: $apkPath", error)
            }
        }

        if (!loadedBaseApk) {
            throw IllegalStateException("Minecraft's base APK resource table was not loaded.")
        }

        // This Activity is declared by Ice, so start with Ice Resources and add
        // Minecraft's APK resource table. Both package IDs are then addressable
        // through the same Resources instance used by AppCompat and GameActivity.
        hostResources.addLoaders(loader)
        Log.i(
            TAG,
            "Merged resource tables: Ice package ID=0x80, Minecraft package ID=0x7f expected; " +
                "providers=${loader.providers.size}"
        )
        return hostResources to loader
    }

    /**
     * Fail early with useful diagnostics if AppCompat's generated IDs still
     * resolve against Minecraft's table or if either class comes from an
     * unexpected class loader.
     */
    private fun verifyMergedResourceTable(
        resources: Resources,
        prepared: IceMinecraftRuntime.PreparedGame
    ) {
        val activityClass = Class.forName(
            IceMinecraftRuntime.MAIN_ACTIVITY_CLASS,
            false,
            prepared.activityClassLoader
        )
        val appCompatClass = Class.forName(
            "androidx.appcompat.app.AppCompatDelegateImpl",
            false,
            prepared.activityClassLoader
        )
        val contentFrameClass = Class.forName(
            "androidx.appcompat.widget.ContentFrameLayout",
            false,
            appCompatClass.classLoader
        )
        val appCompatIds = Class.forName(
            "androidx.appcompat.R\$id",
            false,
            appCompatClass.classLoader
        )
        val appCompatLayouts = Class.forName(
            "androidx.appcompat.R\$layout",
            false,
            appCompatClass.classLoader
        )

        val contentId = appCompatIds.getField("action_bar_activity_content").getInt(null)
        val simpleLayoutId = appCompatLayouts.getField("abc_screen_simple").getInt(null)
        val contentName = resources.getResourceName(contentId)
        val layoutName = resources.getResourceName(simpleLayoutId)
        val hostThemeId = R.style.IceMinecraftHostTheme
        val hostThemeName = resources.getResourceName(hostThemeId)
        val gameThemeId = prepared.activityInfo.theme.takeIf { it != 0 }
            ?: prepared.applicationInfo.theme

        Log.i(
            TAG,
            "ClassLoaders: MainActivity=${activityClass.classLoader}; " +
                "AppCompatDelegateImpl=${appCompatClass.classLoader}; " +
                "ContentFrameLayout=${contentFrameClass.classLoader}"
        )
        Log.i(
            TAG,
            "Resource IDs: AppCompat content=0x${Integer.toHexString(contentId)} " +
                "($contentName); AppCompat layout=0x${Integer.toHexString(simpleLayoutId)} " +
                "($layoutName); Ice theme=0x${Integer.toHexString(hostThemeId)} " +
                "($hostThemeName); Minecraft theme=0x${Integer.toHexString(gameThemeId)}"
        )

        check(((contentId ushr 24) and 0xff) == 0x80) {
            "AppCompat content ID was not linked into Ice's 0x80 resource package: " +
                "0x${Integer.toHexString(contentId)}"
        }
        check(((simpleLayoutId ushr 24) and 0xff) == 0x80) {
            "AppCompat layout ID was not linked into Ice's 0x80 resource package: " +
                "0x${Integer.toHexString(simpleLayoutId)}"
        }
        check(((hostThemeId ushr 24) and 0xff) == 0x80) {
            "Ice's AppCompat host theme was not linked into package ID 0x80: " +
                "0x${Integer.toHexString(hostThemeId)}"
        }
        check(resources.getResourceEntryName(contentId) == "action_bar_activity_content") {
            "AppCompat content ID resolved to an unexpected resource: $contentName"
        }
        check(resources.getResourceEntryName(simpleLayoutId) == "abc_screen_simple") {
            "AppCompat simple layout ID resolved to an unexpected resource: $layoutName"
        }
    }

    override fun getClassLoader(): ClassLoader {
        return if (isGameProcess) hostRuntime?.classLoader ?: super.getClassLoader()
        else super.getClassLoader()
    }

    override fun getAssets(): android.content.res.AssetManager {
        return if (isGameProcess) hostRuntime?.mergedResources?.assets ?: super.getAssets()
        else super.getAssets()
    }

    override fun getResources(): android.content.res.Resources {
        return if (isGameProcess) hostRuntime?.mergedResources ?: super.getResources()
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
            // The replacement Context exposes the merged Ice (0x80) + Minecraft
            // (0x7f) Resources table, so AppCompat and GameActivity resolve IDs
            // against the same combined table. The merged Theme starts with Ice's
            // AppCompat parent and then applies Minecraft's declared styles.
            val minecraftActivityTheme = runtime.mergedResources.newTheme().apply {
                // Start with Ice's AppCompat parent theme from package ID 0x80,
                // then layer Minecraft's own application and Activity styles (0x7f).
                applyStyle(R.style.IceMinecraftHostTheme, true)
                runtime.gameApplicationInfo.theme.takeIf { it != 0 }
                    ?.let { applyStyle(it, true) }
                runtime.gameActivityInfo.theme.takeIf { it != 0 }
                    ?.let { applyStyle(it, true) }
            }
            val activityContext = IceMinecraftActivityContext(
                base = activity.baseContext,
                hostApplication = this,
                gameContext = runtime.gameContext,
                mergedResources = runtime.mergedResources,
                activityTheme = minecraftActivityTheme
            )
            if (!IceMinecraftNative.bindActivityContext(activity, activityContext)) {
                throw IllegalStateException("Android did not allow Ice to attach the Minecraft resource context.")
            }
            recordHostStage("activity.context_bound")

            activity.setTheme(minecraftActivityTheme)
            recordHostStage("activity.minecraft_theme_applied")
            Log.i(
                TAG,
                "Applied merged AppCompat/Minecraft theme; classLoader=${runtime.classLoader} " +
                    "nativeLibrary=${runtime.nativeLibraryPath}"
            )
        } catch (error: Throwable) {
            Log.e(TAG, "Could not prepare Minecraft Activity context/theme", error)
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
