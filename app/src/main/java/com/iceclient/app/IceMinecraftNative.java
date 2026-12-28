package com.iceclient.app;

import android.app.Activity;
import android.content.Context;

/**
 * JNI bridge for attaching the installed game's resource/class-loader Context.
 * The actual Minecraft native library is resolved by Android NativeActivity
 * through the game's BaseDexClassLoader, not by this helper.
 */
final class IceMinecraftNative {
    private static boolean loaded;

    private IceMinecraftNative() {}

    static synchronized void ensureLoaded() {
        if (loaded) return;
        System.loadLibrary("ice_core");
        loaded = true;
    }

    static native boolean bindActivityContext(Activity activity, Context replacementContext);
}
