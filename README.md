# Ice Client — Clean-Room Android

Ice Client is being rebuilt as an original Android-first Bedrock client. The ice-cleanroom-android branch is a fresh Android application project; it does not import or build on LeviLauncher or Xelo Client source code.

## Current checkpoint

This first clean-room checkpoint contains an Ice-owned Android app shell, navigation, persistent theme studio, module-preview page and settings page.

Themes: Liquid Glass (default), Crimson, Poly Frost, Ice, Glacier, Ruby, Sapphire, Emerald and Netherite.

Important: this is not yet a playable Minecraft client. The original Bedrock session/runtime adapter, Minecraft package and session discovery, native integration and in-game feature runtime are not implemented yet. The launch control is disabled so the app does not pretend otherwise.

See CLEAN_ROOM_ARCHITECTURE.md for the source boundary and remaining engineering milestones.
