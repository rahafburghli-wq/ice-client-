package com.iceclient.launcher.game;

/**
 * JNI bridge to Ice's built-in Preloader native module.
 * Java overlay remains a fallback when the native module is not installed/loaded.
 */
public final class IceNativeBridge {
    private static final boolean AVAILABLE;

    static {
        boolean loaded;
        try {
            System.loadLibrary("ice_client_core");
            loaded = true;
        } catch (UnsatisfiedLinkError | SecurityException error) {
            loaded = false;
        }
        AVAILABLE = loaded;
    }

    private IceNativeBridge() {}

    private static native boolean nativeSetCrosshairEnabled(boolean enabled);
    private static native boolean nativeSetCrosshairSettings(
            int size, int opacity, float x, float y, boolean snapToCenter);

    public static boolean setCrosshairEnabled(boolean enabled) {
        if (!AVAILABLE) return false;
        try {
            return nativeSetCrosshairEnabled(enabled);
        } catch (UnsatisfiedLinkError error) {
            return false;
        }
    }

    public static boolean setCrosshairSettings(
            int size, int opacity, float x, float y, boolean snapToCenter) {
        if (!AVAILABLE) return false;
        try {
            return nativeSetCrosshairSettings(size, opacity, x, y, snapToCenter);
        } catch (UnsatisfiedLinkError error) {
            return false;
        }
    }
}
