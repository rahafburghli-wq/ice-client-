package com.iceclient.app.runtime;

import android.content.Context;

/**
 * Ice-owned boundary for a future Bedrock runtime integration.
 *
 * This is an interface only. It intentionally contains no copied launcher,
 * authentication, package-discovery, native-loading or session code.
 */
public interface BedrockRuntimeAdapter {
    enum State {
        UNAVAILABLE,
        IDLE,
        PREPARING,
        RUNNING,
        STOPPING,
        FAILED
    }

    interface Listener {
        void onStateChanged(State state, String detail);
    }

    State getState();

    boolean isAvailable();

    void launch(Context context, Listener listener);

    void stop(Listener listener);
}
