package com.iceclient.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Discovers official Minecraft installations. Actual Play requests are routed
 * through IceMinecraftRuntime and Ice's in-process game-host Activity.
 */
public final class MinecraftAppLauncher {
    private static final String RELEASE_PACKAGE = "com.mojang.minecraftpe";
    private static final String PREVIEW_PACKAGE = "com.mojang.minecraftpreview";

    private MinecraftAppLauncher() {}

    public static final class Installation {
        public final String packageName;
        public final String label;
        public final String versionName;
        public final long versionCode;

        Installation(String packageName, String label, String versionName, long versionCode) {
            this.packageName = packageName;
            this.label = label;
            this.versionName = versionName;
            this.versionCode = versionCode;
        }
    }

    public static List<Installation> findInstalled(Context context) {
        PackageManager manager = context.getPackageManager();
        List<Installation> result = new ArrayList<>();
        addIfInstalled(manager, RELEASE_PACKAGE, "Minecraft Bedrock", result);
        addIfInstalled(manager, PREVIEW_PACKAGE, "Minecraft Preview", result);
        return Collections.unmodifiableList(result);
    }

    private static void addIfInstalled(PackageManager manager, String packageName,
                                       String label, List<Installation> result) {
        try {
            PackageInfo info = manager.getPackageInfo(packageName, 0);
            long versionCode = android.os.Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            String versionName = info.versionName == null || info.versionName.trim().isEmpty()
                    ? "Unknown version" : info.versionName.trim();
            result.add(new Installation(packageName, label, versionName, versionCode));
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            // Android package visibility is restricted to the explicit manifest queries.
        }
    }
}
