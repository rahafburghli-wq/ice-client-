package org.levimc.launcher.util

import android.util.Log

/**
 * Minimal JNI compatibility surface used by LeviLauncher's pinned gxcore runtime.
 * No launcher login, Play Store ownership, installer-source, or license checks are included.
 */
object NativeBridgeHelper {
    private const val TAG = "IceNativeBridge"

    @Volatile
    private var gxcoreLoaded = false

    @JvmStatic
    fun loadMinecraftRuntime(libraryPath: String, telemetryPath: String?) {
        ensureGxCoreLoaded()
        val nativeError = nativeLoadMinecraftRuntime(libraryPath, telemetryPath)
        if (!nativeError.isNullOrBlank()) {
            throw UnsatisfiedLinkError(nativeError)
        }
        Log.i(TAG, "Minecraft native dependency graph initialized")
    }

    @JvmStatic
    fun bootstrapGxCore() {
        ensureGxCoreLoaded()
        nativeBootstrapGxCore()
        Log.i(TAG, "gxcore bootstrap completed")
    }

    @JvmStatic
    private fun ensureGxCoreLoaded() {
        if (gxcoreLoaded) return
        synchronized(this) {
            if (gxcoreLoaded) return
            // GxCore's optional social ABI imports are provided by Ice's own
            // ARM64 core. Load that real library first so Android resolves gxcore's
            // DT_NEEDED entry without the Discord Social SDK.
            System.loadLibrary("ice_core")
            System.loadLibrary("gxcore")
            gxcoreLoaded = true
        }
    }

    @JvmStatic
    private external fun nativeLoadMinecraftRuntime(libraryPath: String, telemetryPath: String?): String?

    @JvmStatic
    private external fun nativeBootstrapGxCore()
}
