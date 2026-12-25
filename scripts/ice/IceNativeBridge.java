package com.iceclient.launcher.game;

import java.io.File;

/**
 * Loads the exact instance-installed Ice Core library so the JNI bridge and
 * Android Preloader address the same shared-object instance.
 */
public final class IceNativeBridge {
    private static volatile String loadedPath;

    private IceNativeBridge() {}

    private static native boolean nativeSetCrosshairEnabled(boolean enabled);
    private static native boolean nativeSetCrosshairSettings(
            int size, int opacity, float x, float y, boolean snapToCenter);

    public static synchronized boolean loadInstalledLibrary(File library) {
        if (library == null || !library.isFile()) return false;
        String path = library.getAbsolutePath();
        if (path.equals(loadedPath)) return true;
        try {
            System.load(path);
            loadedPath = path;
            return true;
        } catch (UnsatisfiedLinkError | SecurityException error) {
            return false;
        }
    }

    public static boolean setCrosshairEnabled(boolean enabled) {
        if (loadedPath == null) return false;
        try {
            return nativeSetCrosshairEnabled(enabled);
        } catch (UnsatisfiedLinkError error) {
            return false;
        }
    }

    public static boolean setCrosshairSettings(
            int size, int opacity, float x, float y, boolean snapToCenter) {
        if (loadedPath == null) return false;
        try {
            return nativeSetCrosshairSettings(size, opacity, x, y, snapToCenter);
        } catch (UnsatisfiedLinkError error) {
            return false;
        }
    }
}
