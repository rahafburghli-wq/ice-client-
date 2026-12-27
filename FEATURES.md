# Ice Client feature roadmap

## Kotlin + C++ checkpoint (2026-12-27)

The ice-kotlin-cpp branch establishes a Kotlin Android Activity and a C++17 NDK library while preserving the existing Ice glassmorphism interface and Ice-owned screens through a temporary Java compatibility base. Rust and the external launcher runtime submodule are removed from this branch.

The current C++ workload validates ZIP central-directory metadata for imported archives. It is not Minecraft's engine, does not inject into another app, and does not provide an in-game FPS boost. The launcher currently opens an already-installed official Minecraft/Preview app as a separate Android application.

## In-game native integration

- Build Ice's own Android Preloader host and version-specific game Activity integration.
- Package Ice's actual Android native modules with the documented pl:: lifecycle.
- Implement hooks only inside the supported in-process Minecraft runtime.
- Connect Kotlin-persisted module settings to C++ module configuration.
- Add HUD rendering, menu registration, input/keybinds, and clean hook teardown.
- Verify every module in a real game session before marking it functional.

Android native mods use Preloader SDK APIs; Windows LeviLamina builds are a separate target and must not be placed in Android packages. Imported LeviPacks stay data-only until a compatible host is available.

## Core

- In-game mod menu with search, module toggles and clean enable/disable behavior.
- HUD editor: move, resize, opacity, and snap.
- Save/load configurations and profiles.
- Themes, accent colour, theme maker with preview.
- Shareable layout codes.
- Separate PvP, survival, and recording layouts.
- Settings backup and restore.

## HUD

- FPS, ping, CPS, and keystrokes.
- Armour, durability, and potion effects.
- Coordinates and direction.
- Clock, battery, memory, and speed.
- Server IP, session timer, stopwatch, and countdown.
- Item, potion, block, and arrow counters.
- Inventory and armour preview, held-item information.
- Combo counter, reach display, and target HUD.
- Compass bar, biome, day counter, and light level.
- TPS estimate, ping graph, and frame-time graph.
- Custom scoreboard, boss bar, and tab list.
- Pack and music display.

## PvP and controls

- Toggle sprint and sneak.
- Custom crosshair.
- Touch button editor and sensitivity.
- Zoom and quick perspective switch.
- Hit colour, hit particles, and hit/kill sounds.
- Haptic feedback.
- Hotbar lock and drop protection.
- Gyro aiming and joystick settings.
- Hitboxes, freelook, snap look, and null movement (subject to server rules).

## Visuals

- Low fire, low shield, and no hurt camera.
- Fullbright (subject to server rules).
- Block outline and chunk borders.
- Time, weather, and sky changer.
- View model, hide hand, or hide HUD.
- Motion blur, damage tint, item physics, and small totem pop.
- Clear water and lava, custom hotbar.
- Nametag tweaks, swing animations, and capes.

## Performance

- Particle reducer.
- FPS limiter and render-distance presets.
- Fog, cloud, shadow, and sky toggles.
- Entity and block-entity culling.
- Auto FPS mode and device benchmark.
- Battery saver and overheating warning.
- Per-server profiles.

## LeviMC and file library

- LeviMC catalogue screen with search, Android ARM64 filtering, package details, and offline cache.
- Import and inspect .levipack, .mcmod, .mcmodpack, .mcworld, .mcpack, and ZIP archives.
- Export or delete staged files from Ice's private library.
- Future: version-aware native package installation, dependency resolution, and integration with the Ice Preloader host.

## Release and testing rules

- First supported in-game release targets Android ARM64 and a declared stable Bedrock/Preloader combination.
- A module is not called working until it appears in the UI, can be enabled/disabled, persists settings, and is tested in-game.
- Performance claims must include repeatable in-world measurements.
- Features that may violate a server's rules must be clearly marked and disabled by default.
