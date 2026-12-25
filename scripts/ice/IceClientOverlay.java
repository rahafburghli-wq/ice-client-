package com.iceclient.launcher.game;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ice-owned in-game menu and first native Android overlay module.
 * Unimplemented modules are intentionally rendered as unavailable, not fake toggles.
 */
public final class IceClientOverlay {
    private static final int BG = Color.rgb(8, 13, 23);
    private static final int PANEL = Color.rgb(17, 27, 43);
    private static final int PANEL_ALT = Color.rgb(24, 38, 58);
    private static final int TEXT = Color.rgb(239, 247, 255);
    private static final int MUTED = Color.rgb(151, 171, 194);
    private static final int ACCENT = Color.rgb(83, 207, 246);
    private static final String PREFS = "ice_client_runtime";
    private static final Map<Activity, IceClientOverlay> INSTANCES = new WeakHashMap<>();

    private static final List<ModuleInfo> MODULES = Arrays.asList(
            new ModuleInfo("custom_crosshair", "Custom Crosshair", "Adjustable crosshair with position, size and opacity.", "PvP & Controls", true),
            new ModuleInfo("toggle_sprint", "Toggle Sprint", "Persistent sprint control.", "PvP & Controls", false),
            new ModuleInfo("toggle_sneak", "Toggle Sneak", "Persistent sneak control.", "PvP & Controls", false),
            new ModuleInfo("touch_editor", "Touch Button Editor", "Move and resize touch controls and tune sensitivity.", "PvP & Controls", false),
            new ModuleInfo("hud_fps_ping_cps_keys", "FPS / Ping / CPS / Keystrokes", "Live performance and input HUD.", "HUD", false),
            new ModuleInfo("hud_armour", "Armour / Durability / Potions", "Equipment and active-effect HUD.", "HUD", false),
            new ModuleInfo("hud_coordinates", "Coordinates / Direction", "Player position and facing direction.", "HUD", false),
            new ModuleInfo("low_fire", "Low Fire", "Reduce first-person fire overlay.", "Visuals", false),
            new ModuleInfo("low_shield", "Low Shield", "Reduce first-person shield obstruction.", "Visuals", false),
            new ModuleInfo("no_hurt_camera", "No Hurt Camera", "Disable hurt-camera movement.", "Visuals", false),
            new ModuleInfo("particle_reducer", "Particle Reducer", "Reduce particle workload.", "Performance", false),
            new ModuleInfo("fps_limiter", "FPS Limiter", "Set a custom frame-rate limit.", "Performance", false),
            new ModuleInfo("render_presets", "Render Distance Presets", "Switch between saved render-distance settings.", "Performance", false)
    );

    private final Activity activity;
    private final FrameLayout overlayRoot;
    private final CrosshairView crosshair;
    private final TextView menuButton;
    private final TextView editDoneButton;
    private final SharedPreferences prefs;
    private Dialog menuDialog;
    private boolean editingHud;

    private IceClientOverlay(Activity activity, ViewGroup content) {
        this.activity = activity;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        overlayRoot = new FrameLayout(activity);
        overlayRoot.setClipChildren(false);
        overlayRoot.setClipToPadding(false);

        crosshair = new CrosshairView(activity);
        overlayRoot.addView(crosshair, new FrameLayout.LayoutParams(-1, -1));
        syncNativeCrosshair();
        overlayRoot.postDelayed(() -> {
            if (overlayRoot.getParent() != null) syncNativeCrosshair();
        }, 1200L);
        overlayRoot.postDelayed(() -> {
            if (overlayRoot.getParent() != null) syncNativeCrosshair();
        }, 2800L);

        menuButton = new TextView(activity);
        menuButton.setText("ICE");
        menuButton.setTextColor(BG);
        menuButton.setTextSize(13);
        menuButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        menuButton.setGravity(Gravity.CENTER);
        menuButton.setBackground(round(ACCENT, 18));
        menuButton.setElevation(dp(9));
        menuButton.setOnClickListener(v -> showMenu());
        FrameLayout.LayoutParams buttonLp = new FrameLayout.LayoutParams(dp(52), dp(46), Gravity.TOP | Gravity.END);
        buttonLp.topMargin = dp(64);
        buttonLp.rightMargin = dp(12);
        overlayRoot.addView(menuButton, buttonLp);

        editDoneButton = new TextView(activity);
        editDoneButton.setText("DONE");
        editDoneButton.setTextColor(BG);
        editDoneButton.setTextSize(12);
        editDoneButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        editDoneButton.setGravity(Gravity.CENTER);
        editDoneButton.setPadding(dp(16), 0, dp(16), 0);
        editDoneButton.setBackground(round(ACCENT, 16));
        editDoneButton.setElevation(dp(12));
        editDoneButton.setVisibility(View.GONE);
        editDoneButton.setOnClickListener(v -> stopHudEditing());
        FrameLayout.LayoutParams doneLp = new FrameLayout.LayoutParams(-2, dp(44), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        doneLp.topMargin = dp(12);
        overlayRoot.addView(editDoneButton, doneLp);

        content.addView(overlayRoot, new ViewGroup.LayoutParams(-1, -1));
    }

    public static void attach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        synchronized (INSTANCES) {
            if (INSTANCES.containsKey(activity)) return;
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return;
            INSTANCES.put(activity, new IceClientOverlay(activity, (ViewGroup) content));
        }
    }

    public static void detach(Activity activity) {
        synchronized (INSTANCES) {
            IceClientOverlay instance = INSTANCES.remove(activity);
            if (instance == null) return;
            if (instance.menuDialog != null && instance.menuDialog.isShowing()) {
                instance.menuDialog.dismiss();
            }
            ViewGroup parent = (ViewGroup) instance.overlayRoot.getParent();
            if (parent != null) parent.removeView(instance.overlayRoot);
        }
    }

    private void showMenu() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        Dialog dialog = new Dialog(activity);
        menuDialog = dialog;

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(16), dp(16), dp(14));
        panel.setBackground(round(BG, 24));

        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("ICE CLIENT", 18, TEXT, true);
        title.setLetterSpacing(0.1f);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = label("✕", 20, MUTED, true);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> dialog.dismiss());
        top.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        panel.addView(top);

        TextView subtitle = label("GAME MODULES  •  ANDROID", 10, ACCENT, true);
        panel.addView(subtitle);
        addGap(panel, 12);

        EditText search = new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        search.setHint("Search modules...");
        search.setPadding(dp(12), 0, dp(12), 0);
        search.setBackground(round(PANEL, 12));
        panel.addView(search, new LinearLayout.LayoutParams(-1, dp(46)));
        addGap(panel, 10);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout results = new LinearLayout(activity);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results, new ScrollView.LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        Runnable render = () -> renderModules(results, search.getText().toString());
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        render.run();

        addGap(panel, 10);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView edit = smallAction("EDIT HUD");
        edit.setOnClickListener(v -> {
            dialog.dismiss();
            showHudEditor();
        });
        actions.addView(edit, new LinearLayout.LayoutParams(0, dp(44), 1f));
        View spacer = new View(activity);
        actions.addView(spacer, new LinearLayout.LayoutParams(dp(8), 1));
        TextView profiles = smallAction("PROFILES");
        profiles.setOnClickListener(v -> {
            dialog.dismiss();
            showProfiles();
        });
        actions.addView(profiles, new LinearLayout.LayoutParams(0, dp(44), 1f));
        panel.addView(actions);

        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.dimAmount = 0.62f;
            window.setAttributes(lp);
            window.setLayout((int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.78f));
        }
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (window != null) window.setLayout(
                (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.78f));
    }

    private void renderModules(LinearLayout target, String query) {
        target.removeAllViews();
        String normalized = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        String category = "";
        int shown = 0;
        for (ModuleInfo module : MODULES) {
            String all = (module.name + " " + module.description + " " + module.category).toLowerCase(Locale.ROOT);
            if (!all.contains(normalized)) continue;
            if (!module.category.equals(category)) {
                category = module.category;
                TextView heading = label(category.toUpperCase(Locale.ROOT), 10, ACCENT, true);
                heading.setPadding(dp(2), dp(8), 0, dp(5));
                target.addView(heading);
            }
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(10), dp(10));
            row.setBackground(round(PANEL, 14));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(7);
            target.addView(row, rowLp);

            LinearLayout words = new LinearLayout(activity);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(label(module.name, 13, TEXT, true));
            TextView description = label(module.description, 10, MUTED, false);
            words.addView(description);
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));

            if (module.available) {
                Switch toggle = new Switch(activity);
                toggle.setButtonTintList(null);
                toggle.setChecked(prefs.getBoolean("module_" + module.id,
                        "custom_crosshair".equals(module.id) && prefs.getBoolean("crosshair_enabled", false)));
                toggle.setOnCheckedChangeListener((button, enabled) -> {
                    if ("custom_crosshair".equals(module.id)) {
                        setCrosshairEnabled(enabled);
                    }
                });
                row.addView(toggle);
            } else {
                TextView status = label("IN DEV", 9, MUTED, true);
                status.setPadding(dp(8), dp(5), dp(8), dp(5));
                status.setBackground(round(PANEL_ALT, 10));
                row.addView(status);
            }
            shown++;
        }
        if (shown == 0) {
            TextView empty = label("No matching modules.", 12, MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(24));
            target.addView(empty);
        }
    }

    private void setCrosshairEnabled(boolean enabled) {
        prefs.edit().putBoolean("crosshair_enabled", enabled)
                .putBoolean("module_custom_crosshair", enabled).apply();
        boolean nativeHandled = IceNativeBridge.setCrosshairEnabled(enabled);
        if (nativeHandled) syncNativeCrosshairSettings();
        crosshair.setVisibility(enabled && (!nativeHandled || editingHud) ? View.VISIBLE : View.GONE);
        crosshair.invalidate();
    }

    private boolean syncNativeCrosshairSettings() {
        return IceNativeBridge.setCrosshairSettings(
                prefs.getInt("crosshair_size", 18),
                prefs.getInt("crosshair_opacity", 95),
                prefs.getFloat("crosshair_x", 0.5f),
                prefs.getFloat("crosshair_y", 0.5f),
                prefs.getBoolean("crosshair_snap", true));
    }

    private void syncNativeCrosshair() {
        syncNativeCrosshairSettings();
        boolean enabled = prefs.getBoolean("crosshair_enabled", false);
        boolean nativeHandled = IceNativeBridge.setCrosshairEnabled(enabled);
        crosshair.setVisibility(enabled && !nativeHandled ? View.VISIBLE : View.GONE);
    }

    private void showHudEditor() {
        Dialog dialog = new Dialog(activity);
        LinearLayout panel = dialogPanel("HUD EDITOR");
        panel.addView(label("Custom Crosshair", 15, TEXT, true));
        panel.addView(label("Change size and opacity, then position it on the game screen.", 11, MUTED, false));
        addGap(panel, 14);

        int size = prefs.getInt("crosshair_size", 18);
        int opacity = prefs.getInt("crosshair_opacity", 95);
        TextView sizeLabel = label("SIZE  " + size + " dp", 11, ACCENT, true);
        panel.addView(sizeLabel);
        SeekBar sizeBar = new SeekBar(activity);
        sizeBar.setMax(32);
        sizeBar.setProgress(size - 8);
        panel.addView(sizeBar);
        addGap(panel, 8);
        TextView opacityLabel = label("OPACITY  " + opacity + "%", 11, ACCENT, true);
        panel.addView(opacityLabel);
        SeekBar opacityBar = new SeekBar(activity);
        opacityBar.setMax(95);
        opacityBar.setProgress(opacity - 5);
        panel.addView(opacityBar);
        addGap(panel, 8);

        Switch snap = new Switch(activity);
        snap.setText("Snap to screen centre");
        snap.setTextColor(TEXT);
        snap.setTextSize(12);
        snap.setChecked(prefs.getBoolean("crosshair_snap", true));
        panel.addView(snap);
        addGap(panel, 12);

        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = progress + 8;
                prefs.edit().putInt("crosshair_size", value).apply();
                syncNativeCrosshairSettings();
                crosshair.invalidate();
                sizeLabel.setText("SIZE  " + value + " dp");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        opacityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = progress + 5;
                prefs.edit().putInt("crosshair_opacity", value).apply();
                syncNativeCrosshairSettings();
                crosshair.invalidate();
                opacityLabel.setText("OPACITY  " + value + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        snap.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean("crosshair_snap", checked).apply();
            if (checked) {
                prefs.edit().putFloat("crosshair_x", 0.5f).putFloat("crosshair_y", 0.5f).apply();
                crosshair.invalidate();
            }
            syncNativeCrosshairSettings();
        });

        TextView position = smallAction("POSITION ON SCREEN");
        position.setOnClickListener(v -> {
            setHudEditing(true);
            dialog.dismiss();
        });
        panel.addView(position);
        addGap(panel, 8);
        TextView done = smallAction("DONE");
        done.setOnClickListener(v -> dialog.dismiss());
        panel.addView(done);

        showDialog(dialog, panel, 0.88f);
    }

    private void setHudEditing(boolean enabled) {
        editingHud = enabled;
        if (enabled) {
            IceNativeBridge.setCrosshairEnabled(false);
            crosshair.setVisibility(prefs.getBoolean("crosshair_enabled", false) ? View.VISIBLE : View.GONE);
        }
        crosshair.setEditing(enabled);
        editDoneButton.setVisibility(enabled ? View.VISIBLE : View.GONE);
    }

    private void stopHudEditing() {
        boolean snap = prefs.getBoolean("crosshair_snap", true);
        if (snap) {
            prefs.edit().putFloat("crosshair_x", 0.5f).putFloat("crosshair_y", 0.5f).apply();
            crosshair.invalidate();
        }
        syncNativeCrosshairSettings();
        editingHud = false;
        crosshair.setEditing(false);
        boolean enabled = prefs.getBoolean("crosshair_enabled", false);
        boolean nativeHandled = IceNativeBridge.setCrosshairEnabled(enabled);
        crosshair.setVisibility(enabled && !nativeHandled ? View.VISIBLE : View.GONE);
        editDoneButton.setVisibility(View.GONE);
    }

    private void showProfiles() {
        Dialog dialog = new Dialog(activity);
        LinearLayout panel = dialogPanel("LAYOUT PROFILES");
        panel.addView(label("Save and restore your Ice overlay layout.", 12, MUTED, false));
        addGap(panel, 12);
        String[] names = {"PvP", "Survival", "Recording"};
        for (String name : names) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackground(round(PANEL, 12));
            TextView label = label(name, 13, TEXT, true);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView save = smallAction("SAVE");
            save.setOnClickListener(v -> {
                saveProfile(name);
                showToast("Saved " + name + " layout");
            });
            row.addView(save, new LinearLayout.LayoutParams(dp(76), dp(38)));
            View gap = new View(activity);
            row.addView(gap, new LinearLayout.LayoutParams(dp(6), 1));
            TextView load = smallAction("LOAD");
            load.setOnClickListener(v -> {
                loadProfile(name);
                dialog.dismiss();
                showToast("Loaded " + name + " layout");
            });
            row.addView(load, new LinearLayout.LayoutParams(dp(76), dp(38)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            panel.addView(row, lp);
        }
        TextView close = smallAction("CLOSE");
        close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(close);
        showDialog(dialog, panel, 0.9f);
    }

    private void saveProfile(String name) {
        try {
            JSONObject values = new JSONObject();
            values.put("crosshair_enabled", prefs.getBoolean("crosshair_enabled", false));
            values.put("crosshair_size", prefs.getInt("crosshair_size", 18));
            values.put("crosshair_opacity", prefs.getInt("crosshair_opacity", 95));
            values.put("crosshair_x", prefs.getFloat("crosshair_x", 0.5f));
            values.put("crosshair_y", prefs.getFloat("crosshair_y", 0.5f));
            values.put("crosshair_snap", prefs.getBoolean("crosshair_snap", true));
            prefs.edit().putString("profile_" + name, values.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void loadProfile(String name) {
        String encoded = prefs.getString("profile_" + name, null);
        if (encoded == null) {
            showToast("Save this profile before loading it.");
            return;
        }
        try {
            JSONObject values = new JSONObject(encoded);
            SharedPreferences.Editor edit = prefs.edit();
            edit.putBoolean("crosshair_enabled", values.optBoolean("crosshair_enabled", false));
            edit.putBoolean("module_custom_crosshair", values.optBoolean("crosshair_enabled", false));
            edit.putInt("crosshair_size", values.optInt("crosshair_size", 18));
            edit.putInt("crosshair_opacity", values.optInt("crosshair_opacity", 95));
            edit.putFloat("crosshair_x", (float) values.optDouble("crosshair_x", 0.5));
            edit.putFloat("crosshair_y", (float) values.optDouble("crosshair_y", 0.5));
            edit.putBoolean("crosshair_snap", values.optBoolean("crosshair_snap", true));
            edit.apply();
            syncNativeCrosshairSettings();
            boolean enabled = values.optBoolean("crosshair_enabled", false);
            boolean nativeHandled = IceNativeBridge.setCrosshairEnabled(enabled);
            crosshair.setVisibility(enabled && !nativeHandled ? View.VISIBLE : View.GONE);
            crosshair.invalidate();
        } catch (Exception e) {
            showToast("That profile could not be loaded.");
        }
    }

    private LinearLayout dialogPanel(String title) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        panel.setBackground(round(BG, 22));
        panel.addView(label(title, 17, TEXT, true));
        addGap(panel, 8);
        return panel;
    }

    private void showDialog(Dialog dialog, View content, float widthRatio) {
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout((int) (activity.getResources().getDisplayMetrics().widthPixels * widthRatio), -2);
        }
    }

    private TextView smallAction(String value) {
        TextView button = label(value, 11, ACCENT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        button.setBackground(round(PANEL_ALT, 12));
        return button;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return text;
    }

    private void addGap(LinearLayout parent, int heightDp) {
        View gap = new View(activity);
        parent.addView(gap, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private float dp(float value) {
        return value * activity.getResources().getDisplayMetrics().density;
    }

    private void showToast(String message) {
        if (activity != null && !activity.isFinishing()) {
            android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static final class ModuleInfo {
        final String id;
        final String name;
        final String description;
        final String category;
        final boolean available;

        ModuleInfo(String id, String name, String description, String category, boolean available) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.category = category;
            this.available = available;
        }
    }

    private final class CrosshairView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lastX;
        private float lastY;
        private boolean moving;

        CrosshairView(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        void setEditing(boolean value) {
            setClickable(value);
            setFocusable(value);
            if (!value) moving = false;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (getVisibility() != View.VISIBLE) return;
            float x = getWidth() * prefs.getFloat("crosshair_x", 0.5f);
            float y = getHeight() * prefs.getFloat("crosshair_y", 0.5f);
            float size = dp(prefs.getInt("crosshair_size", 18));
            float opacity = Math.max(0.05f, Math.min(1f, prefs.getInt("crosshair_opacity", 95) / 100f));
            float gap = size * 0.24f;
            float arm = size * 0.5f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(Color.BLACK);
            paint.setAlpha((int) (opacity * 210));
            paint.setStrokeWidth(dp(4));
            drawArms(canvas, x, y, gap, arm);
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (opacity * 255));
            paint.setStrokeWidth(dp(2));
            drawArms(canvas, x, y, gap, arm);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(ACCENT);
            paint.setAlpha((int) (opacity * 255));
            canvas.drawCircle(x, y, dp(1.7f), paint);
            if (editingHud) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(ACCENT);
                paint.setAlpha(180);
                paint.setStrokeWidth(dp(1));
                canvas.drawCircle(x, y, size * 1.05f, paint);
            }
        }

        private void drawArms(Canvas canvas, float x, float y, float gap, float arm) {
            canvas.drawLine(x, y - gap - arm, x, y - gap, paint);
            canvas.drawLine(x, y + gap, x, y + gap + arm, paint);
            canvas.drawLine(x - gap - arm, y, x - gap, y, paint);
            canvas.drawLine(x + gap, y, x + gap + arm, y, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!editingHud) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = event.getX();
                    lastY = event.getY();
                    moving = true;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (moving && getWidth() > 0 && getHeight() > 0) {
                        float x = Math.max(0.03f, Math.min(0.97f, event.getX() / getWidth()));
                        float y = Math.max(0.03f, Math.min(0.97f, event.getY() / getHeight()));
                        prefs.edit().putFloat("crosshair_x", x).putFloat("crosshair_y", y).putBoolean("crosshair_snap", false).apply();
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    moving = false;
                    syncNativeCrosshairSettings();
                    performClick();
                    return true;
                default:
                    return true;
            }
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
