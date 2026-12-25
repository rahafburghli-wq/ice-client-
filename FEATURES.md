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

This file is the complete Ice Client roadmap. A ★ marks first-release priority; it does not mean the feature is already implemented.

The Android launcher foundation already includes a searchable/toggleable in-game module menu, a HUD editor for supported overlays, FPS/CPS display modules, Auto Sprint, FPS unlocker, and configurable touch/control utilities from the pinned LeviLauncher source.

Ice Client's own **Custom Crosshair** module has now been added to the Android source-injection step in CI. It provides an adjustable centre crosshair with size and opacity settings. It still requires a successful Android build and on-device gameplay test before being marked verified.

The other first-release items remain pending dedicated implementation and testing. In particular, HUD values such as ping, armour, durability, potion effects, coordinates and direction, plus Bedrock rendering changes such as low fire/shield and no hurt camera, need reliable game-state or renderer integration; a launcher-side toggle alone cannot implement them.
