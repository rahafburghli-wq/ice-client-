#![deny(unsafe_op_in_unsafe_fn)]

use eframe::egui::{
    self, Align, Color32, Layout, RichText, CornerRadius, Stroke, Vec2,
};
use jni::{
    jni_sig, jni_str,
    objects::JObject,
    JavaVM, JValue,
};
use serde::{Deserialize, Serialize};
use std::{
    fs,
    path::Path,
    sync::{Arc, Mutex},
    time::Duration,
};
use winit::platform::android::activity::AndroidApp;

const LEVIMC_INDEX_URL: &str = "https://levimc.org/api/v4/mods/index.json";
const MAX_INDEX_BYTES: usize = 6 * 1024 * 1024;

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
enum Page {
    #[default]
    Home,
    Modules,
    LeviMc,
    Accounts,
    Themes,
    Files,
    Settings,
    About,
}

impl Page {
    const ALL: [Page; 8] = [
        Page::Home, Page::Modules, Page::LeviMc, Page::Accounts,
        Page::Themes, Page::Files, Page::Settings, Page::About,
    ];

    fn title(self) -> &'static str {
        match self {
            Page::Home => "Home",
            Page::Modules => "Modules",
            Page::LeviMc => "LeviMC",
            Page::Accounts => "Accounts",
            Page::Themes => "Theme Studio",
            Page::Files => "Files",
            Page::Settings => "Settings",
            Page::About => "About Ice",
        }
    }

    fn glyph(self) -> &'static str {
        match self {
            Page::Home => "⌂",
            Page::Modules => "✣",
            Page::LeviMc => "◆",
            Page::Accounts => "♙",
            Page::Themes => "◉",
            Page::Files => "▣",
            Page::Settings => "⚙",
            Page::About => "ⓘ",
        }
    }
}

#[derive(Clone, Copy)]
struct Palette {
    name: &'static str,
    background: Color32,
    panel: Color32,
    raised: Color32,
    accent: Color32,
    muted: Color32,
    stroke: Color32,
}

fn palette(index: usize) -> Palette {
    let themes: [(&str, (u8, u8, u8), (u8, u8, u8), (u8, u8, u8)); 20] = [
        ("Poly Frost", (19, 17, 32), (39, 34, 60), (197, 168, 255)),
        ("Ice", (7, 17, 29), (16, 43, 66), (98, 221, 245)),
        ("Glacier", (7, 21, 22), (18, 51, 55), (120, 225, 212)),
        ("Ruby", (16, 6, 11), (58, 18, 33), (255, 88, 123)),
        ("Sapphire", (6, 12, 26), (20, 38, 74), (109, 155, 255)),
        ("Emerald", (6, 20, 14), (20, 54, 41), (93, 224, 162)),
        ("Netherite", (11, 11, 13), (43, 43, 49), (215, 180, 123)),
        ("Liquid Glass", (6, 11, 22), (14, 30, 49), (89, 185, 255)),
        ("Crimson", (13, 5, 8), (53, 16, 26), (255, 49, 90)),
        ("Aurora", (6, 17, 29), (14, 43, 54), (100, 243, 209)),
        ("Ender", (8, 6, 21), (33, 22, 58), (181, 140, 255)),
        ("Nether", (16, 6, 3), (57, 23, 14), (255, 119, 56)),
        ("Sakura", (18, 11, 23), (60, 32, 52), (255, 157, 203)),
        ("Abyss", (3, 11, 20), (10, 38, 56), (57, 208, 232)),
        ("Amethyst", (11, 7, 21), (43, 25, 66), (197, 139, 255)),
        ("Desert", (18, 13, 8), (61, 42, 23), (234, 184, 92)),
        ("Cyber", (5, 7, 20), (23, 27, 58), (85, 216, 255)),
        ("Galaxy", (4, 6, 17), (21, 25, 54), (193, 139, 255)),
        ("Void", (5, 6, 8), (25, 26, 32), (201, 208, 220)),
        ("Prism", (8, 11, 26), (36, 22, 59), (255, 157, 226)),
    ];
    let (name, bg, card, accent) = themes[index % themes.len()];
    Palette {
        name,
        background: Color32::from_rgb(bg.0, bg.1, bg.2),
        panel: Color32::from_rgb(card.0, card.1, card.2),
        raised: Color32::from_rgb(
            card.0.saturating_add(12),
            card.1.saturating_add(12),
            card.2.saturating_add(12),
        ),
        accent: Color32::from_rgb(accent.0, accent.1, accent.2),
        muted: Color32::from_rgb(165, 187, 210),
        stroke: Color32::from_rgba_unmultiplied(accent.0, accent.1, accent.2, 90),
    }
}

#[derive(Clone, Serialize, Deserialize)]
struct SavedState {
    #[serde(default)]
    page: Page,
    #[serde(default = "default_theme")]
    theme_index: usize,
    #[serde(default)]
    haptics: bool,
    #[serde(default)]
    keep_awake: bool,
    #[serde(default)]
    module_enabled: std::collections::HashMap<String, bool>,
}

fn default_theme() -> usize { 7 }

impl Default for SavedState {
    fn default() -> Self {
        Self {
            page: Page::Home,
            theme_index: default_theme(),
            haptics: true,
            keep_awake: false,
            module_enabled: std::collections::HashMap::new(),
        }
    }
}

#[derive(Clone, Debug, Default, Deserialize)]
struct ModEntry {
    #[serde(default)]
    id: String,
    #[serde(default)]
    name: String,
    #[serde(default)]
    description: String,
    #[serde(default)]
    owner: String,
    #[serde(default)]
    logo: String,
    #[serde(default)]
    url: String,
    #[serde(default)]
    json: String,
    #[serde(default)]
    license: String,
    #[serde(default)]
    updated: String,
    #[serde(default)]
    stars: u64,
    #[serde(default)]
    downloads: u64,
    #[serde(default)]
    platform: Vec<String>,
    #[serde(default)]
    side: Vec<String>,
    #[serde(rename = "gameVersions", default)]
    game_versions: Vec<String>,
    #[serde(default)]
    tags: Vec<String>,
}

#[derive(Deserialize)]
struct CatalogRoot {
    #[serde(default)]
    mods: Vec<ModEntry>,
}

#[derive(Default)]
struct CatalogState {
    entries: Vec<ModEntry>,
    loading: bool,
    loaded: bool,
    notice: String,
    query: String,
    android_only: bool,
    popular: bool,
}

const MODULES: &[(&str, &str, &str, &str)] = &[
    ("Core", "mod-menu", "Module menu", "Searchable in-game module panel with categories and per-module controls."),
    ("Core", "hud-editor", "HUD editor", "Move, resize, change opacity and snap HUD elements to a grid."),
    ("Core", "config-profiles", "Config profiles", "Save, load and switch between client configurations."),
    ("Core", "layout-codes", "Shareable layout codes", "Export and import shareable HUD layout codes."),
    ("Core", "gameplay-layouts", "Gameplay layouts", "Separate PvP, survival and recording configurations."),
    ("Core", "settings-backup", "Settings backup", "Back up and restore client settings and profiles."),
    ("HUD", "fps-counter", "FPS counter", "Display live frames per second."),
    ("HUD", "ping-display", "Ping display", "Show connection latency while connected to a server."),
    ("HUD", "cps-counter", "CPS counter", "Count clicks per second."),
    ("HUD", "keystrokes", "Keystrokes", "Show movement and action input."),
    ("HUD", "armor-hud", "Armour HUD", "Show equipped armour and durability."),
    ("HUD", "durability-hud", "Durability HUD", "Track held and equipped item durability."),
    ("HUD", "potion-hud", "Potion effects", "Show active effects and remaining duration."),
    ("HUD", "coordinates", "Coordinates", "Display player coordinates."),
    ("HUD", "direction", "Direction", "Show the direction the player is facing."),
    ("HUD", "clock", "Clock", "Display a configurable clock."),
    ("HUD", "battery", "Battery", "Show device battery level."),
    ("HUD", "memory", "Memory", "Show client memory usage."),
    ("HUD", "movement-speed", "Movement speed", "Display player movement speed."),
    ("HUD", "server-address", "Server address", "Show the current server address."),
    ("HUD", "session-timer", "Session timer", "Track time in the current session."),
    ("HUD", "stopwatch", "Stopwatch", "A controllable in-game stopwatch."),
    ("HUD", "countdown", "Countdown", "A configurable countdown timer."),
    ("HUD", "item-counter", "Item counter", "Count selected inventory items."),
    ("HUD", "potion-counter", "Potion counter", "Count remaining potions."),
    ("HUD", "block-counter", "Block counter", "Count selected building blocks."),
    ("HUD", "arrow-counter", "Arrow counter", "Count available arrows."),
    ("HUD", "inventory-preview", "Inventory preview", "Display an inventory preview."),
    ("HUD", "held-item", "Held item info", "Show information about the selected item."),
    ("HUD", "combo-counter", "Combo counter", "Track consecutive hits."),
    ("HUD", "reach-display", "Reach display", "Measure interaction reach."),
    ("HUD", "target-hud", "Target HUD", "Show information about the current target."),
    ("HUD", "compass-bar", "Compass bar", "Display a compact compass."),
    ("HUD", "biome-display", "Biome", "Show the current biome."),
    ("HUD", "day-counter", "Day counter", "Display the current world day."),
    ("HUD", "light-level", "Light level", "Show local block light level."),
    ("HUD", "tps-estimate", "TPS estimate", "Estimate server tick rate."),
    ("HUD", "ping-graph", "Ping graph", "Graph recent connection latency."),
    ("HUD", "frame-time-graph", "Frame-time graph", "Graph frame pacing and frame time."),
    ("HUD", "scoreboard", "Custom scoreboard", "Customize scoreboard presentation."),
    ("HUD", "boss-bar", "Boss bar", "Customize boss-bar display."),
    ("HUD", "tab-list", "Tab list", "Customize player list presentation."),
    ("HUD", "pack-display", "Pack display", "Show the active resource pack."),
    ("HUD", "music-display", "Music display", "Show current music information."),
    ("PvP & Controls", "toggle-sprint", "Toggle sprint", "Toggle sprint without holding the movement input."),
    ("PvP & Controls", "toggle-sneak", "Toggle sneak", "Toggle sneak without holding the movement input."),
    ("PvP & Controls", "custom-crosshair", "Custom crosshair", "Configure the crosshair shape, size and opacity."),
    ("PvP & Controls", "touch-editor", "Touch button editor", "Move and resize touch controls."),
    ("PvP & Controls", "sensitivity", "Sensitivity profiles", "Save touch sensitivity presets."),
    ("PvP & Controls", "zoom", "Zoom", "Configurable view zoom."),
    ("PvP & Controls", "quick-perspective", "Quick perspective", "Switch camera perspective with a shortcut."),
    ("PvP & Controls", "hit-colour", "Hit colour", "Change hit feedback colour."),
    ("PvP & Controls", "hit-particles", "Hit particles", "Customize hit particles."),
    ("PvP & Controls", "combat-sounds", "Hit and kill sounds", "Configure local combat feedback sounds."),
    ("PvP & Controls", "haptics", "Haptic feedback", "Configure supported touch feedback."),
    ("PvP & Controls", "hotbar-lock", "Hotbar lock", "Prevent accidental hotbar changes."),
    ("PvP & Controls", "drop-protection", "Drop protection", "Reduce accidental item dropping."),
    ("PvP & Controls", "gyro-aim", "Gyro aiming", "Use device motion for aiming."),
    ("PvP & Controls", "joystick-settings", "Joystick settings", "Customize movement joystick response."),
    ("PvP & Controls", "hitboxes", "Hitboxes", "Display target hitboxes where permitted."),
    ("PvP & Controls", "freelook", "Freelook", "Move the camera independently of player direction."),
    ("PvP & Controls", "snap-look", "Snap look", "Snap camera direction to preset angles."),
    ("PvP & Controls", "null-movement", "Null movement", "Advanced movement input mode; check server rules."),
    ("Visuals", "low-fire", "Low fire", "Reduce the first-person fire overlay."),
    ("Visuals", "low-shield", "Low shield", "Reduce the shield obstruction."),
    ("Visuals", "no-hurt-camera", "No hurt camera", "Reduce camera movement from damage."),
    ("Visuals", "fullbright", "Fullbright", "Adjust darkness visibility; check server rules."),
    ("Visuals", "block-outline", "Block outline", "Customize block selection outline."),
    ("Visuals", "chunk-borders", "Chunk borders", "Display chunk boundaries."),
    ("Visuals", "time-changer", "Time changer", "Change local world time presentation."),
    ("Visuals", "weather-changer", "Weather changer", "Change local weather presentation."),
    ("Visuals", "sky-changer", "Sky changer", "Customize the sky appearance."),
    ("Visuals", "view-model", "View model", "Adjust first-person item positioning."),
    ("Visuals", "hide-hand", "Hide hand", "Hide the first-person hand."),
    ("Visuals", "hide-hud", "Hide HUD", "Hide selected HUD elements."),
    ("Visuals", "motion-blur", "Motion blur", "Configure motion blur."),
    ("Visuals", "damage-tint", "Damage tint", "Customize the damage screen tint."),
    ("Visuals", "item-physics", "Item physics", "Customize dropped-item presentation."),
    ("Visuals", "small-totem", "Small totem pop", "Reduce totem activation visual size."),
    ("Visuals", "clear-water", "Clear water", "Customize water clarity."),
    ("Visuals", "clear-lava", "Clear lava", "Customize lava visibility."),
    ("Visuals", "custom-hotbar", "Custom hotbar", "Customize hotbar layout and appearance."),
    ("Visuals", "nametag-tweaks", "Nametag tweaks", "Customize player name tags."),
    ("Visuals", "swing-animations", "Swing animations", "Customize first-person swing animation."),
    ("Visuals", "capes", "Capes", "Display compatible cosmetic capes."),
    ("Performance", "particle-reducer", "Particle reducer", "Reduce particle rendering workload."),
    ("Performance", "fps-limiter", "FPS limiter", "Set a target frame-rate limit."),
    ("Performance", "render-distance", "Render distance presets", "Choose supported render-distance presets."),
    ("Performance", "fog-toggle", "Fog control", "Configure fog rendering."),
    ("Performance", "cloud-toggle", "Cloud control", "Configure cloud rendering."),
    ("Performance", "shadow-toggle", "Shadow control", "Configure shadow rendering."),
    ("Performance", "sky-toggle", "Sky rendering", "Configure sky rendering workload."),
    ("Performance", "entity-culling", "Entity culling", "Skip entities that cannot be seen."),
    ("Performance", "block-entity-culling", "Block-entity culling", "Skip hidden block entities."),
    ("Performance", "auto-fps", "Auto FPS mode", "Adjust supported settings based on workload."),
    ("Performance", "device-benchmark", "Device benchmark", "Run a repeatable client-side performance test."),
    ("Performance", "battery-saver", "Battery saver", "Apply a lower-power client profile."),
    ("Performance", "thermal-warning", "Overheating warning", "Warn when Android reports thermal pressure."),
    ("Performance", "server-profiles", "Per-server profiles", "Apply separate configurations per server."),
    ("Replay & Media", "screenshots", "Screenshots", "Capture screenshots from supported game frames."),
    ("Replay & Media", "gallery", "Gallery", "Browse saved captures."),
    ("Replay & Media", "screen-recording", "Screen recording", "Record gameplay with Android media APIs."),
    ("Replay & Media", "replay-mode", "Replay mode", "Review captured gameplay with hideable controls."),
    ("Replay & Media", "camera-paths", "Camera paths", "Create camera paths for supported replay data."),
    ("Replay & Media", "slow-motion", "Slow motion", "Review replay clips at reduced speed."),
    ("Replay & Media", "bookmarks", "Replay bookmarks", "Bookmark key moments in a replay."),
    ("Replay & Media", "instant-clip", "30-second instant clip", "Save the previous 30 seconds of buffered capture."),
    ("Replay & Media", "auto-kill-clip", "Auto clip on kills or wins", "Mark supported match events for clipping."),
    ("Replay & Media", "clip-trimmer", "Clip trimmer", "Trim saved video clips."),
    ("Replay & Media", "vertical-export", "Vertical export", "Export clips in a vertical format."),
    ("Training & Stats", "match-report", "Post-match report", "Summarize supported match results."),
    ("Training & Stats", "personal-bests", "Personal bests", "Track training and match records."),
    ("Training & Stats", "stats-graphs", "Stats graphs", "Visualize saved performance statistics."),
    ("Training & Stats", "playtime", "Playtime", "Track time spent in supported sessions."),
    ("Training & Stats", "match-stats", "Match statistics", "Track match outcomes and metrics."),
    ("Training & Stats", "aim-drills", "Aim drills", "Practice aim in a local training environment."),
    ("Training & Stats", "block-placing-drills", "Block-placing drills", "Practice accurate block placement."),
    ("Training & Stats", "bridging-drills", "Bridging drills", "Practice bridging in a local training environment."),
    ("Utility", "waypoints", "Waypoints", "Save and navigate to marked locations."),
    ("Utility", "death-location", "Death location", "Record the last known death location."),
    ("Utility", "server-quick-join", "Server quick-join", "Save server shortcuts."),
    ("Utility", "auto-reconnect", "Auto reconnect", "Reconnect after supported disconnects."),
    ("Utility", "chat-timestamps", "Chat timestamps", "Add timestamps to chat messages."),
    ("Utility", "chat-history", "Chat history", "Browse recent chat history."),
    ("Utility", "chat-filter", "Chat filter", "Filter selected chat content."),
    ("Utility", "mention-alerts", "Mention alerts", "Notify when selected names are mentioned."),
    ("Utility", "text-macros", "Text macros", "Insert saved chat text."),
    ("Utility", "command-hotkeys", "Command hotkeys", "Run configured chat commands."),
    ("Utility", "auto-gg", "Auto GG", "Send configured post-match text; check server rules."),
    ("Utility", "nick-hider", "Nick hider", "Hide selected identity text locally."),
    ("Utility", "streamer-mode", "Streamer mode", "Hide selected private information on screen."),
    ("Utility", "pack-switcher", "Pack switcher", "Switch compatible resource packs."),
    ("Utility", "skin-switcher", "Skin switcher", "Open supported skin selection controls."),
    ("Reliability", "crash-log-viewer", "Crash log viewer", "Inspect Ice runtime and client error logs."),
    ("Reliability", "safe-mode", "Safe mode", "Start with optional Ice modules disabled."),
    ("Reliability", "auto-disable-crashing", "Auto-disable crashing modules", "Disable modules after repeated faults."),
    ("Reliability", "compatibility-warnings", "Compatibility warnings", "Warn about unsupported game versions or modules."),
    ("Reliability", "server-rule-presets", "Server-rule presets", "Disable rule-sensitive modules for selected servers."),
];

struct IceClientApp {
    android: Option<AndroidApp>,
    saved: SavedState,
    status: Arc<Mutex<String>>,
    catalog: Arc<Mutex<CatalogState>>,
    catalog_started: bool,
    module_query: String,
    selected_category: String,
}

impl IceClientApp {
    fn new(cc: &eframe::CreationContext<'_>, android: Option<AndroidApp>) -> Self {
        let saved = cc.storage
            .and_then(|storage| eframe::get_value::<SavedState>(storage, eframe::APP_KEY))
            .unwrap_or_default();
        Self {
            android,
            saved,
            status: Arc::new(Mutex::new("Ice Client Rust edition is ready.".to_owned())),
            catalog: Arc::new(Mutex::new(CatalogState {
                android_only: true,
                popular: true,
                ..Default::default()
            })),
            catalog_started: false,
            module_query: String::new(),
            selected_category: "All".to_owned(),
        }
    }

    fn set_status(&self, message: impl Into<String>) {
        if let Ok(mut status) = self.status.lock() {
            *status = message.into();
        }
    }

    fn status_text(&self) -> String {
        self.status.lock().map(|s| s.clone()).unwrap_or_default()
    }

    fn apply_theme(&self, ctx: &egui::Context) {
        let p = palette(self.saved.theme_index);
        let mut visuals = egui::Visuals::dark();
        visuals.panel_fill = p.background;
        visuals.window_fill = p.panel;
        visuals.override_text_color = Some(Color32::from_rgb(240, 247, 255));
        visuals.widgets.noninteractive.bg_fill = p.panel;
        visuals.widgets.noninteractive.fg_stroke = Stroke::new(1.0, p.muted);
        visuals.widgets.inactive.bg_fill = p.raised;
        visuals.widgets.inactive.fg_stroke = Stroke::new(1.0, Color32::WHITE);
        visuals.widgets.hovered.bg_fill = p.accent.gamma_multiply(0.45);
        visuals.widgets.hovered.fg_stroke = Stroke::new(1.0, Color32::WHITE);
        visuals.widgets.active.bg_fill = p.accent;
        visuals.selection.bg_fill = p.accent.gamma_multiply(0.6);
        visuals.selection.stroke = Stroke::new(1.0, Color32::WHITE);
        ctx.set_visuals(visuals);
        ctx.global_style_mut(|style| {
            style.spacing.item_spacing = Vec2::new(10.0, 9.0);
            style.visuals.window_corner_radius = CornerRadius::same(16);
        });
    }

    fn begin_catalog_load(&mut self, ctx: &egui::Context) {
        if self.catalog_started {
            return;
        }
        self.catalog_started = true;
        self.refresh_catalog(ctx);
    }

    fn refresh_catalog(&mut self, ctx: &egui::Context) {
        {
            let Ok(mut state) = self.catalog.lock() else { return; };
            if state.loading {
                return;
            }
            state.loading = true;
            state.notice = "Connecting to the LeviMC v4 catalogue…".to_owned();
        }

        let cache_path = self.android.as_ref()
            .and_then(|app| app.internal_data_path())
            .map(|root| root.join("levimc-mod-index-v4.json"));
        let catalog = Arc::clone(&self.catalog);
        let repaint = ctx.clone();

        std::thread::spawn(move || {
            let loaded = load_catalog(cache_path.as_deref());
            if let Ok(mut state) = catalog.lock() {
                state.loading = false;
                match loaded {
                    Ok((entries, from_cache, notice)) => {
                        state.entries = entries;
                        state.loaded = true;
                        state.notice = if from_cache {
                            format!("Offline cache • {}", notice)
                        } else {
                            notice
                        };
                    }
                    Err(error) => {
                        state.notice = error;
                    }
                }
            }
            repaint.request_repaint();
        });
    }

    fn launch_minecraft(&self) {
        let Some(android) = self.android.clone() else {
            self.set_status("Minecraft launching is available in the Android build.");
            return;
        };
        let status = Arc::clone(&self.status);
        let callback_app = android.clone();
        android.run_on_java_main_thread(Box::new(move || {
            let message = launch_official_minecraft(&callback_app);
            if let Ok(mut current) = status.lock() {
                *current = message;
            }
        }));
        self.set_status("Checking for the official Minecraft installation…");
    }

    fn show_home(&mut self, ui: &mut egui::Ui, p: Palette) {
        ui.label(RichText::new("WELCOME BACK").small().strong().color(p.accent));
        ui.heading(RichText::new("Ice Client").size(30.0).strong());
        ui.label(RichText::new("Your Minecraft Bedrock hub. Built by Ice, in Rust.").color(p.muted));
        ui.add_space(16.0);

        card(ui, p, |ui| {
            ui.horizontal(|ui| {
                ui.vertical(|ui| {
                    ui.label(RichText::new("READY WHEN YOU ARE").small().strong().color(p.accent));
                    ui.add_space(5.0);
                    ui.label(RichText::new("Play without another launcher's code").size(22.0).strong());
                    ui.label(RichText::new("Ice checks Android for your official Minecraft installation and opens it using the system launch API.").color(p.muted));
                    ui.add_space(10.0);
                    if ui.add_sized([190.0, 46.0], egui::Button::new(RichText::new("▶  LAUNCH MINECRAFT").strong()).fill(p.accent)).clicked() {
                        self.launch_minecraft();
                    }
                });
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.label(RichText::new("❄").size(72.0).color(p.accent));
                });
            });
        });

        ui.add_space(12.0);
        ui.horizontal(|ui| {
            info_card(ui, p, "CLIENT", "Rust-native UI", "Screens and client state are owned by Ice.");
            info_card(ui, p, "CATALOGUE", "LeviMC v4", "Browse Android ARM64 client projects.");
            info_card(ui, p, "GAME", "Official install", "The game remains installed by you.");
        });
        ui.add_space(10.0);
        card(ui, p, |ui| {
            ui.label(RichText::new("CURRENT BUILD").strong());
            ui.label(RichText::new("1.0.0 Rust Alpha • Android ARM64").color(p.muted));
            ui.label(RichText::new("The new Rust client is being migrated feature-by-feature. Pages that are not connected yet are marked honestly below.").color(p.muted));
        });
    }

    fn show_modules(&mut self, ui: &mut egui::Ui, p: Palette) {
        page_heading(ui, p, "Modules", "The Ice feature catalogue and local UI preferences.");
        card(ui, p, |ui| {
            ui.label(RichText::new("Preview switches only").strong().color(p.accent));
            ui.label(RichText::new("These settings are stored by Ice, but they do not change Minecraft yet. In-game effects need Ice's own Bedrock integration and testing.").color(p.muted));
        });
        ui.add_space(10.0);
        ui.horizontal(|ui| {
            ui.label("Search");
            ui.add_sized([220.0, 30.0], egui::TextEdit::singleline(&mut self.module_query).hint_text("Find a module…"));
            egui::ComboBox::from_id_salt("module_category")
                .selected_text(&self.selected_category)
                .show_ui(ui, |ui| {
                    for category in ["All", "Core", "HUD", "PvP & Controls", "Visuals", "Performance", "Replay & Media", "Training & Stats", "Utility", "Reliability"] {
                        ui.selectable_value(&mut self.selected_category, category.to_owned(), category);
                    }
                });
        });
        ui.add_space(8.0);

        egui::ScrollArea::vertical().show(ui, |ui| {
            let query = self.module_query.to_lowercase();
            let matches: Vec<_> = MODULES.iter().filter(|(category, id, name, description)| {
                (self.selected_category == "All" || self.selected_category == *category)
                    && (query.is_empty()
                        || name.to_lowercase().contains(&query)
                        || description.to_lowercase().contains(&query)
                        || id.contains(&query))
            }).collect();

            for item in matches.chunks(2) {
                ui.horizontal(|ui| {
                    for (category, id, name, description) in item {
                        card(ui, p, |ui| {
                            ui.set_min_width(220.0);
                            ui.label(RichText::new(*category).small().color(p.accent));
                            ui.label(RichText::new(*name).strong());
                            ui.label(RichText::new(*description).small().color(p.muted));
                            let enabled = self.saved.module_enabled.entry((*id).to_string()).or_insert(false);
                            ui.checkbox(enabled, "Save preview preference");
                        });
                    }
                });
                ui.add_space(7.0);
            }
            ui.label(RichText::new(format!("{} catalogue entries", matches.len())).small().color(p.muted));
        });
    }

    fn show_catalog(&mut self, ui: &mut egui::Ui, ctx: &egui::Context, p: Palette) {
        page_heading(ui, p, "LeviMC", "A native Ice page for the public LeviMC v4 catalogue.");
        ui.horizontal(|ui| {
            let mut refresh = false;
            if ui.button("↻  Refresh").clicked() { refresh = true; }
            if let Ok(mut state) = self.catalog.lock() {
                ui.add_sized([230.0, 30.0], egui::TextEdit::singleline(&mut state.query).hint_text("Search projects…"));
                ui.checkbox(&mut state.android_only, "Android ARM64 client only");
                egui::ComboBox::from_id_salt("catalog_sort")
                    .selected_text(if state.popular { "Popular" } else { "Recently updated" })
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut state.popular, true, "Popular");
                        ui.selectable_value(&mut state.popular, false, "Recently updated");
                    });
            }
            if refresh { self.catalog_started = false; self.refresh_catalog(ctx); }
        });
        ui.add_space(8.0);

        let Ok(state) = self.catalog.lock() else { return; };
        if state.loading {
            ui.spinner();
            ui.label(&state.notice);
            return;
        }
        if !state.notice.is_empty() {
            ui.label(RichText::new(&state.notice).small().color(p.muted));
        }

        let query = state.query.to_lowercase();
        let mut entries: Vec<&ModEntry> = state.entries.iter().filter(|entry| {
            if state.android_only && (!entry.platform.iter().any(|v| v == "android-arm64")
                || !entry.side.iter().any(|v| v == "client")) {
                return false;
            }
            if query.is_empty() { return true; }
            let haystack = format!("{} {} {} {} {} {}", entry.name, entry.id, entry.description,
                entry.owner, entry.platform.join(" "), entry.tags.join(" ")).to_lowercase();
            query.split_whitespace().all(|token| haystack.contains(token))
        }).collect();

        if state.popular {
            entries.sort_by(|a, b| b.downloads.cmp(&a.downloads).then_with(|| b.stars.cmp(&a.stars)));
        } else {
            entries.sort_by(|a, b| b.updated.cmp(&a.updated).then_with(|| b.downloads.cmp(&a.downloads)));
        }

        ui.label(RichText::new(format!("{} projects", entries.len())).strong());
        egui::ScrollArea::vertical().show(ui, |ui| {
            for entry in entries {
                card(ui, p, |ui| {
                    ui.horizontal(|ui| {
                        ui.vertical(|ui| {
                            ui.label(RichText::new(&entry.name).strong().size(17.0));
                            ui.label(RichText::new(format!("{}  •  {}", entry.owner, entry.id)).small().color(p.accent));
                        });
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            ui.label(RichText::new(format!("↓ {}   ★ {}", entry.downloads, entry.stars)).small().color(p.muted));
                        });
                    });
                    ui.label(RichText::new(&entry.description).color(p.muted));
                    ui.label(RichText::new(format!("Platforms: {}   •   Sides: {}",
                        if entry.platform.is_empty() { "Not declared".to_owned() } else { entry.platform.join(", ") },
                        if entry.side.is_empty() { "Not declared".to_owned() } else { entry.side.join(", ") }
                    )).small().color(p.muted));
                });
                ui.add_space(6.0);
            }
        });
    }

    fn show_accounts(&mut self, ui: &mut egui::Ui, p: Palette) {
        page_heading(ui, p, "Accounts", "Secure Microsoft device-code sign-in.");
        card(ui, p, |ui| {
            ui.label(RichText::new("Microsoft sign-in is being ported to Rust").strong().size(19.0));
            ui.label(RichText::new("The previous Java authentication layer has been removed. Ice will use a device-code flow and will never ask you to type your Microsoft password into Ice.").color(p.muted));
            ui.label(RichText::new("No account is connected in this Rust alpha.").color(p.accent));
        });
    }

    fn show_themes(&mut self, ui: &mut egui::Ui, p: Palette) {
        page_heading(ui, p, "Theme Studio", "Twenty Ice-owned palettes. Your choice is saved locally.");
        egui::ScrollArea::vertical().show(ui, |ui| {
            for row in (0..20).collect::<Vec<_>>().chunks(4) {
                ui.horizontal(|ui| {
                    for index in row {
                        let theme = palette(*index);
                        let selected = self.saved.theme_index == *index;
                        let fill = if selected { theme.accent.gamma_multiply(0.30) } else { theme.panel };
                        let response = egui::Frame::new()
                            .fill(fill)
                            .stroke(Stroke::new(if selected { 2.0 } else { 1.0 }, theme.stroke))
                            .corner_radius(CornerRadius::same(14))
                            .inner_margin(12)
                            .show(ui, |ui| {
                                ui.set_min_size(Vec2::new(130.0, 64.0));
                                ui.label(RichText::new("❄").size(21.0).color(theme.accent));
                                ui.label(RichText::new(theme.name).strong().small());
                            });
                        if response.response.interact(egui::Sense::click()).clicked() {
                            self.saved.theme_index = *index;
                        }
                    }
                });
                ui.add_space(8.0);
            }
        });
        ui.label(RichText::new(format!("Selected: {}", p.name)).small().color(p.muted));
    }

    fn show_files(&mut self, ui: &mut egui::Ui, p: Palette) {
        page_heading(ui, p, "Files", "Worlds, resource packs, behavior packs and LeviPacks.");
        card(ui, p, |ui| {
            ui.label(RichText::new("Android file access is being rewritten in Rust").strong().size(19.0));
            ui.label(RichText::new("The new Files page will use Android's document picker through Ice's own platform bridge. The old Java file manager and archive code are no longer part of this build.").color(p.muted));
            ui.label(RichText::new("Imports and exports are not enabled in this alpha.").color(p.accent));
        });
    }

    fn show_settings(&mut self, ui: &mut egui::Ui, p: Palette) {
        page_heading(ui, p, "Settings", "Preferences for the Ice launcher.");
        card(ui, p, |ui| {
            ui.checkbox(&mut self.saved.haptics, "UI haptic feedback preference");
            ui.checkbox(&mut self.saved.keep_awake, "Keep the screen awake");
            ui.label(RichText::new("Theme and module preview settings are saved through Ice's Rust app state. Android-specific actions will be connected through the small platform bridge.").small().color(p.muted));
        });
    }

    fn show_about(&mut self, ui: &mut egui::Ui, p: Palette) {
        page_heading(ui, p, "About Ice Client", "A fresh Android-first Minecraft Bedrock companion.");
        card(ui, p, |ui| {
            ui.label(RichText::new("ICE CLIENT").size(23.0).strong().color(p.accent));
            ui.label("Version 1.0.0 Rust Alpha");
            ui.label(RichText::new("The launcher UI, navigation, themes, module catalogue, LeviMC feed and game-launch request are Ice-owned Rust code.").color(p.muted));
            ui.label(RichText::new("No launcher runtime from LeviLauncher or another Minecraft client is bundled.").color(p.muted));
        });
        ui.add_space(10.0);
        card(ui, p, |ui| {
            ui.label(RichText::new("Important runtime note").strong());
            ui.label(RichText::new("Play opens the official Minecraft app installed on Android. It does not embed Minecraft inside Ice. In-game modules, Microsoft/Xbox session storage, file imports and pack installation need their own Ice implementations before they can be marked working.").color(p.muted));
        });
    }
}

impl eframe::App for IceClientApp {
    fn save(&mut self, storage: &mut dyn eframe::Storage) {
        eframe::set_value(storage, eframe::APP_KEY, &self.saved);
    }

    fn ui(&mut self, ui: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let ctx = ui.ctx().clone();
        self.apply_theme(&ctx);
        if self.saved.page == Page::LeviMc && !self.catalog_started {
            self.begin_catalog_load(&ctx);
        }
        let p = palette(self.saved.theme_index);

        egui::Panel::top("ice_header")
            .exact_size(66.0)
            .frame(egui::Frame::new().fill(p.background).inner_margin(egui::Margin::symmetric(16, 8)))
            .show(ui, |ui| {
                ui.horizontal_centered(|ui| {
                    ui.label(RichText::new("❄").size(31.0).strong().color(p.accent));
                    ui.vertical(|ui| {
                        ui.label(RichText::new("Ice Client").size(21.0).strong());
                        ui.label(RichText::new("PLAY  •  OPTIMIZE  •  ENJOY").size(9.0).color(p.muted));
                    });
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        ui.label(RichText::new(self.status_text()).small().color(p.muted));
                        ui.add_space(8.0);
                        ui.label(RichText::new("v1.0.0 Rust Alpha").small().color(p.accent));
                    });
                });
            });

        egui::Panel::left("ice_navigation")
            .exact_size(158.0)
            .resizable(false)
            .frame(egui::Frame::new().fill(p.background).inner_margin(egui::Margin::symmetric(10, 8)))
            .show(ui, |ui| {
                ui.add_space(5.0);
                for page in Page::ALL {
                    let selected = self.saved.page == page;
                    let fill = if selected { p.accent.gamma_multiply(0.27) } else { p.panel };
                    let text = RichText::new(format!("{}   {}", page.glyph(), page.title()))
                        .strong()
                        .color(if selected { p.accent } else { Color32::from_rgb(226, 236, 249) });
                    if ui.add_sized([ui.available_width(), 39.0],
                        egui::Button::new(text).fill(fill).stroke(Stroke::new(1.0, if selected { p.accent } else { p.stroke }))
                    ).clicked() {
                        self.saved.page = page;
                    }
                    ui.add_space(5.0);
                }
                ui.with_layout(Layout::bottom_up(Align::Center), |ui| {
                    ui.label(RichText::new("ICE CLIENT").size(9.0).strong().color(p.muted));
                    ui.label(RichText::new("Android ARM64").size(9.0).color(p.muted));
                });
            });

        egui::CentralPanel::default()
            .frame(egui::Frame::new().fill(p.background).inner_margin(egui::Margin::symmetric(12, 8)))
            .show(ui, |ui| {
                egui::ScrollArea::vertical().show(ui, |ui| {
                    match self.saved.page {
                        Page::Home => self.show_home(ui, p),
                        Page::Modules => self.show_modules(ui, p),
                        Page::LeviMc => self.show_catalog(ui, &ctx, p),
                        Page::Accounts => self.show_accounts(ui, p),
                        Page::Themes => self.show_themes(ui, p),
                        Page::Files => self.show_files(ui, p),
                        Page::Settings => self.show_settings(ui, p),
                        Page::About => self.show_about(ui, p),
                    }
                });
            });
    }
}

fn card<R>(ui: &mut egui::Ui, p: Palette, contents: impl FnOnce(&mut egui::Ui) -> R) -> R {
    egui::Frame::new()
        .fill(p.panel)
        .stroke(Stroke::new(1.0, p.stroke))
        .corner_radius(CornerRadius::same(16))
        .inner_margin(egui::Margin::same(15))
        .show(ui, contents)
        .inner
}

fn page_heading(ui: &mut egui::Ui, p: Palette, title: &str, subtitle: &str) {
    ui.label(RichText::new(title.to_uppercase()).size(25.0).strong().color(p.accent));
    ui.label(RichText::new(subtitle).color(p.muted));
    ui.add_space(12.0);
}

fn info_card(ui: &mut egui::Ui, p: Palette, label: &str, value: &str, detail: &str) {
    card(ui, p, |ui| {
        ui.set_min_width(142.0);
        ui.label(RichText::new(label).size(9.0).strong().color(p.accent));
        ui.label(RichText::new(value).strong());
        ui.label(RichText::new(detail).small().color(p.muted));
    });
}

fn load_catalog(cache: Option<&Path>) -> Result<(Vec<ModEntry>, bool, String), String> {
    let client = reqwest::blocking::Client::builder()
        .connect_timeout(Duration::from_secs(12))
        .timeout(Duration::from_secs(18))
        .user_agent("IceClient-Android/1.0.0")
        .build()
        .map_err(|e| format!("Could not create the LeviMC connection: {e}"))?;

    let network_result = (|| -> Result<(Vec<ModEntry>, Vec<u8>), String> {
        let response = client.get(LEVIMC_INDEX_URL)
            .header(reqwest::header::ACCEPT, "application/json")
            .send()
            .map_err(|e| format!("Could not reach LeviMC: {e}"))?
            .error_for_status()
            .map_err(|e| format!("LeviMC returned an HTTP error: {e}"))?;

        if response.content_length().is_some_and(|len| len as usize > MAX_INDEX_BYTES) {
            return Err("The LeviMC index is larger than the 6 MB safety limit.".to_owned());
        }
        let bytes = response.bytes()
            .map_err(|e| format!("Could not read the LeviMC index: {e}"))?
            .to_vec();
        if bytes.len() > MAX_INDEX_BYTES {
            return Err("The LeviMC index is larger than the 6 MB safety limit.".to_owned());
        }
        let root: CatalogRoot = serde_json::from_slice(&bytes)
            .map_err(|_| "LeviMC returned invalid catalogue JSON.".to_owned())?;
        if root.mods.is_empty() {
            return Err("LeviMC did not return any catalogue projects.".to_owned());
        }
        Ok((root.mods, bytes))
    })();

    match network_result {
        Ok((entries, bytes)) => {
            if let Some(path) = cache {
                if let Some(parent) = path.parent() {
                    let _ = fs::create_dir_all(parent);
                }
                let temporary = path.with_extension("tmp");
                if fs::write(&temporary, &bytes).is_ok() {
                    let _ = fs::rename(&temporary, path);
                }
            }
            Ok((entries, false, "Catalogue updated from LeviMC.".to_owned()))
        }
        Err(network_error) => {
            if let Some(path) = cache {
                if let Ok(bytes) = fs::read(path) {
                    if bytes.len() <= MAX_INDEX_BYTES {
                        if let Ok(root) = serde_json::from_slice::<CatalogRoot>(&bytes) {
                            if !root.mods.is_empty() {
                                return Ok((root.mods, true, network_error));
                            }
                        }
                    }
                }
            }
            Err(network_error)
        }
    }
}

#[cfg(target_os = "android")]
fn launch_official_minecraft(app: &AndroidApp) -> String {
    // SAFETY: AndroidApp exposes the live JavaVM pointer for this Activity.
    let vm = unsafe { JavaVM::from_raw(app.vm_as_ptr().cast()) };
    let activity_ptr = app.activity_as_ptr() as jni::sys::jobject;

    let result = vm.attach_current_thread(|env| -> jni::errors::Result<String> {
        let activity = unsafe { env.as_cast_raw::<JObject>(&activity_ptr)? };
        let package_manager = env.call_method(
            activity.as_ref(),
            jni_str!("getPackageManager"),
            jni_sig!("()Landroid/content/pm/PackageManager;"),
            &[],
        )?.l()?;

        for (package, label) in [
            ("com.mojang.minecraftpe", "Minecraft Bedrock"),
            ("com.mojang.minecraftpreview", "Minecraft Preview"),
        ] {
            let package_name = env.new_string(package)?;
            let intent = env.call_method(
                &package_manager,
                jni_str!("getLaunchIntentForPackage"),
                jni_sig!("(Ljava/lang/String;)Landroid/content/Intent;"),
                &[JValue::Object(&package_name)],
            )?.l()?;

            if !intent.is_null() {
                env.call_method(
                    &intent,
                    jni_str!("addFlags"),
                    jni_sig!("(I)Landroid/content/Intent;"),
                    &[JValue::Int(0x10000000)],
                )?;
                env.call_method(
                    activity.as_ref(),
                    jni_str!("startActivity"),
                    jni_sig!("(Landroid/content/Intent;)V"),
                    &[JValue::Object(&intent)],
                )?;
                return Ok(format!("Opening {label}…"));
            }
        }
        Ok("Minecraft is not installed. Install the official app first.".to_owned())
    });

    result.unwrap_or_else(|error| format!("Could not start Minecraft: {error}"))
}

#[cfg(not(target_os = "android"))]
fn launch_official_minecraft(_app: &AndroidApp) -> String {
    "Game launching is only available on Android.".to_owned()
}

#[cfg(target_os = "android")]
#[no_mangle]
fn android_main(app: AndroidApp) {
    android_logger::init_once(
        android_logger::Config::default().with_max_level(log::LevelFilter::Info),
    );

    let ui_app = app.clone();
    let options = eframe::NativeOptions {
        android_app: Some(app),
        ..Default::default()
    };

    if let Err(error) = eframe::run_native(
        "Ice Client",
        options,
        Box::new(move |cc| Ok(Box::new(IceClientApp::new(cc, Some(ui_app.clone()))))),
    ) {
        log::error!("Ice Client Rust UI stopped: {error}");
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn theme_catalog_contains_twenty_presets() {
        let names = (0..20).map(|index| palette(index).name).collect::<Vec<_>>();
        assert_eq!(names.len(), 20);
        assert!(names.contains(&"Liquid Glass"));
        assert!(names.contains(&"Ice"));
    }

    #[test]
    fn page_catalog_contains_expected_sections() {
        let labels = Page::ALL.map(Page::title);
        assert!(labels.contains(&"Home"));
        assert!(labels.contains(&"LeviMC"));
        assert!(labels.contains(&"Files"));
    }
}
