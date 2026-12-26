package com.iceclient.app.runtime;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.iceclient.app.MinecraftAppLauncher;

import org.levimc.launcher.core.minecraft.MinecraftActivityState;
import org.levimc.launcher.core.minecraft.MinecraftLauncher;
import org.levimc.launcher.core.minecraft.MinecraftVersion;
import org.levimc.launcher.core.versions.GameVersion;

import java.util.List;

/** Starts the installed, licensed Bedrock app inside Ice using LeviLauncher's Android runtime. */
public final class LeviBedrockRuntimeAdapter implements BedrockRuntimeAdapter {
    private final Context appContext;
    private volatile State state = State.UNAVAILABLE;

    public LeviBedrockRuntimeAdapter(Context context) {
        appContext = context.getApplicationContext();
        state = isAvailable() ? State.IDLE : State.UNAVAILABLE;
    }

    @Override
    public State getState() {
        return state;
    }

    @Override
    public boolean isAvailable() {
        MinecraftAppLauncher.Installation installed = releaseInstallation();
        return Build.VERSION.SDK_INT >= 28
                && android.os.Process.is64Bit()
                && supportsArm64()
                && installed != null
                && MinecraftVersion.isAtLeast(installed.versionName, "1.21.80");
    }

    public String getAvailabilityMessage() {
        if (Build.VERSION.SDK_INT < 28) {
            return "Ice's Bedrock runtime requires Android 9 or newer.";
        }
        if (!android.os.Process.is64Bit() || !supportsArm64()) {
            return "This runtime build requires a 64-bit ARM64 Android device.";
        }
        MinecraftAppLauncher.Installation installed = releaseInstallation();
        if (installed == null) {
            List<MinecraftAppLauncher.Installation> all = MinecraftAppLauncher.findInstalled(appContext);
            if (all.isEmpty()) {
                return "Install the official Minecraft Bedrock app from Google Play with an account that owns the game.";
            }
            return "This runtime currently supports the Google Play release of Minecraft Bedrock, not Minecraft Preview. Install the official release to continue.";
        }
        if (!MinecraftVersion.isAtLeast(installed.versionName, "1.21.80")) {
            return "Minecraft " + installed.versionName + " is too old for this runtime. Update Minecraft from Google Play and try again.";
        }
        return "Minecraft is not ready for the Ice runtime.";
    }

    @Override
    public void launch(Context context, Listener listener) {
        if (!(context instanceof Activity)) {
            fail(listener, "Launch Minecraft from Ice's main screen.");
            return;
        }
        Activity activity = (Activity) context;
        MinecraftAppLauncher.Installation installation = releaseInstallation();
        if (!isAvailable() || installation == null) {
            fail(listener, getAvailabilityMessage());
            return;
        }

        try {
            state = State.PREPARING;
            notify(listener, state, "Preparing the official Minecraft runtime…");

            GameVersion version = new GameVersion(
                    "installed",
                    installation.versionName,
                    installation.versionName,
                    null,
                    true,
                    MinecraftLauncher.MC_PACKAGE_NAME,
                    ""
            );
            new MinecraftLauncher(activity).launch(new Intent(), version, new MinecraftLauncher.LaunchCallback() {
                @Override
                public void onLaunchStarted() {
                    state = State.RUNNING;
                    notify(listener, state, "Minecraft is launching inside Ice.");
                }

                @Override
                public void onLaunchFailed(Exception error) {
                    String message = error == null || error.getMessage() == null
                            ? "The Bedrock runtime could not start Minecraft."
                            : error.getMessage();
                    fail(listener, message);
                }
            });
        } catch (Throwable error) {
            fail(listener, error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        }
    }

    @Override
    public void stop(Listener listener) {
        state = State.STOPPING;
        notify(listener, state, "Closing Minecraft…");
        Activity gameActivity = MinecraftActivityState.getCurrentActivity();
        if (gameActivity != null) {
            gameActivity.runOnUiThread(gameActivity::finish);
        }
        state = State.IDLE;
        notify(listener, state, "Minecraft closed.");
    }

    private MinecraftAppLauncher.Installation releaseInstallation() {
        for (MinecraftAppLauncher.Installation candidate : MinecraftAppLauncher.findInstalled(appContext)) {
            if (MinecraftLauncher.MC_PACKAGE_NAME.equals(candidate.packageName)) return candidate;
        }
        return null;
    }

    private static boolean supportsArm64() {
        for (String abi : Build.SUPPORTED_ABIS) {
            if ("arm64-v8a".equals(abi)) return true;
        }
        return false;
    }

    private void fail(Listener listener, String detail) {
        state = State.FAILED;
        notify(listener, state, detail);
    }

    private static void notify(Listener listener, State state, String detail) {
        if (listener != null) listener.onStateChanged(state, detail);
    }
}
