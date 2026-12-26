# Ice Client feature roadmap

## Clean-room checkpoint (2026-12-25)

The new ice-cleanroom-android branch contains an original Android app shell, navigation, theme studio, and demo-only module catalogue. Liquid Glass is the default theme. The 20 presets are Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald, Netherite, Liquid Glass, Crimson, Aurora, Ender, Nether, Sakura, Abyss, Amethyst, Desert, Cyber, Galaxy, Void and Prism.

The Android shell now preserves its header/navigation hierarchy during normal page changes and redraws only the page body. The Bedrock runtime, game/session adapter, real in-game modules, and device testing are not implemented yet. The ARM64 Rust JNI core currently validates imported archives with bounded decompression and path checks; it is not the Bedrock engine. This roadmap is a target specification, not a claim that features are complete.

## Rust native core

- ARM64 Rust `cdylib` loaded through JNI.
- Bounded ZIP inspection rejects malformed archives, path traversal, excessive entry counts and expanded data over the configured limit.
- Import processing runs off the UI thread, with a Java fallback where the Rust library is unavailable.
- Future Bedrock/runtime and performance-critical workloads can move into Rust after profiling; no in-game FPS benefit is claimed yet.

## Core

- ★ In-game mod menu with a floating button, search, and toggles
- ★ HUD editor: move, resize, opacity, and snap
- ★ Save/load configurations and profiles
- Themes, accent colour, theme maker with preview
- Shareable layout codes
- Separate PvP, survival, and recording layouts
- Settings backup and restore

## HUD

- ★ FPS, ping, CPS, and keystrokes
- ★ Armour, durability, and potion effects
- ★ Coordinates and direction
- Clock, battery, memory, and speed
- Server IP, session timer, stopwatch, and countdown
- Item, potion, block, and arrow counters
- Inventory and armour preview, held-item information
- Combo counter, reach display, and target HUD
- Compass bar, biome, day counter, and light level
- TPS estimate, ping graph, and frame-time graph
- Custom scoreboard, boss bar, and tab list
- Pack and music display

## PvP and controls

- ★ Toggle sprint and sneak
- ★ Custom crosshair
- ★ Touch button editor and sensitivity
- Zoom and quick perspective switch
- Hit colour, hit particles, hit and kill sounds
- Haptic feedback
- Hotbar lock and drop protection
- Gyro aiming and joystick settings
- Hitboxes, freelook, snap look, and null movement (subject to server rules)

## Visuals

- ★ Low fire, low shield, and no hurt camera
- Fullbright (subject to server rules)
- Block outline and chunk borders
- Time, weather, and sky changer
- View model, hide hand, or hide HUD
- Motion blur, damage tint, item physics, and small totem pop
- Clear water and lava, custom hotbar
- Nametag tweaks, swing animations, and capes

## Performance

- ★ Particle reducer
- ★ FPS limiter and render-distance presets
- Fog, cloud, shadow, and sky toggles
- Entity and block-entity culling
- Auto FPS mode and device benchmark
- Battery saver and overheating warning
- Per-server profiles

## Replay and media

- Screenshots, gallery, and screen recording
- Replay mode with hideable controls
- Camera paths, slow motion, and bookmarks
- 30-second instant clip, auto clip on kills/wins
- Trimmer and vertical export

## Training and stats

- Post-match report, personal bests, and graphs
- Playtime and match stats
- Aim, block-placing, and bridging drills

## Utility

- Waypoints and death location
- Server quick-join and auto reconnect
- Chat timestamps, history, filter, and mention alerts
- Text macros and command hotkeys (chat only)
- Auto GG (subject to server rules)
- Nick hider and streamer mode
- Pack and skin switcher

## Reliability

- Crash log viewer and safe mode
- Automatically disable crashing modules
- Update compatibility warnings
- Server-rule presets

## LeviPack and LeviMC integration

- ★ Native LeviMC catalogue screen backed by the official v4 JSON API, including offline cache, search, popularity/recent sorting, ARM64/client filters and package detail cards.
- ★ Enabled and path-validated deletion for imported resource packs, behavior packs and LeviPacks.
- The Play action no longer opens the standalone Minecraft app; it reports that the embedded runtime is still pending.

- ★ Open the user's official installed Minecraft Bedrock/Preview app from Home (separate-app launch, not an embedded Ice runtime).
- ★ LeviMC hub page links to the official catalogue, Android launcher guide and Android native-mod tutorial.
- Inspect .levipack, .mcmod, .mcmodpack and ZIP archives without executing content; recognize Android Preloader manifests/config schemas, validate ARM64 ELF entry headers and read basic lip.toml package metadata.
- Full lip-compatible dependency resolution/install, instance-specific file placement, Android Preloader integration and in-process mod loading remain future work.

- Import Android ARM64 .levipack, .mcmod, .zip, and .so native mods into the selected Minecraft instance.
- Validate each archive before installation and reject path traversal or missing native entries.
- Show installed native mods and load enabled mods through the Android Preloader at game start.
- Provide a LeviMC section with client-side catalogue results for the selected Minecraft version.
- Verify that a downloaded native package declares a client build for android-arm64; reject non-ARM64 ELF entries at import.
- Keep Windows .dll / LeviLamina builds out of Android installs; they are not Android native mods.
- Later: add the full lip-compatible package manager so Ice can inspect lip.toml, resolve dependencies, select Android ARM64 variants, and install complete modpacks.

## Release and testing rules

- First release targets Android ARM64 and the selected stable Bedrock version.
- A module is not called working until it appears in the UI, can be enabled/disabled, persists its setting, and is tested in-game.
- Performance claims must include repeatable in-world measurements on the target phone.
- Features that may violate a server's rules must be clearly marked and disabled by default.
