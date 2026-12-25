package com.iceclient.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The full Ice feature catalogue. Entries are visible in the client now, but
 * Bedrock-dependent entries stay clearly locked until an Ice-owned game runtime
 * and the corresponding in-game implementation have been built and tested.
 */
public final class IceModuleCatalog {
    private IceModuleCatalog() {}

    public static final List<IceModule> ALL;
    public static final List<String> CATEGORIES;

    static {
        List<IceModule> modules = new ArrayList<>();
        add(modules, "Core", new String[][]{
            {"mod-menu", "Module menu", "Searchable in-game module panel with categories and per-module controls."},
            {"hud-editor", "HUD editor", "Move, resize, change opacity and snap HUD elements to a grid."},
            {"config-profiles", "Config profiles", "Save, load and switch between client configurations."},
            {"layout-codes", "Shareable layout codes", "Export and import shareable HUD layout codes."},
            {"gameplay-layouts", "Gameplay layouts", "Separate PvP, survival and recording configurations."},
            {"settings-backup", "Settings backup", "Back up and restore client settings and profiles."}
        });
        add(modules, "HUD", new String[][]{
            {"fps-counter", "FPS counter", "Display live frames per second."},
            {"ping-display", "Ping display", "Show connection latency while connected to a server."},
            {"cps-counter", "CPS counter", "Count clicks per second."},
            {"keystrokes", "Keystrokes", "Show movement and action input."},
            {"armor-hud", "Armour HUD", "Show equipped armour and durability."},
            {"durability-hud", "Durability HUD", "Track held and equipped item durability."},
            {"potion-hud", "Potion effects", "Show active effects and remaining duration."},
            {"coordinates", "Coordinates", "Display player coordinates."},
            {"direction", "Direction", "Show the direction the player is facing."},
            {"clock", "Clock", "Display a configurable clock."},
            {"battery", "Battery", "Show device battery level."},
            {"memory", "Memory", "Show client memory usage."},
            {"movement-speed", "Movement speed", "Display player movement speed."},
            {"server-address", "Server address", "Show the current server address."},
            {"session-timer", "Session timer", "Track time in the current session."},
            {"stopwatch", "Stopwatch", "A controllable in-game stopwatch."},
            {"countdown", "Countdown", "A configurable countdown timer."},
            {"item-counter", "Item counter", "Count selected inventory items."},
            {"potion-counter", "Potion counter", "Count remaining potions."},
            {"block-counter", "Block counter", "Count selected building blocks."},
            {"arrow-counter", "Arrow counter", "Count available arrows."},
            {"inventory-preview", "Inventory preview", "Display an inventory preview."},
            {"held-item", "Held item info", "Show information about the selected item."},
            {"combo-counter", "Combo counter", "Track consecutive hits."},
            {"reach-display", "Reach display", "Measure interaction reach."},
            {"target-hud", "Target HUD", "Show information about the current target."},
            {"compass-bar", "Compass bar", "Display a compact compass."},
            {"biome-display", "Biome", "Show the current biome."},
            {"day-counter", "Day counter", "Display the current world day."},
            {"light-level", "Light level", "Show local block light level."},
            {"tps-estimate", "TPS estimate", "Estimate server tick rate."},
            {"ping-graph", "Ping graph", "Graph recent connection latency."},
            {"frame-time-graph", "Frame-time graph", "Graph frame pacing and frame time."},
            {"scoreboard", "Custom scoreboard", "Customize scoreboard presentation."},
            {"boss-bar", "Boss bar", "Customize boss-bar display."},
            {"tab-list", "Tab list", "Customize player list presentation."},
            {"pack-display", "Pack display", "Show the active resource pack."},
            {"music-display", "Music display", "Show current music information."}
        });
        add(modules, "PvP & Controls", new String[][]{
            {"toggle-sprint", "Toggle sprint", "Toggle sprint without holding the movement input."},
            {"toggle-sneak", "Toggle sneak", "Toggle sneak without holding the movement input."},
            {"custom-crosshair", "Custom crosshair", "Configure the crosshair shape, size and opacity."},
            {"touch-editor", "Touch button editor", "Move and resize touch controls."},
            {"sensitivity", "Sensitivity profiles", "Save touch sensitivity presets."},
            {"zoom", "Zoom", "Configurable view zoom."},
            {"quick-perspective", "Quick perspective", "Switch camera perspective with a shortcut."},
            {"hit-colour", "Hit colour", "Change hit feedback colour."},
            {"hit-particles", "Hit particles", "Customize hit particles."},
            {"combat-sounds", "Hit and kill sounds", "Configure local combat feedback sounds."},
            {"haptics", "Haptic feedback", "Configure supported touch feedback."},
            {"hotbar-lock", "Hotbar lock", "Prevent accidental hotbar changes."},
            {"drop-protection", "Drop protection", "Reduce accidental item dropping."},
            {"gyro-aim", "Gyro aiming", "Use device motion for aiming."},
            {"joystick-settings", "Joystick settings", "Customize movement joystick response."},
            {"hitboxes", "Hitboxes", "Display target hitboxes where permitted."},
            {"freelook", "Freelook", "Move the camera independently of player direction."},
            {"snap-look", "Snap look", "Snap camera direction to preset angles."},
            {"null-movement", "Null movement", "Advanced movement input mode; check server rules."}
        });
        add(modules, "Visuals", new String[][]{
            {"low-fire", "Low fire", "Reduce the first-person fire overlay."},
            {"low-shield", "Low shield", "Reduce the shield obstruction."},
            {"no-hurt-camera", "No hurt camera", "Reduce camera movement from damage."},
            {"fullbright", "Fullbright", "Adjust darkness visibility; check server rules."},
            {"block-outline", "Block outline", "Customize block selection outline."},
            {"chunk-borders", "Chunk borders", "Display chunk boundaries."},
            {"time-changer", "Time changer", "Change local world time presentation."},
            {"weather-changer", "Weather changer", "Change local weather presentation."},
            {"sky-changer", "Sky changer", "Customize the sky appearance."},
            {"view-model", "View model", "Adjust first-person item positioning."},
            {"hide-hand", "Hide hand", "Hide the first-person hand."},
            {"hide-hud", "Hide HUD", "Hide selected HUD elements."},
            {"motion-blur", "Motion blur", "Configure motion blur."},
            {"damage-tint", "Damage tint", "Customize the damage screen tint."},
            {"item-physics", "Item physics", "Customize dropped-item presentation."},
            {"small-totem", "Small totem pop", "Reduce totem activation visual size."},
            {"clear-water", "Clear water", "Customize water clarity."},
            {"clear-lava", "Clear lava", "Customize lava visibility."},
            {"custom-hotbar", "Custom hotbar", "Customize hotbar layout and appearance."},
            {"nametag-tweaks", "Nametag tweaks", "Customize player name tags."},
            {"swing-animations", "Swing animations", "Customize first-person swing animation."},
            {"capes", "Capes", "Display compatible cosmetic capes."}
        });
        add(modules, "Performance", new String[][]{
            {"particle-reducer", "Particle reducer", "Reduce particle rendering workload."},
            {"fps-limiter", "FPS limiter", "Set a target frame-rate limit."},
            {"render-distance", "Render distance presets", "Choose supported render-distance presets."},
            {"fog-toggle", "Fog control", "Configure fog rendering."},
            {"cloud-toggle", "Cloud control", "Configure cloud rendering."},
            {"shadow-toggle", "Shadow control", "Configure shadow rendering."},
            {"sky-toggle", "Sky rendering", "Configure sky rendering workload."},
            {"entity-culling", "Entity culling", "Skip entities that cannot be seen."},
            {"block-entity-culling", "Block-entity culling", "Skip hidden block entities."},
            {"auto-fps", "Auto FPS mode", "Adjust supported settings based on workload."},
            {"device-benchmark", "Device benchmark", "Run a repeatable client-side performance test."},
            {"battery-saver", "Battery saver", "Apply a lower-power client profile."},
            {"thermal-warning", "Overheating warning", "Warn when Android reports thermal pressure."},
            {"server-profiles", "Per-server profiles", "Apply separate configurations per server."}
        });
        add(modules, "Replay & Media", new String[][]{
            {"screenshots", "Screenshots", "Capture screenshots from supported game frames."},
            {"gallery", "Gallery", "Browse saved captures."},
            {"screen-recording", "Screen recording", "Record gameplay with Android media APIs."},
            {"replay-mode", "Replay mode", "Review captured gameplay with hideable controls."},
            {"camera-paths", "Camera paths", "Create camera paths for supported replay data."},
            {"slow-motion", "Slow motion", "Review replay clips at reduced speed."},
            {"bookmarks", "Replay bookmarks", "Bookmark key moments in a replay."},
            {"instant-clip", "30-second instant clip", "Save the previous 30 seconds of buffered capture."},
            {"auto-kill-clip", "Auto clip on kills or wins", "Mark supported match events for clipping."},
            {"clip-trimmer", "Clip trimmer", "Trim saved video clips."},
            {"vertical-export", "Vertical export", "Export clips in a vertical format."}
        });
        add(modules, "Training & Stats", new String[][]{
            {"match-report", "Post-match report", "Summarize supported match results."},
            {"personal-bests", "Personal bests", "Track training and match records."},
            {"stats-graphs", "Stats graphs", "Visualize saved performance statistics."},
            {"playtime", "Playtime", "Track time spent in supported sessions."},
            {"match-stats", "Match statistics", "Track match outcomes and metrics."},
            {"aim-drills", "Aim drills", "Practice aim in a local training environment."},
            {"block-placing-drills", "Block-placing drills", "Practice accurate block placement."},
            {"bridging-drills", "Bridging drills", "Practice bridging in a local training environment."}
        });
        add(modules, "Utility", new String[][]{
            {"waypoints", "Waypoints", "Save and navigate to marked locations."},
            {"death-location", "Death location", "Record the last known death location."},
            {"server-quick-join", "Server quick-join", "Save server shortcuts."},
            {"auto-reconnect", "Auto reconnect", "Reconnect after supported disconnects."},
            {"chat-timestamps", "Chat timestamps", "Add timestamps to chat messages."},
            {"chat-history", "Chat history", "Browse recent chat history."},
            {"chat-filter", "Chat filter", "Filter selected chat content."},
            {"mention-alerts", "Mention alerts", "Notify when selected names are mentioned."},
            {"text-macros", "Text macros", "Insert saved chat text."},
            {"command-hotkeys", "Command hotkeys", "Run configured chat commands."},
            {"auto-gg", "Auto GG", "Send configured post-match text; check server rules."},
            {"nick-hider", "Nick hider", "Hide selected identity text locally."},
            {"streamer-mode", "Streamer mode", "Hide selected private information on screen."},
            {"pack-switcher", "Pack switcher", "Switch compatible resource packs."},
            {"skin-switcher", "Skin switcher", "Open supported skin selection controls."}
        });
        add(modules, "Reliability", new String[][]{
            {"crash-log-viewer", "Crash log viewer", "Inspect Ice runtime and client error logs."},
            {"safe-mode", "Safe mode", "Start with optional Ice modules disabled."},
            {"auto-disable-crashing", "Auto-disable crashing modules", "Disable modules after repeated faults."},
            {"compatibility-warnings", "Compatibility warnings", "Warn about unsupported game versions or modules."},
            {"server-rule-presets", "Server-rule presets", "Disable rule-sensitive modules for selected servers."}
        });

        ALL = Collections.unmodifiableList(modules);
        Set<String> categories = new LinkedHashSet<>();
        categories.add("All");
        for (IceModule module : ALL) categories.add(module.category);
        CATEGORIES = Collections.unmodifiableList(new ArrayList<>(categories));
    }

    private static void add(List<IceModule> target, String category, String[][] entries) {
        for (String[] entry : entries) {
            target.add(new IceModule(entry[0], entry[1], category, entry[2], true));
        }
    }

    public static List<IceModule> filter(String category, String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        List<IceModule> filtered = new ArrayList<>();
        for (IceModule module : ALL) {
            boolean categoryMatches = category == null || category.equals("All") || module.category.equals(category);
            boolean textMatches = q.isEmpty()
                    || module.name.toLowerCase().contains(q)
                    || module.description.toLowerCase().contains(q)
                    || module.category.toLowerCase().contains(q);
            if (categoryMatches && textMatches) filtered.add(module);
        }
        return filtered;
    }
}
