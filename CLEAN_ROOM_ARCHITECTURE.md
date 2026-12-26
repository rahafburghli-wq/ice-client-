# Ice Client — Clean-Room Android Architecture

## Source boundary

The `ice-cleanroom-android` app is built only from Ice-owned Android source and build configuration. It does not clone LeviLauncher or Xelo Client, run their patchers, inherit their Activities, or package their UI resources or runtime code.

## Current implementation

- Ice-owned landscape Activity, navigation rail and page system.
- Dark navy glassmorphism home screen with an original panoramic voxel landscape banner and Ice-owned visual design tokens.
- Theme presets: Liquid Glass, Crimson, Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite.
- Searchable module catalogue with category filters and five visual menu layouts.
- Local app preferences for haptics and keeping the screen awake.
- In-app session status UI; no external Minecraft launch-intent handoff.
- No `SYSTEM_ALERT_WINDOW` / display-over-other-apps permission is requested.
- JVM tests for theme and module catalogue integrity and filtering.
- An Ice-owned runtime boundary interface in `runtime/BedrockRuntimeAdapter.java`.

## Module status contract

The module catalogue is a roadmap inventory, not proof of game integration. All entries that change Minecraft are marked as requiring the Bedrock runtime. The UI must not enable or imply an in-game effect until there is a real implementation behind the Ice runtime API and the module has been tested in-game.

## Remaining engine milestones

1. Implement an Ice-owned Android Bedrock runtime/session loader for the target Minecraft version.
2. Establish a supported, licence-respecting in-app game loading path and native module API.
3. Host the Bedrock rendering and input lifecycle inside Ice Client.
4. Implement the in-game HUD and menu bridge within the game process; avoid a separate Android draw-over-apps overlay where possible.
5. Connect real module implementations to the catalogue and persisted per-profile settings.
6. Add module-level tests, compatibility reporting and crash isolation.
7. Validate launch, worlds, input, HUD and gameplay on a physical Android device.

## Compatibility and safety

The app does not try to embed an arbitrary third-party Android Activity; Android cross-application activity embedding has OS-level opt-in and trust restrictions. The intended architecture is a version-specific in-process Bedrock runtime integration, not an overlay permission workaround.

## Competitive quality bar

No feature is described as working on the strength of a UI control alone. Each module must have a real runtime implementation, defined settings, failure handling and test evidence before it is enabled in a public build.
