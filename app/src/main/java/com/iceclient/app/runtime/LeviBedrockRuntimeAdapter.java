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
import org.levimc.launcher.core.versions.VersionManager;
import org.levimc.launcher.util.PlayStoreValidator;

import java.util.List;

/** Uses LeviLauncher's in-process Bedrock runtime while retaining its Play Store launch guard. */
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
                && MinecraftVersion.isAtLeast(installed.versionName, "1.21.80")
                && PlayStoreValidator.isMinecraftFromPlayStore(appContext);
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
                return "Minecraft Bedrock is not installed. You can still use Ice's launcher, LeviMC browser, module settings, accounts, and file manager.";
            }
            return "Minecraft Preview is detected, but this runtime requires the official Minecraft Bedrock release.";
        }
        if (!MinecraftVersion.isAtLeast(installed.versionName, "1.21.80")) {
            return "Minecraft " + installed.versionName + " is too old for this runtime. Update the official game and try again.";
        }
        if (!PlayStoreValidator.isMinecraftFromPlayStore(appContext)) {
            return "Minecraft is detected, but LeviLauncher's launch guard requires the package installer to be Google Play. This installer-source check is not itself proof of account ownership.";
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
        if (!isAvailable()) {
            fail(listener, getAvailabilityMessage());
            return;
        }

        try {
            state = State.PREPARING;
            dispatchState(listener, state, "Preparing the installed Minecraft runtime…");

            VersionManager versionManager = VersionManager.get(activity);
            versionManager.reload();
            GameVersion version = null;
            for (GameVersion candidate : versionManager.getInstalledVersions()) {
                if (candidate != null && candidate.isInstalled
                        && MinecraftLauncher.MC_PACKAGE_NAME.equals(candidate.packageName)) {
                    version = candidate;
                    break;
                }
            }
            if (version == null) {
                fail(listener, "LeviLauncher could not resolve the installed Minecraft version. Reopen Ice and try again.");
                return;
            }

            new MinecraftLauncher(activity).launch(new Intent(), version, new MinecraftLauncher.LaunchCallback() {
                @Override
                public void onLaunchStarted() {
                    state = State.RUNNING;
                    dispatchState(listener, state, "Minecraft is launching inside Ice.");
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
        dispatchState(listener, state, "Closing Minecraft…");
        Activity gameActivity = MinecraftActivityState.getCurrentActivity();
        if (gameActivity != null) {
            gameActivity.runOnUiThread(gameActivity::finish);
        }
        state = State.IDLE;
        dispatchState(listener, state, "Minecraft closed.");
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
        dispatchState(listener, state, detail);
    }

    private static void dispatchState(Listener listener, State state, String detail) {
        if (listener != null) listener.onStateChanged(state, detail);
    }
}
