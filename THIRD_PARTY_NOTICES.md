# Third-party notices

## LeviLauncher Android native preloader and runtime support

Ice Client uses the pinned native preloader source and ARM64 runtime support libraries
from [LiteLDev/LeviLauncher-Android](https://github.com/LiteLDev/LeviLauncher-Android),
pinned at commit `b2be0e4bf9c44631a24d595f4c900ffed12e637c`. Its nested Android preloader
source is pinned at `cc08b40a31471d3e2dedb267f5f17b28da2b0604`.

Ice does **not** include LeviLauncher's Minecraft Java bridge module or its stub store
implementation. The Activity and store classes are loaded from the user's installed
official Minecraft package, preserving Minecraft's own store/license behavior.

Ice adds no Google Play Store ownership, installer-source, or license-verification checks,
and does not bypass Minecraft's own licensing behavior.
