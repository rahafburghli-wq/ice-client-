# Ice Client — Clean-Room Android

Ice is an original Android-first Minecraft Bedrock client project. The `ice-cleanroom-android` branch uses Ice-owned source and does not clone or inherit LeviLauncher or Xelo Client code.

## Launcher

- Landscape-first dark navy neon/glass dashboard based on the Ice Client reference layout.
- Larger left navigation buttons with 43dp touch height.
- Hero landscape banner, a Play button that opens an already-installed official Minecraft Bedrock or Preview app, and Android/device status footer.
- Built-in LeviMC catalogue screen with live API loading, offline cache, search, popularity/recent sorting, Android ARM64/client filtering and native project details.
- Quick Tools and Featured Themes are kept off Home; all themes remain in Theme Studio.
- Five selectable module-menu layouts and twenty persistent themes.
- All secondary pages share a theme-aware hero banner, glass-panel card system and accent styling with Home.
- The navigation rail uses single-line icon/label rows, a restrained selected outline and immersive landscape presentation.
- Immersive system bars use null-safe decor-view flags rather than accessing WindowInsetsController before the Activity decor view is ready.
- Theme accents update primary buttons, page banners, card highlights and navigation selection consistently.

## Accounts

- Local Ice profile labels can be added and selected. They do not authenticate with Microsoft.
- Accounts is reachable from the sidebar and a Sign in shortcut in the header.
- Microsoft sign-in uses MinecraftAuth 5.0.2 with the official Bedrock Android application configuration. Ice shows a dedicated device-code screen, then completes the Xbox profile and Minecraft Bedrock certificate exchange after approval.
- The full serialized Bedrock auth manager is encrypted using Android Keystore AES-GCM. No custom app-registration ID or Microsoft password entry is required.

## Files and imports

- Android Storage Access Framework import and export pickers.
- World archives: `.mcworld` or `.zip`.
- Resource packs: `.mcpack`, `.mcaddon` or `.zip`.
- Behavior packs: `.mcpack`, `.mcaddon` or `.zip`.
- LeviPacks: `.levipack` archives.
- Each staged file has its own Export and confirmed Delete actions. The Delete control is enabled and removes only the selected file directly inside its Ice library category.
- LeviPack import accepts .levipack, .mcmod, .mcmodpack and ZIP archives. The inspector recognizes Android Preloader manifests, reads config schemas, checks Android ARM64 ELF entry headers and recognizes basic lip.toml package metadata. It never executes an imported library.
- Imports are staged and checked on a background thread. ARM64 builds use Ice's Rust JNI core to validate ZIP headers, entry paths, entry counts and expanded-size limits; other ABIs retain the Java validator. Files remain in Ice's private library and can be exported to a user-selected folder.
- Temporary cache can be cleared without deleting imported library files.

## Rust native core

- A Rust `cdylib` is compiled for Android `arm64-v8a` and called through a small JNI boundary.
- The first native workload is bounded ZIP archive inspection for world, resource-pack and LeviPack imports.
- Android screens and Android system APIs remain Java-based; this avoids a risky UI rewrite that would not automatically make the launcher faster.
- This native helper is not the Bedrock runtime and does not claim an in-game FPS improvement. Native runtime/game workloads can be moved into Rust as they are implemented and benchmarked.

## Runtime and module status

The imported files are stored by Ice; they are not yet installed into Minecraft's private data. Importing a world/pack into the Ice library is not the same as activating it in Bedrock. Direct Minecraft data access and exporting a live world require the version-specific in-app Bedrock runtime/file bridge, which is not implemented yet. The Play button is reserved for the in-client runtime. It no longer opens the separate Minecraft app as a workaround. The isolated game-instance loader, in-process Bedrock Activity bridge, target-version native runtime and startup/recovery path still need to be integrated. Ice does not request display-over-other-apps permission.

Navigation now reuses the existing app shell and only redraws the selected page; profile and module-layout changes also avoid rebuilding the whole launcher. Theme changes intentionally rebuild the shell so colors update everywhere. The module catalogue is still a roadmap inventory. Bedrock-dependent modules remain unavailable until connected to a tested Ice runtime.

## Third-party authentication library

Ice uses the unmodified MinecraftAuth 5.0.2 library under LGPL-3.0-or-later. See `THIRD_PARTY_NOTICES.md` and `licenses/MinecraftAuth-LGPL-3.0.txt` for attribution and license terms.
