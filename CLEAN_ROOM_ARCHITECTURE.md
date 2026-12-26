# Ice Client — Clean-Room Android Architecture

## Source boundary

The `ice-cleanroom-android` app is built only from Ice-owned Android source and build configuration. It does not clone LeviLauncher or Xelo Client, run their patchers, inherit their Activities, or package their UI resources or runtime code.

## Current implementation

- Ice-owned Activity, manifest, navigation rail and page system.
- Landscape-first orientation.
- Theme tokens for Liquid Glass, Crimson, Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite.
- Searchable module catalogue with category filters.
- Ice-owned module metadata and descriptions.
- Local app preferences for haptics and keeping the screen awake.
- Minecraft Bedrock package visibility and a standard Android launch-intent handoff. Ice does not check installer source; Minecraft retains its own startup/licensing behavior.
- JVM tests for theme and module catalogue integrity and filtering.
- Explicit runtime boundary interface in `runtime/BedrockRuntimeAdapter.java`.

## Module status contract

The module catalogue is a complete roadmap inventory, not proof of game integration. All entries that change Minecraft are marked as requiring the Bedrock runtime. The UI must not enable or imply an in-game effect until there is a real implementation behind the Ice runtime API and the module has been tested in-game.

## Remaining engine milestones

1. Implement a documented Ice-owned Android Bedrock session adapter without copying third-party launcher source.
2. Establish a supported, licence-respecting game loading path and native module API.
3. Implement the in-game overlay and module lifecycle.
4. Connect real module implementations to the catalogue and persisted per-profile settings.
5. Add module-level tests, compatibility reporting and crash isolation.
6. Validate launch, import, HUD and gameplay behaviour on a physical Android device.

## Competitive quality bar

No feature is described as working on the strength of a UI toggle alone. Each module must have a real runtime implementation, defined settings, failure handling and test evidence before it is enabled in a public build.
