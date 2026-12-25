# Ice Client Android — feature scope

## Included in the current launcher build

These are launcher/runtime capabilities inherited from the pinned LeviLauncher Android source and rebranded for Ice:

- Bedrock launcher flow, version/profile management, and per-instance isolation.
- Microsoft account and official game installation handling.
- ARM64 native mod loader and mod import/management.
- Module menu with per-module enable/disable, settings, favorites, and keybinds where supported by each module.
- Built-in modules: FPS display and unlocker, Zoom, HUD toggle, AutoSprint, camera perspective, Quick Drop, CPS display, Snaplook, Gyroscope, virtual cursor, Pojav controls, More Buttons, and Hotbar Slot.
- Resource-pack, behavior-pack, world, screenshot, and content management.
- Crash reporting and log collection.

## Not claimed as implemented

These need a dedicated Android Bedrock implementation and physical-device testing before being enabled:

- Distant Horizons / LOD terrain streaming
- Litematica or Schematica
- Java Edition shader loaders
- Desktop replay capture/editor
- Proximity voice chat
- Lua scripting runtime
- Windows x64 DLL modules

## Safety defaults

- Optional and third-party native modules are not auto-enabled.
- The official Minecraft ownership/Play Store check remains enabled.
- Only Android ARM64 native libraries are suitable; Windows DLLs and Java mods are not Android Bedrock mods.
- Built-in module defaults are inherited from upstream; a module being listed does not mean it is active.
