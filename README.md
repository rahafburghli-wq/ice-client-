# Ice Client — Clean-Room Android

Ice is an original Android-first Minecraft Bedrock client project. The `ice-cleanroom-android` branch builds only Ice-owned Android sources; it does not clone or inherit LeviLauncher or Xelo Client code.

## Current app shell

- Landscape-first navigation rail and content workspace.
- Searchable module catalogue with category filters and per-entry status.
- Five switchable module-menu layouts: Atlas-inspired split list/details, LeviLauncher-inspired compact rows, Flarial-inspired compact tiles, Blueberry-inspired category board, and the original Ice glass card grid. All layouts preserve module search, category filtering, and the selected Ice theme.
- Nine persistent themes: Liquid Glass, Crimson, Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite.
- Theme colours are applied consistently to navigation, cards, search, category filters, module entries and settings.
- App-side haptic feedback and keep-screen-awake preferences work and persist locally.
- The home screen detects whether Android can resolve the Minecraft Bedrock launcher activity and provides a real Launch Minecraft handoff.
- Ice does not perform an installer-source / Play Store check. The Minecraft app itself remains responsible for its own licensing and startup requirements.
- Original Ice snowflake launcher icon is packaged as an Android adaptive icon.

## Honest runtime status

The catalogue contains the full planned module set and five switchable visual layouts, but **gameplay modules are not active**. Each Bedrock-dependent entry is visibly marked as requiring the Ice game engine. The app does not show fake enabled switches.

The Android-to-Minecraft launch handoff is implemented, but the independent Bedrock session/runtime, native loading layer, in-game overlay and module API are still being developed. Starting Minecraft does not yet inject Ice modules or display an in-game Ice overlay. Until those pieces exist and are tested in a real world, this build is a landscape launcher shell and client-management UI—not a playable feature client.

See [CLEAN_ROOM_ARCHITECTURE.md](CLEAN_ROOM_ARCHITECTURE.md) and [FEATURES.md](FEATURES.md).
