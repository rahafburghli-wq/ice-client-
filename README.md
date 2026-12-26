# Ice Client — Clean-Room Android

Ice is an original Android-first Minecraft Bedrock client project. The `ice-cleanroom-android` branch uses Ice-owned source and does not clone or inherit LeviLauncher or Xelo Client code.

## Launcher

- Landscape-first dark navy neon/glass dashboard based on the Ice Client reference layout.
- Larger left navigation buttons with 43dp touch height.
- Hero landscape banner, installation panel and 2×2 Quick Tools card.
- Featured theme tiles and Android/device status footer.
- Five selectable module-menu layouts and twenty persistent themes.

## Accounts

- Local Ice profile labels can be added and selected. They do not authenticate with Microsoft.
- Microsoft/Xbox authentication is not connected yet. The app does not collect Microsoft passwords; a secure public OAuth/Xbox flow must be configured before that button can sign in.

## Files and imports

- Android Storage Access Framework import and export pickers.
- World archives: `.mcworld` or `.zip`.
- Resource packs/add-ons: `.mcpack`, `.mcaddon` or `.zip`.
- LeviPacks: `.levipack` archives.
- Imports are staged and checked on a background thread. ARM64 builds use Ice's Rust JNI core to validate ZIP headers, entry paths, entry counts and expanded-size limits; other ABIs retain the Java validator. Files remain in Ice's private library and can be exported to a user-selected folder.
- Temporary cache can be cleared without deleting imported library files.

## Rust native core

- A Rust `cdylib` is compiled for Android `arm64-v8a` and called through a small JNI boundary.
- The first native workload is bounded ZIP archive inspection for world, resource-pack and LeviPack imports.
- Android screens and Android system APIs remain Java-based; this avoids a risky UI rewrite that would not automatically make the launcher faster.
- This native helper is not the Bedrock runtime and does not claim an in-game FPS improvement. Native runtime/game workloads can be moved into Rust as they are implemented and benchmarked.

## Runtime and module status

The imported files are stored by Ice; they are not yet installed into Minecraft's private data. Importing a world/pack into the Ice library is not the same as activating it in Bedrock. Direct Minecraft data access and exporting a live world require the version-specific in-app Bedrock runtime/file bridge, which is not implemented yet. The launch button does not open the separate Minecraft app and the app does not request display-over-other-apps permission.

Navigation now reuses the existing app shell and only redraws the selected page; profile and module-layout changes also avoid rebuilding the whole launcher. Theme changes intentionally rebuild the shell so colors update everywhere. The module catalogue is still a roadmap inventory. Bedrock-dependent modules remain unavailable until connected to a tested Ice runtime.
