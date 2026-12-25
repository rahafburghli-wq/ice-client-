#!/usr/bin/env python3
"""Install Ice Client Android-side modules into the pinned LeviLauncher source."""
from pathlib import Path
import re
import shutil
import sys

PACKAGE_ROOT = Path("app/src/main/java/org/levimc/launcher/core/mods/inbuilt")
PROVIDER = PACKAGE_ROOT / "InbuiltModuleProvider.java"
OVERLAY_DIR = PACKAGE_ROOT / "overlay"


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"Expected one {label} anchor, found {count}")
    return text.replace(old, new, 1)


def patch_provider(root: Path) -> None:
    path = root / PROVIDER
    text = path.read_text(encoding="utf-8")

    import_anchor = "import org.levimc.launcher.core.mods.inbuilt.overlay.MoreButtonsEditor;\n"
    text = replace_once(
        text, import_anchor,
        import_anchor + "import org.levimc.launcher.core.mods.inbuilt.overlay.IceCrosshairOverlay;\n",
        "Ice crosshair overlay import"
    )

    load_anchor = """        mods.add(create(activity, manager, overlayManager, ModIds.HOTBAR_SLOT,
                R.string.inbuilt_mod_hotbar_slot, R.string.inbuilt_mod_hotbar_slot_desc,
                groupName));

        return mods;"""
    load_replacement = """        mods.add(create(activity, manager, overlayManager, ModIds.HOTBAR_SLOT,
                R.string.inbuilt_mod_hotbar_slot, R.string.inbuilt_mod_hotbar_slot_desc,
                groupName));
        mods.add(createIceCrosshair(activity));

        return mods;"""
    text = replace_once(text, load_anchor, load_replacement, "module registration")

    create_anchor = "    private static UnifiedMod create(Activity activity, InbuiltModManager manager,\n"
    custom_factory = """    private static UnifiedMod createIceCrosshair(Activity activity) {
        android.content.SharedPreferences prefs = activity.getSharedPreferences(
                "ice_client_crosshair", Context.MODE_PRIVATE);
        List<UnifiedMod.ConfigEntry> configs = new ArrayList<>();
        configs.add(config(CFG_OVERLAY_SIZE, "Crosshair size (dp)",
                UnifiedMod.ConfigType.SLIDER_INT, "18", "8", "40",
                String.valueOf(prefs.getInt(CFG_OVERLAY_SIZE, 18))));
        configs.add(config(CFG_OVERLAY_OPACITY, "Crosshair opacity (%)",
                UnifiedMod.ConfigType.SLIDER_INT, "95", "5", "100",
                String.valueOf(prefs.getInt(CFG_OVERLAY_OPACITY, 95))));

        UnifiedMod mod = new UnifiedMod(
                "ice_crosshair",
                "Custom Crosshair",
                "Shows a centered, adjustable crosshair over the game.",
                "ice_client",
                UnifiedMod.Source.INBUILT,
                IceCrosshairOverlay.isEnabled(activity),
                configs,
                false,
                "ice_client",
                "Ice Client",
                (item, enabled) -> IceCrosshairOverlay.setEnabled(activity, enabled),
                (item, config, value) -> IceCrosshairOverlay.updateSetting(activity, config.key, value)
        );
        mod.setLocalConfigSchema(createLocalConfigSchema(activity, mod));
        if (mod.isEnabled()) IceCrosshairOverlay.setEnabled(activity, true);
        return mod;
    }

"""
    text = replace_once(text, create_anchor, custom_factory + create_anchor, "crosshair module factory")
    path.write_text(text, encoding="utf-8")


def patch_minecraft_activity(root: Path) -> None:
    path = root / "app/src/main/java/org/levimc/launcher/core/minecraft/MinecraftActivity.kt"
    text = path.read_text(encoding="utf-8")
    anchor = """    private fun startInbuiltModServices() {
        overlayManager = InbuiltOverlayManager(this)
        overlayManager?.showEnabledOverlays()
    }"""
    replacement = """    private fun startInbuiltModServices() {
        overlayManager = InbuiltOverlayManager(this)
        overlayManager?.showEnabledOverlays()
        org.levimc.launcher.core.mods.inbuilt.overlay.IceCrosshairOverlay.restore(this)
    }"""
    path.write_text(replace_once(text, anchor, replacement, "Minecraft game-session module restore"), encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch_ice_modules.py <LeviLauncher-source-directory>")
    root = Path(sys.argv[1]).resolve()
    source = Path(__file__).resolve().parent / "modules" / "IceCrosshairOverlay.java"
    destination = root / OVERLAY_DIR / "IceCrosshairOverlay.java"
    if not source.is_file():
        raise RuntimeError(f"Missing Ice module source: {source}")
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.exists():
        raise RuntimeError(f"Refusing to overwrite unexpected upstream file: {destination}")
    shutil.copyfile(source, destination)
    patch_provider(root)
    patch_minecraft_activity(root)
    print("Installed Ice Client Custom Crosshair module into the in-game module registry.")


if __name__ == "__main__":
    main()
