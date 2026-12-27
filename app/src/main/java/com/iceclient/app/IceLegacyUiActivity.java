package com.iceclient.app;


import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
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
import android.os.Environment;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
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
import android.widget.SeekBar;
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
 * Ice-owned landscape client screens preserved during the Kotlin migration.
 * Minecraft is opened through Android's normal package launch API.
 */
public class IceLegacyUiActivity extends Activity {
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
    private static final int MODULES_PAGE_SIZE = 24;
    private static final String[] MODULE_LAYOUTS = {"Atlas", "LeviLauncher", "Flarial", "Blueberry", "Ice"};
    private static final String[] PAGES = {"HOME", "MODULES", "LEVI_MC", "ACCOUNTS", "THEMES", "FILES", "SETTINGS", "ABOUT"};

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
    private int moduleVisibleLimit = MODULES_PAGE_SIZE;
    private View moduleSearchHost;
    private Runnable pendingModuleSearch;
    private String pendingImportCategory = "worlds";
    private File pendingExportFile;
    private volatile boolean cancelMicrosoftAuth;
    private Thread microsoftAuthThread;
    private AlertDialog microsoftDeviceCodeDialog;
    private TextView microsoftDeviceCodeStatus;
    private String pendingHotkeyModuleId = "";
    private TextView pendingHotkeyView;
    private final List<ExternalLeviPackCatalog.Pack> externalPacks = new ArrayList<>();
    private boolean externalPackScanRunning;
    private String externalPackFingerprint = "";
    private String externalPackScanFingerprint = "";

    private final List<LeviMcCatalog.Entry> leviMcEntries = new ArrayList<>();
    private boolean leviMcLoading;
    private boolean leviMcLoaded;
    private boolean leviMcStale;
    private String leviMcError = "";
    private String leviMcQuery = "";
    private boolean leviMcAndroidOnly = true;
    private boolean leviMcPopularSort = true;
    private int leviMcVisibleLimit = 30;
    private LinearLayout leviMcResults;
    private TextView leviMcCount;
    private TextView leviMcStatus;
    private TextView leviMcRefreshButton;
    private static final String KEY_LAST_MINECRAFT_EXIT_SHOWN = "last_minecraft_exit_shown";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            theme = IceTheme.find(prefs.getString(KEY_THEME, "Liquid Glass"));
            moduleLayout = validModuleLayout(prefs.getString(KEY_MODULE_LAYOUT, "Ice"));
            page = prefs.getString(KEY_PAGE, "HOME");
            if (!isKnownPage(page)) page = "HOME";
            applyKeepAwake();
            render();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && content != null) {
                content.postDelayed(this::showPreviousMinecraftHostExit, 250L);
            }
        } catch (Throwable error) {
            android.util.Log.e("IceClientStartup", "Ice could not render its main screen.", error);
            showStartupFailure(error);
        }
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.R)
    private void showPreviousMinecraftHostExit() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || isFinishing() || isDestroyed()) return;
        try {
            ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (manager == null) return;
            List<ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(getPackageName(), 0, 8);
            if (exits == null || exits.isEmpty()) return;

            long alreadyShown = prefs.getLong(KEY_LAST_MINECRAFT_EXIT_SHOWN, 0L);
            for (ApplicationExitInfo info : exits) {
                String processName = info.getProcessName();
                if (processName == null || !processName.endsWith(":minecraft")) continue;
                if (info.getTimestamp() <= alreadyShown) continue;

                int reason = info.getReason();
                if (reason == ApplicationExitInfo.REASON_EXIT_SELF
                        || reason == ApplicationExitInfo.REASON_USER_REQUESTED) {
                    prefs.edit().putLong(KEY_LAST_MINECRAFT_EXIT_SHOWN, info.getTimestamp()).apply();
                    return;
                }

                StringBuilder report = new StringBuilder();
                report.append("Ice Minecraft host stopped unexpectedly\n")
                        .append("Process: ").append(processName).append('\n')
                        .append("Reason: ").append(exitReasonLabel(reason)).append(" (").append(reason).append(")\n")
                        .append("Status: ").append(info.getStatus()).append('\n')
                        .append("Time: ").append(new java.util.Date(info.getTimestamp())).append('\n');
                if (info.getDescription() != null && !info.getDescription().trim().isEmpty()) {
                    report.append("System detail: ").append(info.getDescription()).append('\n');
                }
                String systemTrace = readExitTrace(info);
                if (!systemTrace.isEmpty()) {
                    report.append("\nSystem trace:\n").append(systemTrace);
                }
                String javaReport = getSharedPreferences("ice_host_state", MODE_PRIVATE)
                        .getString("last_host_crash_report", "");
                String lastStage = getSharedPreferences("ice_host_state", MODE_PRIVATE)
                        .getString("last_host_stage", "");
                String lastError = getSharedPreferences("ice_host_state", MODE_PRIVATE)
                        .getString("last_host_error", "");
                if (!lastStage.isEmpty()) report.append("Last launch stage: ").append(lastStage).append('\n');
                if (!lastError.isEmpty()) report.append("Last host error: ").append(lastError).append('\n');
                if (!javaReport.isEmpty()) report.append("\n").append(javaReport);
                report.append("\n\nCopy this report and send it to Ice support so the launch failure can be traced.");

                prefs.edit().putLong(KEY_LAST_MINECRAFT_EXIT_SHOWN, info.getTimestamp()).apply();
                final String reportText = report.toString();
                new AlertDialog.Builder(this)
                        .setTitle("Minecraft stopped inside Ice")
                        .setMessage(reportText)
                        .setPositiveButton("COPY REPORT", (dialog, which) -> {
                            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(ClipData.newPlainText("Ice Minecraft crash report", reportText));
                                Toast.makeText(this, "Crash report copied.", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton("CLOSE", null)
                        .show();
                return;
            }
        } catch (Throwable error) {
            android.util.Log.w("IceMinecraftHost", "Could not read previous Minecraft process exit details.", error);
        }
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.R)
    private String readExitTrace(ApplicationExitInfo info) {
        try (InputStream input = info.getTraceInputStream()) {
            if (input == null) return "";
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int total = 0;
            int count;
            while ((count = input.read(buffer)) != -1 && total < 64 * 1024) {
                int accepted = Math.min(count, 64 * 1024 - total);
                output.write(buffer, 0, accepted);
                total += accepted;
                if (accepted < count) break;
            }
            return output.toString(java.nio.charset.StandardCharsets.UTF_8.name());
        } catch (Exception unavailable) {
            return "";
        }
    }

    private String exitReasonLabel(int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_CRASH: return "Java crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Native crash";
            case ApplicationExitInfo.REASON_ANR: return "Application not responding";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "System low memory";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "Process initialization failure";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED: return "A required process died";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "Excessive resource usage";
            default: return "Unexpected process exit";
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs != null) {
            try {
                applyKeepAwake();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && content != null) {
                    content.postDelayed(this::showPreviousMinecraftHostExit, 180L);
                }
                // Rebuild only the current page when returning from Android's file picker.
                if ("HOME".equals(page) && content != null) renderPage();
            } catch (Throwable error) {
                android.util.Log.e("IceClientStartup", "Ice failed while resuming its main screen.", error);
                showStartupFailure(error);
            }
        }
    }

    /**
     * Safe, dependency-free fallback UI shown when normal startup fails.
     * It lets the user copy the real stack trace without needing ADB or a PC.
     */
    private void showStartupFailure(Throwable error) {
        String report = "Ice Client startup failure\n"
                + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n"
                + "Android " + android.os.Build.VERSION.RELEASE + "\n\n"
                + android.util.Log.getStackTraceString(error);

        try {
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setGravity(Gravity.CENTER_VERTICAL);
            root.setPadding(dp(24), dp(18), dp(24), dp(18));
            root.setBackgroundColor(0xFF07111D);

            TextView heading = new TextView(this);
            heading.setText("ICE CLIENT COULD NOT START");
            heading.setTextColor(0xFF8ADFFF);
            heading.setTextSize(19);
            heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            root.addView(heading, new LinearLayout.LayoutParams(-1, -2));

            TextView explanation = new TextView(this);
            explanation.setText("A startup error was caught. Ice stayed open so you can copy the diagnostic details.");
            explanation.setTextColor(0xFFEAF5FF);
            explanation.setTextSize(12);
            LinearLayout.LayoutParams explanationLp = new LinearLayout.LayoutParams(-1, -2);
            explanationLp.topMargin = dp(8);
            root.addView(explanation, explanationLp);

            ScrollView scroll = new ScrollView(this);
            TextView details = new TextView(this);
            details.setText(report);
            details.setTextColor(0xFFB7C8DC);
            details.setTextSize(10);
            details.setTextIsSelectable(true);
            details.setPadding(dp(10), dp(10), dp(10), dp(10));
            details.setBackgroundColor(0xFF101F30);
            scroll.addView(details, new ScrollView.LayoutParams(-1, -2));
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
            scrollLp.topMargin = dp(12);
            root.addView(scroll, scrollLp);

            TextView copy = new TextView(this);
            copy.setText("COPY ERROR DETAILS");
            copy.setTextColor(0xFFFFFFFF);
            copy.setTextSize(12);
            copy.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            copy.setGravity(Gravity.CENTER);
            copy.setBackground(panel(0xFF17618A, 0xFF64CBF5, 12));
            LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(-1, dp(46));
            copyLp.topMargin = dp(12);
            root.addView(copy, copyLp);
            copy.setOnClickListener(v -> {
                try {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Ice Client startup error", report));
                        Toast.makeText(this, "Error details copied. Paste them into ChatGPT.", Toast.LENGTH_LONG).show();
                    }
                } catch (Throwable copyError) {
                    android.util.Log.e("IceClientStartup", "Could not copy startup details.", copyError);
                }
            });

            TextView reset = new TextView(this);
            reset.setText("RESET ICE SETTINGS");
            reset.setTextColor(0xFFB7C8DC);
            reset.setTextSize(11);
            reset.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(-1, dp(38));
            resetLp.topMargin = dp(5);
            root.addView(reset, resetLp);
            reset.setOnClickListener(v -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().clear().apply();
                recreate();
            });

            setContentView(root);
        } catch (Throwable displayError) {
            android.util.Log.e("IceClientStartup", "Could not show the startup diagnostic screen.", displayError);
            Toast.makeText(this, "Ice Client startup failed: " + error.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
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

        TextView version = label("v" + appVersionName() + "\nICE CLIENT", 8, theme.muted, true);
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
            case "LEVI_MC": return "◆";
            case "ACCOUNTS": return "♙";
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
            case "LEVI_MC": return "LeviMC";
            case "ACCOUNTS": return "Accounts";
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

        TextView signIn = label(MicrosoftAccountAuth.isConnected(this) ? "Account" : "Sign in", 9, theme.text, true);
        signIn.setGravity(Gravity.CENTER);
        signIn.setContentDescription("Sign in to Microsoft or manage accounts");
        signIn.setBackground(panel(theme.surface, theme.stroke, 12));
        LinearLayout.LayoutParams signInLp = new LinearLayout.LayoutParams(dp(64), dp(40));
        signInLp.leftMargin = dp(5);
        row.addView(signIn, signInLp);
        signIn.setOnClickListener(v -> changePage("ACCOUNTS"));

        TextView pro = label("♛  Pro", 11, 0xFFC58BFF, true);
        pro.setGravity(Gravity.CENTER);
        pro.setPadding(dp(13), dp(8), dp(13), dp(8));
        pro.setBackground(panel(0xAA211B43, 0x995E53AE, 17));
        addHeaderButton(row, pro, dp(5));
        pro.setOnClickListener(v -> showIceInfoDialog("VIP · NOT ACTIVE YET", "Ice Pro is a preview", "This VIP panel is a design preview, not a live membership store. Ice Pro does not have an active checkout, subscription or paid benefits in this alpha. Cosmetic themes, profile badges and extra visual customisation are planned for later. We are building and testing the free launcher and Bedrock runtime first; core gameplay features are intended to remain free. Nothing is being charged when you open this panel.", "UNDERSTOOD"));

        ImageView notifications = headerImageIcon(R.drawable.ic_bell);
        addHeaderButton(row, notifications, dp(6));
        notifications.setOnClickListener(v -> showIceInfoDialog("ICE UPDATES", "You're all caught up", "There are no new notices right now. Important Ice Client updates and release notes will appear here when available.", "NICE"));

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

        private void cancelPendingModuleSearch() {
        if (moduleSearchHost != null && pendingModuleSearch != null) {
            moduleSearchHost.removeCallbacks(pendingModuleSearch);
        }
        pendingModuleSearch = null;
        moduleSearchHost = null;
    }

    private void renderPage() {
        if (content == null) return;
        cancelPendingModuleSearch();
        content.removeAllViews();
        switch (page) {
            case "MODULES": renderModules(); break;
            case "LEVI_MC": renderLeviMc(); break;
            case "THEMES": renderThemes(); break;
            case "FILES": renderFiles(); break;
            case "ACCOUNTS": renderAccounts(); break;
            case "SETTINGS": renderSettings(); break;
            case "ABOUT": renderAbout(); break;
            default: renderHome(); break;
        }
    }

    private void showIceInfoDialog(String eyebrow, String title, String message, String actionLabel) {
        // Android's native dialog widgets avoid the cyan-only custom window that
        // appeared on some Android 16 devices.
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(eyebrow + "\n\n" + message)
                .setPositiveButton(actionLabel, (window, which) -> window.dismiss())
                .create();
        dialog.setOnShowListener(window -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setDimAmount(0.68f);
                int width = Math.min(getResources().getDisplayMetrics().widthPixels - dp(40), dp(520));
                dialog.getWindow().setLayout(width, -2);
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(theme.accent);
        });
        dialog.show();
    }

    private void showLauncherModeDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Minecraft is not installed")
                .setMessage("Ice is ready to use. You can browse LeviMC, configure modules, sign in, and manage imported files. To play, install the official Minecraft Bedrock or Preview app with an account that owns the game.")
                .setPositiveButton("OPEN LEVIMC", (dialog, which) -> changePage("LEVI_MC"))
                .setNeutralButton("VIEW MODULES", (dialog, which) -> changePage("MODULES"))
                .setNegativeButton("CLOSE", null)
                .show();
    }

    private void launchMinecraft() {
        List<MinecraftAppLauncher.Installation> installed = MinecraftAppLauncher.findInstalled(this);
        if (installed.isEmpty()) {
            showLauncherModeDialog();
            return;
        }
        if (installed.size() == 1) {
            openMinecraftInstallation(installed.get(0));
            return;
        }
        String[] choices = new String[installed.size()];
        for (int i = 0; i < installed.size(); i++) {
            MinecraftAppLauncher.Installation item = installed.get(i);
            choices[i] = item.label + "  ·  " + item.versionName;
        }
        new AlertDialog.Builder(this)
                .setTitle("Choose Minecraft")
                .setItems(choices, (dialog, which) -> openMinecraftInstallation(installed.get(which)))
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void openMinecraftInstallation(MinecraftAppLauncher.Installation installation) {
        try {
            IceMinecraftRuntime.launch(this, installation);
        } catch (RuntimeException error) {
            showIceInfoDialog("ICE GAME HOST", "Could not start Minecraft inside Ice",
                    error.getMessage() == null
                            ? "Ice could not prepare the in-client Minecraft runtime for this installation."
                            : error.getMessage(),
                    "OK");
        }
    }

    private void renderLeviMc() {
        pageTitle("LeviMC", "Browse the live LeviMC catalogue without leaving Ice.");

        LinearLayout summary = card();
        rowTitle(summary, "LEVI MC RESOURCE CATALOGUE", "LIVE INDEX");
        addTo(summary, label("Search projects, compare Android ARM64 compatibility, and inspect package metadata in Ice. The catalogue is read directly from LeviMC's public API.", 8, theme.muted, false), 0, dp(6), 0, dp(5));
        LinearLayout statusLine = new LinearLayout(this);
        statusLine.setOrientation(LinearLayout.HORIZONTAL);
        leviMcStatus = label(leviMcLoading ? "CONNECTING TO LEVIMC…" : (leviMcLoaded ? "CATALOGUE READY" : "CATALOGUE NOT LOADED"), 7, theme.accent, true);
        leviMcStatus.setGravity(Gravity.CENTER_VERTICAL);
        statusLine.addView(leviMcStatus, new LinearLayout.LayoutParams(0, dp(34), 1f));
        leviMcRefreshButton = smallAction(leviMcLoading ? "REFRESHING…" : "↻ REFRESH", !leviMcLoading);
        leviMcRefreshButton.setMinWidth(dp(96));
        statusLine.addView(leviMcRefreshButton, new LinearLayout.LayoutParams(-2, dp(34)));
        leviMcRefreshButton.setOnClickListener(v -> loadLeviMcCatalog());
        addTo(summary, statusLine, 0, dp(3), 0, dp(2));
        add(summary, 0, 0, 0, dp(8));

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(10);
        search.setTextColor(theme.text);
        search.setHintTextColor(theme.muted);
        search.setHint("Search LeviMC mods, authors and tags…");
        search.setPadding(dp(11), 0, dp(11), 0);
        search.setBackground(panel(theme.surface, theme.stroke, 12));
        search.setText(leviMcQuery);
        add(search, 0, 0, 0, dp(7));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                leviMcQuery = s == null ? "" : s.toString();
                leviMcVisibleLimit = 30;
                renderLeviMcResults();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        TextView androidOnly = smallAction(leviMcAndroidOnly ? "✓  ANDROID ARM64" : "ANDROID ARM64", true);
        TextView allPlatforms = smallAction(!leviMcAndroidOnly ? "✓  ALL PLATFORMS" : "ALL PLATFORMS", true);
        filters.addView(androidOnly, new LinearLayout.LayoutParams(0, dp(34), 1f));
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        allLp.leftMargin = dp(6);
        filters.addView(allPlatforms, allLp);
        androidOnly.setOnClickListener(v -> {
            leviMcAndroidOnly = true;
            leviMcVisibleLimit = 30;
            renderPage();
        });
        allPlatforms.setOnClickListener(v -> {
            leviMcAndroidOnly = false;
            leviMcVisibleLimit = 30;
            renderPage();
        });
        add(filters, 0, 0, 0, dp(6));

        LinearLayout sorts = new LinearLayout(this);
        sorts.setOrientation(LinearLayout.HORIZONTAL);
        TextView popular = smallAction(leviMcPopularSort ? "✓  POPULAR" : "POPULAR", true);
        TextView recent = smallAction(!leviMcPopularSort ? "✓  RECENTLY UPDATED" : "RECENTLY UPDATED", true);
        sorts.addView(popular, new LinearLayout.LayoutParams(0, dp(32), 1f));
        LinearLayout.LayoutParams recentLp = new LinearLayout.LayoutParams(0, dp(32), 1f);
        recentLp.leftMargin = dp(6);
        sorts.addView(recent, recentLp);
        popular.setOnClickListener(v -> {
            leviMcPopularSort = true;
            renderLeviMcResults();
            popular.setText("✓  POPULAR");
            recent.setText("RECENTLY UPDATED");
        });
        recent.setOnClickListener(v -> {
            leviMcPopularSort = false;
            renderLeviMcResults();
            popular.setText("POPULAR");
            recent.setText("✓  RECENTLY UPDATED");
        });
        add(sorts, 0, 0, 0, dp(7));

        leviMcCount = label("Loading catalogue…", 8, theme.muted, true);
        add(leviMcCount, 0, 0, 0, dp(6));
        leviMcResults = new LinearLayout(this);
        leviMcResults.setOrientation(LinearLayout.VERTICAL);
        add(leviMcResults, 0, 0, 0, dp(8));
        if (!leviMcLoading && !leviMcLoaded) loadLeviMcCatalog();
        renderLeviMcResults();
    }

    private void loadLeviMcCatalog() {
        if (leviMcLoading) return;
        leviMcLoading = true;
        leviMcError = "";
        if (leviMcStatus != null) leviMcStatus.setText("CONNECTING TO LEVIMC…");
        if (leviMcRefreshButton != null) {
            leviMcRefreshButton.setText("REFRESHING…");
            leviMcRefreshButton.setEnabled(false);
            leviMcRefreshButton.setAlpha(0.62f);
        }
        renderLeviMcResults();
        new Thread(() -> {
            LeviMcCatalog.LoadResult result = null;
            String failure = "";
            try {
                result = LeviMcCatalog.load(getFilesDir());
            } catch (IOException error) {
                failure = error.getMessage() == null ? "Could not load LeviMC catalogue." : error.getMessage();
            }
            LeviMcCatalog.LoadResult loaded = result;
            String errorText = failure;
            runOnUiThread(() -> {
                leviMcLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (loaded != null) {
                    leviMcEntries.clear();
                    leviMcEntries.addAll(loaded.entries);
                    leviMcLoaded = true;
                    leviMcStale = loaded.fromCache;
                    leviMcError = loaded.notice;
                    if (leviMcStatus != null) {
                        leviMcStatus.setText(loaded.fromCache
                                ? "OFFLINE COPY · " + loaded.entries.size() + " PROJECTS"
                                : "LIVE · " + loaded.entries.size() + " PROJECTS");
                    }
                } else {
                    leviMcError = errorText;
                    if (leviMcStatus != null) {
                        leviMcStatus.setText(leviMcLoaded
                                ? "REFRESH FAILED · CURRENT LIST KEPT"
                                : "CATALOGUE UNAVAILABLE");
                    }
                }
                if (leviMcRefreshButton != null) {
                    leviMcRefreshButton.setText("↻ REFRESH");
                    leviMcRefreshButton.setEnabled(true);
                    leviMcRefreshButton.setAlpha(1f);
                }
                renderLeviMcResults();
            });
        }, "ice-levimc-catalog").start();
    }

    private void renderLeviMcResults() {
        if (leviMcResults == null || leviMcCount == null) return;
        leviMcResults.removeAllViews();
        if (leviMcLoading && !leviMcLoaded) {
            leviMcCount.setText("Loading LeviMC projects…");
            LinearLayout loading = card();
            addTo(loading, label("Fetching the current LeviMC index…", 9, theme.text, true), 0, 0, 0, dp(4));
            addTo(loading, label("The app stays on this screen. A cached catalogue is used when the network is unavailable.", 8, theme.muted, false), 0, 0, 0, 0);
            add(loading, 0, 0, 0, dp(6));
            return;
        }
        if (!leviMcLoaded) {
            leviMcCount.setText("LeviMC catalogue unavailable");
            LinearLayout error = card();
            addTo(error, label("COULD NOT LOAD THE CATALOGUE", 9, theme.text, true), 0, 0, 0, dp(5));
            addTo(error, label(leviMcError.isEmpty() ? "Check your internet connection and try again." : leviMcError, 8, theme.muted, false), 0, 0, 0, dp(7));
            TextView retry = smallAction("RETRY", true);
            error.addView(retry, new LinearLayout.LayoutParams(-1, dp(36)));
            retry.setOnClickListener(v -> loadLeviMcCatalog());
            add(error, 0, 0, 0, dp(6));
            return;
        }

        if (leviMcLoading) {
            LinearLayout refreshing = card();
            addTo(refreshing, label("REFRESHING THE LIVE LEVIMC INDEX", 8, theme.accent, true), 0, 0, 0, dp(4));
            addTo(refreshing, label("Your current catalogue stays usable while Ice fetches the newest project list.", 8, theme.muted, false), 0, 0, 0, 0);
            add(refreshing, 0, 0, 0, dp(6));
        } else if (!leviMcError.isEmpty()) {
            LinearLayout notice = card();
            addTo(notice, label(leviMcStale ? "OFFLINE COPY · REFRESH NOTICE" : "REFRESH NOTICE", 8, theme.accent, true), 0, 0, 0, dp(4));
            addTo(notice, label(leviMcError, 8, theme.muted, false), 0, 0, 0, 0);
            add(notice, 0, 0, 0, dp(6));
        }

        List<LeviMcCatalog.Entry> filtered = new ArrayList<>();
        for (LeviMcCatalog.Entry entry : leviMcEntries) {
            if (LeviMcCatalog.matches(entry, leviMcQuery, leviMcAndroidOnly)) filtered.add(entry);
        }
        LeviMcCatalog.sort(filtered, leviMcPopularSort);
        leviMcCount.setText(filtered.size() + " PROJECTS"
                + (leviMcAndroidOnly ? " · ANDROID ARM64 CLIENT" : " · ALL PLATFORMS")
                + (leviMcStale ? " · CACHED" : ""));
        if (filtered.isEmpty()) {
            LinearLayout empty = card();
            addTo(empty, label("NO MATCHING PROJECTS", 9, theme.text, true), 0, 0, 0, dp(4));
            addTo(empty, label("Try another search or switch to All Platforms.", 8, theme.muted, false), 0, 0, 0, 0);
            add(empty, 0, 0, 0, dp(6));
            return;
        }
        int end = Math.min(filtered.size(), leviMcVisibleLimit);
        for (int i = 0; i < end; i++) {
            LeviMcCatalog.Entry entry = filtered.get(i);
            LinearLayout item = card();
            rowTitle(item, entry.name, entry.androidArm64() ? "ANDROID ARM64" : entry.platformLabel());
            addTo(item, label("BY " + entry.owner, 7, theme.accent, true), 0, dp(3), 0, dp(3));
            TextView description = label(entry.description, 8, theme.muted, false);
            description.setMaxLines(3);
            description.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addTo(item, description, 0, 0, 0, dp(6));
            addTo(item, label(entry.downloads + " downloads   ·   ★ " + entry.stars
                    + (entry.gameVersions.isEmpty() ? "" : "   ·   " + entry.gameVersions.get(0)),
                    7, theme.muted, true), 0, 0, 0, dp(6));
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            TextView details = smallAction("VIEW DETAILS", true);
            TextView download = smallAction(
                    entry.androidArm64() && entry.clientSide() ? "DOWNLOAD" : "NO ANDROID BUILD",
                    entry.androidArm64() && entry.clientSide());
            actions.addView(details, new LinearLayout.LayoutParams(0, dp(36), 1f));
            LinearLayout.LayoutParams downloadLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            downloadLp.leftMargin = dp(6);
            actions.addView(download, downloadLp);
            details.setOnClickListener(v -> showLeviMcDetails(entry));
            if (entry.androidArm64() && entry.clientSide()) {
                download.setOnClickListener(v -> downloadLeviMcMod(entry));
            }
            addTo(item, actions, 0, 0, 0, 0);
            add(item, 0, 0, 0, dp(7));
        }
        if (end < filtered.size()) {
            TextView more = smallAction("SHOW MORE  (" + (filtered.size() - end) + " LEFT)", true);
            leviMcResults.addView(more, new LinearLayout.LayoutParams(-1, dp(38)));
            more.setOnClickListener(v -> {
                leviMcVisibleLimit += 30;
                renderLeviMcResults();
            });
        }
    }

    private void showLeviMcDetails(LeviMcCatalog.Entry entry) {
        StringBuilder details = new StringBuilder();
        details.append("BY ").append(entry.owner)
                .append("\n\n").append(entry.description)
                .append("\n\nPlatforms: ").append(entry.platformLabel())
                .append("\nSide: ").append(entry.sideLabel())
                .append("\nGame versions: ").append(entry.gameVersions.isEmpty() ? "Not declared" : String.join(", ", entry.gameVersions))
                .append("\nStars: ").append(entry.stars)
                .append("\nDownloads: ").append(entry.downloads)
                .append("\nLicense: ").append(entry.license.isEmpty() ? "Not listed" : entry.license)
                .append("\nUpdated: ").append(entry.updated.isEmpty() ? "Unknown" : entry.updated);
        if (!entry.dependencies.isEmpty()) {
            details.append("\n\nDependencies:");
            for (String dep : entry.dependencies) details.append("\n• ").append(dep);
        }
        details.append("\n\nIce status: Download saves the selected Android release package to Downloads/IceClient. It does not install or activate the mod yet; Bedrock Preloader integration is still being developed.");
        new AlertDialog.Builder(this).setTitle(entry.name).setMessage(details.toString())
                .setPositiveButton("DOWNLOAD ANDROID BUILD", (dialog, which) -> downloadLeviMcMod(entry))
                .setNeutralButton("COPY PACKAGE ID", (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("LeviMC package ID", entry.id));
                        Toast.makeText(this, "Package ID copied.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("CLOSE", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void downloadLeviMcMod(LeviMcCatalog.Entry entry) {
        if (!entry.androidArm64() || !entry.clientSide()) {
            showIceInfoDialog("LEVI MC DOWNLOAD", "No Android build available",
                    "This project does not declare an Android ARM64 client build in the LeviMC catalogue.",
                    "OK");
            return;
        }

        AlertDialog loading = new AlertDialog.Builder(this)
                .setTitle("Preparing " + entry.name)
                .setMessage("Finding the newest Android ARM64 client package…")
                .setNegativeButton("CANCEL", null)
                .create();
        loading.show();
        new Thread(() -> {
            List<LeviMcCatalog.ReleaseAsset> assets = null;
            String failure = "";
            try {
                assets = LeviMcCatalog.loadLatestAndroidClientAssets(entry);
            } catch (IOException error) {
                failure = error.getMessage() == null ? "Could not find a downloadable release." : error.getMessage();
            }
            List<LeviMcCatalog.ReleaseAsset> foundAssets = assets;
            String errorText = failure;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                try { loading.dismiss(); } catch (RuntimeException ignored) {}
                if (foundAssets == null || foundAssets.isEmpty()) {
                    showIceInfoDialog("LEVI MC DOWNLOAD", "Download unavailable",
                            errorText + "\n\nYou can still open the project page from its LeviMC details.",
                            "OK");
                    return;
                }
                showLeviMcReleaseAssets(entry, foundAssets);
            });
        }, "ice-levimc-release").start();
    }

    private void showLeviMcReleaseAssets(LeviMcCatalog.Entry entry,
                                         List<LeviMcCatalog.ReleaseAsset> assets) {
        if (assets.size() == 1) {
            LeviMcCatalog.ReleaseAsset asset = assets.get(0);
            new AlertDialog.Builder(this)
                    .setTitle(entry.name + " · " + asset.version)
                    .setMessage(asset.name + "\n" + asset.sizeLabel()
                            + "\n\nThe file will be saved to Downloads/IceClient. Downloading does not install or activate it.")
                    .setPositiveButton("DOWNLOAD", (dialog, which) -> enqueueLeviMcDownload(entry, asset))
                    .setNegativeButton("CANCEL", null)
                    .show();
            return;
        }

        String[] choices = new String[assets.size()];
        for (int i = 0; i < assets.size(); i++) {
            LeviMcCatalog.ReleaseAsset asset = assets.get(i);
            choices[i] = asset.name + "  ·  " + asset.sizeLabel();
        }
        new AlertDialog.Builder(this)
                .setTitle(entry.name + " · " + assets.get(0).version)
                .setItems(choices, (dialog, which) -> enqueueLeviMcDownload(entry, assets.get(which)))
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void enqueueLeviMcDownload(LeviMcCatalog.Entry entry,
                                       LeviMcCatalog.ReleaseAsset asset) {
        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Android's download service is unavailable.");

            String projectName = entry.name.replaceAll("[^A-Za-z0-9._-]", "_");
            String fileName = asset.name.replaceAll("[^A-Za-z0-9._-]", "_");
            if (fileName.isEmpty()) fileName = "levimc-package.mcmod";
            String destination = "IceClient/" + projectName + "-" + asset.version + "-" + fileName;

            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(asset.downloadUrl));
            request.setTitle("Ice Client · " + entry.name);
            request.setDescription("LeviMC Android package · " + asset.sizeLabel());
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(false);
            request.setMimeType("application/octet-stream");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, destination);
            } else {
                request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, destination);
            }
            long downloadId = manager.enqueue(request);
            Toast.makeText(this, "Download queued. Check Downloads/IceClient.", Toast.LENGTH_LONG).show();
            android.util.Log.i("IceLeviMc", "Queued package download id=" + downloadId + " url=" + asset.downloadUrl);
        } catch (Exception error) {
            showIceInfoDialog("LEVI MC DOWNLOAD", "Could not start download",
                    error.getMessage() == null ? "Android could not queue this file." : error.getMessage(),
                    "OK");
        }
    }

    private void showComingSoon(String feature) {
        showIceInfoDialog("COMING TO ICE", feature,
                feature + " is on the Ice roadmap, but its integration is not connected in this alpha yet. This screen will become functional when that feature is implemented and tested.",
                "GOT IT");
    }

    private String minecraftInstallDescription() {
        List<MinecraftAppLauncher.Installation> installed = MinecraftAppLauncher.findInstalled(this);
        if (installed.isEmpty()) return "Minecraft Bedrock not detected";
        MinecraftAppLauncher.Installation game = installed.get(0);
        return game.label + " · " + game.versionName + " (" + game.versionCode + ")";
    }

    private String appVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName == null ? "unknown" : info.versionName;
        } catch (PackageManager.NameNotFoundException | RuntimeException error) {
            return "unknown";
        }
    }

    /** A controller or physical keyboard takes precedence over the touch UI. */
    private String currentInputMode() {
        boolean keyboard = false;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device == null || device.isVirtual()) continue;
            int sources = device.getSources();
            if ((sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
                return "Controller detected";
            }
            if ((sources & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) {
                keyboard = true;
            }
        }
        return keyboard ? "Physical keyboard detected" : "Touch controls detected";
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
        addTo(heroContent, label("Your Minecraft Bedrock launcher.", 10, theme.text, false), 0, 0, 0, dp(2));
        addTo(heroContent, label("Fast. Powerful. Customizable.", 10, theme.muted, false), 0, 0, 0, 0);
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
        try {
            block.setImageDrawable(getPackageManager().getApplicationIcon(MinecraftAppLauncher.findInstalled(this).get(0).packageName));
        } catch (Exception notInstalled) {
            block.setImageResource(R.drawable.ic_launcher_foreground);
        }
        block.setContentDescription("Installed Minecraft Bedrock app icon");
        block.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams blockLp = new LinearLayout.LayoutParams(dp(82), dp(82));
        blockLp.rightMargin = dp(10);
        installDetails.addView(block, blockLp);

        LinearLayout gameInfo = new LinearLayout(this);
        gameInfo.setOrientation(LinearLayout.VERTICAL);
        gameInfo.setGravity(Gravity.CENTER_VERTICAL);
        addTo(gameInfo, label("Minecraft Bedrock", 14, theme.text, true), 0, 0, 0, dp(3));
        addTo(gameInfo, label(minecraftInstallDescription(), 8, theme.muted, false), 0, 0, 0, dp(5));
        boolean minecraftAvailable = !MinecraftAppLauncher.findInstalled(this).isEmpty();
        boolean minecraftReady = minecraftAvailable;
        String installState = minecraftReady
                ? "●  Installed · ready to open"
                : "●  Minecraft not detected · launcher mode";
        gameInfo.addView(label(installState, 8, 0xFFFFC27A, true));
        installDetails.addView(gameInfo, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView launch = primaryAction(minecraftReady ? "PLAY   ▶" : (minecraftAvailable ? "CHECK" : "EXPLORE"));
        LinearLayout.LayoutParams launchLp = new LinearLayout.LayoutParams(dp(112), dp(54));
        launchLp.leftMargin = dp(7);
        installDetails.addView(launch, launchLp);
        launch.setOnClickListener(v -> launchMinecraft());
        installation.addView(installDetails);

        dashboard.addView(installation, new LinearLayout.LayoutParams(-1, dp(128)));
        LinearLayout.LayoutParams dashLp = new LinearLayout.LayoutParams(-1, -2);
        dashLp.bottomMargin = dp(12);
        content.addView(dashboard, dashLp);

        if (!minecraftAvailable) {
            LinearLayout launcherMode = card();
            rowTitle(launcherMode, "ICE LAUNCHER MODE", "READY");
            addTo(launcherMode, label(
                    "Ice remains usable before Minecraft is installed. Browse and refresh LeviMC, explore module settings, sign in, and manage imported worlds and packs. Game launch becomes available after a supported Minecraft installation is present.",
                    8, theme.muted, false), 0, dp(6), 0, dp(9));
            LinearLayout modeActions = new LinearLayout(this);
            modeActions.setOrientation(LinearLayout.HORIZONTAL);
            TextView browseLeviMc = smallAction("OPEN LEVIMC", true);
            TextView browseModules = smallAction("VIEW MODULES", true);
            modeActions.addView(browseLeviMc, new LinearLayout.LayoutParams(0, dp(36), 1f));
            LinearLayout.LayoutParams modulesLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            modulesLp.leftMargin = dp(7);
            modeActions.addView(browseModules, modulesLp);
            browseLeviMc.setOnClickListener(v -> changePage("LEVI_MC"));
            browseModules.setOnClickListener(v -> changePage("MODULES"));
            addTo(launcherMode, modeActions, 0, dp(2), 0, 0);
            add(launcherMode, 0, 0, 0, dp(8));
        }

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(11), dp(8), dp(11), dp(8));
        footer.setBackground(panel(theme.surface, theme.stroke, 12));
        TextView ready = label("●  Ice launcher ready", 8, 0xFF4BE08B, true);
        footer.addView(ready, new LinearLayout.LayoutParams(0, -2, 1f));
        footer.addView(label("ANDROID " + Build.VERSION.RELEASE + "  •  "
                + (Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0].toUpperCase(Locale.ROOT) : "DEVICE")
                + (minecraftReady ? "   •   BEDROCK READY" : "   •   LAUNCHER MODE"), 7, theme.muted, true));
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
                TextView delete = smallAction("DELETE", true);
                delete.setTextColor(0xFFFF91A5);
                delete.setBackground(panel(0x33351A27, 0x995B2A40, 9));
                delete.setContentDescription("Delete " + file.getName() + " from Ice library");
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

    private void showSignOutConfirmation() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(10), dp(20), dp(8));
        body.setBackground(panel(theme.surface, theme.stroke, 18));
        addTo(body, label("Sign out of Ice Client?", 17, theme.text, true), 0, 0, 0, dp(7));
        TextView message = label("This removes the saved Microsoft, Xbox and Minecraft Bedrock session from this device. You can sign in again at any time.", 10, theme.muted, false);
        message.setLineSpacing(dp(2), 1f);
        addTo(body, message, 0, 0, 0, dp(15));
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = label("KEEP ACCOUNT", 9, theme.text, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(panel(theme.raisedSurface, theme.stroke, 10));
        actions.addView(cancel, new LinearLayout.LayoutParams(0, dp(42), 1f));
        TextView confirm = label("SIGN OUT", 10, Color.WHITE, true);
        confirm.setGravity(Gravity.CENTER);
        confirm.setBackground(panel(0xFF8D4055, 0xFFB65B72, 10));
        LinearLayout.LayoutParams confirmLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        confirmLp.leftMargin = dp(8);
        actions.addView(confirm, confirmLp);
        addTo(body, actions, 0, 0, 0, 0);
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        cancel.setOnClickListener(v -> dialog.dismiss());
        confirm.setOnClickListener(v -> {
            confirm.setEnabled(false);
            cancelMicrosoftSignIn();
            boolean cleared = MicrosoftAccountAuth.clearSession(this);
            dialog.dismiss();
            if (cleared) {
                page = "ACCOUNTS";
                prefs.edit().putString(KEY_PAGE, page).apply();
                render();
                Toast.makeText(this, "Signed out. You can connect another account.", Toast.LENGTH_SHORT).show();
            } else {
                renderPage();
                new AlertDialog.Builder(this).setTitle("Could not fully sign out")
                        .setMessage("Ice could not clear its encrypted account data. Please try again.")
                        .setPositiveButton("OK", (d, w) -> d.dismiss()).show();
            }
        });
        dialog.setView(body);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(36), dp(440)), -2);
        }
    }

    private void renderAccounts() {
        pageTitle("Accounts", "Connect your Microsoft account and complete Xbox + Minecraft Bedrock authentication.");
        LinearLayout microsoft = card();
        boolean connected = MicrosoftAccountAuth.isConnected(this);
        rowTitle(microsoft, "MICROSOFT / XBOX / MINECRAFT", connected ? "CONNECTED" : "NOT CONNECTED");

        if (connected) {
            String minecraftName = MicrosoftAccountAuth.getMinecraftName(this);
            String gamertag = MicrosoftAccountAuth.getGamertag(this);
            addTo(microsoft, label("Minecraft profile: " + safeAccountLabel(minecraftName), 11, theme.text, true),
                    0, dp(8), 0, dp(4));
            addTo(microsoft, label("Xbox gamertag: " + safeAccountLabel(gamertag), 9, theme.muted, false),
                    0, 0, 0, dp(7));
            addTo(microsoft, label("Microsoft authorization, Xbox profile and Minecraft Bedrock certificate are saved securely on this device.", 9, theme.muted, false),
                    0, 0, 0, dp(9));
            TextView disconnect = label("SIGN OUT  ↗", 10, 0xFFFFB4B4, true);
            disconnect.setGravity(Gravity.CENTER);
            disconnect.setPadding(dp(16), dp(11), dp(16), dp(11));
            disconnect.setBackground(panel(0xFF351D2A, 0xFF8D4055, 11));
            disconnect.setClickable(true);
            disconnect.setFocusable(true);
            addTo(microsoft, disconnect, 0, dp(3), 0, 0);
            disconnect.setOnClickListener(v -> showSignOutConfirmation());
        } else {
            addTo(microsoft, label("Sign in using a one-time Microsoft code. Ice shows the code on its own screen, opens Microsoft's sign-in page, and waits for approval. After approval, Ice completes the Xbox and Minecraft Bedrock authentication automatically. Your Microsoft password is never entered into Ice.", 9, theme.muted, false),
                    0, dp(8), 0, dp(10));

            TextView connect = primaryAction("SIGN IN WITH MICROSOFT   ↗");
            connect.setTextSize(11);
            addTo(microsoft, connect, 0, 0, 0, dp(5));
            connect.setOnClickListener(v -> startMicrosoftSignIn());

            addTo(microsoft, label("No app registration, client ID or password setup is required.", 8, theme.accent, false),
                    0, dp(4), 0, 0);
        }
        add(microsoft, 0, 0, 0, dp(7));

        LinearLayout local = card();
        Set<String> accounts = new HashSet<>(prefs.getStringSet(KEY_LOCAL_ACCOUNTS, new HashSet<>()));
        String active = prefs.getString(KEY_ACTIVE_ACCOUNT, "");
        rowTitle(local, "LOCAL PROFILES", accounts.size() + " SAVED");
        addTo(local, label("Local profiles are interface presets only. The Microsoft account above is the real Xbox and Minecraft sign-in.", 9, theme.muted, false),
                0, dp(6), 0, dp(8));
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

    private String safeAccountLabel(String value) {
        return value == null || value.trim().isEmpty() ? "Not available" : value.trim();
    }

    private void startMicrosoftSignIn() {
        cancelMicrosoftSignIn();
        cancelMicrosoftAuth = false;
        AlertDialog loading = new AlertDialog.Builder(this)
                .setTitle("Microsoft sign-in")
                .setMessage("Connecting to Microsoft's secure device-code sign-in…")
                .setNegativeButton("CANCEL", (dialog, which) -> cancelMicrosoftSignIn())
                .create();
        loading.show();

        microsoftAuthThread = new Thread(() -> {
            try {
                MicrosoftAccountAuth.loginWithDeviceCode(
                        getApplicationContext(),
                        deviceCode -> runOnUiThread(() -> {
                            if (loading.isShowing()) loading.dismiss();
                            if (!cancelMicrosoftAuth && !isFinishing()) {
                                showMicrosoftDeviceCode(
                                        deviceCode.getVerificationUri(),
                                        deviceCode.getDirectVerificationUri(),
                                        deviceCode.getUserCode()
                                );
                            }
                        }),
                        status -> runOnUiThread(() -> {
                            if (microsoftDeviceCodeStatus != null
                                    && microsoftDeviceCodeDialog != null
                                    && microsoftDeviceCodeDialog.isShowing()) {
                                microsoftDeviceCodeStatus.setText(status);
                            } else if (loading.isShowing()) {
                                loading.setMessage(status);
                            }
                        }),
                        () -> cancelMicrosoftAuth || Thread.currentThread().isInterrupted()
                );

                runOnUiThread(() -> {
                    if (loading.isShowing()) loading.dismiss();
                    if (microsoftDeviceCodeDialog != null && microsoftDeviceCodeDialog.isShowing()) {
                        microsoftDeviceCodeDialog.dismiss();
                    }
                    microsoftDeviceCodeStatus = null;
                    if (!isFinishing() && !cancelMicrosoftAuth) {
                        Toast.makeText(this, "Microsoft, Xbox and Minecraft Bedrock connected.", Toast.LENGTH_LONG).show();
                        render();
                    }
                });
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (Exception error) {
                String message = MicrosoftAccountAuth.describeError(error);
                runOnUiThread(() -> {
                    if (loading.isShowing()) loading.dismiss();
                    if (microsoftDeviceCodeDialog != null && microsoftDeviceCodeDialog.isShowing()) {
                        microsoftDeviceCodeDialog.dismiss();
                    }
                    microsoftDeviceCodeStatus = null;
                    if (!cancelMicrosoftAuth && !isFinishing()) {
                        new AlertDialog.Builder(this)
                                .setTitle("Microsoft sign-in failed")
                                .setMessage(message)
                                .setPositiveButton("OK", (dialog, which) -> dialog.dismiss()).show();
                    }
                });
            }
        }, "ice-minecraft-bedrock-auth");
        microsoftAuthThread.start();
    }

    private void showMicrosoftDeviceCode(String verificationUri, String directVerificationUri, String userCode) {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setPadding(dp(22), dp(18), dp(22), dp(18));
        screen.setBackground(panel(theme.backgroundBottom, theme.stroke, 22));
        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView snowflake = label("❄", 28, theme.accent, true);
        snowflake.setGravity(Gravity.CENTER);
        snowflake.setBackground(panel(theme.surface, theme.stroke, 13));
        brandRow.addView(snowflake, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout brandText = new LinearLayout(this);
        brandText.setOrientation(LinearLayout.VERTICAL);
        addTo(brandText, label("ICE CLIENT", 10, theme.accent, true), 0, 0, 0, dp(3));
        addTo(brandText, label("MICROSOFT ACCOUNT LINK", 8, theme.muted, true), 0, 0, 0, 0);
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(0, -2, 1f);
        brandLp.leftMargin = dp(11);
        brandRow.addView(brandText, brandLp);
        addTo(screen, brandRow, 0, 0, 0, dp(20));
        addTo(screen, label("SECURE DEVICE SIGN-IN", 8, theme.accent, true), 0, 0, 0, dp(5));
        addTo(screen, label("Finish signing in", 21, theme.text, true), 0, 0, 0, dp(6));
        TextView explanation = label("Use Microsoft's official sign-in page to approve Ice Client. Keep this screen open while the connection is completed.", 10, theme.muted, false);
        explanation.setLineSpacing(dp(2), 1f);
        addTo(screen, explanation, 0, 0, 0, dp(17));
        LinearLayout codeCard = new LinearLayout(this);
        codeCard.setOrientation(LinearLayout.VERTICAL);
        codeCard.setGravity(Gravity.CENTER);
        codeCard.setPadding(dp(16), dp(17), dp(16), dp(16));
        codeCard.setBackground(panel(theme.surface, theme.accent, 16));
        addTo(codeCard, label("YOUR ONE-TIME CODE", 8, theme.muted, true), 0, 0, 0, dp(9));
        TextView code = label(userCode, 30, theme.text, true);
        code.setGravity(Gravity.CENTER);
        code.setLetterSpacing(0.12f);
        code.setSingleLine(true);
        code.setTextIsSelectable(true);
        addTo(codeCard, code, 0, 0, 0, dp(7));
        TextView copy = label("COPY CODE", 9, theme.accent, true);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(dp(12), dp(8), dp(12), dp(8));
        copy.setBackground(panel(theme.raisedSurface, theme.stroke, 9));
        copy.setClickable(true);
        addTo(codeCard, copy, dp(24), 0, dp(24), 0);
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Microsoft login code", userCode));
                Toast.makeText(this, "Login code copied.", Toast.LENGTH_SHORT).show();
            }
        });
        addTo(screen, codeCard, 0, 0, 0, dp(14));
        // Put the Microsoft website action near the top so it is visible even
        // on short landscape screens. Prefer Microsoft's direct URL, with the
        // standard verification URI as a safe fallback.
        TextView open = primaryAction("OPEN MICROSOFT WEBSITE  ↗");
        open.setTextSize(11);
        screen.addView(open, new LinearLayout.LayoutParams(-1, dp(50)));
        open.setOnClickListener(v -> {
            String target = directVerificationUri == null || directVerificationUri.trim().isEmpty()
                    ? verificationUri : directVerificationUri;
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(target));
                if (intent.resolveActivity(getPackageManager()) != null) {
                    startActivity(intent);
                } else {
                    Toast.makeText(this, "No browser is available to open Microsoft's sign-in page.", Toast.LENGTH_LONG).show();
                }
            } catch (RuntimeException error) {
                Toast.makeText(this, "Could not open Microsoft's sign-in page. Visit " + verificationUri, Toast.LENGTH_LONG).show();
            }
        });
        TextView website = label("Website: " + verificationUri, 9, theme.accent, true);
        website.setGravity(Gravity.CENTER);
        website.setTextIsSelectable(true);
        addTo(screen, website, 0, dp(8), 0, dp(4));
        LinearLayout status = new LinearLayout(this);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(9), dp(10), dp(9), dp(10));
        status.setBackground(panel(theme.surface, theme.stroke, 10));
        microsoftDeviceCodeStatus = label("●  Waiting for Microsoft approval…", 9, 0xFF63DDA0, true);
        status.addView(microsoftDeviceCodeStatus);
        addTo(screen, status, 0, dp(8), 0, dp(7));
        TextView safety = label("Your Microsoft password is entered only on Microsoft's website, never in Ice.", 8, theme.muted, false);
        safety.setGravity(Gravity.CENTER);
        addTo(screen, safety, 0, dp(3), 0, 0);
        // Scroll the entire device-code panel; otherwise the website button can
        // be clipped off-screen on smaller Android landscape displays.
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(screen, new ScrollView.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        dialog.setView(scroll);
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "CANCEL", (d, w) -> cancelMicrosoftSignIn());
        microsoftDeviceCodeDialog = dialog;
        dialog.setOnCancelListener(d -> cancelMicrosoftSignIn());
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(theme.muted);
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        int maxHeight = getResources().getDisplayMetrics().heightPixels - dp(72);
        dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(460)),
                Math.min(maxHeight, dp(560)));
    }

    private void cancelMicrosoftSignIn() {
        cancelMicrosoftAuth = true;
        if (microsoftAuthThread != null) microsoftAuthThread.interrupt();
        if (microsoftDeviceCodeDialog != null && microsoftDeviceCodeDialog.isShowing()) {
            microsoftDeviceCodeDialog.dismiss();
        }
        microsoftDeviceCodeStatus = null;
    }

    private void confirmDeleteImportedFile(File file, String category) {
        new AlertDialog.Builder(this)
                .setTitle("Delete imported file?")
                .setMessage("Delete " + file.getName() + " from Ice's " + category.replace('_', ' ') + " library? This cannot be undone. It removes only the copy stored in Ice.")
                .setNegativeButton("CANCEL", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("DELETE", (dialog, which) -> {
                    try {
                        ImportedFileOperations.delete(libraryFolder(category), file);
                        if ("levipacks".equals(category)) {
                            externalPackFingerprint = "";
                            externalPacks.clear();
                        }
                        Toast.makeText(this, "Deleted " + file.getName(), Toast.LENGTH_LONG).show();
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
        if ("levipacks".equals(category)) return name.endsWith(".levipack")
                || name.endsWith(".mcmod") || name.endsWith(".mcmodpack")
                || name.endsWith(".zip");
        return false;
    }

    private boolean isSafeZipArchive(File file) {
        if (NativeCore.isAvailable()
                && NativeCore.validateArchive(file, MAX_LIBRARY_FILE_BYTES, MAX_ZIP_ENTRIES)) {
            return true;
        }
        // Java remains the compatibility fallback for unsupported ZIP variants
        // and devices where the native library is unavailable.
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
                        if ("levipacks".equals(category)) {
                            externalPackFingerprint = "";
                            selectedCategory = "External";
                            page = "MODULES";
                            prefs.edit().putString(KEY_PAGE, page).commit();
                            Toast.makeText(this, "LeviPack imported. Checking Modules → External…", Toast.LENGTH_LONG).show();
                            render();
                        } else {
                            Toast.makeText(this, "Saved to Ice Library: " + imported.getName(), Toast.LENGTH_LONG).show();
                            renderPage();
                        }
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
        rowTitle(about, "KOTLIN + C++ FOUNDATION", NativeCore.isAvailable() ? "NATIVE CORE ACTIVE" : "JAVA FALLBACK");
        addTo(about, label("Ice now has a Kotlin launcher Activity and an Android NDK C++ library through JNI. The C++ core performs bounded ZIP-header and path inspection; the existing Ice screen layer is being migrated without changing its appearance.", 9, theme.muted, false), 0, dp(7), 0, dp(8));
        rowTitle(about, "IN-GAME NATIVE MODS", "NOT CONNECTED");
        addTo(about, label("The C++ library inside the launcher cannot hook a separate Minecraft app. Actual Android HUDs and game hooks need a compatible in-process Android Preloader host and version-matched native mod packages. Ice does not claim in-game hooks or FPS gains yet.", 9, theme.muted, false), 0, dp(7), 0, 0);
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
                if (!prefs.edit().putString(KEY_MODULE_LAYOUT, moduleLayout).commit()) {
                    Toast.makeText(this, "Could not save menu layout. Please try again.", Toast.LENGTH_SHORT).show();
                }
                selectedModuleId = "";
                moduleVisibleLimit = MODULES_PAGE_SIZE;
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

        TextView note = label("LAYOUT PRESETS CHANGE PRESENTATION ONLY. GAME MODULES NEED THE ICE BEDROCK ENGINE. IMPORTED LEVIPACK MODULES APPEAR UNDER EXTERNAL.", 7, theme.muted, true);
        note.setLineSpacing(dp(1), 1f);
        add(note, 0, 0, 0, dp(6));

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        add(grid, 0, 0, 0, 0);
        moduleSearchHost = grid;
        renderModuleGrid(grid);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                moduleQuery = s == null ? "" : s.toString();
                selectedModuleId = "";
                moduleVisibleLimit = MODULES_PAGE_SIZE;
                if (pendingModuleSearch != null) grid.removeCallbacks(pendingModuleSearch);
                pendingModuleSearch = () -> {
                    pendingModuleSearch = null;
                    if ("MODULES".equals(page) && grid.getParent() != null) {
                        renderModuleGrid(grid);
                    }
                };
                grid.postDelayed(pendingModuleSearch, 180L);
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
            if (!"All".equals(category)) addCategoryChip(categories, category);
        }
        addCategoryChip(categories, "External");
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
            moduleVisibleLimit = MODULES_PAGE_SIZE;
            renderPage();
        });
    }

    private void renderModulesKeepingSearch() {
        renderPage();
    }

    private void renderModuleGrid(LinearLayout grid) {
        grid.removeAllViews();
        if ("External".equals(selectedCategory)) {
            renderExternalPackModules(grid);
            return;
        }
        List<IceModule> filtered = IceModuleCatalog.filter(selectedCategory, moduleQuery);
        int visibleCount = Math.min(moduleVisibleLimit, filtered.size());
        moduleCountLabel.setText(visibleCount + " shown / " + filtered.size() + " found");

        if (!filtered.isEmpty()) {
            boolean selectedExists = false;
            for (IceModule module : filtered) {
                if (module.id.equals(selectedModuleId)) selectedExists = true;
            }
            if (!selectedExists) selectedModuleId = filtered.get(0).id;
        }

        List<IceModule> visible = new ArrayList<>(filtered.subList(0, visibleCount));
        switch (moduleLayout) {
            case "Atlas":
                renderAtlasLayout(grid, visible);
                break;
            case "LeviLauncher":
                renderLeviLayout(grid, visible);
                break;
            case "Flarial":
                renderFlarialLayout(grid, visible);
                break;
            case "Blueberry":
                renderBlueberryLayout(grid, visible);
                break;
            default:
                renderIceLayout(grid, visible);
                break;
        }

        if (filtered.isEmpty()) {
            LinearLayout empty = card();
            addTo(empty, label("NO MODULES FOUND", 11, theme.text, true), 0, 0, 0, dp(5));
            addTo(empty, label("Try another search or choose a different category.", 9, theme.muted, false), 0, 0, 0, 0);
            grid.addView(empty);
        } else if (visibleCount < filtered.size()) {
            TextView loadMore = smallAction(
                    "LOAD MORE  •  " + (filtered.size() - visibleCount) + " LEFT", true);
            LinearLayout.LayoutParams loadMoreLp = new LinearLayout.LayoutParams(-1, dp(36));
            loadMoreLp.topMargin = dp(3);
            loadMoreLp.bottomMargin = dp(8);
            grid.addView(loadMore, loadMoreLp);
            loadMore.setOnClickListener(v -> {
                haptic(v);
                moduleVisibleLimit = Math.min(filtered.size(), moduleVisibleLimit + MODULES_PAGE_SIZE);
                renderModuleGrid(grid);
            });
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
            if (!"All".equals(category)) addBlueberryCategoryItem(categoryPanel, category);
        }
        addBlueberryCategoryItem(categoryPanel, "External");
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

    private String modulePref(String moduleId, String field) {
        return "module." + moduleId + "." + field;
    }

    private boolean moduleHasHotkey(IceModule module) {
        String id = module.id;
        return !(id.equals("mod-menu") || id.equals("hud-editor") ||
                id.equals("config-profiles") || id.equals("layout-codes") ||
                id.equals("settings-backup") || id.equals("device-benchmark") ||
                id.equals("gallery") || id.equals("clip-trimmer") ||
                id.equals("vertical-export") || id.equals("stats-graphs") ||
                id.equals("crash-log-viewer") || id.equals("safe-mode") ||
                id.equals("compatibility-warnings") || id.equals("server-rule-presets"));
    }

    private String moduleGlyph(IceModule module) {
        String id = module.id;
        if (id.contains("zoom")) return "⌕";
        if (id.contains("sprint")) return "»";
        if (id.contains("sneak")) return "↓";
        if (id.contains("crosshair") || id.contains("aim")) return "⊕";
        if (id.contains("perspective") || id.contains("freelook")) return "◉";
        if (id.contains("waypoint") || id.contains("death")) return "⌖";
        if (id.contains("screenshot") || id.contains("clip")) return "▣";
        if (id.contains("chat") || id.contains("macro")) return "▤";
        return module.name.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private String hotkeyLabel(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN || keyCode == 0) return "NOT SET";
        return KeyEvent.keyCodeToString(keyCode).replace("KEYCODE_", "").replace('_', ' ');
    }

    private String[] moduleOptionNames(IceModule module) {
        switch (module.id) {
            case "zoom": return new String[]{"Zoom level", "Transition speed", "Button size"};
            case "fps-counter": return new String[]{"Text size", "Opacity", "Refresh interval"};
            case "ping-display": return new String[]{"Text size", "Opacity", "Refresh interval"};
            case "cps-counter": return new String[]{"Text size", "Opacity", "Sample window"};
            case "keystrokes": return new String[]{"HUD scale", "Opacity", "Show key labels"};
            case "coordinates": return new String[]{"Text size", "Opacity", "Decimal places"};
            case "toggle-sprint": return new String[]{"Activation delay", "Button size", "Hold-to-toggle window"};
            case "toggle-sneak": return new String[]{"Activation delay", "Button size", "Hold-to-toggle window"};
            case "custom-crosshair": return new String[]{"Crosshair size", "Line thickness", "Opacity"};
            case "touch-editor": return new String[]{"Button size", "Button opacity", "Button spacing"};
            case "sensitivity": return new String[]{"Touch sensitivity", "Gyro sensitivity", "Smoothing"};
            case "quick-perspective": return new String[]{"Switch cooldown", "Camera smoothing"};
            case "gyro-aim": return new String[]{"Gyro sensitivity", "Smoothing", "Dead zone"};
            case "joystick-settings": return new String[]{"Joystick size", "Dead zone", "Sensitivity"};
            case "freelook": return new String[]{"Look speed", "Smoothing", "Maximum angle"};
            case "low-fire": case "low-shield": case "no-hurt-camera":
            case "motion-blur": case "damage-tint": case "small-totem":
                return new String[]{"Effect intensity", "Opacity"};
            case "fullbright": return new String[]{"Brightness", "Colour strength"};
            case "block-outline": return new String[]{"Outline thickness", "Opacity"};
            case "fps-limiter": return new String[]{"FPS target", "Limit while idle"};
            case "particle-reducer": return new String[]{"Particle amount", "Update interval"};
            case "render-distance": return new String[]{"Maximum chunks", "Adaptive distance"};
            case "entity-culling": case "block-entity-culling":
                return new String[]{"Culling distance", "Update interval"};
            case "auto-fps": return new String[]{"Performance aggressiveness", "Sampling interval"};
            case "battery-saver": return new String[]{"Power saving strength", "Low battery threshold"};
            case "screen-recording": return new String[]{"Recording quality", "Frame rate", "Audio level"};
            case "instant-clip": return new String[]{"Clip duration", "Capture quality"};
            case "replay-mode": return new String[]{"Replay quality", "Playback speed"};
            case "match-report": case "match-stats": case "personal-bests":
                return new String[]{"Tracking detail", "Display scale"};
            case "aim-drills": case "block-placing-drills": case "bridging-drills":
                return new String[]{"Drill difficulty", "Practice duration"};
            case "waypoints": return new String[]{"Waypoint size", "Marker distance"};
            case "death-location": return new String[]{"Marker duration", "Alert level"};
            case "chat-timestamps": case "chat-history": case "chat-filter":
                return new String[]{"Text size", "Opacity", "History length"};
            case "text-macros": case "command-hotkeys": return new String[]{"Macro delay", "Confirmation"};
            case "nick-hider": case "streamer-mode": return new String[]{"Mask strength", "Hide chat names"};
            case "auto-reconnect": return new String[]{"Retry delay", "Maximum retries"};
            case "mention-alerts": return new String[]{"Alert level", "Cooldown"};
            case "pack-switcher": return new String[]{"Preview size", "Confirm before switching"};
            default:
                if ("HUD".equals(module.category)) return new String[]{"Text size", "Opacity", "Refresh interval"};
                if ("PvP & Controls".equals(module.category)) return new String[]{"Sensitivity", "Button size", "Smoothing"};
                if ("Visuals".equals(module.category)) return new String[]{"Effect intensity", "Opacity"};
                if ("Performance".equals(module.category)) return new String[]{"Performance strength", "Update interval"};
                if ("Replay & Media".equals(module.category)) return new String[]{"Capture quality", "Buffer length"};
                if ("Training & Stats".equals(module.category)) return new String[]{"Difficulty", "Display scale"};
                if ("Utility".equals(module.category)) return new String[]{"Display scale", "Alert level"};
                return new String[]{"Display size", "Opacity"};
        }
    }

    private String formatModuleOption(String moduleId, String option, int progress) {
        if ("zoom".equals(moduleId) && "Zoom level".equals(option)) {
            return String.format(Locale.ROOT, "%.1fx", 1.0 + (progress / 100.0) * 9.0);
        }
        if ("FPS target".equals(option)) return (30 + progress * 3) + " FPS";
        if (option.toLowerCase(Locale.ROOT).contains("interval")
                || option.toLowerCase(Locale.ROOT).contains("cooldown")
                || option.toLowerCase(Locale.ROOT).contains("delay")) {
            return (50 + progress * 9) + " ms";
        }
        if (option.toLowerCase(Locale.ROOT).contains("duration")
                || option.toLowerCase(Locale.ROOT).contains("window")) {
            return (1 + progress / 10) + " s";
        }
        if (option.toLowerCase(Locale.ROOT).contains("chunks")
                || option.toLowerCase(Locale.ROOT).contains("distance")) {
            return (2 + Math.round(progress * 0.48f)) + " chunks";
        }
        if (option.toLowerCase(Locale.ROOT).contains("sensitivity")) {
            return String.format(Locale.ROOT, "%.2fx", 0.2 + (progress / 100.0) * 2.8);
        }
        return progress + "%";
    }

    private boolean hasHotkeyConflict(String moduleId, int keyCode) {
        for (IceModule candidate : IceModuleCatalog.ALL) {
            if (!candidate.id.equals(moduleId)
                    && prefs.getInt(modulePref(candidate.id, "hotkey"), 0) == keyCode) return true;
        }
        return false;
    }

    private void stopHotkeyCapture() {
        pendingHotkeyModuleId = "";
        pendingHotkeyView = null;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (!pendingHotkeyModuleId.isEmpty() && event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_ESCAPE || code == KeyEvent.KEYCODE_BACK) {
                if (pendingHotkeyView != null) {
                    pendingHotkeyView.setText("⌨  " + hotkeyLabel(prefs.getInt(
                            modulePref(pendingHotkeyModuleId, "hotkey"), 0)) + "  •  TAP TO CHANGE");
                }
                stopHotkeyCapture();
                Toast.makeText(this, "Hotkey capture cancelled.", Toast.LENGTH_SHORT).show();
                return true;
            }
            if (code == KeyEvent.KEYCODE_UNKNOWN || hasHotkeyConflict(pendingHotkeyModuleId, code)) {
                Toast.makeText(this, "That key is unavailable or already assigned. Choose another.", Toast.LENGTH_SHORT).show();
                return true;
            }
            String moduleId = pendingHotkeyModuleId;
            boolean saved = prefs.edit().putInt(modulePref(moduleId, "hotkey"), code).commit();
            if (pendingHotkeyView != null) {
                pendingHotkeyView.setText("⌨  " + hotkeyLabel(saved ? code
                        : prefs.getInt(modulePref(moduleId, "hotkey"), 0)) + "  •  TAP TO CHANGE");
            }
            stopHotkeyCapture();
            Toast.makeText(this, saved ? "Hotkey saved." : "Could not save hotkey.", Toast.LENGTH_SHORT).show();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void showModuleDetails(IceModule module) {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.setPadding(dp(18), dp(16), dp(18), dp(14));
        panelView.setBackground(panel(theme.backgroundBottom, theme.stroke, 18));
        addTo(panelView, label(module.category.toUpperCase(Locale.ROOT) + "  /  MODULE SETTINGS", 8, theme.accent, true), 0, 0, 0, dp(6));
        addTo(panelView, label(module.name, 19, theme.text, true), 0, 0, 0, dp(5));
        TextView description = label(module.description, 10, theme.muted, false);
        description.setLineSpacing(dp(2), 1f);
        addTo(panelView, description, 0, 0, 0, dp(12));

        Switch enabled = new Switch(this);
        enabled.setText("Enable when the game runtime is available");
        enabled.setTextColor(theme.text);
        enabled.setTextSize(10);
        enabled.setChecked(prefs.getBoolean(modulePref(module.id, "enabled"), false));
        enabled.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(modulePref(module.id, "enabled"), checked).apply());
        addTo(panelView, enabled, 0, 0, 0, dp(3));
        addTo(panelView, label("This saves your preferred state locally. Ice will apply it only after the matching module is connected to a compatible Bedrock runtime. It does not activate the feature in Minecraft in this alpha.", 8, theme.muted, false), 0, 0, 0, dp(10));

        addTo(panelView, label("MODULE-SPECIFIC OPTIONS", 8, theme.accent, true), 0, 0, 0, dp(5));
        String[] optionNames = moduleOptionNames(module);
        for (String option : optionNames) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.VERTICAL);
            int savedValue = prefs.getInt(modulePref(module.id, option), 50);
            TextView value = label(option + "  •  " + formatModuleOption(module.id, option, savedValue), 9, theme.text, true);
            SeekBar slider = new SeekBar(this);
            slider.setMax(100);
            slider.setProgress(Math.max(0, Math.min(100, savedValue)));
            slider.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));
            slider.setThumbTintList(android.content.res.ColorStateList.valueOf(theme.accent));
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    value.setText(option + "  •  " + formatModuleOption(module.id, option, progress));
                    if (fromUser) prefs.edit().putInt(modulePref(module.id, option), progress).apply();
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
            addTo(line, value, 0, 0, 0, dp(2));
            addTo(line, slider, 0, 0, 0, dp(5));
            addTo(panelView, line, 0, 0, 0, dp(4));
        }

        if (moduleHasHotkey(module)) {
            addTo(panelView, label("KEYBOARD HOTKEY", 8, theme.accent, true), 0, dp(7), 0, dp(3));
            LinearLayout hotkeyRow = new LinearLayout(this);
            hotkeyRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView key = smallAction("⌨  " + hotkeyLabel(prefs.getInt(modulePref(module.id, "hotkey"), 0)) + "  •  SET KEY", true);
            hotkeyRow.addView(key, new LinearLayout.LayoutParams(0, dp(38), 1f));
            TextView clearKey = smallAction("CLEAR", false);
            LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(dp(70), dp(38));
            clearLp.leftMargin = dp(6);
            hotkeyRow.addView(clearKey, clearLp);
            addTo(panelView, hotkeyRow, 0, 0, 0, dp(6));
            key.setOnClickListener(v -> {
                pendingHotkeyModuleId = module.id;
                pendingHotkeyView = key;
                key.setText("PRESS A KEY…  (ESC TO CANCEL)");
                key.setFocusable(true);
                key.setFocusableInTouchMode(true);
                key.requestFocus();
                Toast.makeText(this, "Press the physical keyboard key you want to assign.", Toast.LENGTH_SHORT).show();
            });
            clearKey.setOnClickListener(v -> {
                prefs.edit().putInt(modulePref(module.id, "hotkey"), 0).apply();
                key.setText("⌨  NOT SET  •  SET KEY");
                if (module.id.equals(pendingHotkeyModuleId)) stopHotkeyCapture();
            });
            addTo(panelView, label("Hotkeys are saved separately from touchscreen controls. They can be configured now; in-game activation requires the Bedrock runtime.", 8, theme.muted, false), 0, 0, 0, dp(8));

            addTo(panelView, label("TOUCHSCREEN BUTTON", 8, theme.accent, true), 0, 0, 0, dp(4));
            addTo(panelView, label("These buttons are intended for touch gameplay only. Ice hides them when a physical keyboard or controller is detected.", 8, theme.muted, false), 0, 0, 0, dp(5));
            LinearLayout touchRow = new LinearLayout(this);
            touchRow.setOrientation(LinearLayout.HORIZONTAL);
            touchRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView touchPreview = label(moduleGlyph(module) + "  " + module.name.toUpperCase(Locale.ROOT), 9, theme.text, true);
            touchPreview.setGravity(Gravity.CENTER);
            touchPreview.setPadding(dp(10), dp(9), dp(10), dp(9));
            touchPreview.setBackground(panel(theme.accentSoft, theme.accent, 12));
            touchRow.addView(touchPreview, new LinearLayout.LayoutParams(0, dp(42), 1f));
            Switch showButton = new Switch(this);
            showButton.setChecked(prefs.getBoolean(modulePref(module.id, "touch_button"), true));
            showButton.setText("Show");
            showButton.setTextColor(theme.text);
            showButton.setTextSize(9);
            showButton.setOnCheckedChangeListener((button, checked) ->
                    prefs.edit().putBoolean(modulePref(module.id, "touch_button"), checked).apply());
            LinearLayout.LayoutParams showLp = new LinearLayout.LayoutParams(-2, -2);
            showLp.leftMargin = dp(8);
            touchRow.addView(showButton, showLp);
            addTo(panelView, touchRow, 0, 0, 0, dp(5));
            TextView mode = label("Current input: " + currentInputMode(), 8, theme.accent, true);
            addTo(panelView, mode, 0, 0, 0, dp(4));
            TextView buttonSize = label("Touch button size  •  " + prefs.getInt(modulePref(module.id, "touch_size"), 50) + "%", 8, theme.muted, false);
            SeekBar size = new SeekBar(this);
            size.setMax(100);
            size.setProgress(prefs.getInt(modulePref(module.id, "touch_size"), 50));
            size.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));
            size.setThumbTintList(android.content.res.ColorStateList.valueOf(theme.accent));
            size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    buttonSize.setText("Touch button size  •  " + progress + "%");
                    if (fromUser) prefs.edit().putInt(modulePref(module.id, "touch_size"), progress).apply();
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
            addTo(panelView, buttonSize, 0, 0, 0, dp(2));
            addTo(panelView, size, 0, 0, 0, dp(8));
            addTo(panelView, label("The preview and preferences are saved in Ice. The actual floating button cannot appear over Minecraft until Ice's in-app Bedrock runtime and overlay host are connected.", 8, theme.muted, false), 0, 0, 0, dp(4));
        } else {
            addTo(panelView, label("This is a setup or background feature, so it does not need a hotkey or touchscreen button.", 8, theme.muted, false), 0, dp(8), 0, dp(4));
        }

        addTo(panelView, label("LOCAL SETTINGS ARE SAVED. GAMEPLAY EFFECTS REQUIRE A COMPATIBLE, TESTED ICE RUNTIME MODULE.", 7, theme.muted, true), 0, dp(8), 0, 0);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(panelView);
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        dialog.setView(scroll);
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, "DONE", (d, w) -> d.dismiss());
        dialog.setOnDismissListener(d -> {
            if (module.id.equals(pendingHotkeyModuleId)) stopHotkeyCapture();
        });
        dialog.show();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(36), dp(520)),
                Math.min(getResources().getDisplayMetrics().heightPixels - dp(64), dp(620)));
    }

    private String externalPrefKey(String packFileName, String moduleId, String settingId) {
        String packKey = packFileName == null ? "pack" : packFileName.replaceAll("[^A-Za-z0-9_.-]", "_");
        return "external." + packKey + "." + moduleId + "." + settingId;
    }

    private String externalPackFingerprint() {
        StringBuilder fingerprint = new StringBuilder();
        for (File file : libraryFiles("levipacks")) {
            fingerprint.append(file.getName()).append(':').append(file.length()).append(':')
                    .append(file.lastModified()).append(';');
        }
        return fingerprint.toString();
    }

    private void renderExternalPackModules(LinearLayout grid) {
        String fingerprint = externalPackFingerprint();
        if (externalPackScanRunning) {
            moduleCountLabel.setText("SCANNING");
            LinearLayout loading = card();
            addTo(loading, label("READING IMPORTED LEVIPACKS…", 10, theme.text, true), 0, 0, 0, dp(5));
            addTo(loading, label("Ice is reading only supported metadata. Pack code is never executed during import.", 8, theme.muted, false), 0, 0, 0, 0);
            grid.addView(loading);
            return;
        }
        if (!fingerprint.equals(externalPackFingerprint)) {
            externalPackScanRunning = true;
            externalPackScanFingerprint = fingerprint;
            moduleCountLabel.setText("SCANNING");
            LinearLayout loading = card();
            addTo(loading, label("INDEXING EXTERNAL PACKS…", 10, theme.text, true), 0, 0, 0, dp(5));
            addTo(loading, label("Checking Android LeviPack mod manifests and configuration schemas. This does not install or execute the pack.", 8, theme.muted, false), 0, 0, 0, 0);
            grid.addView(loading);
            new Thread(() -> {
                List<ExternalLeviPackCatalog.Pack> parsed = new ArrayList<>();
                for (File file : libraryFiles("levipacks")) {
                    try {
                        parsed.add(ExternalLeviPackCatalog.inspect(file));
                    } catch (IOException error) {
                        parsed.add(new ExternalLeviPackCatalog.Pack(file.getName(), file.getName(),
                                "Ice could not inspect this archive: " + error.getMessage(), false,
                                "UNREADABLE ARCHIVE", new ArrayList<>()));
                    }
                }
                runOnUiThread(() -> {
                    externalPacks.clear();
                    externalPacks.addAll(parsed);
                    externalPackFingerprint = externalPackScanFingerprint;
                    externalPackScanRunning = false;
                    if (!isFinishing() && "MODULES".equals(page)
                            && "External".equals(selectedCategory) && moduleSearchHost == grid) {
                        renderModuleGrid(grid);
                    }
                });
            }, "ice-levipack-index").start();
            return;
        }

        LinearLayout intro = card();
        rowTitle(intro, "EXTERNAL LEVIPACKS", "IMPORTED FILES");
        addTo(intro, label("Imported Android LeviPacks appear here inside the existing Modules menu. Ice reads each mod manifest plus config/config.schema.json to show its name, loader, version and available settings. It never runs the pack's native code.", 8, theme.muted, false), 0, dp(6), 0, dp(5));
        addTo(intro, label("The Bedrock runtime bridge is still under development, so external modules are configuration-only and cannot affect gameplay yet.", 8, theme.muted, false), 0, 0, 0, 0);
        grid.addView(intro);

        int totalModules = 0;
        for (ExternalLeviPackCatalog.Pack pack : externalPacks) {
            for (ExternalLeviPackCatalog.Module module : pack.modules) {
                if (moduleQuery.isEmpty()
                        || pack.name.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT))
                        || module.name.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT))
                        || module.description.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT))) {
                    totalModules++;
                }
            }
        }
        moduleCountLabel.setText(totalModules + " modules / " + externalPacks.size() + " packs");

        if (externalPacks.isEmpty()) {
            LinearLayout empty = card();
            addTo(empty, label("NO LEVIPACKS IMPORTED", 10, theme.text, true), 0, 0, 0, dp(5));
            addTo(empty, label("Open Files → LeviPacks to import a .levipack. It will appear in this External tab after indexing.", 8, theme.muted, false), 0, 0, 0, 0);
            grid.addView(empty);
            return;
        }

        boolean anyVisibleModule = false;
        for (ExternalLeviPackCatalog.Pack pack : externalPacks) {
            boolean packMatches = moduleQuery.isEmpty()
                    || pack.name.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT))
                    || pack.fileName.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT));
            LinearLayout packCard = card();
            rowTitle(packCard, pack.name, pack.modules.size() + " MODULES");
            addTo(packCard, label(pack.fileName, 7, theme.muted, true), 0, dp(4), 0, dp(2));
            if (!pack.description.isEmpty()) addTo(packCard, label(pack.description, 8, theme.muted, false), 0, 0, 0, dp(4));
            addTo(packCard, label(pack.status, 7, theme.accent, true), 0, 0, 0, dp(6));
            if (pack.modules.isEmpty()) {
                String emptyPackMessage = pack.status.startsWith("LIP PACKAGE")
                        ? "This is a recognized LIP package. Ice can read its metadata, but dependency resolution, installation and runtime loading are not connected."
                        : "No Android mod manifest was detected. This may be a resource/behavior pack, a Windows-only mod, or a LeviPack layout that Ice cannot identify yet.";
                addTo(packCard, label(emptyPackMessage, 8, theme.muted, false), 0, 0, 0, 0);
            } else {
                for (ExternalLeviPackCatalog.Module module : pack.modules) {
                    boolean moduleMatches = moduleQuery.isEmpty() || packMatches
                            || module.name.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT))
                            || module.description.toLowerCase(Locale.ROOT).contains(moduleQuery.toLowerCase(Locale.ROOT));
                    if (!moduleMatches) continue;
                    anyVisibleModule = true;
                    LinearLayout moduleCard = new LinearLayout(this);
                    moduleCard.setOrientation(LinearLayout.HORIZONTAL);
                    moduleCard.setGravity(Gravity.CENTER_VERTICAL);
                    moduleCard.setPadding(dp(8), dp(7), dp(7), dp(7));
                    moduleCard.setBackground(panel(theme.raisedSurface, theme.stroke, 10));
                    LinearLayout words = new LinearLayout(this);
                    words.setOrientation(LinearLayout.VERTICAL);
                    addTo(words, label(module.name, 9, theme.text, true), 0, 0, 0, dp(2));
                    if (!module.description.isEmpty()) addTo(words, label(module.description, 7, theme.muted, false), 0, 0, 0, dp(2));
                    addTo(words, label("SETTINGS ONLY · RUNTIME NOT CONNECTED", 6, theme.accent, true), 0, 0, 0, 0);
                    moduleCard.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView configure = smallAction(module.settings.isEmpty() ? "NO OPTIONS" : "SETTINGS", !module.settings.isEmpty());
                    LinearLayout.LayoutParams configureLp = new LinearLayout.LayoutParams(dp(76), dp(32));
                    configureLp.leftMargin = dp(6);
                    moduleCard.addView(configure, configureLp);
                    configure.setOnClickListener(v -> showExternalModuleSettings(pack, module));
                    LinearLayout.LayoutParams moduleLp = new LinearLayout.LayoutParams(-1, -2);
                    moduleLp.topMargin = dp(5);
                    packCard.addView(moduleCard, moduleLp);
                }
            }
            if (packMatches || !pack.modules.isEmpty()) {
                LinearLayout.LayoutParams packLp = new LinearLayout.LayoutParams(-1, -2);
                packLp.bottomMargin = dp(7);
                grid.addView(packCard, packLp);
            }
        }
        if (!moduleQuery.isEmpty() && !anyVisibleModule) {
            LinearLayout empty = card();
            addTo(empty, label("NO MATCHING EXTERNAL MODULES", 9, theme.text, true), 0, 0, 0, dp(4));
            addTo(empty, label("Try a different search or clear the search field.", 8, theme.muted, false), 0, 0, 0, 0);
            grid.addView(empty);
        }
    }

    private void showExternalModuleSettings(ExternalLeviPackCatalog.Pack pack,
                                            ExternalLeviPackCatalog.Module module) {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.setPadding(dp(18), dp(16), dp(18), dp(14));
        panelView.setBackground(panel(theme.backgroundBottom, theme.stroke, 18));
        addTo(panelView, label("EXTERNAL  /  " + pack.name.toUpperCase(Locale.ROOT), 8, theme.accent, true), 0, 0, 0, dp(6));
        addTo(panelView, label(module.name, 18, theme.text, true), 0, 0, 0, dp(4));
        if (!module.description.isEmpty()) addTo(panelView, label(module.description, 9, theme.muted, false), 0, 0, 0, dp(8));
        addTo(panelView, label("Ice found this module's settings metadata and can save your choices locally. Its code is not loaded or executed. In-game activation stays unavailable until a compatible, tested Bedrock runtime exists.", 8, theme.muted, false), 0, 0, 0, dp(10));

        if (module.settings.isEmpty()) {
            addTo(panelView, label("This module does not declare configurable settings in its Ice manifest.", 8, theme.muted, false), 0, 0, 0, dp(5));
        }
        for (ExternalLeviPackCatalog.Setting setting : module.settings) {
            String key = externalPrefKey(pack.fileName, module.id, setting.id);
            if (!setting.description.isEmpty()) {
                addTo(panelView, label(setting.description, 7, theme.muted, false), 0, 0, 0, dp(3));
            }
            if ("toggle".equals(setting.type)) {
                Switch toggle = new Switch(this);
                toggle.setText(setting.name);
                toggle.setTextSize(9);
                toggle.setTextColor(theme.text);
                toggle.setChecked(prefs.getBoolean(key, setting.defaultChecked));
                toggle.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean(key, checked).apply());
                addTo(panelView, toggle, 0, 0, 0, dp(7));
            } else if ("select".equals(setting.type)) {
                String fallback = setting.defaultText.isEmpty() ? setting.options.get(0) : setting.defaultText;
                String saved = prefs.getString(key, fallback);
                TextView choice = smallAction(setting.name + "  •  " + saved, true);
                addTo(panelView, choice, 0, 0, 0, dp(7));
                choice.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle(setting.name)
                        .setItems(setting.options.toArray(new String[0]), (dialog, which) -> {
                            String selected = setting.options.get(which);
                            prefs.edit().putString(key, selected).apply();
                            choice.setText(setting.name + "  •  " + selected);
                        }).show());
            } else if ("text".equals(setting.type)) {
                EditText value = new EditText(this);
                value.setSingleLine(true);
                value.setTextSize(9);
                value.setTextColor(theme.text);
                value.setHintTextColor(theme.muted);
                value.setHint(setting.name);
                value.setBackground(panel(theme.surface, theme.stroke, 9));
                value.setPadding(dp(9), dp(6), dp(9), dp(6));
                value.setText(prefs.getString(key, setting.defaultText));
                value.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        prefs.edit().putString(key, s == null ? "" : s.toString()).apply();
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
                addTo(panelView, value, 0, 0, 0, dp(8));
            } else {
                int saved = Math.max(setting.min, Math.min(setting.max, prefs.getInt(key, setting.defaultValue)));
                TextView value = label(setting.name + "  •  " + saved, 9, theme.text, true);
                SeekBar slider = new SeekBar(this);
                slider.setMax(setting.max - setting.min);
                slider.setProgress(saved - setting.min);
                slider.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));
                slider.setThumbTintList(android.content.res.ColorStateList.valueOf(theme.accent));
                slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                        int actual = setting.min + progress;
                        value.setText(setting.name + "  •  " + actual);
                        if (fromUser) prefs.edit().putInt(key, actual).apply();
                    }
                    @Override public void onStartTrackingTouch(SeekBar bar) {}
                    @Override public void onStopTrackingTouch(SeekBar bar) {}
                });
                addTo(panelView, value, 0, 0, 0, dp(2));
                addTo(panelView, slider, 0, 0, 0, dp(8));
            }
        }
        addTo(panelView, label("Pack settings are stored by Ice and remain available after restarting the launcher.", 7, theme.muted, false), 0, dp(4), 0, 0);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(panelView);
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        dialog.setView(scroll);
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, "DONE", (d, w) -> d.dismiss());
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(36), dp(520)),
                    Math.min(getResources().getDisplayMetrics().heightPixels - dp(64), dp(620)));
        }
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
                    if (!prefs.edit().putString(KEY_THEME, name).commit()) {
                        Toast.makeText(this, "Could not save theme. Please try again.", Toast.LENGTH_SHORT).show();
                        return;
                    }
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
        addTo(about, label("Clean-room source • v" + appVersionName() + " • Microsoft device-code sign-in", 9, theme.muted, false), 0, dp(6), 0, 0);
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
        if (value.contains("levimc")) return "◆";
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
