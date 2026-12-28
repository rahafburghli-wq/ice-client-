# Third-party notices

## LeviLauncher Android source module

Ice Client references the `minecraft` Android library module from
[LiteLDev/LeviLauncher-Android](https://github.com/LiteLDev/LeviLauncher-Android),
pinned at commit `b2be0e4bf9c44631a24d595f4c900ffed12e637c`. The upstream repository includes an
Apache License 2.0 license file; its license and source remain available in
`vendor/LeviLauncher-Android`.

Ice Client does not import LeviLauncher's launcher account checks or its
Play Store verification path. Ice's merged manifest removes
`com.android.vending.CHECK_LICENSE`. Minecraft's own licensing and account
behavior is otherwise left untouched.
