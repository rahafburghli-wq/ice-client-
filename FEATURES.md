# ICE CLIENT FEATURE LIST

★ = first release

## CORE
★ Mod menu with button, search and toggles
★ HUD editor (move, resize, opacity, snap)
★ Config save/load and profiles
- Themes, accent colour, theme maker with preview
- Shareable layout codes
- Separate PvP, survival and recording layouts
- Settings backup and restore

## HUD
★ FPS, ping, CPS, keystrokes
★ Armour, durability, potion effects
★ Coordinates and direction
- Clock, battery, memory, speed
- Server IP, session timer, stopwatch, countdown
- Item, potion, block and arrow counters
- Inventory and armour preview, held item info
- Combo counter, reach display, target HUD
- Compass bar, biome, day counter, light level
- TPS estimate, ping graph, frame time graph
- Custom scoreboard, boss bar, tab list
- Pack and music display

## PVP AND CONTROLS
★ Toggle sprint and sneak
★ Custom crosshair
★ Touch button editor and sensitivity
- Zoom, quick perspective switch
- Hit colour, hit particles, hit and kill sounds
- Haptic feedback
- Hotbar lock, drop protection
- Gyro aiming, joystick settings
- Hitboxes, freelook, snap look, null movement (check server rules)

## VISUALS
★ Low fire, low shield, no hurt cam
- Fullbright (check server rules)
- Block outline, chunk borders
- Time, weather and sky changer
- View model, hide hand or HUD
- Motion blur, damage tint, item physics, small totem pop
- Clear water and lava, custom hotbar
- Nametag tweaks, swing animations, capes

## PERFORMANCE
★ Particle reducer
★ FPS limiter, render distance presets
- Fog, cloud, shadow and sky toggles
- Entity and block-entity culling
- Auto FPS mode, device benchmark
- Battery saver, overheating warning
- Per-server profiles

## REPLAY AND MEDIA
- Screenshots, gallery, screen recording
- Replay mode with hideable controls
- Camera paths, slow motion, bookmarks
- 30-second instant clip, auto clip on kills/wins
- Trimmer, vertical export

## TRAINING AND STATS
- Post-match report, personal bests, graphs
- Playtime and match stats
- Aim, block-placing and bridging drills

## UTILITY
- Waypoints, death location
- Server quick-join, auto reconnect
- Chat timestamps, history, filter, mention alerts
- Text macros and command hotkeys (chat only)
- Auto GG (check server rules)
- Nick hider, streamer mode
- Pack and skin switcher

## RELIABILITY
- Crash log viewer, safe mode
- Auto-disable crashing modules
- Update compatibility warnings
- Server-rule presets



---

## Implementation status

This is the complete requested roadmap. A ★ means required for the first public release; it does not mean already completed.

### Implemented in the current source (build/device verification still required)
- Ice-authored Home, Mods, HUD, Packs, Theme Studio and Settings navigation.
- Seven persistent theme presets (Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite) with local UI preview; custom theme creation is still not implemented.
- IceHomeUi is decoupled from the inherited launcher Activity and mod model via the IceLauncherHost interface and IceModInfo view model; the current Activity itself is still inherited and is not yet a fully standalone launcher.
- Ice-owned installed-mod list with search and per-mod enable/disable for the selected Bedrock instance.
- Android .levipack document picker/importer with archive path checks, manifest/version checks, ARM64 ELF validation, staging and instance-scoped install.
- Floating in-game ICE button, searchable module list, toggle UI and IN DEV states for unfinished modules.
- Ice native Preloader Core with a custom crosshair module, persistent size/opacity/snap settings and HUD draw commands.
- Java fallback crosshair if the native Core module is not available.
- Crosshair HUD editing (drag position, size, opacity and centre snap), plus PvP/Survival/Recording profile save/load for the crosshair settings.

### First-release work still outstanding
- Complete, reusable Ice module registry with general module configuration and profiles (the in-game menu exists, but only Custom Crosshair is functional).
- Full HUD editor for arbitrary widgets, not only the crosshair.
- Live FPS, ping, CPS, keystrokes, armour, durability, potion, coordinates and direction readers/renderers.
- Toggle sprint/sneak and touch button editor/sensitivity controls.
- Low fire, low shield and no hurt camera.
- Particle reducer, FPS limiter and render-distance presets.

### Not yet implemented
All non-star features in the roadmap remain planned, including replay/media, training/stats, advanced visuals, advanced HUD widgets, server utilities and reliability automation.

### Release gate
No module is labelled complete just because a menu switch exists. It must have a real Bedrock runtime adapter, persist its settings where applicable, handle enable/disable safely, and pass an in-game test on the supported Minecraft version. The current CI build is a development check and does not replace testing on a physical Android device and multiplayer/singleplayer worlds.
