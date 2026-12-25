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

The ★ markers define the first-release acceptance scope; they do not claim implementation. In this transition milestone:
- The Ice-authored Home, Mods, HUD, Packs, and Settings navigation surface has been added.
- A dedicated .levipack importer has been added for Android ARM64 native mods. It validates the archive and manifest before installing and refreshes the selected instance's mod registry.
- Existing game-launch/session setup is still backed by a pinned, licensed open-source Android runtime foundation. Its inherited mods/content management screens are temporary bridges, not Ice's final UX.
- The following first-release gameplay systems are **not yet complete or verified**: Ice's own in-game module menu and runtime registry; HUD data readers and renderer/editor; ping, armour, durability, potion, coordinate and direction data; sprint/sneak; crosshair integration; touch-button editor; low-fire/low-shield/no-hurt-camera renderer changes; particle reducer; FPS limiter; render-distance presets; config persistence/profile switching.
- All non-star roadmap items remain planned until implemented and tested.

Features that require Bedrock memory, renderer, network, or input access must be implemented through version-aware native adapters. A launcher toggle or mock HUD value does not count as a working gameplay feature.
