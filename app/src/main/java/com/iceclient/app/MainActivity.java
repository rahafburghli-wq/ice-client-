package com.iceclient.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

/**
 * Original Ice Android shell. It deliberately has no LeviLauncher imports,
 * resources, inherited Activity, or bundled launcher runtime.
 */
public final class MainActivity extends Activity {
    private static final String PREFS = "ice_cleanroom_preferences";
    private static final String KEY_THEME = "theme";
    private static final String KEY_PAGE = "last_page";
    private static final String[] PAGES = {"HOME", "MODULES", "THEMES", "SETTINGS"};
    private SharedPreferences prefs;
    private IceTheme theme;
    private LinearLayout root, content, navigation;
    private String page = "HOME";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        theme = IceTheme.find(prefs.getString(KEY_THEME, "Liquid Glass"));
        page = prefs.getString(KEY_PAGE, "HOME");
        if (!isKnownPage(page)) page = "HOME";
        render();
    }

    private boolean isKnownPage(String value) {
        for (String item : PAGES) if (item.equals(value)) return true;
        return false;
    }

    private void render() {
        applySystemBars();
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{theme.backgroundTop, theme.backgroundBottom}));

        View glowA = glow(theme.accent, 210);
        FrameLayout.LayoutParams glowALp = new FrameLayout.LayoutParams(dp(230), dp(230), Gravity.TOP | Gravity.END);
        glowALp.setMargins(0, dp(18), dp(-95), 0);
        frame.addView(glowA, glowALp);
        View glowB = glow(theme.accentSoft, 180);
        FrameLayout.LayoutParams glowBLp = new FrameLayout.LayoutParams(dp(190), dp(190), Gravity.BOTTOM | Gravity.START);
        glowBLp.setMargins(dp(-90), 0, 0, dp(105));
        frame.addView(glowB, glowBLp);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(12));
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        root.addView(buildHeader(), new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(14), 0, dp(12));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(buildNavigation(), new LinearLayout.LayoutParams(-1, dp(54)));
        setContentView(frame);
        renderPage();
    }

    private void applySystemBars() {
        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(theme.backgroundTop);
        window.setNavigationBarColor(theme.backgroundBottom);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        window.getDecorView().setSystemUiVisibility(0);
    }

    private View glow(int color, int alpha) {
        int c = (alpha << 24) | (color & 0x00FFFFFF);
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{c, 0x00000000});
        drawable.setShape(GradientDrawable.OVAL);
        View view = new View(this);
        view.setBackground(drawable);
        return view;
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView title = label("ICE", 25, theme.text, true);
        title.setLetterSpacing(0.18f);
        TextView subtitle = label("ANDROID BEDROCK CLIENT", 9, theme.muted, true);
        subtitle.setLetterSpacing(0.16f);
        brand.addView(title);
        brand.addView(subtitle);
        row.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView chip = label("CLEAN ROOM  •  ALPHA", 9, theme.accent, true);
        chip.setPadding(dp(11), dp(9), dp(11), dp(9));
        chip.setBackground(panel(theme.accentSoft, theme.stroke, 30));
        row.addView(chip);
        return row;
    }

    private View buildNavigation() {
        navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        navigation.setGravity(Gravity.CENTER);
        navigation.setPadding(dp(5), dp(5), dp(5), dp(5));
        navigation.setBackground(panel(theme.surface, theme.stroke, 22));
        for (String item : PAGES) {
            TextView tab = label(item.equals("MODULES") ? "MODS" : item, 9,
                    item.equals(page) ? theme.backgroundBottom : theme.muted, true);
            tab.setGravity(Gravity.CENTER);
            tab.setBackground(item.equals(page) ? panel(theme.accent, theme.accent, 16) :
                    panel(Color.TRANSPARENT, Color.TRANSPARENT, 16));
            navigation.addView(tab, new LinearLayout.LayoutParams(0, -1, 1f));
            tab.setOnClickListener(v -> {
                page = item;
                prefs.edit().putString(KEY_PAGE, page).apply();
                render();
            });
        }
        return navigation;
    }

    private void renderPage() {
        content.removeAllViews();
        switch (page) {
            case "MODULES": renderModules(); break;
            case "THEMES": renderThemes(); break;
            case "SETTINGS": renderSettings(); break;
            default: renderHome(); break;
        }
    }

    private void renderHome() {
        TextView eyebrow = label("BUILT DIFFERENT. BUILT FROM ZERO.", 10, theme.accent, true);
        eyebrow.setLetterSpacing(0.13f);
        add(eyebrow, 0, dp(8), 0, dp(12));

        LinearLayout hero = card();
        TextView heading = label("Meet your new\nBedrock client.", 29, theme.text, true);
        heading.setLineSpacing(dp(2), 1f);
        hero.addView(heading);
        TextView detail = label("A fresh Ice identity, its own interface, and a theme system designed for mobile.", 13, theme.muted, false);
        detail.setLineSpacing(dp(3), 1f);
        addTo(hero, detail, dp(12), 0, 0, 0);
        TextView status = label("GAME RUNTIME NOT CONNECTED YET", 9, theme.accent, true);
        status.setPadding(dp(10), dp(9), dp(10), dp(9));
        status.setBackground(panel(theme.accentSoft, theme.stroke, 12));
        addTo(hero, status, 0, dp(18), 0, 0);
        Button launch = actionButton("GAME RUNTIME NOT READY", false);
        addTo(hero, launch, 0, dp(14), 0, 0);
        launch.setOnClickListener(v -> Toast.makeText(this,
                "The original Ice Bedrock runtime has not been implemented yet.", Toast.LENGTH_LONG).show());
        add(hero, 0, 0, 0, dp(14));

        LinearLayout themeCard = card();
        rowTitle(themeCard, "YOUR CURRENT THEME", theme.name.toUpperCase(Locale.ROOT));
        TextView themeDescription = label(theme.glass
                ? "Layered frosted panels, translucent surfaces and cool atmospheric highlights."
                : "A dedicated colour palette applied across the entire Ice interface.", 12, theme.muted, false);
        addTo(themeCard, themeDescription, 0, dp(10), 0, 0);
        Button change = actionButton("OPEN THEME STUDIO", true);
        addTo(themeCard, change, 0, dp(14), 0, 0);
        change.setOnClickListener(v -> {
            page = "THEMES";
            prefs.edit().putString(KEY_PAGE, page).apply();
            render();
        });
        add(themeCard, 0, 0, 0, dp(14));

        LinearLayout architecture = card();
        rowTitle(architecture, "PROJECT STATUS", "CLEAN ROOM");
        addTo(architecture, label("No LeviLauncher Activity, UI classes, resources or launcher runtime are included in this app module.", 12, theme.muted, false), 0, dp(10), 0, 0);
        add(architecture, 0, 0, 0, dp(12));
    }

    private void renderModules() {
        pageTitle("Module library", "Original Ice controls will connect to the Bedrock runtime when that layer exists.");
        LinearLayout info = card();
        addTo(info, label("PREVIEW MODE", 10, theme.accent, true), 0, 0, 0, dp(6));
        addTo(info, label("These switches save interface preferences only. They do not change Minecraft yet.", 12, theme.muted, false), 0, 0, 0, 0);
        add(info, 0, 0, 0, dp(12));
        String[][] modules = {
                {"Custom Crosshair", "A configurable centre-screen reticle."},
                {"FPS / Ping HUD", "A compact performance and connection display."},
                {"Low Fire", "A reduced first-person fire overlay."},
                {"Particle Control", "A future particle density control."},
                {"Toggle Sprint", "A dedicated mobile sprint control."}
        };
        for (String[] module : modules) {
            LinearLayout tile = card();
            rowTitle(tile, module[0], "DEMO");
            addTo(tile, label(module[1], 12, theme.muted, false), 0, dp(8), 0, dp(9));
            Button toggle = actionButton(prefs.getBoolean("demo_" + module[0], false) ? "SAVED: ON" : "SAVED: OFF", true);
            addTo(tile, toggle, 0, 0, 0, 0);
            toggle.setOnClickListener(v -> {
                boolean next = !prefs.getBoolean("demo_" + module[0], false);
                prefs.edit().putBoolean("demo_" + module[0], next).apply();
                renderPage();
            });
            add(tile, 0, 0, 0, dp(10));
        }
    }

    private void renderThemes() {
        pageTitle("Theme studio", "Nine original presets. Your selection is saved on this device.");
        String[][] descriptions = {
                {"Poly Frost", "Violet frost and soft graphite."},
                {"Ice", "Arctic cyan over midnight blue."},
                {"Glacier", "Glacial teal and deep evergreen."},
                {"Ruby", "Rich ruby with warm rose highlights."},
                {"Sapphire", "Royal blue and cool steel."},
                {"Emerald", "Forest green and mint."},
                {"Netherite", "Forged charcoal and antique metal."},
                {"Liquid Glass", "Frosted translucent surfaces and luminous glass accents."},
                {"Crimson", "Dark velvet surfaces with sharp crimson highlights."}
        };
        for (int i = 0; i < descriptions.length; i += 2) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 2, descriptions.length); j++) {
                String name = descriptions[j][0];
                IceTheme candidate = IceTheme.find(name);
                LinearLayout tile = card();
                tile.setPadding(dp(12), dp(13), dp(12), dp(13));
                View swatch = new View(this);
                swatch.setBackground(panel(candidate.accent, candidate.accent, 10));
                tile.addView(swatch, new LinearLayout.LayoutParams(-1, dp(7)));
                addTo(tile, label(name, 14, theme.text, true), 0, dp(11), 0, 0);
                addTo(tile, label(descriptions[j][1], 10, theme.muted, false), 0, dp(5), 0, 0);
                Button select = actionButton(name.equals(theme.name) ? "ACTIVE" : "APPLY THEME", true);
                addTo(tile, select, 0, dp(12), 0, 0);
                select.setOnClickListener(v -> {
                    prefs.edit().putString(KEY_THEME, name).apply();
                    theme = IceTheme.find(name);
                    render();
                });
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j == i) tileLp.rightMargin = dp(6); else tileLp.leftMargin = dp(6);
                line.addView(tile, tileLp);
            }
            add(line, 0, 0, 0, dp(12));
        }
    }

    private void renderSettings() {
        pageTitle("Settings", "The independent Ice shell is separated from the future game engine.");
        LinearLayout architecture = card();
        rowTitle(architecture, "ARCHITECTURE", "ICE-OWNED");
        addTo(architecture, label("This clean-room app is a new Android project. It does not import LeviLauncher Java/Kotlin classes, layouts, resources, or runtime code.", 12, theme.muted, false), 0, dp(10), 0, 0);
        add(architecture, 0, 0, 0, dp(12));

        LinearLayout runtime = card();
        rowTitle(runtime, "BEDROCK ADAPTER", "NOT IMPLEMENTED");
        addTo(runtime, label("The next engineering milestone is an original Android Bedrock session adapter and native integration layer. Until then, Ice is a launcher-shell and theme preview, not a playable client.", 12, theme.muted, false), 0, dp(10), 0, 0);
        add(runtime, 0, 0, 0, dp(12));

        LinearLayout about = card();
        rowTitle(about, "ICE CLIENT", "ANDROID FIRST");
        addTo(about, label("Clean-room foundation • 0.1.0 Alpha", 12, theme.muted, false), 0, dp(10), 0, 0);
        add(about, 0, 0, 0, dp(12));
    }

    private void pageTitle(String heading, String subheading) {
        add(label(heading, 23, theme.text, true), 0, 0, 0, dp(7));
        TextView detail = label(subheading, 12, theme.muted, false);
        detail.setLineSpacing(dp(2), 1f);
        add(detail, 0, 0, 0, dp(14));
    }

    private void rowTitle(LinearLayout parent, String left, String right) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = label(left, 14, theme.text, true);
        line.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        line.addView(label(right, 9, theme.accent, true));
        parent.addView(line);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(16), dp(17), dp(16));
        box.setBackground(panel(theme.surface, theme.stroke, 22));
        return box;
    }

    private Button actionButton(String caption, boolean enabled) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(caption);
        button.setTextSize(10);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(enabled ? theme.backgroundBottom : theme.muted);
        button.setEnabled(enabled);
        button.setMinHeight(dp(42));
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setBackground(panel(enabled ? theme.accent : theme.raisedSurface,
                enabled ? theme.accent : theme.stroke, 14));
        return button;
    }

    private TextView label(String text, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private GradientDrawable panel(int color, int stroke, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private void add(View view, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(left, top, right, bottom);
        content.addView(view, lp);
    }

    private void addTo(LinearLayout parent, View view, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(left, top, right, bottom);
        parent.addView(view, lp);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
