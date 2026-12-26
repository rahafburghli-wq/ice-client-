# Ice Client — Clean-Room Android Architecture

## Source boundary

Ice keeps its own launcher UI, navigation, themes, file library, and LeviMC catalogue. The Bedrock runtime uses the pinned `LiteLDev/LeviLauncher-Android` source submodule under Apache License 2.0. The Pojav Controls dependency retains its separate LGPL-3.0 license and NOTICE. The player must install and own the official Google Play Minecraft app; Ice does not bundle a Minecraft APK or proprietary game assets.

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

## Bedrock runtime

- Play prepares the official installed release with LeviLauncher's Android runtime pipeline, including the Mojang GameActivity host, loading screen, ARM64 library extraction, native dependency loader, version checks and game Activity lifecycle.
- The Minecraft Activity runs inside Ice's process. The runtime continues to validate the official Google Play installation; Ice does not bypass Minecraft licensing or include game binaries.
- An Ice-branded in-game button is attached to the Minecraft Activity's own decor view. It opens an Ice panel without requesting Android's system-overlay permission.
- On game exit, the runtime returns to Ice's MainActivity rather than opening LeviLauncher's launcher UI.
- The build must pass CI compilation and archive checks; physical launch testing on a device is still required.
- Pack activation, world access/export and Ice-specific module hooks still require their own implementation and validation.

## LeviMC and external package inspection

The LeviMC page reads the official v4 JSON catalogue into an Ice-native searchable/filterable list, with cached offline fallback and package details. It does not open the external website as the main browsing surface. The archive inspector recognizes supported LeviLauncher Preloader manifests and basic LIP lip.toml metadata. It validates Android ARM64 ELF headers and reads module configuration schemas, but it does not resolve LIP dependencies, install package contents into a game instance, load native libraries or activate mods.

## Module status contract

The module catalogue is a roadmap inventory, not proof of game integration. Bedrock-dependent entries remain marked as requiring the Bedrock runtime. No module switch may imply an in-game effect until a real implementation has been connected and tested.
