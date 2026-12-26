package org.levimc.launcher.core.discord;

import android.app.Application;

/** Ice build shim: optional Discord Rich Presence is intentionally disabled. */
public final class DiscordPresence {
    private DiscordPresence() {}

    public static void initialize(Application application) {
        // No-op: the upstream optional Discord Social SDK is not packaged.
    }

    public static boolean isConfigured() {
        return false;
    }

    public static void refresh() {
        // No-op while Rich Presence is disabled in Ice builds.
    }

    public static void shutdown() {
        // No-op while Rich Presence is disabled in Ice builds.
    }
}
