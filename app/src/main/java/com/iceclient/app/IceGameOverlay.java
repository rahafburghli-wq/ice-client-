package com.iceclient.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;
import java.util.WeakHashMap;

/** Ice-owned menu entry point drawn inside the Bedrock Activity window. */
public final class IceGameOverlay {
    private static final Map<Activity, FrameLayout> ATTACHED = new WeakHashMap<>();

    private IceGameOverlay() {}

    public static void attach(Activity activity) {
        if (activity == null) return;
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed() || ATTACHED.containsKey(activity)) return;
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;

            FrameLayout root = new FrameLayout(activity);
            root.setClipChildren(false);
            root.setClipToPadding(false);
            root.setClickable(false);

            TextView launcher = action(activity, "ICE", 0xFF071424, 0xFF72D9FF);
            FrameLayout.LayoutParams launcherLp = new FrameLayout.LayoutParams(
                    dp(activity, 54), dp(activity, 42), Gravity.TOP | Gravity.END);
            launcherLp.topMargin = dp(activity, 14);
            launcherLp.rightMargin = dp(activity, 14);
            root.addView(launcher, launcherLp);

            LinearLayout panel = buildPanel(activity);
            panel.setVisibility(View.GONE);
            FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
                    dp(activity, 300), -2, Gravity.TOP | Gravity.END);
            panelLp.topMargin = dp(activity, 64);
            panelLp.rightMargin = dp(activity, 14);
            root.addView(panel, panelLp);

            launcher.setOnClickListener(v -> {
                panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            });
            ((ViewGroup) decor).addView(root, new ViewGroup.LayoutParams(-1, -1));
            ATTACHED.put(activity, root);
        });
    }

    public static void detach(Activity activity) {
        if (activity == null) return;
        FrameLayout root = ATTACHED.remove(activity);
        if (root == null) return;
        activity.runOnUiThread(() -> {
            if (root.getParent() instanceof ViewGroup) {
                ((ViewGroup) root.getParent()).removeView(root);
            }
        });
    }

    private static LinearLayout buildPanel(Activity activity) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));
        panel.setBackground(roundRect(0xF20A1527, 0xFF67CFFF, dp(activity, 15)));
        panel.setElevation(dp(activity, 12));

        panel.addView(text(activity, "ICE CLIENT", 15, 0xFFF0F7FF, true));
        TextView subtitle = text(activity, "IN-GAME MENU", 9, 0xFF70D5FF, true);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(activity, 3);
        panel.addView(subtitle, subtitleLp);

        TextView status = text(activity, "Minecraft is running inside Ice.", 11, 0xFFE2EDF8, true);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(activity, 13);
        panel.addView(status, statusLp);

        TextView note = text(activity,
                "The Bedrock runtime is connected. Ice's module hooks and HUD controls are being integrated separately; unfinished features are not shown as active.",
                10, 0xFFB7C8DC, false);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(activity, 7);
        panel.addView(note, noteLp);

        TextView close = action(activity, "CLOSE", 0xFF17324C, 0xFF8EDCFF);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(-1, dp(activity, 38));
        closeLp.topMargin = dp(activity, 13);
        panel.addView(close, closeLp);
        close.setOnClickListener(v -> panel.setVisibility(View.GONE));
        return panel;
    }

    private static TextView action(Activity activity, String value, int background, int border) {
        TextView view = text(activity, value, 10, 0xFFF0F7FF, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(activity, 9), dp(activity, 7), dp(activity, 9), dp(activity, 7));
        view.setBackground(roundRect(background, border, dp(activity, 11)));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    private static TextView text(Activity activity, String value, int size, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private static GradientDrawable roundRect(int color, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        shape.setStroke(1, stroke);
        return shape;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
