package com.iceclient.app;

import android.app.Activity;
import android.content.Context;

/**
 * JNI entry points for Ice's in-client Minecraft host. The library is an Ice-owned
 * native forwarder, not a copy of Minecraft's library.
 */
final class IceMinecraftNative {
    private static boolean loaded;

    private IceMinecraftNative() {}

    static synchronized void loadForwarder() {
        if (loaded) return;
        System.loadLibrary("minecraftpe");
        loaded = true;
    }

    static native boolean setRealLibraryPath(String path);

    static native boolean bindActivityContext(Activity activity, Context replacementContext);
}
