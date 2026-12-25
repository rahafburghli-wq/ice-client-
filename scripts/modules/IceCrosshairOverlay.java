package org.levimc.launcher.core.mods.inbuilt.overlay;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.levimc.launcher.core.mods.inbuilt.model.ModIds;

import java.lang.ref.WeakReference;

/**
 * Ice Client's touch-through custom crosshair.
 *
 * This is a presentation overlay only. It does not read or modify Minecraft
 * memory, input state, combat state, or server data.
 */
public final class IceCrosshairOverlay extends View {
    private static final String PREFS = "ice_client_crosshair";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_SIZE = "overlay_size";
    private static final String KEY_OPACITY = "overlay_opacity";

    private static final Paint OUTLINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint FOREGROUND = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static WeakReference<IceCrosshairOverlay> activeView = new WeakReference<>(null);
    private static WeakReference<Activity> activeActivity = new WeakReference<>(null);

    private float armLength;
    private float gap;
    private float strokeWidth;
    private int opacity;

    private IceCrosshairOverlay(Activity activity) {
        super(activity);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setBackgroundColor(Color.TRANSPARENT);
        refreshFromPreferences();
    }

    public static void setEnabled(Activity activity, boolean enabled) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
        Runnable action = () -> applyEnabled(activity, enabled);
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else activity.runOnUiThread(action);
    }

    private static void applyEnabled(Activity activity, boolean enabled) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        IceCrosshairOverlay current = activeView.get();
        if (!enabled) {
            if (current != null) current.removeFromParent();
            activeView.clear();
            activeActivity.clear();
            return;
        }
        if (current != null && current.getContext() == activity && current.getParent() != null) {
            current.refreshFromPreferences();
            return;
        }
        if (current != null) current.removeFromParent();
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) content;
        IceCrosshairOverlay overlay = new IceCrosshairOverlay(activity);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER));
        overlay.bringToFront();
        activeView = new WeakReference<>(overlay);
        activeActivity = new WeakReference<>(activity);
    }

    private void removeFromParent() {
        if (getParent() instanceof ViewGroup) {
            ((ViewGroup) getParent()).removeView(this);
        }
    }

    public static void updateSetting(Activity activity, String key, String value) {
        if (activity == null || key == null || value == null) return;
        int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return;
        }
        if (KEY_SIZE.equals(key)) parsed = Math.max(8, Math.min(40, parsed));
        else if (KEY_OPACITY.equals(key)) parsed = Math.max(5, Math.min(100, parsed));
        else return;

        activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
                .edit().putInt(key, parsed).apply();
        IceCrosshairOverlay current = activeView.get();
        if (current != null) current.refreshFromPreferences();
    }

    public static void restore(Activity activity) {
        if (isEnabled(activity)) setEnabled(activity, true);
    }

    public static boolean isEnabled(Activity activity) {
        return activity != null && activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    private void refreshFromPreferences() {
        android.content.SharedPreferences prefs = getContext()
                .getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
        float density = getResources().getDisplayMetrics().density;
        float size = prefs.getInt(KEY_SIZE, 18);
        armLength = Math.max(3f, size * 0.42f) * density;
        gap = Math.max(2f, size * 0.18f) * density;
        strokeWidth = Math.max(1.5f, size * 0.09f) * density;
        opacity = prefs.getInt(KEY_OPACITY, 95);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        if (cx <= 0f || cy <= 0f) return;

        OUTLINE.setColor(Color.BLACK);
        OUTLINE.setStyle(Paint.Style.STROKE);
        OUTLINE.setStrokeCap(Paint.Cap.SQUARE);
        OUTLINE.setStrokeWidth(strokeWidth + 2f);
        FOREGROUND.setColor(Color.WHITE);
        FOREGROUND.setStyle(Paint.Style.STROKE);
        FOREGROUND.setStrokeCap(Paint.Cap.SQUARE);
        FOREGROUND.setStrokeWidth(strokeWidth);

        int alpha = Math.round(255f * opacity / 100f);
        OUTLINE.setAlpha(alpha);
        FOREGROUND.setAlpha(alpha);

        drawSegments(canvas, cx, cy, OUTLINE);
        drawSegments(canvas, cx, cy, FOREGROUND);
    }

    private void drawSegments(Canvas canvas, float cx, float cy, Paint paint) {
        canvas.drawLine(cx - gap - armLength, cy, cx - gap, cy, paint);
        canvas.drawLine(cx + gap, cy, cx + gap + armLength, cy, paint);
        canvas.drawLine(cx, cy - gap - armLength, cx, cy - gap, paint);
        canvas.drawLine(cx, cy + gap, cx, cy + gap + armLength, paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (activeView.get() == this) {
            activeView.clear();
            activeActivity.clear();
        }
    }
}
