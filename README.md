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
- Imported files are checked as ZIP archives, staged in Ice's private library and can be exported to a user-selected folder.
- Temporary cache can be cleared without deleting imported library files.

## Runtime and module status

The imported files are stored by Ice; they are not yet installed into Minecraft's private data. Importing a world/pack into the Ice library is not the same as activating it in Bedrock. Direct Minecraft data access and exporting a live world require the version-specific in-app Bedrock runtime/file bridge, which is not implemented yet. The launch button does not open the separate Minecraft app and the app does not request display-over-other-apps permission.

The module catalogue is still a roadmap inventory. Bedrock-dependent modules remain unavailable until connected to a tested Ice runtime.
