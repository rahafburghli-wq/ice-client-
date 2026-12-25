package com.iceclient.launcher.ui;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

import org.levimc.launcher.ui.activities.MainActivity;
import org.levimc.launcher.core.mods.Mod;

/**
 * Ice-owned launcher surface.
 *
 * The Bedrock launch/session engine is deliberately kept behind MainActivity's
 * narrow callbacks. All visible navigation, page layout, colours and copy are
 * authored by Ice rather than reusing the upstream launcher layout.
 */
public final class IceHomeUi {
    private static final int BG = Color.rgb(8, 13, 23);
    private static final int PANEL = Color.rgb(17, 26, 42);
    private static final int PANEL_ALT = Color.rgb(22, 34, 53);
    private static final int TEXT = Color.rgb(240, 247, 255);
    private static final int MUTED = Color.rgb(151, 171, 194);
    private static final int ACCENT = Color.rgb(83, 207, 246);
    private static final int ACCENT_DARK = Color.rgb(27, 119, 166);

    private final MainActivity host;
    private final LinearLayout root;
    private final LinearLayout page;
    private final LinearLayout nav;
    private String activePage = "HOME";

    private IceHomeUi(MainActivity host) {
        this.host = host;
        root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(18), dp(16), dp(18), dp(10));

        root.addView(header(), new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        page = new LinearLayout(host);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(18), 0, dp(18));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollLp.topMargin = dp(8);
        root.addView(scroll, scrollLp);

        nav = new LinearLayout(host);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setBackground(round(PANEL, 22));
        nav.setPadding(dp(4), dp(5), dp(4), dp(5));
        root.addView(nav, new LinearLayout.LayoutParams(-1, dp(58)));

        renderPage();
        renderNav();
    }

    public static void install(MainActivity host, View originalRoot) {
        IceHomeUi ui = new IceHomeUi(host);
        FrameLayout frame = new FrameLayout(host);
        originalRoot.setAlpha(0f);
        originalRoot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        frame.addView(originalRoot, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(ui.root, new FrameLayout.LayoutParams(-1, -1));
        host.setContentView(frame);
    }

    private View header() {
        LinearLayout wrap = new LinearLayout(host);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout brand = new LinearLayout(host);
        brand.setOrientation(LinearLayout.VERTICAL);

        TextView name = text("ICE", 25, TEXT, true);
        name.setLetterSpacing(0.16f);
        TextView sub = text("BEDROCK CLIENT", 10, MUTED, true);
        sub.setLetterSpacing(0.18f);
        brand.addView(name);
        brand.addView(sub);
        wrap.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView status = text("ANDROID  •  ARM64", 10, ACCENT, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(12), dp(8), dp(12), dp(8));
        status.setBackground(round(Color.rgb(16, 48, 66), 30));
        wrap.addView(status, new LinearLayout.LayoutParams(-2, -2));
        return wrap;
    }

    private void renderNav() {
        nav.removeAllViews();
        String[] pages = {"HOME", "MODS", "HUD", "PACKS", "SETTINGS"};
        for (String key : pages) {
            TextView item = text(key, 10, key.equals(activePage) ? BG : MUTED, true);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(7), 0, dp(7), 0);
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
            case "SETTINGS": showSettings(); break;
            default: showHome(); break;
        }
    }

    private void showHome() {
        page.addView(text("YOUR BEDROCK. YOUR RULES.", 11, ACCENT, true));
        addGap(page, 7);
        page.addView(text("A client built around you.", 27, TEXT, true));
        addGap(page, 7);
        page.addView(text("A fresh Android-first client experience with custom controls, HUD tools, visual options and native mod support.", 14, MUTED, false));
        addGap(page, 18);

        LinearLayout hero = card();
        hero.addView(text("READY WHEN YOU ARE", 10, ACCENT, true));
        addGap(hero, 8);
        hero.addView(text("Minecraft Bedrock", 20, TEXT, true));
        hero.addView(text("Select your installed game instance and start a session.", 12, MUTED, false));
        addGap(hero, 14);
        hero.addView(action("LAUNCH MINECRAFT", true, v -> host.iceLaunchGame()));
        addGap(hero, 8);
        hero.addView(action("SELECT GAME VERSION", false, v -> host.iceSelectVersion()));
        page.addView(hero);
        addGap(page, 12);

        LinearLayout tools = card();
        tools.addView(text("QUICK ACCESS", 10, ACCENT, true));
        addGap(tools, 10);
        tools.addView(action("MANAGE MODULES", false, v -> navigate("MODS")));
        addGap(tools, 8);
        tools.addView(action("IMPORT A .LEVIPACK", false, v -> host.iceImportLevipack()));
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
        imports.addView(action("IMPORT .LEVIPACK", true, v -> host.iceImportLevipack()));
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
        List<Mod> installed;
        try {
            installed = host.iceGetInstalledMods();
        } catch (RuntimeException error) {
            installed = new java.util.ArrayList<>();
        }
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        int shown = 0;
        for (Mod mod : installed) {
            String name = mod.getDisplayName() == null ? mod.getId() : mod.getDisplayName();
            String detail = ((mod.getAuthor() == null || mod.getAuthor().isEmpty()) ? "Unknown author" : mod.getAuthor())
                    + "  •  " + (mod.getVersion() == null ? "?" : mod.getVersion());
            if (!name.toLowerCase(java.util.Locale.ROOT).contains(q)
                    && !mod.getId().toLowerCase(java.util.Locale.ROOT).contains(q)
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
            labels.addView(text(mod.getEntryPath(), 9, MUTED, false));
            row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));

            Switch enabled = new Switch(host);
            enabled.setChecked(mod.isEnabled());
            enabled.setOnCheckedChangeListener((button, value) ->
                    host.iceSetModEnabled(mod.getId(), value));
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
        mods.addView(action("IMPORT .LEVIPACK", true, v -> host.iceImportLevipack()));
        page.addView(mods);
        addGap(page, 10);
        LinearLayout content = card();
        content.addView(text("MINECRAFT CONTENT", 10, ACCENT, true));
        content.addView(text("Resource packs  •  Behaviour packs  •  Worlds  •  Skins", 13, TEXT, true));
        addGap(content, 10);
        content.addView(action("OPEN CONTENT MANAGER", false, v -> host.iceOpenContent()));
        page.addView(content);
        addGap(page, 10);
        page.addView(text("Windows .dll mods are not Android .so mods and cannot be loaded on this device.", 11, MUTED, false));
    }

    private void showSettings() {
        page.addView(text("ICE SETTINGS", 11, ACCENT, true));
        page.addView(text("Make the client work your way.", 24, TEXT, true));
        addGap(page, 14);
        LinearLayout instance = card();
        instance.addView(text("GAME INSTANCE", 10, ACCENT, true));
        instance.addView(text("Choose the installed Bedrock version to launch.", 12, MUTED, false));
        addGap(instance, 10);
        instance.addView(action("SELECT VERSION", false, v -> host.iceSelectVersion()));
        addGap(instance, 8);
        instance.addView(action("INSTANCE SETTINGS", false, v -> host.iceOpenInstanceSettings()));
        page.addView(instance);
        addGap(page, 10);
        LinearLayout reliability = card();
        reliability.addView(text("RELIABILITY", 10, ACCENT, true));
        reliability.addView(text("Crash logs, safe mode, compatibility warnings and automatic disabling of crashing modules are part of the Ice roadmap.", 12, MUTED, false));
        page.addView(reliability);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(round(PANEL, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(2);
        card.setLayoutParams(lp);
        return card;
    }

    private Button action(String label, boolean primary, View.OnClickListener listener) {
        Button b = new Button(host);
        b.setText(label);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setTextColor(primary ? BG : TEXT);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(round(primary ? ACCENT : PANEL_ALT, 14));
        b.setOnClickListener(listener);
        b.setMinHeight(dp(46));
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
