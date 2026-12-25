# Ice Client — Android-first Bedrock client

Ice Client is an original Android-first Bedrock client project. Its visual interface, theme system, module menu, HUD tools and settings are authored for Ice. The project is being rebuilt so the Ice interface and launcher application are not dependent on LeviLauncher screens.

## Current rebuild branch

The active redesign branch is `ice-standalone-android`.

- The old launcher layout is no longer retained invisibly underneath the Ice screen. Ice sets its own root as the Activity content view.
- `IceHomeUi` is decoupled from LeviLauncher's `MainActivity` and `Mod` UI/model classes through the Ice-owned `IceLauncherHost` interface and `IceModInfo` model.
- The Theme Studio includes seven saved palettes: Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite. Theme preview works without starting Minecraft.
- The .levipack importer and first native in-game crosshair module remain part of the project.

## Honest architecture status

This is **not yet a fully standalone launcher**. The current Activity still inherits from the pinned open-source LeviLauncher Android foundation, and the existing game/session, version-management and some content-management services are still bridged through it. The visible Ice UI no longer overlays or hides the original launcher screen, but the inherited launcher Activity/runtime has not yet been replaced.

The next architectural milestone is an Ice-owned launcher Activity and a narrow, documented Bedrock session adapter. That work must preserve attribution and upstream licensing where code is retained. Do not describe the current branch as fully independent until the Activity, startup flow and launcher services have actually been replaced and tested.

## Themes

Theme presets are persistent and update the launcher immediately:

- **Poly Frost** — violet frost and graphite
- **Ice** — arctic cyan and midnight blue
- **Glacier** — glacial teal
- **Ruby** — crimson and rose
- **Sapphire** — royal blue
- **Emerald** — forest green
- **Netherite** — forged charcoal and warm metal

The current Theme Studio is a preset selector and live UI preview, not a user-defined theme editor yet.

## Minecraft access and compatibility

Ice does not bundle Minecraft, remove purchase or licence checks, or modify Minecraft to bypass them. It is intended to work with a legitimately installed Bedrock copy. The current project does not add support for cracked or modified Minecraft APKs.

## .levipack support

Ice includes a dedicated Android .levipack import path. It validates the archive structure, manifest, declared Minecraft version range and Android ARM64 ELF library before installing into the selected instance. A .levipack is a native Android mod package, not a Minecraft resource pack. Windows .dll mods are not loadable on Android.

## Feature roadmap and build status

The complete roadmap is in [FEATURES.md](FEATURES.md). A ★ is a first-release requirement, not a claim that the feature is already complete. The GitHub Actions workflow builds an ARM64 debug APK, runs unit tests, validates APK identity and required native libraries, and performs an ARM64 emulator startup smoke test. That does not replace testing on a physical Android device or in an actual Minecraft world.

## Licensing and attribution

The retained runtime foundation keeps its upstream Apache-2.0 licence and notices. Ice does not include proprietary Flarial, Atlas, Blueberry or other client source. Minecraft is owned by Mojang/Microsoft. Ice Client is an independent community project and is not affiliated with Mojang, Microsoft, LeviMC, LeviLauncher, Flarial, Atlas or Blueberry.
