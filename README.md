# Ice Client — Minecraft Bedrock for Android

Ice is being built as a **combined Android launcher and Bedrock client**. The intended deliverable is one installable Android app: launch Minecraft, manage client options and content, and access supported client modules without needing to install a separate launcher.

## Current development baseline

The first Android build is based on **Xelo Client 1.6 beta** (GPL-3.0), pinned to upstream commit `a810750f22bd11f5b02c5ec1ca0cd4fe852443cd`. The build workflow applies Ice branding and produces an installable ARM64 debug APK.

The upstream base already includes an Android launcher flow, native Preloader integration, launcher-side overlays/modules, theme and config import/export, resource-pack handling, options editing, and device information. Its own README marks the in-game mod menu and version manager as unfinished. Ice does not claim those are complete yet.

## Target device and compatibility

- Platform: Android, `arm64-v8a`
- Primary test device: Redmi Note 14 4G (Helio G99-Ultra / Mali-G57)
- Initial Minecraft target: Bedrock 1.26.70
- Graphics target: OpenGL-first; no Vulkan-only requirement
- Status: **experimental — no on-device compatibility or performance result has been certified yet**

The launcher requires a legitimate Minecraft Bedrock installation. Ice does not provide Minecraft game files, bypass account checks, or bypass server protections.

## Build

Open the **Actions** tab and run **Build Ice Client (Android)**, or push a commit to `main`. The workflow checks out the pinned upstream source, applies the Ice app identity, compiles the ARM64 Android app, and uploads:

- `IceClient-Android` — signed debug APK for device testing
- `IceClient-Corresponding-Source` — source bundle for the exact build, including upstream sources and Ice's modifications

The CI debug signing key is temporary, so a later CI build may need the previous test APK uninstalled before installing the new one. A persistent release signing key can be configured before public releases.

## Feature specification

The complete planned scope is maintained in [FEATURES.md](FEATURES.md). Items marked ★ define the first public test release; all other entries are later roadmap items. The list is a specification, not a claim that those features have already been built.

### LeviPack / LeviMC

Ice is being wired to the Android Preloader API so Android ARM64 native mods can load from the selected instance's mods folder. Standalone `.levipack` / `.mcmod` packages contain a native `.so` plus a `manifest.json`; they are different from lip modpacks (`lip.toml`), which need a compatible package manager. The first LeviMC section is a browser/catalogue entry point, while archive import and native loading are being validated separately. Windows `.dll` / LeviLamina mods are not compatible with Android.

### Roadmap

1. Establish a repeatable Android APK build and verify launch on the target phone.
2. Make launcher navigation, LeviPack import, and native mod loading reliable.
3. Build the ★ first-release module set in [FEATURES.md](FEATURES.md).
4. Add the remaining HUD, PvP, visuals, performance, replay, utility, and reliability features in phases.
5. Measure real gameplay FPS and thermal behaviour before publishing performance claims; then add persistent release signing.

## Credits and license

Ice's initial application base is **Xelo Client** by the Xelo Client contributors. The upstream project is licensed under **GNU GPL-3.0**. This derivative retains the upstream attribution and license; modifications distributed from this repository and the corresponding source bundle are also provided under GPL-3.0. See [LICENSE](LICENSE) and the upstream [Xelo Client repository](https://github.com/Xelo-Client/Xelo-Client).

Ice is an independent community project and is not affiliated with, endorsed by, or sponsored by Mojang or Microsoft.
