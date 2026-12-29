package com.iceclient.app

import android.app.Activity
import android.app.Application
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import dev.clawz.android.ClawzRuntime
import java.util.WeakHashMap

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

    @Volatile
    private var clawzInitialized = false

    @Volatile
    private var clawzGameHookAttached = false

    private var clawzAttachWarningLogged = false

    private data class ClawzControls(
        val container: FrameLayout,
        val touchLayer: View,
        val toggleButton: TextView
    )

    private val clawzControls = WeakHashMap<Activity, ClawzControls>()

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
        recordHostStage("runtime.levi_native_runtime_prepare")
        IceMinecraftGameRuntime.prepare(this, null)
        recordHostStage("runtime.levi_native_runtime_ready")
        recordHostStage("runtime.game_preflight_complete")
        val hostInfo = super.getApplicationInfo()
        val mergedResources = IceResourceTableMerger.merge(
            hostResources = super.getResources(),
            gameApplicationInfo = prepared.applicationInfo
        )
        verifyMergedResourceTable(mergedResources, prepared)

        val gameInfo = ApplicationInfo(prepared.applicationInfo).apply {
            // The Activity belongs to Ice's process, so writable files are stored in
            // Ice's sandbox. We do not read or alter Minecraft's private app data.
            dataDir = hostInfo.dataDir
            deviceProtectedDataDir = hostInfo.deviceProtectedDataDir
            uid = hostInfo.uid
            // Keep the installed Minecraft source APK and Ice-owned native runtime path visible.
            nativeLibraryDir = hostInfo.nativeLibraryDir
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
            nativeLibraryPath = prepared.nativeLibrary.absolutePath,
            versionName = prepared.versionName
        )
        Thread.currentThread().contextClassLoader = prepared.activityClassLoader
        recordHostStage("runtime.class_loader_ready")

        // Load Clawz inside the same :minecraft process as the installed Bedrock engine.
        // The native hook is pinned to the user's 70v2 ELF build ID and refuses mismatches.
        try {
            recordHostStage("runtime.clawz_initializing")
            clawzInitialized = ClawzRuntime.initialize(this)
            if (clawzInitialized) {
                ClawzRuntime.setInGame(true)
                recordHostStage("runtime.clawz_initialized")
                tryAttachClawzToGame("application_onCreate")
            } else {
                Log.w(TAG, "Clawz Android runtime returned false during initialization.")
                recordHostStage("runtime.clawz_initialization_failed")
            }
        } catch (error: Throwable) {
            clawzInitialized = false
            Log.e(TAG, "Clawz could not initialize; vanilla Bedrock host will continue.", error)
            recordHostStage("runtime.clawz_initialization_failed")
        }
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
        val hostClassLoader = IceHostApplication::class.java.classLoader
            ?: throw IllegalStateException("Ice host class loader is unavailable.")

        val activityClass = Class.forName(
            IceMinecraftRuntime.MAIN_ACTIVITY_CLASS,
            false,
            prepared.activityClassLoader
        )
        val gameAppCompatClass = Class.forName(
            "androidx.appcompat.app.AppCompatDelegateImpl",
            false,
            prepared.activityClassLoader
        )
        val contentFrameClass = Class.forName(
            "androidx.appcompat.widget.ContentFrameLayout",
            false,
            gameAppCompatClass.classLoader
        )

        // The Minecraft Activity resolves AppCompat through Minecraft's class loader.
        // Ice's own generated R constants must be loaded separately from Ice's loader.
        val gameAppCompatIds = Class.forName(
            "androidx.appcompat.R\$id",
            false,
            gameAppCompatClass.classLoader
        )
        val gameAppCompatLayouts = Class.forName(
            "androidx.appcompat.R\$layout",
            false,
            gameAppCompatClass.classLoader
        )
        val hostAppCompatIds = Class.forName(
            "androidx.appcompat.R\$id",
            false,
            hostClassLoader
        )
        val hostAppCompatLayouts = Class.forName(
            "androidx.appcompat.R\$layout",
            false,
            hostClassLoader
        )

        val gameContentId = gameAppCompatIds.getField("action_bar_activity_content").getInt(null)
        val gameSimpleLayoutId = gameAppCompatLayouts.getField("abc_screen_simple").getInt(null)
        val hostContentId = hostAppCompatIds.getField("action_bar_activity_content").getInt(null)
        val hostSimpleLayoutId = hostAppCompatLayouts.getField("abc_screen_simple").getInt(null)

        // Resolve Minecraft's IDs in both its original Resources and the merged table.
        // A 0x7f ID here is expected: the class belongs to the installed Minecraft APK.
        val gameContentName = prepared.packageContext.resources.getResourceName(gameContentId)
        val mergedGameContentName = resources.getResourceName(gameContentId)
        val gameLayoutName = prepared.packageContext.resources.getResourceName(gameSimpleLayoutId)
        val mergedGameLayoutName = resources.getResourceName(gameSimpleLayoutId)

        // Resolve Ice's generated IDs against the merged host + Minecraft Resources.
        val hostContentName = resources.getResourceName(hostContentId)
        val hostLayoutName = resources.getResourceName(hostSimpleLayoutId)
        val hostThemeId = R.style.IceMinecraftHostTheme
        val hostThemeName = resources.getResourceName(hostThemeId)
        val gameThemeId = prepared.activityInfo.theme.takeIf { it != 0 }
            ?: prepared.applicationInfo.theme
        val gameThemeName = if (gameThemeId != 0) {
            runCatching { resources.getResourceName(gameThemeId) }
                .getOrElse { "unresolved:${it.javaClass.simpleName}" }
        } else {
            "none"
        }

        val gameActivityBaseClass = generateSequence(activityClass.superclass) { it.superclass }
            .firstOrNull { it.name == "com.google.androidgamesdk.GameActivity" }

        Log.i(
            TAG,
            "ClassLoaders: MainActivity=${activityClass.classLoader}; " +
                "GameActivity=${gameActivityBaseClass?.classLoader}; " +
                "Minecraft AppCompatDelegateImpl=${gameAppCompatClass.classLoader}; " +
                "Minecraft ContentFrameLayout=${contentFrameClass.classLoader}; " +
                "Ice AppCompat R=${hostAppCompatIds.classLoader}; " +
                "Minecraft AppCompat R=${gameAppCompatIds.classLoader}"
        )
        Log.i(
            TAG,
            "AppCompat resource IDs: Ice content=0x${Integer.toHexString(hostContentId)} " +
                "($hostContentName); Ice layout=0x${Integer.toHexString(hostSimpleLayoutId)} " +
                "($hostLayoutName); Minecraft content=0x${Integer.toHexString(gameContentId)} " +
                "($gameContentName; merged=$mergedGameContentName); " +
                "Minecraft layout=0x${Integer.toHexString(gameSimpleLayoutId)} " +
                "($gameLayoutName; merged=$mergedGameLayoutName)"
        )
        Log.i(
            TAG,
            "Theme resources: Ice=0x${Integer.toHexString(hostThemeId)} ($hostThemeName); " +
                "Minecraft=0x${Integer.toHexString(gameThemeId)} ($gameThemeName)"
        )

        check(((hostContentId ushr 24) and 0xff) == 0x80) {
            "Ice AppCompat content ID was not linked into package 0x80: " +
                "0x${Integer.toHexString(hostContentId)}"
        }
        check(((hostSimpleLayoutId ushr 24) and 0xff) == 0x80) {
            "Ice AppCompat layout ID was not linked into package 0x80: " +
                "0x${Integer.toHexString(hostSimpleLayoutId)}"
        }
        check(((hostThemeId ushr 24) and 0xff) == 0x80) {
            "Ice host theme was not linked into package 0x80: " +
                "0x${Integer.toHexString(hostThemeId)}"
        }
        check(resources.getResourceEntryName(hostContentId) == "action_bar_activity_content") {
            "Ice AppCompat content ID resolved to an unexpected resource: $hostContentName"
        }
        check(resources.getResourceEntryName(hostSimpleLayoutId) == "abc_screen_simple") {
            "Ice AppCompat layout ID resolved to an unexpected resource: $hostLayoutName"
        }
        check(prepared.packageContext.resources.getResourceEntryName(gameContentId) ==
            "action_bar_activity_content"
        ) {
            "Minecraft AppCompat content ID did not resolve in Minecraft's own resource table: " +
                "0x${Integer.toHexString(gameContentId)} -> $gameContentName"
        }
        check(resources.getResourceEntryName(gameContentId) == "action_bar_activity_content") {
            "Minecraft AppCompat content ID did not resolve in the merged resource table: " +
                "0x${Integer.toHexString(gameContentId)} -> $mergedGameContentName"
        }
        check(prepared.packageContext.resources.getResourceEntryName(gameSimpleLayoutId) ==
            "abc_screen_simple"
        ) {
            "Minecraft AppCompat layout ID did not resolve in Minecraft's own resource table: " +
                "0x${Integer.toHexString(gameSimpleLayoutId)} -> $gameLayoutName"
        }
        check(resources.getResourceEntryName(gameSimpleLayoutId) == "abc_screen_simple") {
            "Minecraft AppCompat layout ID did not resolve in the merged resource table: " +
                "0x${Integer.toHexString(gameSimpleLayoutId)} -> $mergedGameLayoutName"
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
            try {
                if (clawzInitialized) ClawzRuntime.shutdown()
            } catch (error: Throwable) {
                Log.w(TAG, "Could not shut down Clawz cleanly before the game process exits.", error)
            }
            clawzGameHookAttached = false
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
    override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity.javaClass.name == IceMinecraftRuntime.MAIN_ACTIVITY_CLASS) {
            org.levimc.launcher.preloader.PreloaderInput.setActivity(activity)
            if (clawzInitialized) {
                ClawzRuntime.setInGame(true)
                tryAttachClawzToGame("activity_post_created")
                installClawzControls(activity)
            }
        }
    }

    override fun onActivityPreDestroyed(activity: Activity) {
        if (activity.javaClass.name == IceMinecraftRuntime.MAIN_ACTIVITY_CLASS) {
            val controls = clawzControls.remove(activity)
            controls?.let { (activity.window.decorView as? ViewGroup)?.removeView(it.container) }
            if (clawzInitialized) {
                try {
                    ClawzRuntime.setInGame(false)
                } catch (error: Throwable) {
                    Log.w(TAG, "Could not reset Clawz game state during Activity teardown.", error)
                }
            }
            org.levimc.launcher.preloader.PreloaderInput.clearActivity()
        }
    }
    override fun onActivityPostStarted(activity: Activity) {
        if (activity.javaClass.name == IceMinecraftRuntime.MAIN_ACTIVITY_CLASS) {
            tryAttachClawzToGame("activity_post_started")
        }
    }
    override fun onActivityPostResumed(activity: Activity) {
        if (activity.javaClass.name == IceMinecraftRuntime.MAIN_ACTIVITY_CLASS) {
            tryAttachClawzToGame("activity_post_resumed")
        }
    }
    override fun onActivityPostPaused(activity: Activity) = Unit
    override fun onActivityPostStopped(activity: Activity) = Unit
    override fun onActivityPostSaveInstanceState(activity: Activity, outState: Bundle) = Unit

    private fun tryAttachClawzToGame(stage: String) {
        if (!clawzInitialized || clawzGameHookAttached) return
        try {
            if (ClawzRuntime.attachToGame()) {
                clawzGameHookAttached = true
                clawzAttachWarningLogged = false
                recordHostStage("clawz.egl_hook_attached")
                Log.i(TAG, "Clawz EGL hook attached to the matching Bedrock build at $stage.")
                for ((activity, controls) in clawzControls) {
                    controls.toggleButton.isEnabled = true
                    controls.toggleButton.alpha = 1.0f
                }
            } else if (!clawzAttachWarningLogged) {
                clawzAttachWarningLogged = true
                recordHostStage("clawz.waiting_for_matching_bedrock_library")
                Log.i(TAG, "Clawz is waiting for the matching libminecraftpe.so to load; retry stage=$stage.")
            }
        } catch (error: Throwable) {
            Log.e(TAG, "Clawz attachment attempt failed at $stage; Bedrock will continue without the hook.", error)
            recordHostStage("clawz.egl_hook_attach_failed")
        }
    }

    private fun installClawzControls(activity: Activity) {
        if (clawzControls.containsKey(activity)) return
        val decor = activity.window.decorView as? ViewGroup ?: return
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density + 0.5f).toInt()

        val container = FrameLayout(activity)
        val touchLayer = object : View(activity) {
            init {
                isClickable = true
                setBackgroundColor(Color.TRANSPARENT)
                visibility = View.GONE
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (!clawzGameHookAttached || !ClawzRuntime.isMenuOpen()) return false
                ClawzRuntime.onTouchEvent(event)
                return true
            }
        }
        container.addView(
            touchLayer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val toggleButton = TextView(activity).apply {
            text = "C"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "Toggle Clawz Client menu"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(26, 48, 76))
                setStroke(dp(2), Color.rgb(105, 190, 255))
            }
            elevation = dp(8).toFloat()
            isEnabled = clawzGameHookAttached
            alpha = if (isEnabled) 1.0f else 0.45f
            setOnClickListener {
                if (!clawzGameHookAttached) return@setOnClickListener
                ClawzRuntime.toggleMenu()
                val open = ClawzRuntime.isMenuOpen()
                touchLayer.visibility = if (open) View.VISIBLE else View.GONE
                text = if (open) "×" else "C"
            }
        }
        val buttonParams = FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(12)
            marginEnd = dp(12)
        }
        container.addView(toggleButton, buttonParams)
        decor.addView(
            container,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        clawzControls[activity] = ClawzControls(container, touchLayer, toggleButton)
    }
}

private object PackageManagerFlags {
    fun activityMetaData(): Int {
        @Suppress("DEPRECATION")
        return android.content.pm.PackageManager.GET_META_DATA
    }
}
