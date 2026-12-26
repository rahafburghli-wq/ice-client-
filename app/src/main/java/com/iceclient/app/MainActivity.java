package com.iceclient.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

/**
 * Ice-owned landscape client shell. The Bedrock runtime is intentionally
 * separate; this Activity contains no third-party launcher classes or code.
 */
public final class MainActivity extends Activity {
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";
    private static final String PREFS = "ice_cleanroom_preferences";
    private static final String KEY_THEME = "theme";
    private static final String KEY_PAGE = "last_page";
    private static final String KEY_HAPTICS = "ui_haptics";
    private static final String KEY_KEEP_AWAKE = "keep_awake";
    private static final String KEY_MODULE_LAYOUT = "module_layout";
    private static final String[] MODULE_LAYOUTS = {"Atlas", "LeviLauncher", "Flarial", "Blueberry", "Ice"};
    private static final String[] PAGES = {"HOME", "MODULES", "THEMES", "SETTINGS"};

    private SharedPreferences prefs;
    private IceTheme theme;
    private LinearLayout content;
    private String page = "HOME";
    private String selectedCategory = "All";
    private String moduleQuery = "";
    private String moduleLayout = "Ice";
    private String selectedModuleId = "";
    private TextView moduleCountLabel;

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
            if ("HOME".equals(page) && content != null) render();
        }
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

        View glowA = glow(theme.accent, 52);
        FrameLayout.LayoutParams glowALp = new FrameLayout.LayoutParams(dp(250), dp(250), Gravity.TOP | Gravity.END);
        glowALp.setMargins(0, dp(-115), dp(-100), 0);
        frame.addView(glowA, glowALp);
        View glowB = glow(theme.accentSoft, 38);
        FrameLayout.LayoutParams glowBLp = new FrameLayout.LayoutParams(dp(210), dp(210), Gravity.BOTTOM | Gravity.START);
        glowBLp.setMargins(dp(-100), 0, 0, dp(-100));
        frame.addView(glowB, glowBLp);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.HORIZONTAL);
        shell.setPadding(dp(10), dp(8), dp(10), dp(8));
        frame.addView(shell, new FrameLayout.LayoutParams(-1, -1));

        shell.addView(buildNavigationRail(), new LinearLayout.LayoutParams(dp(70), -1));
        View divider = new View(this);
        divider.setBackgroundColor(theme.stroke);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(dp(1), -1);
        dividerLp.setMargins(dp(8), dp(3), dp(10), dp(3));
        shell.addView(divider, dividerLp);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        shell.addView(main, new LinearLayout.LayoutParams(0, -1, 1f));

        main.addView(buildHeader(), new LinearLayout.LayoutParams(-1, dp(42)));

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(false);
        scroller.setClipToPadding(false);
        scroller.setVerticalScrollBarEnabled(false);
        scroller.setPadding(dp(1), dp(7), dp(2), dp(4));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(content, new ScrollView.LayoutParams(-1, -2));
        main.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1f));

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
        rail.setPadding(dp(4), dp(5), dp(4), dp(5));
        rail.setBackground(panel(theme.surface, theme.stroke, 20));

        TextView logo = label("I", 23, theme.accent, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(panel(theme.accentSoft, theme.stroke, 14));
        rail.addView(logo, new LinearLayout.LayoutParams(dp(40), dp(38)));

        TextView brand = label("ICE", 9, theme.text, true);
        brand.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(-1, dp(20));
        brandLp.topMargin = dp(2);
        rail.addView(brand, brandLp);

        View gap = new View(this);
        rail.addView(gap, new LinearLayout.LayoutParams(1, dp(7)));

        for (String item : PAGES) {
            TextView nav = label(navLabel(item), 8, item.equals(page) ? theme.backgroundBottom : theme.muted, true);
            nav.setGravity(Gravity.CENTER);
            nav.setLineSpacing(0, 0.95f);
            nav.setPadding(dp(1), 0, dp(1), 0);
            nav.setBackground(item.equals(page) ? panel(theme.accent, theme.accent, 11)
                    : panel(Color.TRANSPARENT, Color.TRANSPARENT, 11));
            LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(-1, dp(27));
            navLp.topMargin = dp(4);
            rail.addView(nav, navLp);
            nav.setOnClickListener(v -> {
                haptic(v);
                page = item;
                prefs.edit().putString(KEY_PAGE, page).apply();
                render();
            });
        }

        View spacer = new View(this);
        rail.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        TextView version = label("0.2", 8, theme.muted, true);
        version.setGravity(Gravity.CENTER);
        rail.addView(version, new LinearLayout.LayoutParams(-1, dp(20)));
        return rail;
    }

    private String navLabel(String item) {
        switch (item) {
            case "MODULES": return "MODULES";
            case "THEMES": return "THEMES";
            case "SETTINGS": return "SETTINGS";
            default: return "HOME";
        }
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        String title;
        String subtitle;
        switch (page) {
            case "MODULES":
                title = "Module library";
                subtitle = "Choose your menu style • " + moduleLayout;
                break;
            case "THEMES":
                title = "Theme studio";
                subtitle = "Your selected theme styles the whole client";
                break;
            case "SETTINGS":
                title = "Settings";
                subtitle = "App preferences and client status";
                break;
            default:
                title = "Welcome to Ice";
                subtitle = "An original Android Bedrock client";
                break;
        }
        titleBlock.addView(label(title, 17, theme.text, true));
        titleBlock.addView(label(subtitle, 8, theme.muted, false));
        row.addView(titleBlock, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView themeChip = label(theme.name.toUpperCase(Locale.ROOT), 8, theme.accent, true);
        themeChip.setPadding(dp(10), dp(7), dp(10), dp(7));
        themeChip.setBackground(panel(theme.accentSoft, theme.stroke, 20));
        row.addView(themeChip);
        return row;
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

    private boolean isMinecraftInstalled() {
        // Android package visibility is declared for this package in the manifest.
        // This checks only whether Android can resolve a launcher Activity; it does
        // not inspect installer source, purchase state, signatures or licences.
        return getPackageManager().getLaunchIntentForPackage(MINECRAFT_PACKAGE) != null;
    }

    private boolean launchMinecraft() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(MINECRAFT_PACKAGE);
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private void renderHome() {
        LinearLayout heroRow = new LinearLayout(this);
        heroRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout hero = card();
        addTo(hero, label("BUILT DIFFERENT. BUILT FROM ZERO.", 9, theme.accent, true), 0, 0, 0, dp(6));
        addTo(hero, label("Your Bedrock client.\nYour rules. Your style.", 23, theme.text, true), 0, 0, 0, dp(8));
        addTo(hero, label("Clean-room Android shell with its own design system, module catalogue and future Ice runtime.", 10, theme.muted, false), 0, 0, 0, dp(10));
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(dp(9), dp(7), dp(9), dp(7));
        status.setBackground(panel(theme.accentSoft, theme.stroke, 11));
        addTo(status, label("MINECRAFT BEDROCK", 8, theme.accent, true), 0, 0, dp(7), 0);
        status.addView(label(isMinecraftInstalled() ? "INSTALLED" : "NOT FOUND", 8, theme.text, true));
        addTo(hero, status, 0, 0, 0, dp(8));
        TextView launchButton = smallAction("LAUNCH MINECRAFT", true);
        addTo(hero, launchButton, 0, 0, 0, 0);
        launchButton.setOnClickListener(v -> {
            haptic(v);
            if (!launchMinecraft()) {
                String message = isMinecraftInstalled()
                        ? "Android could not open Minecraft. Check that the installed app can launch normally."
                        : "Minecraft Bedrock was not found on this device. Install it, then return to Ice Client.";
                new AlertDialog.Builder(this)
                        .setTitle(isMinecraftInstalled() ? "Launch failed" : "Minecraft not found")
                        .setMessage(message)
                        .setPositiveButton("OK", (dialog, which) -> dialog.dismiss())
                        .show();
            }
        });

        LinearLayout featureColumn = new LinearLayout(this);
        featureColumn.setOrientation(LinearLayout.VERTICAL);
        LinearLayout themeCard = card();
        rowTitle(themeCard, "ACTIVE THEME", theme.name.toUpperCase(Locale.ROOT));
        addTo(themeCard, label(theme.glass
                ? "Translucent glass layers, soft strokes and cool ambient light."
                : "A consistent palette across navigation, cards, controls and module screens.", 9, theme.muted, false), 0, dp(6), 0, dp(8));
        addTo(themeCard, smallAction("OPEN THEME STUDIO", true), 0, 0, 0, 0);
        themeCard.setOnClickListener(v -> changePage("THEMES"));

        LinearLayout catalogueCard = card();
        rowTitle(catalogueCard, "MODULE CATALOGUE", String.valueOf(IceModuleCatalog.ALL.size()));
        addTo(catalogueCard, label("Organized categories, searchable entries and clear runtime status.", 9, theme.muted, false), 0, dp(6), 0, dp(8));
        addTo(catalogueCard, smallAction("BROWSE MODULES", true), 0, 0, 0, 0);
        catalogueCard.setOnClickListener(v -> changePage("MODULES"));

        featureColumn.addView(themeCard, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams catLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        catLp.topMargin = dp(7);
        featureColumn.addView(catalogueCard, catLp);

        heroRow.addView(hero, new LinearLayout.LayoutParams(0, -1, 1.15f));
        LinearLayout.LayoutParams featureLp = new LinearLayout.LayoutParams(0, -1, 0.85f);
        featureLp.leftMargin = dp(8);
        heroRow.addView(featureColumn, featureLp);
        add(heroRow, 0, 0, 0, dp(8));

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        addCompactStat(statusRow, "SOURCE", "ICE-OWNED");
        addCompactStat(statusRow, "THEMES", "9 PRESETS");
        addCompactStat(statusRow, "GAME MODULES", "RUNTIME PENDING");
        add(statusRow, 0, 0, 0, dp(8));

        LinearLayout next = card();
        rowTitle(next, "NEXT MILESTONE", "GAME RUNTIME");
        addTo(next, label("The independent Bedrock session adapter and in-game module bridge must be implemented before gameplay controls can be enabled. No menu switch will pretend to change Minecraft before it is connected.", 10, theme.muted, false), 0, dp(6), 0, 0);
        add(next, 0, 0, 0, dp(5));
    }

    private void addCompactStat(LinearLayout row, String label, String value) {
        LinearLayout stat = new LinearLayout(this);
        stat.setOrientation(LinearLayout.VERTICAL);
        stat.setPadding(dp(9), dp(7), dp(9), dp(7));
        stat.setBackground(panel(theme.surface, theme.stroke, 12));
        stat.addView(label(label, 7, theme.muted, true));
        stat.addView(label(value, 9, theme.text, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(5);
        row.addView(stat, lp);
    }

    private String validModuleLayout(String value) {
        for (String layout : MODULE_LAYOUTS) if (layout.equals(value)) return value;
        return "Ice";
    }

    private void renderModules() {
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
                render();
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
        pageTitle("Theme studio", "Nine presets. The active palette is applied to the navigation rail, module cards, filters and settings.");
        String[][] descriptions = {
            {"Poly Frost", "Violet frost and graphite."},
            {"Ice", "Arctic cyan and midnight blue."},
            {"Glacier", "Glacial teal and deep evergreen."},
            {"Ruby", "Ruby red and warm rose."},
            {"Sapphire", "Royal blue and cool steel."},
            {"Emerald", "Forest green and mint."},
            {"Netherite", "Forged charcoal and antique metal."},
            {"Liquid Glass", "Translucent glass surfaces and cool ambient light."},
            {"Crimson", "Dark wine surfaces and sharp crimson highlights."}
        };
        int columns = 2;
        for (int i = 0; i < descriptions.length; i += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + columns, descriptions.length); j++) {
                String name = descriptions[j][0];
                IceTheme candidate = IceTheme.find(name);
                LinearLayout tile = card();
                tile.setPadding(dp(11), dp(10), dp(11), dp(10));
                View swatch = new View(this);
                swatch.setBackground(panel(candidate.accent, candidate.stroke, 6));
                tile.addView(swatch, new LinearLayout.LayoutParams(-1, dp(5)));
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

    private void renderSettings() {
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
        add(label(title, 17, theme.text, true), 0, 0, 0, dp(2));
        add(label(subtitle, 8, theme.muted, false), 0, 0, 0, dp(7));
    }

    private void rowTitle(LinearLayout parent, String left, String right) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(left, 10, theme.text, true);
        line.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        line.addView(label(right, 7, theme.accent, true));
        parent.addView(line);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(11), dp(12), dp(11));
        box.setBackground(panel(theme.surface, theme.stroke, 16));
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

    private void changePage(String next) {
        page = next;
        prefs.edit().putString(KEY_PAGE, page).apply();
        render();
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
    public void onBackPressed() {
        if (!"HOME".equals(page)) {
            changePage("HOME");
        } else {
            super.onBackPressed();
        }
    }
}
