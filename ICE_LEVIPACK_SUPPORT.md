# Android .levipack support

Ice treats an Android LeviPack as a native mod package. It is distinct from Minecraft resource/behaviour packs.

## Accepted package

The archive contains one mod root folder with:
- manifest.json
- the manifest entry library (an Android ARM64 .so)
- optional config/, resources/, and icon files

The manifest must use type preload-native, include a name and version, and name a relative .so entry. If minecraft_versions is non-empty, the selected Bedrock version must match one of the declared values or wildcard prefixes.

## Import path

1. The user selects Import .LEVIPACK from Ice's Packs or Home screen.
2. Android's document picker supplies a content URI.
3. Ice copies the source archive into a bounded temporary file.
4. Ice rejects invalid paths, duplicate/multiple manifests, oversized archives, unsupported manifest types, incompatible version declarations, and non-ARM64 ELF entries.
5. Ice extracts to a temporary directory under the selected instance's mods directory.
6. Ice atomically moves the completed folder into place and refreshes that instance's module list.

The importer does not execute the library at import time. Native code is loaded only by the Bedrock Preloader runtime during a game session. Users should only install native mods from sources they trust.

## Android/Windows distinction

Android packages use ARM64 .so libraries and the Android Preloader runtime. Windows LeviLamina packages use Windows DLLs and a different runtime. Renaming a DLL to .so does not make it Android-compatible.

## Current implementation boundary

The Ice-owned archive validator and installer are in scripts/ice/IceLevipackImporter.java. The selected instance's existing mod directory and Preloader runtime are currently provided by the licensed game-runtime foundation. Replacing that foundation's instance storage and process bootstrap remains separate engineering work; the Ice importer does not claim to make every third-party mod compatible.
