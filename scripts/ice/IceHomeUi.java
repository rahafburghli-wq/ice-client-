package com.iceclient.launcher.ui;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.SharedPreferences;
import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import com.iceclient.launcher.ui.IceLauncherHost;
import com.iceclient.launcher.ui.IceModInfo;

/**
 * Ice-owned launcher surface.
 *
 * The Bedrock launch/session engine is deliberately kept behind MainActivity's
 * narrow callbacks. All visible navigation, page layout, colours and copy are
 * authored by Ice rather than reusing the upstream launcher layout.
 */
public final class IceHomeUi {
    private int BG, PANEL, PANEL_ALT, TEXT, MUTED, ACCENT, ACCENT_DARK;
    private String themeName = "Ice";
    private TextView titleLabel, subLabel, statusLabel;

    private final Activity host;
    private final IceLauncherHost bridge;
    private final LinearLayout root;
    private final LinearLayout page;
    private final LinearLayout nav;
    private String activePage = "HOME";

    private IceHomeUi(Activity host, IceLauncherHost bridge) {
        this.host = host;
        this.bridge = bridge;
        loadTheme();
        root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(10), dp(6), dp(10), dp(6));

        root.addView(header(), new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        page = new LinearLayout(host);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(6), 0, dp(6));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollLp.topMargin = dp(3);
        root.addView(scroll, scrollLp);

        nav = new LinearLayout(host);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setBackground(round(PANEL, 22));
        nav.setPadding(dp(2), dp(3), dp(2), dp(3));
        root.addView(nav, new LinearLayout.LayoutParams(-1, dp(40)));

        renderPage();
        renderNav();
    }

    public static void install(Activity host, IceLauncherHost bridge, View ignoredLegacyRoot) {
        // Ice owns the actual content view. The upstream launcher layout is not
        // retained behind a transparent overlay or left in the view hierarchy.
        IceHomeUi ui = new IceHomeUi(host, bridge);
        host.setContentView(ui.root);
    }

    private View header() {
        LinearLayout wrap = new LinearLayout(host);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout brand = new LinearLayout(host);
        brand.setOrientation(LinearLayout.VERTICAL);

        titleLabel = text("ICE", 20, TEXT, true);
        titleLabel.setLetterSpacing(0.16f);
        subLabel = text("ANDROID BEDROCK CLIENT", 8, MUTED, true);
        subLabel.setLetterSpacing(0.18f);
        brand.addView(titleLabel);
        brand.addView(subLabel);
        wrap.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));

        statusLabel = text(themeName.toUpperCase(java.util.Locale.ROOT), 8, ACCENT, true);
        statusLabel.setGravity(Gravity.CENTER);
        statusLabel.setPadding(dp(9), dp(5), dp(9), dp(5));
        statusLabel.setBackground(round(PANEL_ALT, 30));
        wrap.addView(statusLabel, new LinearLayout.LayoutParams(-2, -2));
        return wrap;
    }

    private void renderNav() {
        nav.removeAllViews();
        String[] pages = {"HOME", "MODS", "HUD", "PACKS", "THEME", "SETTINGS"};
        for (String key : pages) {
            TextView item = text(key.equals("SETTINGS") ? "SET" : key, 8, key.equals(activePage) ? BG : MUTED, true);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2), 0, dp(2), 0);
            item.setBackground(key.equals(activePage) ? round(ACCENT, 14) : round(Color.TRANSPARENT, 14));
            item.setOnClickListener(v -> {
                activePage = key;
                renderPage();
                renderNav();
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1f));
        }
    }

    private void renderPage() {
        page.removeAllViews();
        switch (activePage) {
            case "MODS": showMods(); break;
            case "HUD": showHud(); break;
            case "PACKS": showPacks(); break;
            case "THEME": showThemes(); break;
            case "SETTINGS": showSettings(); break;
            default: showHome(); break;
        }
    }

    private void showHome() {
        page.addView(text("YOUR BEDROCK. YOUR RULES.", 11, ACCENT, true));
        addGap(page, 7);
        page.addView(text("Your game. Your style.", 22, TEXT, true));
        addGap(page, 7);
        page.addView(text("An Android-first Bedrock client with custom controls, HUD tools, visuals and native mod support.", 12, MUTED, false));
        addGap(page, 10);

        LinearLayout hero = card();
        hero.addView(text("READY WHEN YOU ARE", 10, ACCENT, true));
        addGap(hero, 8);
        hero.addView(text("Minecraft Bedrock", 20, TEXT, true));
        hero.addView(text("Select your installed game instance and start a session.", 12, MUTED, false));
        addGap(hero, 14);
        hero.addView(action("LAUNCH MINECRAFT", true, v -> bridge.iceLaunchGame()));
        addGap(hero, 8);
        hero.addView(action("SELECT GAME VERSION", false, v -> bridge.iceSelectVersion()));
        page.addView(hero);
        addGap(page, 12);

        LinearLayout tools = card();
        tools.addView(text("QUICK ACCESS", 10, ACCENT, true));
        addGap(tools, 10);
        tools.addView(action("MANAGE MODULES", false, v -> navigate("MODS")));
        addGap(tools, 8);
        tools.addView(action("OPEN THEME STUDIO", false, v -> navigate("THEME")));
        addGap(tools, 8);
        tools.addView(action("IMPORT A .LEVIPACK", false, v -> bridge.iceImportLevipack()));
        page.addView(tools);
        addGap(page, 12);
        page.addView(text("ICE IS UNDER ACTIVE DEVELOPMENT", 10, MUTED, true));
        page.addView(text("Only features connected to the game runtime will be labelled ready. The roadmap is not a claim that every module is already implemented.", 12, MUTED, false));
    }

    private void showMods() {
        page.addView(text("MOD LIBRARY", 11, ACCENT, true));
        page.addView(text("Your mods. Your instance.", 24, TEXT, true));
        page.addView(text("Manage native Android .levipack packages installed into the selected Minecraft version. These are separate from Minecraft resource packs.", 13, MUTED, false));
        addGap(page, 14);

        LinearLayout imports = card();
        imports.addView(text("IMPORT ANDROID MOD", 10, ACCENT, true));
        addGap(imports, 6);
        imports.addView(text("Choose a .levipack built for Android ARM64. Ice validates its manifest, game version and native library before installing.", 12, MUTED, false));
        addGap(imports, 10);
        imports.addView(action("IMPORT .LEVIPACK", true, v -> bridge.iceImportLevipack()));
        page.addView(imports);
        addGap(page, 12);

        page.addView(text("INSTALLED MODS", 10, ACCENT, true));
        EditText search = new EditText(host);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        search.setHint("Search installed mods...");
        search.setPadding(dp(12), 0, dp(12), 0);
        search.setBackground(round(PANEL, 12));
        page.addView(search, new LinearLayout.LayoutParams(-1, dp(46)));
        addGap(page, 8);

        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        page.addView(list, new LinearLayout.LayoutParams(-1, -2));
        Runnable render = () -> renderInstalledMods(list, search.getText().toString());
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        render.run();

        addGap(page, 12);
        LinearLayout note = card();
        note.addView(text("ICE GAME MODULES", 10, ACCENT, true));
        addGap(note, 6);
        note.addView(text("The in-game ICE button opens the searchable gameplay module menu and HUD editor. Only modules connected to a real game hook are enabled; unfinished modules are labelled IN DEV.", 12, MUTED, false));
        page.addView(note);
    }

    private void renderInstalledMods(LinearLayout target, String query) {
        target.removeAllViews();
        List<IceModInfo> installed;
        try {
            installed = bridge.iceGetInstalledMods();
        } catch (RuntimeException error) {
            installed = new java.util.ArrayList<>();
        }
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        int shown = 0;
        for (IceModInfo mod : installed) {
            String name = mod.displayName;
            String detail = (mod.author.isEmpty() ? "Unknown author" : mod.author)
                    + "  •  " + mod.version;
            if (!name.toLowerCase(java.util.Locale.ROOT).contains(q)
                    && !mod.id.toLowerCase(java.util.Locale.ROOT).contains(q)
                    && !detail.toLowerCase(java.util.Locale.ROOT).contains(q)) continue;

            LinearLayout row = new LinearLayout(host);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(round(PANEL, 14));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(7);
            target.addView(row, rowLp);

            LinearLayout labels = new LinearLayout(host);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.addView(text(name, 13, TEXT, true));
            labels.addView(text(detail, 10, MUTED, false));
            labels.addView(text(mod.entryPath, 9, MUTED, false));
            row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));

            Switch enabled = new Switch(host);
            enabled.setChecked(mod.enabled);
            enabled.setOnCheckedChangeListener((button, value) ->
                    bridge.iceSetModEnabled(mod.id, value));
            row.addView(enabled);
            shown++;
        }
        if (shown == 0) {
            LinearLayout empty = card();
            empty.addView(text("No installed mods match this search.", 12, MUTED, false));
            target.addView(empty);
        }
    }

    private void navigate(String destination) {
        activePage = destination;
        renderPage();
        renderNav();
    }

    private void showHud() {
        page.addView(text("HUD STUDIO", 11, ACCENT, true));
        page.addView(text("Your screen, arranged your way.", 24, TEXT, true));
        page.addView(text("The Ice HUD editor is planned around drag positioning, resize handles, opacity and snap guides, with saved layouts for PvP, survival and recording.", 13, MUTED, false));
        addGap(page, 12);
        String[] items = {"FPS  •  PING  •  CPS  •  KEYSTROKES", "ARMOUR  •  DURABILITY  •  POTIONS", "COORDINATES  •  DIRECTION"};
        for (String item : items) {
            LinearLayout c = card();
            c.addView(text(item, 12, TEXT, true));
            c.addView(text("First-release HUD module", 11, MUTED, false));
            page.addView(c);
            addGap(page, 8);
        }
    }

    private void showPacks() {
        page.addView(text("CONTENT & PACKS", 11, ACCENT, true));
        page.addView(text("Bring your Bedrock setup with you.", 24, TEXT, true));
        page.addView(text("Ice keeps native .levipack mods separate from Minecraft resource packs, behaviour packs, skins and worlds.", 13, MUTED, false));
        addGap(page, 12);
        LinearLayout mods = card();
        mods.addView(text("ANDROID NATIVE MODS", 10, ACCENT, true));
        mods.addView(text(".levipack  •  .mcmod  •  Android ARM64 .so", 13, TEXT, true));
        mods.addView(text("Open the mod manager to import a native mod package.", 12, MUTED, false));
        addGap(mods, 10);
        mods.addView(action("IMPORT .LEVIPACK", true, v -> bridge.iceImportLevipack()));
        page.addView(mods);
        addGap(page, 10);
        LinearLayout content = card();
        content.addView(text("MINECRAFT CONTENT", 10, ACCENT, true));
        content.addView(text("Resource packs  •  Behaviour packs  •  Worlds  •  Skins", 13, TEXT, true));
        addGap(content, 10);
        content.addView(text("Ice content browser is being rebuilt as a native Ice screen.", 11, MUTED, false));
        page.addView(content);
        addGap(page, 10);
        page.addView(text("Windows .dll mods are not Android .so mods and cannot be loaded on this device.", 11, MUTED, false));
    }

    private void showSettings() {
        page.addView(text("ICE SETTINGS", 11, ACCENT, true));
        page.addView(text("Make the client work your way.", 24, TEXT, true));
        addGap(page, 14);
        LinearLayout theme = card();
        theme.addView(text("APPEARANCE", 10, ACCENT, true));
        theme.addView(text("Current theme: " + themeName, 15, TEXT, true));
        addGap(theme, 8);
        theme.addView(action("OPEN THEME STUDIO", true, v -> navigate("THEME")));
        page.addView(theme);
        addGap(page, 10);
        LinearLayout instance = card();
        instance.addView(text("GAME INSTANCE", 10, ACCENT, true));
        instance.addView(text("Choose the installed Bedrock version to launch.", 12, MUTED, false));
        addGap(instance, 10);
        instance.addView(action("SELECT VERSION", false, v -> bridge.iceSelectVersion()));
        addGap(instance, 8);
        instance.addView(text("Advanced instance options are being rebuilt for Ice.", 11, MUTED, false));
        page.addView(instance);
        addGap(page, 10);
        LinearLayout reliability = card();
        reliability.addView(text("RELIABILITY", 10, ACCENT, true));
        reliability.addView(text("Crash logs, safe mode, compatibility warnings and automatic disabling of crashing modules are part of the Ice roadmap.", 12, MUTED, false));
        page.addView(reliability);
    }

    private void showThemes() {
        page.addView(text("ICE THEME STUDIO", 11, ACCENT, true));
        page.addView(text("Set the atmosphere.", 27, TEXT, true));
        page.addView(text("Choose a full interface palette. Your selection is saved on this device and updates the launcher instantly.", 13, MUTED, false));
        addGap(page, 14);

        LinearLayout preview = card();
        preview.addView(text("LIVE PREVIEW  •  " + themeName.toUpperCase(java.util.Locale.ROOT), 10, ACCENT, true));
        addGap(preview, 8);
        preview.addView(text("Ice Client", 23, TEXT, true));
        preview.addView(text("A clean, focused Bedrock setup.", 12, MUTED, false));
        addGap(preview, 12);
        LinearLayout chips = new LinearLayout(host);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        int[] swatches = {ACCENT, ACCENT_DARK, PANEL_ALT};
        for (int color : swatches) {
            View swatch = new View(host);
            swatch.setBackground(round(color, 20));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(28), dp(28));
            lp.rightMargin = dp(8);
            chips.addView(swatch, lp);
        }
        preview.addView(chips);
        addGap(preview, 12);
        TextView sampleAction = text("PRIMARY ACTION  •  LAUNCH", 10, BG, true);
        sampleAction.setGravity(Gravity.CENTER);
        sampleAction.setPadding(dp(14), dp(9), dp(14), dp(9));
        sampleAction.setBackground(round(ACCENT, 12));
        preview.addView(sampleAction);
        page.addView(preview);
        addGap(page, 14);

        page.addView(text("AVAILABLE PALETTES", 10, ACCENT, true));
        addGap(page, 8);
        String[] themes = {"Poly Frost", "Ice", "Glacier", "Ruby", "Sapphire", "Emerald", "Netherite"};
        String[] descriptions = {
            "Soft violet frost with a cool graphite base",
            "Bright arctic cyan and deep midnight blue",
            "Glacial teal with icy blue surfaces",
            "Dark crimson with polished ruby accents",
            "Royal blue with sapphire highlights",
            "Forest green with luminous emerald accents",
            "Forged charcoal, warm metal and muted ember"
        };
        int[] accents = {
            Color.rgb(184, 164, 255), Color.rgb(83, 207, 246),
            Color.rgb(111, 224, 218), Color.rgb(255, 91, 128),
            Color.rgb(102, 151, 255), Color.rgb(90, 215, 145),
            Color.rgb(222, 157, 99)
        };
        for (int i = 0; i < themes.length; i++) {
            final String selected = themes[i];
            LinearLayout option = new LinearLayout(host);
            option.setOrientation(LinearLayout.HORIZONTAL);
            option.setGravity(Gravity.CENTER_VERTICAL);
            option.setPadding(dp(12), dp(11), dp(12), dp(11));
            GradientDrawable optionBg = round(PANEL, 16);
            optionBg.setStroke(dp(themeName.equals(selected) ? 2 : 1),
                    themeName.equals(selected) ? ACCENT : PANEL_ALT);
            option.setBackground(optionBg);

            View swatch = new View(host);
            swatch.setBackground(round(accents[i], 20));
            option.addView(swatch, new LinearLayout.LayoutParams(dp(34), dp(34)));

            LinearLayout words = new LinearLayout(host);
            words.setOrientation(LinearLayout.VERTICAL);
            words.setPadding(dp(12), 0, dp(8), 0);
            words.addView(text(themes[i] + (themeName.equals(selected) ? "  ✓" : ""),
                    14, TEXT, true));
            words.addView(text(descriptions[i], 10, MUTED, false));
            option.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
            option.setOnClickListener(v -> selectTheme(selected));
            LinearLayout.LayoutParams optionLp = new LinearLayout.LayoutParams(-1, -2);
            optionLp.bottomMargin = dp(8);
            page.addView(option, optionLp);
        }
        addGap(page, 8);
        page.addView(text("Theme previews are local UI previews; they do not require starting Minecraft.", 11, MUTED, false));
    }

    private void loadTheme() {
        SharedPreferences prefs = host.getSharedPreferences("ice_client_preferences", 0);
        applyThemePalette(prefs.getString("launcher_theme", "Ice"));
    }

    private void selectTheme(String name) {
        applyThemePalette(name);
        host.getSharedPreferences("ice_client_preferences", 0)
                .edit().putString("launcher_theme", themeName).apply();
        root.setBackgroundColor(BG);
        if (titleLabel != null) titleLabel.setTextColor(TEXT);
        if (subLabel != null) subLabel.setTextColor(MUTED);
        if (statusLabel != null) {
            statusLabel.setText(themeName.toUpperCase(java.util.Locale.ROOT));
            statusLabel.setTextColor(ACCENT);
            statusLabel.setBackground(round(PANEL_ALT, 30));
        }
        nav.setBackground(round(PANEL, 22));
        renderPage();
        renderNav();
    }

    private void applyThemePalette(String name) {
        themeName = name == null ? "Ice" : name;
        switch (themeName) {
            case "Poly Frost":
                BG = Color.rgb(10, 10, 23); PANEL = Color.rgb(22, 21, 41);
                PANEL_ALT = Color.rgb(37, 34, 62); TEXT = Color.rgb(247, 245, 255);
                MUTED = Color.rgb(176, 171, 205); ACCENT = Color.rgb(184, 164, 255);
                ACCENT_DARK = Color.rgb(112, 91, 185); break;
            case "Glacier":
                BG = Color.rgb(6, 17, 23); PANEL = Color.rgb(15, 37, 46);
                PANEL_ALT = Color.rgb(23, 53, 64); TEXT = Color.rgb(237, 252, 255);
                MUTED = Color.rgb(151, 191, 201); ACCENT = Color.rgb(111, 224, 218);
                ACCENT_DARK = Color.rgb(37, 139, 143); break;
            case "Ruby":
                BG = Color.rgb(20, 7, 13); PANEL = Color.rgb(40, 15, 26);
                PANEL_ALT = Color.rgb(57, 21, 37); TEXT = Color.rgb(255, 241, 246);
                MUTED = Color.rgb(199, 153, 170); ACCENT = Color.rgb(255, 91, 128);
                ACCENT_DARK = Color.rgb(172, 38, 77); break;
            case "Sapphire":
                BG = Color.rgb(7, 12, 27); PANEL = Color.rgb(18, 29, 57);
                PANEL_ALT = Color.rgb(27, 43, 78); TEXT = Color.rgb(241, 246, 255);
                MUTED = Color.rgb(157, 176, 213); ACCENT = Color.rgb(102, 151, 255);
                ACCENT_DARK = Color.rgb(49, 88, 177); break;
            case "Emerald":
                BG = Color.rgb(6, 18, 12); PANEL = Color.rgb(16, 39, 27);
                PANEL_ALT = Color.rgb(25, 55, 38); TEXT = Color.rgb(239, 255, 245);
                MUTED = Color.rgb(155, 190, 169); ACCENT = Color.rgb(90, 215, 145);
                ACCENT_DARK = Color.rgb(34, 133, 83); break;
            case "Netherite":
                BG = Color.rgb(16, 14, 12); PANEL = Color.rgb(36, 31, 26);
                PANEL_ALT = Color.rgb(52, 44, 36); TEXT = Color.rgb(255, 248, 239);
                MUTED = Color.rgb(190, 176, 159); ACCENT = Color.rgb(222, 157, 99);
                ACCENT_DARK = Color.rgb(139, 86, 46); break;
            case "Ice":
            default:
                themeName = "Ice";
                BG = Color.rgb(8, 13, 23); PANEL = Color.rgb(17, 26, 42);
                PANEL_ALT = Color.rgb(22, 34, 53); TEXT = Color.rgb(240, 247, 255);
                MUTED = Color.rgb(151, 171, 194); ACCENT = Color.rgb(83, 207, 246);
                ACCENT_DARK = Color.rgb(27, 119, 166); break;
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable cardSurface = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{PANEL_ALT, PANEL});
        cardSurface.setCornerRadius(dp(16));
        cardSurface.setStroke(dp(1), Color.argb(42, 255, 255, 255));
        card.setBackground(cardSurface);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(2);
        card.setLayoutParams(lp);
        return card;
    }

    private Button action(String label, boolean primary, View.OnClickListener listener) {
        Button b = new Button(host);
        b.setText(label);
        b.setTextSize(11);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setTextColor(primary ? BG : TEXT);
        b.setPadding(dp(10), dp(5), dp(10), dp(5));
        b.setBackground(round(primary ? ACCENT : PANEL_ALT, 14));
        b.setOnClickListener(listener);
        b.setMinHeight(dp(38));
        b.setStateListAnimator(null);
        return b;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(host);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private void addGap(LinearLayout target, int valueDp) {
        View gap = new View(host);
        target.addView(gap, new LinearLayout.LayoutParams(1, dp(valueDp)));
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }
}
