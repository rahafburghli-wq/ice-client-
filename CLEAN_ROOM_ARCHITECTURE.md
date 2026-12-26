# Ice Client — Clean-Room Android Architecture

## Source boundary

The `ice-cleanroom-android` app is built only from Ice-owned Android source and build configuration. It does not clone LeviLauncher or Xelo Client, run their patchers, inherit their Activities, or package their UI resources or runtime code.

## Implemented launcher features

- Ice-owned landscape Activity, dark glass dashboard, large touch navigation, header controls and status footer.
- Original voxel hero image and 18 selectable presets, including Aurora, Ender, Nether, Sakura, Abyss, Amethyst, Desert, Cyber and Galaxy. Each preset has its own full-app color palette and artwork preview.
- Searchable module catalogue with five presentation layouts.
- Local haptic and keep-awake preferences.
- Quick Tools for accounts, world import/export and cache cleanup.

## Accounts

- Local profile labels are saved in SharedPreferences and selectable.
- Microsoft/Xbox authentication is not integrated. A secure account flow requires an Ice-owned OAuth client registration, redirect setup and Xbox Live authentication handling. No password capture form is permitted.

## File library

- Android Storage Access Framework for selecting import sources and export destinations.
- Private Ice library folders for worlds, resource packs and LeviPacks.
- Accepted extensions: `.mcworld` / `.zip`, `.mcpack` / `.mcaddon` / `.zip`, and `.levipack`.
- Archive validation and path checks before storing; no archive content is extracted or executed.
- File export streams a staged archive to a user-selected destination.
- Cache cleanup does not touch the Ice library.

## Runtime boundary and limitations

The app does not start the standalone Minecraft Activity and does not request `SYSTEM_ALERT_WINDOW`. The Bedrock runtime remains an interface boundary only; no compatible Mojang `MainActivity` host, installed-APK runtime extraction, game-library loader, or in-game Ice overlay is currently integrated. Staging an archive in Ice's private storage does not install it into Minecraft. Direct Bedrock world access, pack activation, live world export and in-app gameplay require the target-version in-process Bedrock runtime and file/session bridge.

## LeviMC and external package inspection

The LeviMC page reads the official v4 JSON catalogue into an Ice-native searchable/filterable list, with cached offline fallback and package details. It does not open the external website as the main browsing surface. The archive inspector recognizes supported LeviLauncher Preloader manifests and basic LIP lip.toml metadata. It validates Android ARM64 ELF headers and reads module configuration schemas, but it does not resolve LIP dependencies, install package contents into a game instance, load native libraries or activate mods.

## Module status contract

The module catalogue is a roadmap inventory, not proof of game integration. Bedrock-dependent entries remain marked as requiring the Bedrock runtime. No module switch may imply an in-game effect until a real implementation has been connected and tested.
