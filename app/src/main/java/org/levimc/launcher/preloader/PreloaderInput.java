package org.levimc.launcher.preloader;

/**
 * Minimal input/runtime bridge for LeviLauncher's pinned native preloader.
 * Ice uses this only to initialize the preloader lifecycle and bind/clear the
 * current Activity. It does not bring in LeviLauncher account or Play checks.
 */
public final class PreloaderInput {
    private PreloaderInput() {}

    private static native void nativePrepareRuntime();
    private static native void nativeSetActivity(Object activity);
    private static native void nativeClearActivity();

    public static void prepareRuntime() {
        try {
            nativePrepareRuntime();
        } catch (UnsatisfiedLinkError ignored) {
            // Keep vanilla Minecraft launch available if optional preloader hooks are absent.
        }
    }

    public static void setActivity(Object activity) {
        try {
            nativeSetActivity(activity);
        } catch (UnsatisfiedLinkError ignored) {
            // Native input hooks are optional to launching the game itself.
        }
    }

    public static void clearActivity() {
        try {
            nativeClearActivity();
        } catch (UnsatisfiedLinkError ignored) {
            // The game may already have unloaded the preloader during shutdown.
        }
    }
}
