# Third-party runtime notices

## LeviLauncher Android

Ice's in-process Android Bedrock runtime integration uses the pinned source submodule at `third_party/LeviLauncher-Android` from LiteLDev/LeviLauncher-Android.

Source: https://github.com/LiteLDev/LeviLauncher-Android  
License: Apache License 2.0 (see `third_party/LeviLauncher-Android/LICENSE`).

Ice-specific runtime integration is isolated in `:levi_runtime` and the Ice application layer. The return-to-launcher behavior is modified to return to Ice rather than LeviLauncher's launcher screen. The optional Discord Rich Presence integration is disabled in Ice builds because the upstream Discord Social SDK AAR is not included in the public source repository.

## Pojav Controls

The runtime uses the Pojav Controls module from the same upstream repository. Its separate `LICENSE` and `NOTICE` are retained in the pinned submodule. The module is licensed under LGPL-3.0.

## Minecraft

Ice does not bundle a Minecraft APK, game assets, account tokens or proprietary Minecraft native libraries. The player must have the official Minecraft Bedrock app installed and own a valid license. The runtime uses the installed app's own APK/split files and native libraries, and retains Play Store validation. Minecraft is a Mojang/Microsoft product; Ice is not affiliated with or endorsed by Mojang or Microsoft.
