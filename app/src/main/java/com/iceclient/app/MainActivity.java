package com.iceclient.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.provider.OpenableColumns;
import android.widget.Toast;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Ice-owned landscape client shell. The Bedrock runtime is intentionally
 * separate; this Activity contains no third-party launcher classes or code.
 */
public final class MainActivity extends Activity {
    private static final String PREFS = "ice_cleanroom_preferences";
    private static final String KEY_THEME = "theme";
    private static final String KEY_PAGE = "last_page";
    private static final String KEY_HAPTICS = "ui_haptics";
    private static final String KEY_KEEP_AWAKE = "keep_awake";
    private static final String KEY_MODULE_LAYOUT = "module_layout";
    private static final String KEY_LOCAL_ACCOUNTS = "local_accounts";
    private static final String KEY_ACTIVE_ACCOUNT = "active_local_account";
    private static final int REQUEST_IMPORT_FILE = 4101;
    private static final int REQUEST_EXPORT_FILE = 4102;
    private static final long MAX_LIBRARY_FILE_BYTES = 512L * 1024L * 1024L;
    private static final int MAX_ZIP_ENTRIES = 100_000;
    private static final String[] MODULE_LAYOUTS = {"Atlas", "LeviLauncher", "Flarial", "Blueberry", "Ice"};
    private static final String[] PAGES = {"HOME", "MODULES", "THEMES", "FILES", "SETTINGS", "ABOUT"};

    private SharedPreferences prefs;
    private IceTheme theme;
    private LinearLayout content;
    private final Map<String, LinearLayout> navigationButtons = new HashMap<>();
    private String page = "HOME";
    private String selectedCategory = "All";
    private String moduleQuery = "";
    private String moduleLayout = "Ice";
    private String selectedModuleId = "";
    private TextView moduleCountLabel;
    private String pendingImportCategory = "worlds";
    private File pendingExportFile;
    private volatile boolean cancelMicrosoftAuth;
    private Thread microsoftAuthThread;
    private AlertDialog microsoftDeviceCodeDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        theme = IceTheme.find(prefs.getString(KEY_THEME, "Liquid Glass"));
        moduleLayout = validModuleLayout(prefs.getString(KEY_MODULE_LAYOUT, "Ice"));
        page = prefs.getString(KEY_PAGE, "HOME");
        if (!isKnownPage(page)) page = "HOME";
        applyKeepAwake();
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs != null) {
            applyKeepAwake();
            // Rebuild only the current page when returning from Android's file picker.
            if ("HOME".equals(page) && content != null) renderPage();
        }
    }

    private boolean isKnownPage(String value) {
        if ("ACCOUNTS".equals(value)) return true;
        for (String item : PAGES) if (item.equals(value)) return true;
        return false;
    }

    private void render() {
        navigationButtons.clear();
        applySystemBars();
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{theme.backgroundTop, theme.backgroundBottom}));

        View glowA = glow(theme.accent, 52);
        FrameLayout.LayoutParams glowALp = new FrameLayout.LayoutParams(dp(260), dp(260),
                Gravity.TOP | Gravity.END);
        glowALp.setMargins(0, dp(-110), dp(-100), 0);
        frame.addView(glowA, glowALp);
        View glowB = glow(theme.accentSoft, 38);
        FrameLayout.LayoutParams glowBLp = new FrameLayout.LayoutParams(dp(220), dp(220),
                Gravity.BOTTOM | Gravity.START);
        glowBLp.setMargins(dp(-100), 0, 0, dp(-100));
        frame.addView(glowB, glowBLp);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(7), dp(10), dp(7));
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        root.addView(buildHeader(), new LinearLayout.LayoutParams(-1, dp(66)));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams shellLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        shellLp.topMargin = dp(5);
        root.addView(shell, shellLp);

        int navigationWidth = getResources().getConfiguration().screenWidthDp < 400 ? 112 : 122;
        shell.addView(buildNavigationRail(), new LinearLayout.LayoutParams(dp(navigationWidth), -1));

        View divider = new View(this);
        divider.setBackgroundColor(theme.stroke);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(dp(1), -1);
        dividerLp.setMargins(dp(8), dp(3), dp(10), dp(3));
        shell.addView(divider, dividerLp);

        LinearLayout mainArea = new LinearLayout(this);
        mainArea.setOrientation(LinearLayout.VERTICAL);
        shell.addView(mainArea, new LinearLayout.LayoutParams(0, -1, 1f));

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(false);
        scroller.setClipToPadding(false);
        scroller.setVerticalScrollBarEnabled(false);
        scroller.setPadding(dp(1), dp(3), dp(2), dp(4));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(content, new ScrollView.LayoutParams(-1, -2));
        mainArea.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(frame);
        renderPage();
    }

    private void applySystemBars() {
        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setStatusBarColor(theme.backgroundTop);
        window.setNavigationBarColor(theme.backgroundBottom);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }

        // Use the decor-view immersive flags on every Android version.
        // WindowInsetsController can be null before PhoneWindow creates/attaches
        // its decor view (notably when this runs during Activity.onCreate).
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        View decor = window.getDecorView();
        if (decor != null) {
            decor.setSystemUiVisibility(flags);
        }
    }
    private void applyKeepAwake() {
        if (prefs.getBoolean(KEY_KEEP_AWAKE, false)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private View glow(int color, int alpha) {
        int c = ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{c, 0x00000000});
        drawable.setShape(GradientDrawable.OVAL);
        View view = new View(this);
        view.setBackground(drawable);
        return view;
    }

    private View buildNavigationRail() {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(6), dp(7), dp(6), dp(7));
        rail.setBackground(panel(mixColor(theme.surface, theme.backgroundBottom, 0.16f),
                theme.stroke, 18));

        ScrollView navScroll = new ScrollView(this);
        navScroll.setFillViewport(false);
        navScroll.setVerticalScrollBarEnabled(false);
        LinearLayout navItems = new LinearLayout(this);
        navItems.setOrientation(LinearLayout.VERTICAL);
        for (String item : PAGES) {
            boolean selected = item.equals(page);
            LinearLayout nav = new LinearLayout(this);
            nav.setOrientation(LinearLayout.HORIZONTAL);
            nav.setGravity(Gravity.CENTER_VERTICAL);
            nav.setPadding(dp(10), 0, dp(5), 0);
            nav.setBackground(navigationBackground(selected));

            TextView glyph = label(navGlyph(item), 19, selected ? theme.accent : theme.muted, true);
            glyph.setGravity(Gravity.CENTER);
            nav.addView(glyph, new LinearLayout.LayoutParams(dp(27), -1));

            TextView title = label(navTitle(item), 11, theme.text, selected);
            title.setSingleLine(true);
            title.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -1, 1f);
            titleLp.leftMargin = dp(7);
            nav.addView(title, titleLp);

            LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(-1, dp(48));
            navLp.topMargin = dp(6);
            navItems.addView(nav, navLp);
            navigationButtons.put(item, nav);
            nav.setClickable(true);
            nav.setFocusable(true);
            nav.setOnClickListener(v -> {
                haptic(v);
                changePage(item);
            });
        }
        navScroll.addView(navItems, new ScrollView.LayoutParams(-1, -2));
        rail.addView(navScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView version = label("v0.9.0\nICE CLIENT", 8, theme.muted, true);
        version.setGravity(Gravity.CENTER);
        version.setBackground(panel(theme.raisedSurface, theme.stroke, 10));
        rail.addView(version, new LinearLayout.LayoutParams(-1, dp(40)));
        return rail;
    }

    private GradientDrawable navigationBackground(boolean selected) {
        int fill = selected ? mixColor(theme.surface, theme.accent, 0.20f) : Color.TRANSPARENT;
        return panel(fill, selected ? theme.accent : Color.TRANSPARENT, 12);
    }

    private String navGlyph(String item) {
        switch (item) {
            case "MODULES": return "✣";
            case "THEMES": return "◉";
            case "SETTINGS": return "☷";
            case "FILES": return "▣";
            case "ABOUT": return "ⓘ";
            default: return "⌂";
        }
    }

    private String navTitle(String item) {
        switch (item) {
            case "MODULES": return "Modules";
            case "THEMES": return "Themes";
            case "SETTINGS": return "Settings";
            case "FILES": return "Files";
            case "ABOUT": return "About";
            default: return "Home";
        }
    }
    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(7), 0, dp(2), 0);

        TextView logo = label("❄", 34, theme.accent, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(panel(theme.accentSoft, theme.stroke, 16));
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(56), dp(54));
        logoLp.rightMargin = dp(12);
        row.addView(logo, logoLp);

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.addView(label("Ice Client", 23, theme.text, true));
        brand.addView(label("Play. Optimize. Enjoy.", 11, theme.muted, false));
        row.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView pro = label("♛  Pro", 11, 0xFFC58BFF, true);
        pro.setGravity(Gravity.CENTER);
        pro.setPadding(dp(13), dp(8), dp(13), dp(8));
        pro.setBackground(panel(0xAA211B43, 0x995E53AE, 17));
        addHeaderButton(row, pro, dp(5));
        pro.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Ice Pro")
                .setMessage("VIP cosmetics are planned for a future release: exclusive themes, profile badges and visual effects. Membership is not active in this alpha, and all core gameplay features are intended to remain free.")
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show());

        ImageView notifications = headerImageIcon(R.drawable.ic_bell);
        addHeaderButton(row, notifications, dp(6));
        notifications.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Notifications")
                .setMessage("You're all caught up. Ice update notices will appear here in a future release.")
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show());

        TextView settings = headerIcon("⚙");
        addHeaderButton(row, settings, dp(6));
        settings.setOnClickListener(v -> changePage("SETTINGS"));

        if (getResources().getConfiguration().screenWidthDp >= 420) {
            TextView minimize = headerIcon("—");
            addHeaderButton(row, minimize, dp(6));
            minimize.setOnClickListener(v -> moveTaskToBack(true));

            TextView close = headerIcon("×");
            addHeaderButton(row, close, dp(5));
            close.setOnClickListener(v -> finish());
        }
        return row;
    }

        private ImageView headerImageIcon(int resource) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(resource);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        icon.setBackground(panel(theme.surface, theme.stroke, 12));
        return icon;
    }

        private TextView headerIcon(String value) {
        TextView icon = label(value, 19, theme.text, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(panel(theme.surface, theme.stroke, 12));
        return icon;
    }

    private void addHeaderButton(LinearLayout parent, View button, int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40));
        if (button instanceof TextView && ((TextView) button).getText().toString().contains("Pro")) {
            lp.width = -2;
        } else {
            lp.width = dp(40);
        }
        lp.leftMargin = leftMargin;
        parent.addView(button, lp);
    }

        private void renderPage() {
        if (content == null) return;
        content.removeAllViews();
        switch (page) {
            case "MODULES": renderModules(); break;
            case "THEMES": renderThemes(); break;
            case "FILES": renderFiles(); break;
            case "ACCOUNTS": renderAccounts(); break;
            case "SETTINGS": renderSettings(); break;
            case "ABOUT": renderAbout(); break;
            default: renderHome(); break;
        }
    }

        private void showRuntimeNotice() {
        new AlertDialog.Builder(this)
                .setTitle("In-app runtime not ready")
                .setMessage("Ice is being built to host the Bedrock runtime inside Ice Client. This alpha does not contain the native game loader yet, so an Ice session cannot start. Ice will not open the separate Minecraft app, and it does not request Android's display-over-other-apps permission.")
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show();
    }

    private void showComingSoon(String feature) {
        new AlertDialog.Builder(this)
                .setTitle(feature)
                .setMessage(feature + " is part of the launcher roadmap, but the file/account integration is not connected in this alpha yet.")
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show();
    }

    private void renderHome() {
        FrameLayout hero = new FrameLayout(this);
        GradientDrawable heroOutline = new GradientDrawable();
        heroOutline.setColor(0xFF0B1424);
        heroOutline.setCornerRadius(dp(18));
        heroOutline.setStroke(dp(1), theme.stroke);
        hero.setBackground(heroOutline);
        hero.setClipToOutline(true);

        ImageView heroImage = new ImageView(this);
        heroImage.setImageResource(R.drawable.ice_hero);
        heroImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(heroImage, new FrameLayout.LayoutParams(-1, -1));

        View scrim = new View(this);
        GradientDrawable scrimGradient = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF5081428, withAlpha(theme.accent, 0x26), withAlpha(theme.accentSoft, 0x58)});
        scrimGradient.setCornerRadius(dp(18));
        scrim.setBackground(scrimGradient);
        hero.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout heroContent = new LinearLayout(this);
        heroContent.setOrientation(LinearLayout.VERTICAL);
        heroContent.setGravity(Gravity.CENTER_VERTICAL);
        heroContent.setPadding(dp(18), dp(12), dp(12), dp(12));
        addTo(heroContent, label("Welcome to Ice Client!", 21, theme.text, true), 0, 0, 0, dp(4));
        addTo(heroContent, label("The ultimate Minecraft launcher for Android.", 10, theme.text, false), 0, 0, 0, dp(2));
        addTo(heroContent, label("Fast. Powerful. Customizable.", 10, theme.muted, false), 0, 0, 0, dp(8));
        TextView playNow = primaryAction("Play Now   ▶");
        heroContent.addView(playNow, new LinearLayout.LayoutParams(dp(166), dp(42)));
        playNow.setOnClickListener(v -> showRuntimeNotice());
        hero.addView(heroContent, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, dp(150));
        heroLp.bottomMargin = dp(12);
        content.addView(hero, heroLp);

        LinearLayout dashboardHeading = new LinearLayout(this);
        dashboardHeading.setOrientation(LinearLayout.HORIZONTAL);
        dashboardHeading.setGravity(Gravity.CENTER_VERTICAL);
        dashboardHeading.addView(label("⬡  Your Installations", 15, theme.text, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView manageAll = label("Manage All   ›", 9, theme.text, true);
        manageAll.setGravity(Gravity.CENTER);
        manageAll.setPadding(dp(12), dp(7), dp(12), dp(7));
        manageAll.setBackground(panel(theme.surface, theme.stroke, 12));
        dashboardHeading.addView(manageAll);
        manageAll.setOnClickListener(v -> changePage("FILES"));
        add(dashboardHeading, 0, 0, 0, dp(6));

        LinearLayout dashboard = new LinearLayout(this);
        dashboard.setOrientation(LinearLayout.HORIZONTAL);
        dashboard.setGravity(Gravity.TOP);

        LinearLayout installation = card();
        installation.setBackground(panel(theme.surface, theme.stroke, 16));
        LinearLayout installDetails = new LinearLayout(this);
        installDetails.setOrientation(LinearLayout.HORIZONTAL);
        installDetails.setGravity(Gravity.CENTER_VERTICAL);

        ImageView block = new ImageView(this);
        block.setImageResource(R.drawable.grass_block);
        block.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams blockLp = new LinearLayout.LayoutParams(dp(76), dp(76));
        blockLp.rightMargin = dp(10);
        installDetails.addView(block, blockLp);

        LinearLayout gameInfo = new LinearLayout(this);
        gameInfo.setOrientation(LinearLayout.VERTICAL);
        gameInfo.setGravity(Gravity.CENTER_VERTICAL);
        addTo(gameInfo, label("Minecraft Bedrock", 14, theme.text, true), 0, 0, 0, dp(3));
        addTo(gameInfo, label("In-app session", 9, theme.muted, false), 0, 0, 0, dp(6));
        gameInfo.addView(label("●  Ice runtime not connected", 8, 0xFFFFC27A, true));
        installDetails.addView(gameInfo, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView edit = label("✎", 18, theme.accent, true);
        edit.setGravity(Gravity.CENTER);
        edit.setContentDescription("Edit installation");
        installDetails.addView(edit, new LinearLayout.LayoutParams(dp(27), dp(40)));

        TextView more = label("⋮", 20, theme.accent, true);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("More installation options");
        installDetails.addView(more, new LinearLayout.LayoutParams(dp(24), dp(40)));

        TextView launch = primaryAction("Play   ▶");
        LinearLayout.LayoutParams launchLp = new LinearLayout.LayoutParams(dp(112), dp(54));
        launchLp.leftMargin = dp(7);
        installDetails.addView(launch, launchLp);
        launch.setOnClickListener(v -> showRuntimeNotice());
        installation.addView(installDetails);

        LinearLayout.LayoutParams installLp = new LinearLayout.LayoutParams(0, dp(128), 2.05f);
        installLp.rightMargin = dp(8);
        dashboard.addView(installation, installLp);

        LinearLayout quickPanel = card();
        quickPanel.setBackground(panel(theme.surface, theme.stroke, 16));
        LinearLayout quickTitle = new LinearLayout(this);
        quickTitle.setOrientation(LinearLayout.HORIZONTAL);
        quickTitle.setGravity(Gravity.CENTER_VERTICAL);
        quickTitle.addView(label("ϟ  Quick Tools", 14, theme.text, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        quickTitle.addView(label("4 ACTIONS", 8, theme.accent, true));
        quickPanel.addView(quickTitle);

        LinearLayout quickRowOne = new LinearLayout(this);
        quickRowOne.setOrientation(LinearLayout.HORIZONTAL);
        quickRowOne.addView(quickTool("♙", "Add Account", () -> changePage("ACCOUNTS")),
                new LinearLayout.LayoutParams(0, dp(58), 1f));
        LinearLayout.LayoutParams q2lp = new LinearLayout.LayoutParams(0, dp(58), 1f);
        q2lp.leftMargin = dp(6);
        quickRowOne.addView(quickTool("▣", "Import World", () -> beginImport("worlds")), q2lp);
        LinearLayout.LayoutParams qRowLp = new LinearLayout.LayoutParams(-1, dp(58));
        qRowLp.topMargin = dp(8);
        quickPanel.addView(quickRowOne, qRowLp);

        LinearLayout quickRowTwo = new LinearLayout(this);
        quickRowTwo.setOrientation(LinearLayout.HORIZONTAL);
        quickRowTwo.addView(quickTool("⇧", "Export World", () -> exportLatest("worlds")),
                new LinearLayout.LayoutParams(0, dp(58), 1f));
        LinearLayout.LayoutParams q4lp = new LinearLayout.LayoutParams(0, dp(58), 1f);
        q4lp.leftMargin = dp(6);
        quickRowTwo.addView(quickTool("⌫", "Clear Cache", this::confirmClearCache), q4lp);
        LinearLayout.LayoutParams qRowTwoLp = new LinearLayout.LayoutParams(-1, dp(58));
        qRowTwoLp.topMargin = dp(6);
        quickPanel.addView(quickRowTwo, qRowTwoLp);
        dashboard.addView(quickPanel, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout.LayoutParams dashLp = new LinearLayout.LayoutParams(-1, -2);
        dashLp.bottomMargin = dp(12);
        content.addView(dashboard, dashLp);

        LinearLayout themeHeading = new LinearLayout(this);
        themeHeading.setOrientation(LinearLayout.HORIZONTAL);
        themeHeading.setGravity(Gravity.CENTER_VERTICAL);
        themeHeading.addView(label("◉  Featured Themes", 14, theme.text, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        TextView viewAll = label("View All  ›", 9, theme.muted, true);
        themeHeading.addView(viewAll);
        viewAll.setPadding(dp(9), dp(6), dp(9), dp(6));
        viewAll.setBackground(panel(theme.surface, theme.stroke, 12));
        viewAll.setOnClickListener(v -> changePage("THEMES"));
        add(themeHeading, 0, 0, 0, dp(6));

        HorizontalScrollView themeScroll = new HorizontalScrollView(this);
        themeScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout themeTiles = new LinearLayout(this);
        themeTiles.setOrientation(LinearLayout.HORIZONTAL);
        String[] featured = {"Liquid Glass", "Crimson", "Poly Frost", "Ice", "Glacier",
                "Ruby", "Sapphire", "Emerald", "Netherite", "Aurora", "Ender",
                "Nether", "Sakura", "Abyss", "Amethyst", "Desert", "Cyber", "Galaxy", "Void", "Prism"};
        int[] themeImages = {
                R.drawable.theme_liquid_glass, R.drawable.theme_crimson,
                R.drawable.theme_poly_frost, R.drawable.theme_ice,
                R.drawable.theme_glacier, R.drawable.theme_ruby,
                R.drawable.theme_sapphire, R.drawable.theme_emerald,
                R.drawable.theme_netherite
        };
        for (int i = 0; i < featured.length; i++) {
            final String themeName = featured[i];
            boolean selected = themeName.equals(theme.name);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(3), dp(3), dp(3), dp(3));
            tile.setBackground(panel(selected ? theme.accentSoft : theme.surface,
                    selected ? theme.accent : theme.stroke, 11));
            IceTheme candidate = IceTheme.find(themeName);
            if (i < themeImages.length) {
                ImageView artwork = new ImageView(this);
                artwork.setImageResource(themeImages[i]);
                artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
                artwork.setBackground(panel(candidate.raisedSurface, candidate.stroke, 8));
                artwork.setClipToOutline(true);
                tile.addView(artwork, new LinearLayout.LayoutParams(-1, dp(48)));
            } else {
                tile.addView(themeArtwork(themeName, candidate),
                        new LinearLayout.LayoutParams(-1, dp(48)));
            }
            TextView themeLabel = label(themeName, 8, theme.text, true);
            themeLabel.setGravity(Gravity.CENTER);
            tile.addView(themeLabel, new LinearLayout.LayoutParams(-1, dp(24)));
            LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(dp(94), dp(80));
            tileLp.rightMargin = dp(6);
            themeTiles.addView(tile, tileLp);
            tile.setOnClickListener(v -> {
                prefs.edit().putString(KEY_THEME, themeName).apply();
                theme = IceTheme.find(themeName);
                render();
            });
        }
        themeScroll.addView(themeTiles, new HorizontalScrollView.LayoutParams(-2, -2));
        add(themeScroll, 0, 0, 0, dp(8));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(11), dp(8), dp(11), dp(8));
        footer.setBackground(panel(theme.surface, theme.stroke, 12));
        TextView ready = label("●  Ice launcher ready", 8, 0xFF4BE08B, true);
        footer.addView(ready, new LinearLayout.LayoutParams(0, -2, 1f));
        footer.addView(label("ANDROID " + Build.VERSION.RELEASE + "  •  "
                + (Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0].toUpperCase(Locale.ROOT) : "DEVICE")
                + "   •   BEDROCK ENGINE PENDING", 7, theme.muted, true));
        add(footer, 0, 0, 0, dp(5));
    }

    private TextView primaryAction(String text) {
        TextView button = label(text, 10, Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{mixColor(theme.accent, Color.WHITE, 0.18f), theme.accent});
        gradient.setCornerRadius(dp(13));
        gradient.setStroke(dp(1), 0x663CA9FF);
        button.setBackground(gradient);
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    private View quickTool(String icon, String title, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(8), dp(6), dp(6), dp(6));
        tile.setBackground(panel(theme.raisedSurface, theme.stroke, 11));
        TextView glyph = label(icon, 18, theme.accent, true);
        glyph.setGravity(Gravity.CENTER);
        tile.addView(glyph, new LinearLayout.LayoutParams(dp(30), -1));
        TextView words = label(title, 9, theme.text, true);
        words.setGravity(Gravity.CENTER_VERTICAL);
        words.setMaxLines(2);
        tile.addView(words, new LinearLayout.LayoutParams(0, -1, 1f));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> {
            haptic(v);
            action.run();
        });
        return tile;
    }

        private void addCompactStat(LinearLayout row, String title, String value) {
        LinearLayout stat = new LinearLayout(this);
        stat.setOrientation(LinearLayout.VERTICAL);
        stat.setPadding(dp(9), dp(7), dp(9), dp(7));
        stat.setBackground(panel(theme.surface, theme.stroke, 12));
        stat.addView(label(title, 7, theme.muted, true));
        stat.addView(label(value, 9, theme.text, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(5);
        row.addView(stat, lp);
    }

    private String validModuleLayout(String value) {
        for (String layout : MODULE_LAYOUTS) if (layout.equals(value)) return value;
        return "Ice";
    }

        private void renderFiles() {
        pageTitle("Files & Library", "Manage imported worlds, resource packs, behavior packs and LeviPacks.");
        add(label("FILES ARE STORED PRIVATELY IN ICE. EXPORT A COPY OR DELETE AN IMPORTED FILE AT ANY TIME.", 7, theme.muted, true),
                0, 0, 0, dp(7));
        renderFileCategory("worlds", "WORLD BACKUPS", "Import .mcworld or .zip world backups.");
        renderFileCategory("resource_packs", "RESOURCE PACKS", "Import .mcpack, .mcaddon or .zip resource packs.");
        renderFileCategory("behavior_packs", "BEHAVIOR PACKS", "Import .mcpack, .mcaddon or .zip behavior packs.");
        renderFileCategory("levipacks", "LEVIPACKS",
                "Import .levipack bundles. Ice stores these safely; it does not execute or install their contents yet.");

        LinearLayout note = card();
        rowTitle(note, "HOW PACKS GET INTO MINECRAFT", "RUNTIME PENDING");
        addTo(note, label("These files are stored in Ice's private library. Export and delete work on these stored copies. Installing packs into Minecraft's active folders and exporting live Minecraft worlds still require the in-app Bedrock file/runtime bridge, which is not connected yet.", 8, theme.muted, false), 0, dp(6), 0, 0);
        add(note, 0, 0, 0, dp(7));
    }

    private void renderFileCategory(String folder, String heading, String description) {
        LinearLayout section = card();
        List<File> files = libraryFiles(folder);
        rowTitle(section, heading, files.size() + " FILES");
        addTo(section, label(description, 8, theme.muted, false), 0, dp(5), 0, dp(7));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView importButton = smallAction("＋  IMPORT", true);
        TextView exportButton = smallAction("EXPORT LATEST", true);
        actions.addView(importButton, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        exportLp.leftMargin = dp(6);
        actions.addView(exportButton, exportLp);
        section.addView(actions);
        importButton.setOnClickListener(v -> beginImport(folder));
        exportButton.setOnClickListener(v -> exportLatest(folder));

        if (files.isEmpty()) {
            addTo(section, label("Nothing imported yet.", 8, theme.muted, false), 0, dp(7), 0, 0);
        } else {
            for (File file : files) {
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.HORIZONTAL);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(7), dp(5), dp(5), dp(5));
                item.setBackground(panel(theme.raisedSurface, theme.stroke, 9));
                LinearLayout words = new LinearLayout(this);
                words.setOrientation(LinearLayout.VERTICAL);
                TextView name = label(file.getName(), 8, theme.text, true);
                name.setMaxLines(1);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                words.addView(name);
                words.addView(label(formatBytes(file.length()), 7, theme.muted, false));
                item.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView save = smallAction("EXPORT", true);
                LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(dp(60), dp(31));
                saveLp.leftMargin = dp(5);
                item.addView(save, saveLp);
                save.setOnClickListener(v -> startExport(file));
                TextView delete = smallAction("DELETE", false);
                LinearLayout.LayoutParams deleteLp = new LinearLayout.LayoutParams(dp(62), dp(31));
                deleteLp.leftMargin = dp(5);
                item.addView(delete, deleteLp);
                delete.setOnClickListener(v -> confirmDeleteImportedFile(file, folder));
                LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
                itemLp.topMargin = dp(5);
                section.addView(item, itemLp);
            }
        }
        add(section, 0, 0, 0, dp(7));
    }

    private void renderAccounts() {
        pageTitle("Accounts", "Sign in with Microsoft to connect your Xbox account to Ice.");
        LinearLayout microsoft = card();
        boolean connected = MicrosoftAccountAuth.isConnected(this);
        rowTitle(microsoft, "MICROSOFT / XBOX", connected ? "CONNECTED" : "NOT CONNECTED");

        if (connected) {
            addTo(microsoft, label("Your Microsoft authorization is saved securely on this device. Xbox profile and Minecraft game-session validation are the next integration step.", 9, theme.muted, false), 0, dp(8), 0, dp(9));
            TextView disconnect = smallAction("DISCONNECT ACCOUNT", false);
            addTo(microsoft, disconnect, 0, 0, 0, 0);
            disconnect.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Disconnect Microsoft account?")
                    .setMessage("Ice will erase the encrypted Microsoft refresh token from this device.")
                    .setNegativeButton("CANCEL", (dialog, which) -> dialog.dismiss())
                    .setPositiveButton("DISCONNECT", (dialog, which) -> {
                        cancelMicrosoftSignIn();
                        MicrosoftAccountAuth.clearSession(this);
                        Toast.makeText(this, "Microsoft account disconnected.", Toast.LENGTH_SHORT).show();
                        renderPage();
                    }).show());
        } else {
            addTo(microsoft, label("Connect using Microsoft's secure device-code sign-in. Ice will show a code; open Microsoft's website, enter that code and sign in there. Your Microsoft password is never entered into Ice.", 9, theme.muted, false), 0, dp(8), 0, dp(10));

            TextView connect = primaryAction("SIGN IN WITH MICROSOFT   ↗");
            connect.setTextSize(11);
            addTo(microsoft, connect, 0, 0, 0, dp(7));
            connect.setOnClickListener(v -> {
                String clientId = MicrosoftAccountAuth.getClientId(this);
                if (!isValidMicrosoftClientId(clientId)) {
                    showMicrosoftClientIdSetup();
                    return;
                }
                startMicrosoftSignIn(clientId);
            });

            TextView setup = smallAction("ONE-TIME APP SETUP", false);
            addTo(microsoft, setup, 0, 0, 0, 0);
            setup.setOnClickListener(v -> showMicrosoftClientIdSetup());
            addTo(microsoft, label("You only need the Ice app ID once. After setup, normal sign-in is just one tap.", 8, theme.muted, false), 0, dp(6), 0, 0);
        }
        add(microsoft, 0, 0, 0, dp(7));

        LinearLayout local = card();
        Set<String> accounts = new HashSet<>(prefs.getStringSet(KEY_LOCAL_ACCOUNTS, new HashSet<>()));
        String active = prefs.getString(KEY_ACTIVE_ACCOUNT, "");
        rowTitle(local, "LOCAL PROFILES", accounts.size() + " SAVED");
        addTo(local, label("Local profiles are display/profile presets only. They do not sign in to Microsoft or unlock online play.", 9, theme.muted, false), 0, dp(6), 0, dp(8));
        TextView addProfile = smallAction("＋  ADD LOCAL PROFILE", true);
        addTo(local, addProfile, 0, 0, 0, dp(5));
        addProfile.setOnClickListener(v -> showAddLocalProfile());

        if (accounts.isEmpty()) {
            addTo(local, label("No local profiles yet.", 8, theme.muted, false), 0, dp(5), 0, 0);
        } else {
            for (String account : accounts) {
                LinearLayout line = new LinearLayout(this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.setPadding(dp(8), dp(7), dp(8), dp(7));
                line.setBackground(panel(theme.raisedSurface, theme.stroke, 9));
                TextView name = label((account.equals(active) ? "●  " : "○  ") + account, 9,
                        account.equals(active) ? theme.accent : theme.text, true);
                line.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView select = smallAction(account.equals(active) ? "ACTIVE" : "SELECT", true);
                LinearLayout.LayoutParams selectLp = new LinearLayout.LayoutParams(dp(70), dp(30));
                line.addView(select, selectLp);
                select.setOnClickListener(v -> {
                    prefs.edit().putString(KEY_ACTIVE_ACCOUNT, account).apply();
                    renderPage();
                });
                LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(-1, -2);
                lineLp.topMargin = dp(5);
                local.addView(line, lineLp);
            }
        }
        add(local, 0, 0, 0, dp(7));
    }
    private boolean isValidMicrosoftClientId(String value) {
        try {
            return UUID.fromString(value).toString().equalsIgnoreCase(value);
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private void showMicrosoftClientIdSetup() {
        LinearLayout contentView = new LinearLayout(this);
        contentView.setOrientation(LinearLayout.VERTICAL);
        contentView.setPadding(dp(17), dp(8), dp(17), dp(4));
        addTo(contentView, label("This is a one-time setup for the Ice app. It is a public Application (client) ID, not your Microsoft password or a client secret.", 9, theme.muted, false), 0, 0, 0, dp(9));

        EditText clientIdInput = new EditText(this);
        clientIdInput.setSingleLine(true);
        clientIdInput.setTextSize(11);
        clientIdInput.setTextColor(theme.text);
        clientIdInput.setHintTextColor(theme.muted);
        clientIdInput.setHint("Ice Application (client) ID");
        clientIdInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        clientIdInput.setPadding(dp(11), dp(7), dp(11), dp(7));
        clientIdInput.setText(MicrosoftAccountAuth.getClientId(this));
        clientIdInput.setBackground(panel(theme.raisedSurface, theme.stroke, 10));
        addTo(contentView, clientIdInput, 0, 0, 0, dp(8));

        TextView instructions = label("Register Ice as a public client in Microsoft Entra, allow personal Microsoft accounts and enable public client flows. Copy its Application (client) ID here. No client secret is needed for device-code sign-in.", 8, theme.muted, false);
        instructions.setLineSpacing(dp(1), 1f);
        addTo(contentView, instructions, 0, 0, 0, dp(7));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("One-time Microsoft setup")
                .setView(contentView)
                .setPositiveButton("SAVE APP ID", null)
                .setNeutralButton("OPEN ENTRA", (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://entra.microsoft.com")));
                    } catch (RuntimeException error) {
                        Toast.makeText(this, "Could not open Microsoft Entra.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("CANCEL", (d, w) -> d.dismiss())
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = clientIdInput.getText() == null ? "" : clientIdInput.getText().toString().trim();
            if (!isValidMicrosoftClientId(value)) {
                clientIdInput.setError("Enter a valid Application (client) ID.");
                return;
            }
            MicrosoftAccountAuth.saveClientId(this, value);
            dialog.dismiss();
            Toast.makeText(this, "Ice sign-in configured. You can now sign in with one tap.", Toast.LENGTH_LONG).show();
            renderPage();
        }));
        dialog.show();
    }

    private void showMicrosoftRegistrationHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Prepare Microsoft sign-in for Ice")
                .setMessage("1. Open entra.microsoft.com in your browser and go to App registrations > New registration.\n\n2. Name it Ice Client. Set Supported account types to accounts in any organizational directory and personal Microsoft accounts.\n\n3. Open Authentication > Advanced settings and enable Allow public client flows. Save.\n\n4. Copy the Application (client) ID from the Overview page and paste it into Ice.\n\nIce uses Microsoft's device-code sign-in, so no redirect URI or client secret is needed. Never paste your Microsoft password or a client secret into Ice.")
                .setPositiveButton("OPEN MICROSOFT ENTRA", (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://entra.microsoft.com")));
                    } catch (RuntimeException error) {
                        Toast.makeText(this, "Could not open Microsoft Entra in a browser.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("CLOSE", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void startMicrosoftSignIn(String clientId) {
        cancelMicrosoftAuth = false;
        AlertDialog loading = new AlertDialog.Builder(this)
                .setTitle("Microsoft sign-in")
                .setMessage("Requesting a secure sign-in code from Microsoft…")
                .setNegativeButton("CANCEL", (dialog, which) -> cancelMicrosoftSignIn())
                .create();
        loading.show();

        microsoftAuthThread = new Thread(() -> {
            try {
                JSONObject device = MicrosoftAccountAuth.requestDeviceCode(clientId);
                String deviceCode = device.optString("device_code", "");
                String userCode = device.optString("user_code", "");
                String verificationUri = device.optString("verification_uri", "https://microsoft.com/devicelogin");
                int expiresIn = Math.max(60, device.optInt("expires_in", 900));
                int interval = Math.max(1, device.optInt("interval", 5));
                if (deviceCode.isEmpty() || userCode.isEmpty()) {
                    throw new IOException("Microsoft did not return a usable device sign-in code.");
                }

                runOnUiThread(() -> {
                    if (loading.isShowing()) loading.dismiss();
                    if (!cancelMicrosoftAuth && !isFinishing()) {
                        showMicrosoftDeviceCode(verificationUri, userCode);
                    }
                });

                long deadline = System.currentTimeMillis() + expiresIn * 1000L;
                while (!cancelMicrosoftAuth && System.currentTimeMillis() < deadline) {
                    Thread.sleep(interval * 1000L);
                    if (cancelMicrosoftAuth) return;
                    JSONObject token = MicrosoftAccountAuth.pollForToken(clientId, deviceCode);
                    String error = token.optString("error", "");
                    if ("authorization_pending".equals(error)) continue;
                    if ("slow_down".equals(error)) {
                        interval += 5;
                        continue;
                    }
                    if (!error.isEmpty()) throw new IOException(token.optString("error_description", error));
                    String refreshToken = token.optString("refresh_token", "");
                    if (refreshToken.isEmpty()) {
                        throw new IOException("Microsoft sign-in completed without an offline refresh token. Check that offline_access is enabled for the app.");
                    }
                    MicrosoftAccountAuth.saveSession(this, clientId, refreshToken);
                    runOnUiThread(() -> {
                        if (microsoftDeviceCodeDialog != null && microsoftDeviceCodeDialog.isShowing()) {
                            microsoftDeviceCodeDialog.dismiss();
                        }
                        if (!isFinishing()) {
                            Toast.makeText(this, "Microsoft account connected.", Toast.LENGTH_LONG).show();
                            renderPage();
                        }
                    });
                    return;
                }
                if (!cancelMicrosoftAuth) throw new IOException("The Microsoft sign-in code expired. Start sign-in again.");
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception error) {
                String message = error.getMessage() == null ? "Microsoft sign-in could not be completed." : error.getMessage();
                if (message.length() > 260) message = message.substring(0, 260);
                final String safeMessage = message;
                runOnUiThread(() -> {
                    if (loading.isShowing()) loading.dismiss();
                    if (microsoftDeviceCodeDialog != null && microsoftDeviceCodeDialog.isShowing()) {
                        microsoftDeviceCodeDialog.dismiss();
                    }
                    if (!cancelMicrosoftAuth && !isFinishing()) {
                        new AlertDialog.Builder(this)
                                .setTitle("Microsoft sign-in failed")
                                .setMessage(safeMessage)
                                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show();
                    }
                });
            }
        }, "ice-microsoft-device-auth");
        microsoftAuthThread.start();
    }

    private void showMicrosoftDeviceCode(String verificationUri, String userCode) {
        LinearLayout codeScreen = new LinearLayout(this);
        codeScreen.setOrientation(LinearLayout.VERTICAL);
        codeScreen.setPadding(dp(17), dp(8), dp(17), dp(4));

        addTo(codeScreen, label("MICROSOFT ACCOUNT", 8, theme.accent, true), 0, 0, 0, dp(5));
        TextView heading = label("Finish signing in", 19, theme.text, true);
        addTo(codeScreen, heading, 0, 0, 0, dp(4));
        TextView instructions = label("Open the Microsoft sign-in page and enter this code. Complete sign-in on Microsoft's website.", 9, theme.muted, false);
        instructions.setLineSpacing(dp(1), 1f);
        addTo(codeScreen, instructions, 0, 0, 0, dp(11));

        LinearLayout codeCard = new LinearLayout(this);
        codeCard.setOrientation(LinearLayout.VERTICAL);
        codeCard.setGravity(Gravity.CENTER);
        codeCard.setPadding(dp(15), dp(14), dp(15), dp(14));
        GradientDrawable codeBackground = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{mixColor(theme.surface, theme.accent, 0.25f), theme.surface});
        codeBackground.setCornerRadius(dp(16));
        codeBackground.setStroke(dp(1), theme.accent);
        codeCard.setBackground(codeBackground);
        addTo(codeCard, label("YOUR LOGIN CODE", 8, theme.muted, true), 0, 0, 0, dp(7));
        TextView code = label(userCode, 28, theme.text, true);
        code.setGravity(Gravity.CENTER);
        code.setLetterSpacing(0.14f);
        code.setSingleLine(true);
        code.setTextIsSelectable(true);
        codeCard.addView(code, new LinearLayout.LayoutParams(-1, dp(46)));
        addTo(codeScreen, codeCard, 0, 0, 0, dp(11));

        TextView siteLabel = label(verificationUri, 10, theme.accent, true);
        siteLabel.setGravity(Gravity.CENTER);
        addTo(codeScreen, siteLabel, 0, 0, 0, dp(8));

        TextView open = primaryAction("OPEN MICROSOFT LOGIN   ↗");
        open.setTextSize(10);
        codeScreen.addView(open, new LinearLayout.LayoutParams(-1, dp(43)));
        open.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(verificationUri)));
            } catch (RuntimeException error) {
                Toast.makeText(this, "Could not open Microsoft's sign-in page.", Toast.LENGTH_LONG).show();
            }
        });

        TextView copy = smallAction("COPY LOGIN CODE", false);
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(-1, dp(38));
        copyLp.topMargin = dp(7);
        codeScreen.addView(copy, copyLp);
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Microsoft login code", userCode));
                Toast.makeText(this, "Login code copied.", Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout status = new LinearLayout(this);
        status.setGravity(Gravity.CENTER);
        status.setOrientation(LinearLayout.HORIZONTAL);
        TextView waiting = label("●  Waiting for Microsoft approval…", 8, 0xFF63DDA0, true);
        status.addView(waiting);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, dp(33));
        statusLp.topMargin = dp(5);
        codeScreen.addView(status, statusLp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Microsoft sign-in")
                .setView(codeScreen)
                .setNegativeButton("CANCEL", (d, w) -> cancelMicrosoftSignIn())
                .create();
        microsoftDeviceCodeDialog = dialog;
        dialog.show();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(36), dp(480)), -2);
    }
    private void cancelMicrosoftSignIn() {
        cancelMicrosoftAuth = true;
        if (microsoftAuthThread != null) microsoftAuthThread.interrupt();
        if (microsoftDeviceCodeDialog != null && microsoftDeviceCodeDialog.isShowing()) {
            microsoftDeviceCodeDialog.dismiss();
        }
    }

    private void confirmDeleteImportedFile(File file, String category) {
        new AlertDialog.Builder(this)
                .setTitle("Delete imported file?")
                .setMessage("Delete " + file.getName() + " from Ice's " + category.replace('_', ' ') + " library? This cannot be undone. It removes only the copy stored in Ice.")
                .setNegativeButton("CANCEL", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("DELETE", (dialog, which) -> {
                    try {
                        File folder = libraryFolder(category).getCanonicalFile();
                        File target = file.getCanonicalFile();
                        if (!folder.equals(target.getParentFile()) || !target.isFile()) {
                            throw new IOException("That file is not inside this Ice library section.");
                        }
                        if (!target.delete()) throw new IOException("Android could not delete that file.");
                        Toast.makeText(this, "Deleted " + target.getName(), Toast.LENGTH_LONG).show();
                        renderPage();
                    } catch (IOException error) {
                        showFileError(error.getMessage() == null ? "Could not delete that file." : error.getMessage());
                    }
                }).show();
    }

    private void showAddLocalProfile() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Profile name");
        input.setTextColor(theme.text);
        input.setHintTextColor(theme.muted);
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        input.setBackground(panel(theme.raisedSurface, theme.stroke, 9));
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(dp(18), dp(8), dp(18), 0);
        wrapper.addView(input, new LinearLayout.LayoutParams(-1, dp(42)));
        new AlertDialog.Builder(this)
                .setTitle("Add local profile")
                .setMessage("This creates an Ice profile label, not a Microsoft login.")
                .setView(wrapper)
                .setNegativeButton("CANCEL", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("ADD", (dialog, which) -> {
                    String value = input.getText() == null ? "" : input.getText().toString().trim();
                    if (value.isEmpty()) {
                        Toast.makeText(this, "Enter a profile name.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Set<String> accounts = new HashSet<>(prefs.getStringSet(KEY_LOCAL_ACCOUNTS, new HashSet<>()));
                    accounts.add(value);
                    prefs.edit().putStringSet(KEY_LOCAL_ACCOUNTS, accounts)
                            .putString(KEY_ACTIVE_ACCOUNT, value).apply();
                    renderPage();
                }).show();
    }

    private void beginImport(String category) {
        pendingImportCategory = category;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/octet-stream", "application/zip", "application/x-zip-compressed", "*/*"
        });
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(picker, REQUEST_IMPORT_FILE);
        } catch (RuntimeException error) {
            showFileError("No Android file picker is available on this device.");
        }
    }

    private void startExport(File file) {
        if (file == null || !file.isFile()) {
            showFileError("That file is no longer in the Ice library.");
            return;
        }
        pendingExportFile = file;
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.addCategory(Intent.CATEGORY_OPENABLE);
        save.setType("application/octet-stream");
        save.putExtra(Intent.EXTRA_TITLE, file.getName());
        save.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(save, REQUEST_EXPORT_FILE);
        } catch (RuntimeException error) {
            showFileError("No Android save picker is available on this device.");
        }
    }

    private void exportLatest(String category) {
        List<File> files = libraryFiles(category);
        if (files.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Nothing to export")
                    .setMessage("Import a file into this section first. Ice can export files that are stored in its library.")
                    .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show();
            if (!"FILES".equals(page)) changePage("FILES");
            return;
        }
        startExport(files.get(0));
    }

    private File handleImportResult(Uri uri, String category) throws IOException {
        String displayName = queryDisplayName(uri);
        String lowerName = displayName.toLowerCase(Locale.ROOT);
        if (!isAllowedExtension(lowerName, category)) {
            throw new IOException("That file type does not belong in this section. Selected: " + displayName);
        }
        File folder = libraryFolder(category);
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("Could not create the Ice library folder.");
        File destination = uniqueFile(folder, safeFileName(displayName));
        File staged = File.createTempFile("ice-import-", ".pending", folder);
        try {
            try (InputStream input = getContentResolver().openInputStream(uri);
                 OutputStream output = new FileOutputStream(staged)) {
                if (input == null) throw new IOException("Android could not open that file.");
                copyWithLimit(input, output);
            }
            if (!isSafeZipArchive(staged)) {
                throw new IOException("The selected file is not a valid or safe ZIP-based Minecraft world, pack or LeviPack archive.");
            }
            if (!staged.renameTo(destination)) {
                throw new IOException("The archive was checked, but Ice could not finish saving it.");
            }
            return destination;
        } finally {
            if (staged.exists()) staged.delete();
        }
    }

    private String queryDisplayName(Uri uri) {
        String result = "imported-file";
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) result = cursor.getString(index);
            }
        } catch (RuntimeException ignored) {}
        return result == null || result.trim().isEmpty() ? "imported-file" : result;
    }

    private boolean isAllowedExtension(String name, String category) {
        if ("worlds".equals(category)) return name.endsWith(".mcworld") || name.endsWith(".zip");
        if ("resource_packs".equals(category)) return name.endsWith(".mcpack")
                || name.endsWith(".mcaddon") || name.endsWith(".zip");
        if ("behavior_packs".equals(category)) return name.endsWith(".mcpack")
                || name.endsWith(".mcaddon") || name.endsWith(".zip");
        if ("levipacks".equals(category)) return name.endsWith(".levipack");
        return false;
    }

    private boolean isSafeZipArchive(File file) {
        if (NativeCore.isAvailable()) {
            return NativeCore.validateArchive(file, MAX_LIBRARY_FILE_BYTES, MAX_ZIP_ENTRIES);
        }
        return isSafeZipArchiveJava(file);
    }

    private boolean isSafeZipArchiveJava(File file) {
        int entries = 0;
        long expandedBytes = 0;
        try (InputStream raw = new FileInputStream(file);
             ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName().replace('\\', '/');
                if (name.startsWith("/") || name.equals("..") || name.startsWith("../")
                        || name.contains("/../") || name.contains(":")) return false;
                entries++;
                if (entries > MAX_ZIP_ENTRIES) return false;
                int count;
                while ((count = zip.read(buffer)) != -1) {
                    expandedBytes += count;
                    if (expandedBytes > MAX_LIBRARY_FILE_BYTES) return false;
                }
                zip.closeEntry();
            }
        } catch (IOException error) {
            return false;
        }
        return entries > 0;
    }

        private void copyWithLimit(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[16384];
        long total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > MAX_LIBRARY_FILE_BYTES) throw new IOException("Files over 512 MB are not supported in this alpha.");
            output.write(buffer, 0, count);
        }
        output.flush();
    }

    private String safeFileName(String name) {
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?'
                    || c == '"' || c == '<' || c == '>' || c == '|'
                    || Character.isISOControl(c)) {
                cleaned.append('_');
            } else {
                cleaned.append(c);
            }
        }
        String safe = cleaned.toString().trim();
        while (safe.startsWith(".")) safe = safe.substring(1);
        if (safe.isEmpty()) safe = "imported-file";
        return safe.length() > 120 ? safe.substring(safe.length() - 120) : safe;
    }

    private File uniqueFile(File folder, String name) {
        File target = new File(folder, name);
        if (!target.exists()) return target;
        String base = name;
        String extension = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            extension = name.substring(dot);
        }
        int index = 2;
        do {
            target = new File(folder, base + " (" + index++ + ")" + extension);
        } while (target.exists());
        return target;
    }

    private File libraryFolder(String category) {
        String folder;
        switch (category) {
            case "worlds": folder = "worlds"; break;
            case "resource_packs": folder = "resource_packs"; break;
            case "behavior_packs": folder = "behavior_packs"; break;
            case "levipacks": folder = "levipacks"; break;
            default: throw new IllegalArgumentException("Unknown Ice library category.");
        }
        return new File(new File(getFilesDir(), "ice_library"), folder);
    }

    private List<File> libraryFiles(String category) {
        File folder = libraryFolder(category);
        if (!folder.exists()) folder.mkdirs();
        File[] entries = folder.listFiles(File::isFile);
        List<File> result = new ArrayList<>();
        if (entries != null) result.addAll(Arrays.asList(entries));
        result.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return result;
    }

    private String formatBytes(long size) {
        if (size < 1024) return size + " B";
        if (size < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KB", size / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", size / (1024.0 * 1024.0));
    }

    private void confirmClearCache() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Ice cache?")
                .setMessage("This clears temporary cache files only. Imported worlds, resource packs and LeviPacks in your Ice Library will be kept.")
                .setNegativeButton("CANCEL", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("CLEAR", (dialog, which) -> {
                    deleteContents(getCacheDir());
                    Toast.makeText(this, "Ice cache cleared.", Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void deleteContents(File folder) {
        File[] children = folder.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) deleteContents(child);
            child.delete();
        }
    }

    private void showFileError(String message) {
        new AlertDialog.Builder(this).setTitle("File operation failed")
                .setMessage(message)
                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_IMPORT_FILE) {
            final String category = pendingImportCategory;
            Toast.makeText(this, "Checking archive in background…", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                try {
                    File imported = handleImportResult(uri, category);
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        Toast.makeText(this, "Saved to Ice Library: " + imported.getName(), Toast.LENGTH_LONG).show();
                        renderPage();
                    });
                } catch (IOException error) {
                    runOnUiThread(() -> {
                        if (!isFinishing()) {
                            showFileError(error.getMessage() == null ? "Could not import that file." : error.getMessage());
                        }
                    });
                }
            }, "ice-import").start();
        } else if (requestCode == REQUEST_EXPORT_FILE) {
            File source = pendingExportFile;
            pendingExportFile = null;
            if (source == null || !source.isFile()) {
                showFileError("The source file is no longer available.");
                return;
            }
            try (InputStream input = new FileInputStream(source);
                 OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                if (output == null) throw new IOException("Android could not create the destination file.");
                copyWithLimit(input, output);
                Toast.makeText(this, "Exported " + source.getName(), Toast.LENGTH_LONG).show();
            } catch (IOException error) {
                showFileError(error.getMessage() == null ? "Could not export that file." : error.getMessage());
            }
        }
    }

        private void renderAbout() {
        pageTitle("Made from zero.", "Ice is an original Android-first Bedrock client project.");
        LinearLayout about = card();
        rowTitle(about, "PROJECT STATUS", "ANDROID ALPHA");
        addTo(about, label("Ice has its own app shell, design system, themes and module catalogue. It does not use LeviLauncher or Xelo source code.", 9, theme.muted, false), 0, dp(8), 0, dp(8));
        rowTitle(about, "RUST NATIVE CORE", NativeCore.isAvailable() ? "ACTIVE · ARM64" : "JAVA FALLBACK");
        addTo(about, label("Ice uses an ARM64 Rust library through JNI for bounded archive inspection. Large file imports are checked on a background thread so the launcher UI can remain responsive. Other ABIs use the Java fallback.", 9, theme.muted, false), 0, dp(7), 0, dp(8));
        rowTitle(about, "IN-APP BEDROCK RUNTIME", "NOT CONNECTED");
        addTo(about, label("The Rust core is not the Bedrock game engine and does not provide an in-game FPS boost yet. The version-specific runtime loader and tested in-game bridge are still under development. No external Minecraft Activity or display-over-other-apps permission is used by this build.", 9, theme.muted, false), 0, dp(7), 0, 0);
        add(about, 0, 0, 0, dp(7));
    }

        private void renderModules() {
        pageTitle("Modules", "Browse the Ice feature library and choose how your module menu is arranged.");
        TextView layoutTitle = label("MENU LAYOUT", 8, theme.accent, true);
        add(layoutTitle, 0, 0, 0, dp(4));

        HorizontalScrollView layoutScroll = new HorizontalScrollView(this);
        layoutScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout layoutOptions = new LinearLayout(this);
        layoutOptions.setOrientation(LinearLayout.HORIZONTAL);
        for (String layout : MODULE_LAYOUTS) {
            boolean active = layout.equals(moduleLayout);
            TextView option = label(layout, 8, active ? theme.backgroundBottom : theme.muted, true);
            option.setGravity(Gravity.CENTER);
            option.setPadding(dp(12), dp(7), dp(12), dp(7));
            option.setBackground(panel(active ? theme.accent : theme.surface,
                    active ? theme.accent : theme.stroke, 18));
            LinearLayout.LayoutParams optionLp = new LinearLayout.LayoutParams(-2, dp(31));
            optionLp.rightMargin = dp(5);
            layoutOptions.addView(option, optionLp);
            option.setOnClickListener(v -> {
                haptic(v);
                moduleLayout = layout;
                prefs.edit().putString(KEY_MODULE_LAYOUT, moduleLayout).apply();
                selectedModuleId = "";
                renderPage();
            });
        }
        layoutScroll.addView(layoutOptions, new HorizontalScrollView.LayoutParams(-2, -1));
        add(layoutScroll, 0, 0, 0, dp(7));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(10);
        search.setTextColor(theme.text);
        search.setHintTextColor(theme.muted);
        search.setHint("Search modules...");
        search.setPadding(dp(11), 0, dp(11), 0);
        search.setBackground(panel(theme.surface, theme.stroke, 12));
        search.setText(moduleQuery);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, dp(37), 1f));

        moduleCountLabel = label("", 8, theme.accent, true);
        moduleCountLabel.setGravity(Gravity.CENTER);
        moduleCountLabel.setPadding(dp(9), 0, dp(9), 0);
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(-2, dp(37));
        countLp.leftMargin = dp(7);
        countLp.rightMargin = dp(1);
        moduleCountLabel.setBackground(panel(theme.accentSoft, theme.stroke, 11));
        searchRow.addView(moduleCountLabel, countLp);
        add(searchRow, 0, 0, 0, dp(6));

        if (!"Blueberry".equals(moduleLayout)) {
            addCategoryChips();
        }

        TextView note = label("LAYOUT PRESETS CHANGE PRESENTATION ONLY. GAME MODULES STILL NEED THE ICE BEDROCK ENGINE.", 7, theme.muted, true);
        note.setLineSpacing(dp(1), 1f);
        add(note, 0, 0, 0, dp(6));

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        add(grid, 0, 0, 0, 0);
        renderModuleGrid(grid);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                moduleQuery = s == null ? "" : s.toString();
                selectedModuleId = "";
                renderModuleGrid(grid);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void addCategoryChips() {
        HorizontalScrollView categoriesScroll = new HorizontalScrollView(this);
        categoriesScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout categories = new LinearLayout(this);
        categories.setOrientation(LinearLayout.HORIZONTAL);
        addCategoryChip(categories, "All");
        for (String category : IceModuleCatalog.CATEGORIES) {
            addCategoryChip(categories, category);
        }
        categoriesScroll.addView(categories, new HorizontalScrollView.LayoutParams(-2, -1));
        add(categoriesScroll, 0, 0, 0, dp(6));
    }

    private void addCategoryChip(LinearLayout categories, String category) {
        TextView chip = label(category.toUpperCase(Locale.ROOT), 7,
                category.equals(selectedCategory) ? theme.backgroundBottom : theme.muted, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(10), 0, dp(10), 0);
        chip.setBackground(category.equals(selectedCategory)
                ? panel(theme.accent, theme.accent, 15)
                : panel(theme.surface, theme.stroke, 15));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, dp(29));
        chipLp.rightMargin = dp(5);
        categories.addView(chip, chipLp);
        chip.setOnClickListener(v -> {
            haptic(v);
            selectedCategory = category;
            selectedModuleId = "";
            renderPage();
        });
    }

    private void renderModulesKeepingSearch() {
        renderPage();
    }

    private void renderModuleGrid(LinearLayout grid) {
        grid.removeAllViews();
        List<IceModule> filtered = IceModuleCatalog.filter(selectedCategory, moduleQuery);
        moduleCountLabel.setText(filtered.size() + " / " + IceModuleCatalog.ALL.size());
        if (!filtered.isEmpty()) {
            boolean selectedExists = false;
            for (IceModule module : filtered) if (module.id.equals(selectedModuleId)) selectedExists = true;
            if (!selectedExists) selectedModuleId = filtered.get(0).id;
        }

        switch (moduleLayout) {
            case "Atlas":
                renderAtlasLayout(grid, filtered);
                break;
            case "LeviLauncher":
                renderLeviLayout(grid, filtered);
                break;
            case "Flarial":
                renderFlarialLayout(grid, filtered);
                break;
            case "Blueberry":
                renderBlueberryLayout(grid, filtered);
                break;
            default:
                renderIceLayout(grid, filtered);
                break;
        }
        if (filtered.isEmpty()) {
            LinearLayout empty = card();
            addTo(empty, label("NO MODULES FOUND", 11, theme.text, true), 0, 0, 0, dp(5));
            addTo(empty, label("Try another search or choose a different category.", 9, theme.muted, false), 0, 0, 0, 0);
            grid.addView(empty);
        }
    }

    /** Atlas-inspired split view: searchable module list and a dedicated detail pane. */
    private void renderAtlasLayout(LinearLayout parent, List<IceModule> modules) {
        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout listPanel = card();
        rowTitle(listPanel, "MODULES", "SELECT A MODULE");
        for (IceModule module : modules) {
            TextView item = label(module.name + "\n" + module.category, 9,
                    module.id.equals(selectedModuleId) ? theme.text : theme.muted, true);
            item.setPadding(dp(9), dp(7), dp(9), dp(7));
            item.setBackground(panel(module.id.equals(selectedModuleId) ? theme.accentSoft : theme.raisedSurface,
                    module.id.equals(selectedModuleId) ? theme.accent : theme.stroke, 10));
            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
            itemLp.topMargin = dp(5);
            listPanel.addView(item, itemLp);
            item.setOnClickListener(v -> {
                selectedModuleId = module.id;
                renderModuleGrid(parent);
            });
        }

        LinearLayout detailPanel = card();
        IceModule selected = findModule(modules, selectedModuleId);
        rowTitle(detailPanel, "MODULE DETAILS", "ATLAS-STYLE");
        if (selected != null) {
            addTo(detailPanel, label(selected.name, 17, theme.text, true), 0, dp(12), 0, dp(4));
            addTo(detailPanel, label(selected.category.toUpperCase(Locale.ROOT), 8, theme.accent, true), 0, 0, 0, dp(9));
            addTo(detailPanel, label(selected.description, 10, theme.muted, false), 0, 0, 0, dp(12));
            addTo(detailPanel, label("STATUS", 7, theme.muted, true), 0, 0, 0, dp(3));
            addTo(detailPanel, label("WAITING FOR ICE GAME ENGINE", 8, theme.accent, true), 0, 0, 0, dp(8));
            addTo(detailPanel, label("Settings and live toggles appear when this module has a tested Bedrock implementation.", 9, theme.muted, false), 0, 0, 0, 0);
        }
        split.addView(listPanel, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(0, -2, 1f);
        detailLp.leftMargin = dp(7);
        split.addView(detailPanel, detailLp);
        parent.addView(split);
    }

    private IceModule findModule(List<IceModule> modules, String id) {
        for (IceModule module : modules) if (module.id.equals(id)) return module;
        return modules.isEmpty() ? null : modules.get(0);
    }

    /** LeviLauncher-inspired compact inbuilt-mod cards with a simple action row. */
    private void renderLeviLayout(LinearLayout parent, List<IceModule> modules) {
        for (IceModule module : modules) {
            LinearLayout row = card();
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView moduleText = label(module.name + "\n" + module.category.toUpperCase(Locale.ROOT), 9, theme.text, true);
            moduleText.setMaxLines(2);
            row.addView(moduleText, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView state = smallAction("ENGINE NEEDED", false);
            row.addView(state);
            TextView info = label("  ›", 20, theme.accent, true);
            info.setGravity(Gravity.CENTER);
            row.addView(info, new LinearLayout.LayoutParams(dp(27), dp(34)));
            row.setOnClickListener(v -> showModuleDetails(module));
            addTo(parent, row, 0, 0, 0, dp(5));
        }
    }

    /** Flarial-inspired compact tiled grid with clear per-module state pills. */
    private void renderFlarialLayout(LinearLayout parent, List<IceModule> modules) {
        int columns = 3;
        for (int i = 0; i < modules.size(); i += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + columns, modules.size()); j++) {
                IceModule module = modules.get(j);
                LinearLayout tile = card();
                tile.setPadding(dp(8), dp(8), dp(8), dp(8));
                TextView glyph = label(module.name.substring(0, 1).toUpperCase(Locale.ROOT), 14, theme.accent, true);
                glyph.setGravity(Gravity.CENTER);
                glyph.setBackground(panel(theme.accentSoft, theme.stroke, 9));
                tile.addView(glyph, new LinearLayout.LayoutParams(dp(28), dp(26)));
                addTo(tile, label(module.name, 9, theme.text, true), 0, dp(5), 0, dp(3));
                TextView state = label("NEEDS ENGINE", 7, theme.accent, true);
                state.setPadding(dp(6), dp(4), dp(6), dp(4));
                state.setBackground(panel(theme.accentSoft, theme.stroke, 8));
                tile.addView(state, new LinearLayout.LayoutParams(-2, -2));
                tile.setOnClickListener(v -> showModuleDetails(module));
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j % columns == 0) tileLp.rightMargin = dp(4); else tileLp.leftMargin = dp(4);
                row.addView(tile, tileLp);
            }
            if (modules.size() % columns == 1 && i + columns > modules.size()) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(6);
            parent.addView(row, rowLp);
        }
    }

    private void addBlueberryCategoryItem(LinearLayout panelView, String category) {
        TextView item = label(category, 8, category.equals(selectedCategory) ? theme.text : theme.muted, true);
        item.setPadding(dp(7), dp(8), dp(7), dp(8));
        item.setBackground(panel(category.equals(selectedCategory) ? theme.accentSoft : Color.TRANSPARENT,
                category.equals(selectedCategory) ? theme.accent : Color.TRANSPARENT, 8));
        LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
        itemLp.topMargin = dp(3);
        panelView.addView(item, itemLp);
        item.setOnClickListener(v -> {
            selectedCategory = category;
            selectedModuleId = "";
            renderPage();
        });
    }

    /** Blueberry-inspired category sidebar and modular feature board. */
    private void renderBlueberryLayout(LinearLayout parent, List<IceModule> modules) {
        LinearLayout board = new LinearLayout(this);
        board.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout categoryPanel = card();
        rowTitle(categoryPanel, "SECTIONS", "LIBRARY");
        addBlueberryCategoryItem(categoryPanel, "All");
        for (String category : IceModuleCatalog.CATEGORIES) {
            addBlueberryCategoryItem(categoryPanel, category);
        }
        LinearLayout featureGrid = new LinearLayout(this);
        featureGrid.setOrientation(LinearLayout.VERTICAL);
        renderIceCards(featureGrid, modules, 2, true);
        board.addView(categoryPanel, new LinearLayout.LayoutParams(dp(145), -2));
        LinearLayout.LayoutParams featuresLp = new LinearLayout.LayoutParams(0, -2, 1f);
        featuresLp.leftMargin = dp(7);
        board.addView(featureGrid, featuresLp);
        parent.addView(board);
    }

    /** Original Ice glass layout: frosted two-column cards and readable descriptions. */
    private void renderIceLayout(LinearLayout parent, List<IceModule> modules) {
        renderIceCards(parent, modules, 2, false);
    }

    private void renderIceCards(LinearLayout parent, List<IceModule> modules, int columns, boolean compact) {
        for (int i = 0; i < modules.size(); i += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + columns, modules.size()); j++) {
                IceModule module = modules.get(j);
                LinearLayout tile = card();
                if (compact) tile.setPadding(dp(8), dp(8), dp(8), dp(8));
                rowTitle(tile, module.name, module.category.toUpperCase(Locale.ROOT));
                if (!compact) {
                    TextView detail = label(module.description, 8, theme.muted, false);
                    detail.setMaxLines(2);
                    detail.setLineSpacing(dp(1), 1f);
                    addTo(tile, detail, 0, dp(5), 0, dp(7));
                }
                TextView status = label(compact ? "ENGINE PENDING" : "NEEDS GAME ENGINE", 7, theme.accent, true);
                status.setPadding(dp(6), dp(5), dp(6), dp(5));
                status.setBackground(panel(theme.accentSoft, theme.stroke, 8));
                tile.addView(status, new LinearLayout.LayoutParams(-2, -2));
                tile.setOnClickListener(v -> showModuleDetails(module));
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j % columns == 0) tileLp.rightMargin = dp(4); else tileLp.leftMargin = dp(4);
                row.addView(tile, tileLp);
            }
            if (modules.size() % columns == 1 && i + columns > modules.size()) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(7);
            parent.addView(row, rowLp);
        }
    }

    private void showModuleDetails(IceModule module) {
        new AlertDialog.Builder(this)
                .setTitle(module.name)
                .setMessage(module.description + "\n\nCategory: " + module.category
                        + "\nStatus: Needs the original Ice Bedrock runtime. This entry is catalogued but does not alter Minecraft in this build.")
                .setPositiveButton("GOT IT", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void renderThemes() {
        pageTitle("Theme studio", "20 themes. Every choice updates the whole Ice interface and is saved automatically.");
        String[][] descriptions = {
            {"Poly Frost", "Violet frost and graphite."},
            {"Ice", "Arctic cyan and midnight blue."},
            {"Glacier", "Glacial teal and deep evergreen."},
            {"Ruby", "Ruby red and warm rose."},
            {"Sapphire", "Royal blue and cool steel."},
            {"Emerald", "Forest green and mint."},
            {"Netherite", "Forged charcoal and antique metal."},
            {"Liquid Glass", "Translucent navy glass and cool blue light."},
            {"Crimson", "Dark wine surfaces and sharp crimson highlights."},
            {"Aurora", "Northern lights in mint, teal and polar green."},
            {"Ender", "End dimension violet with enchanted purple glow."},
            {"Nether", "Basalt black, magma orange and lava red."},
            {"Sakura", "Cherry blossom pink, rose and soft moonlight."},
            {"Abyss", "Deep ocean navy with bioluminescent cyan."},
            {"Amethyst", "Crystal cave violet with lavender highlights."},
            {"Desert", "Warm sandstone, amber and sunset gold."},
            {"Cyber", "Futuristic midnight blue and electric neon cyan."},
            {"Galaxy", "Deep-space navy, nebula violet and starlight."},
            {"Void", "Near-black graphite, silver frost and quiet monochrome glow."},
            {"Prism", "Holographic glass, iridescent color and shifting rainbow light."}
        };
        int columns = 2;
        for (int i = 0; i < descriptions.length; i += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + columns, descriptions.length); j++) {
                String name = descriptions[j][0];
                IceTheme candidate = IceTheme.find(name);
                LinearLayout tile = card();
                tile.setPadding(dp(9), dp(9), dp(9), dp(9));
                tile.addView(themeArtwork(name, candidate),
                        new LinearLayout.LayoutParams(-1, dp(49)));
                addTo(tile, label(name, 12, theme.text, true), 0, dp(7), 0, dp(3));
                addTo(tile, label(descriptions[j][1], 8, theme.muted, false), 0, 0, 0, dp(6));
                TextView select = smallAction(name.equals(theme.name) ? "ACTIVE THEME" : "APPLY THEME", true);
                addTo(tile, select, 0, 0, 0, 0);
                select.setOnClickListener(v -> {
                    haptic(v);
                    prefs.edit().putString(KEY_THEME, name).apply();
                    theme = IceTheme.find(name);
                    render();
                });
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (j % columns == 0) tileLp.rightMargin = dp(4);
                else tileLp.leftMargin = dp(4);
                row.addView(tile, tileLp);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(7);
            content.addView(row, rowLp);
        }
    }

    private View themeArtwork(String themeName, IceTheme candidate) {
        FrameLayout art = new FrameLayout(this);
        GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{candidate.backgroundTop, candidate.accent, candidate.backgroundBottom});
        gradient.setCornerRadius(dp(8));
        gradient.setStroke(dp(1), candidate.stroke);
        art.setBackground(gradient);

        TextView mark = label(themeGlyph(themeName), 24, Color.WHITE, true);
        mark.setGravity(Gravity.CENTER);
        mark.setShadowLayer(dp(8), 0, 0, candidate.accent);
        art.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        TextView accent = label("✦", 10, candidate.accent, true);
        FrameLayout.LayoutParams accentLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        accentLp.setMargins(0, dp(2), dp(6), 0);
        art.addView(accent, accentLp);
        return art;
    }

    private String themeGlyph(String themeName) {
        switch (themeName) {
            case "Aurora": return "✧";
            case "Ender": return "◈";
            case "Nether": return "♨";
            case "Sakura": return "✿";
            case "Abyss": return "≋";
            case "Amethyst": return "◆";
            case "Desert": return "☼";
            case "Cyber": return "▦";
            case "Galaxy": return "✧";
            case "Void": return "◐";
            case "Prism": return "✺";
            case "Crimson": return "♦";
            case "Ruby": return "◆";
            case "Sapphire": return "✦";
            case "Emerald": return "❖";
            case "Netherite": return "⚒";
            case "Glacier": return "❄";
            case "Poly Frost": return "✧";
            case "Liquid Glass": return "◌";
            default: return "❄";
        }
    }

        private void renderSettings() {
        pageTitle("Settings", "Customize the Ice launcher experience and review runtime status.");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout app = card();
        rowTitle(app, "APP EXPERIENCE", "LOCAL");
        addTo(app, label("These controls affect Ice itself and are available now.", 9, theme.muted, false), 0, dp(5), 0, dp(7));
        addSetting(app, "UI haptics", "Vibrate lightly on supported UI actions.", KEY_HAPTICS, true);
        addSetting(app, "Keep screen awake", "Prevent the display from sleeping while Ice is open.", KEY_KEEP_AWAKE, false);

        LinearLayout status = card();
        rowTitle(status, "GAME ENGINE", "NOT CONNECTED");
        addTo(status, label("The clean-room project still needs its own Bedrock session adapter, native loading layer and tested in-game API bridge. Game-dependent module controls remain unavailable until those components exist.", 9, theme.muted, false), 0, dp(8), 0, dp(0));
        row.addView(app, new LinearLayout.LayoutParams(0, -2, 1.1f));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(0, -2, 0.9f);
        statusLp.leftMargin = dp(7);
        row.addView(status, statusLp);
        add(row, 0, 0, 0, dp(8));

        LinearLayout about = card();
        rowTitle(about, "ICE CLIENT", "ANDROID FIRST");
        addTo(about, label("Clean-room source • 0.2 Alpha • Liquid Glass and Crimson included", 9, theme.muted, false), 0, dp(6), 0, 0);
        add(about, 0, 0, 0, dp(7));
    }

    private void addSetting(LinearLayout parent, String title, String subtitle, String key, boolean defaultValue) {
        LinearLayout setting = new LinearLayout(this);
        setting.setOrientation(LinearLayout.HORIZONTAL);
        setting.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(label(title, 10, theme.text, true));
        TextView detail = label(subtitle, 8, theme.muted, false);
        detail.setMaxLines(2);
        words.addView(detail);
        setting.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch toggle = new Switch(this);
        toggle.setButtonTintList(null);
        toggle.setChecked(prefs.getBoolean(key, defaultValue));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            if (KEY_KEEP_AWAKE.equals(key)) applyKeepAwake();
            haptic(setting);
        });
        setting.addView(toggle);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(7);
        parent.addView(setting, lp);
    }

    private void pageTitle(String title, String subtitle) {
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{mixColor(theme.surface, theme.accent, 0.22f),
                        mixColor(theme.surface, theme.backgroundBottom, 0.10f),
                        theme.surface});
        background.setCornerRadius(dp(16));
        background.setStroke(dp(1), theme.stroke);
        banner.setBackground(background);

        FrameLayout iconTile = new FrameLayout(this);
        iconTile.setBackground(panel(mixColor(theme.accentSoft, theme.accent, 0.22f),
                theme.accent, 12));
        TextView icon = label(pageGlyph(title), 22, theme.accent, true);
        icon.setGravity(Gravity.CENTER);
        iconTile.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        iconLp.rightMargin = dp(11);
        banner.addView(iconTile, iconLp);

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setGravity(Gravity.CENTER_VERTICAL);
        words.addView(label(title, 17, theme.text, true));
        TextView detail = label(subtitle, 9, theme.muted, false);
        detail.setMaxLines(2);
        detail.setLineSpacing(dp(1), 1.0f);
        words.addView(detail, new LinearLayout.LayoutParams(-1, -2));
        banner.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView themeBadge = label(theme.name.toUpperCase(Locale.ROOT), 7, theme.accent, true);
        themeBadge.setGravity(Gravity.CENTER);
        themeBadge.setPadding(dp(8), dp(6), dp(8), dp(6));
        themeBadge.setBackground(panel(mixColor(theme.surface, theme.accent, 0.16f),
                theme.stroke, 10));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(-2, -2);
        badgeLp.leftMargin = dp(8);
        banner.addView(themeBadge, badgeLp);

        add(banner, 0, 0, 0, dp(9));
    }

    private String pageGlyph(String title) {
        String value = title == null ? "" : title.toLowerCase(Locale.ROOT);
        if (value.contains("module")) return "✣";
        if (value.contains("theme")) return "◉";
        if (value.contains("file") || value.contains("library")) return "▣";
        if (value.contains("account")) return "♙";
        if (value.contains("setting")) return "⚙";
        if (value.contains("about")) return "ⓘ";
        return "❄";
    }
    private void rowTitle(LinearLayout parent, String left, String right) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(left, 11, theme.text, true);
        line.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView status = label(right, 7, theme.accent, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(7), dp(4), dp(7), dp(4));
        status.setBackground(panel(mixColor(theme.surface, theme.accent, 0.14f),
                theme.stroke, 8));
        line.addView(status);
        parent.addView(line);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(13), dp(12), dp(13), dp(12));
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{mixColor(theme.surface, theme.accent, theme.glass ? 0.14f : 0.09f),
                        theme.surface});
        background.setCornerRadius(dp(16));
        background.setStroke(dp(1), theme.stroke);
        box.setBackground(background);
        if (Build.VERSION.SDK_INT >= 21) box.setElevation(dp(3));
        return box;
    }
    private TextView smallAction(String text, boolean enabled) {
        TextView button = label(text, 8, enabled ? theme.backgroundBottom : theme.muted, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(9), dp(7), dp(9), dp(7));
        button.setBackground(panel(enabled ? theme.accent : theme.raisedSurface,
                enabled ? theme.accent : theme.stroke, 9));
        button.setEnabled(enabled);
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

    private int mixColor(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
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

    private void updateNavigationSelection() {
        for (Map.Entry<String, LinearLayout> entry : navigationButtons.entrySet()) {
            boolean selected = entry.getKey().equals(page);
            LinearLayout nav = entry.getValue();
            nav.setBackground(navigationBackground(selected));
            if (nav.getChildCount() >= 2) {
                ((TextView) nav.getChildAt(0)).setTextColor(selected ? theme.accent : theme.muted);
                ((TextView) nav.getChildAt(1)).setTextColor(theme.text);
                ((TextView) nav.getChildAt(1)).setTypeface(Typeface.DEFAULT,
                        selected ? Typeface.BOLD : Typeface.NORMAL);
            }
        }
    }
    private void changePage(String next) {
        String target = isKnownPage(next) ? next : "HOME";
        if (target.equals(page)) return;
        page = target;
        prefs.edit().putString(KEY_PAGE, page).apply();
        updateNavigationSelection();
        renderPage();
    }

    private void haptic(View view) {
        if (prefs.getBoolean(KEY_HAPTICS, true)) {
            if (Build.VERSION.SDK_INT >= 30) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        cancelMicrosoftSignIn();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (!"HOME".equals(page)) {
            changePage("HOME");
        } else {
            super.onBackPressed();
        }
    }
}
