# Ice Client — Clean-Room Android

Ice is an original Android-first Minecraft Bedrock client project. The `ice-cleanroom-android` branch uses Ice-owned Android source and does not clone or inherit LeviLauncher or Xelo Client code.

## Current app shell

- Landscape-first, dark navy glassmorphism launcher with icy accents and an original panoramic voxel landscape banner.
- Navigation for Home, Modules, Themes, Files, Settings and About.
- Home screen with an in-app session status card, quick-tool shortcuts, featured themes and an Ice Pro concept badge.
- Five switchable module-menu layouts: Atlas-inspired split list/details, LeviLauncher-inspired compact rows, Flarial-inspired compact tiles, Blueberry-inspired category board, and the original Ice glass card grid. These are visual inspirations only; all code and resources are Ice-owned.
- Nine persistent themes: Liquid Glass, Crimson, Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite.
- Local app preferences for haptics and keep-awake.

## Launch and runtime status

The home screen is designed around an **in-app Bedrock session**. This alpha intentionally does not open the standalone Minecraft app through an Android launch intent and does not request `SYSTEM_ALERT_WINDOW` / display-over-other-apps permission.

The in-app native Bedrock runtime loader, session handoff, rendering host and tested module bridge are **not implemented yet**. The Launch Ice Session control reports that limitation instead of pretending to start a game. The independent runtime must be completed and tested against the target Bedrock version before the control can become functional.

## Honest module status

The catalogue is the planned feature inventory, not proof of game integration. Bedrock-dependent entries remain marked as requiring the Ice game engine. No module toggle is represented as working until its implementation is connected and tested in a real world.

See [CLEAN_ROOM_ARCHITECTURE.md](CLEAN_ROOM_ARCHITECTURE.md) and [FEATURES.md](FEATURES.md).
