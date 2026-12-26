package com.iceclient.app;

import android.app.Activity;
import android.os.Bundle;

/** Keeps the LeviLauncher runtime services while retaining Ice as the host app. */
public final class IceApplication extends org.levimc.launcher.core.minecraft.LauncherApplication {
    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle state) {}

            @Override public void onActivityStarted(Activity activity) {}

            @Override public void onActivityResumed(Activity activity) {
                if ("org.levimc.launcher.core.minecraft.MinecraftActivity".equals(activity.getClass().getName())) {
                    IceGameOverlay.attach(activity);
                }
            }

            @Override public void onActivityPaused(Activity activity) {}

            @Override public void onActivityStopped(Activity activity) {}

            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

            @Override public void onActivityDestroyed(Activity activity) {
                IceGameOverlay.detach(activity);
            }
        });
    }
}
