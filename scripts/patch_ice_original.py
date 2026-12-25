#!/usr/bin/env python3
"""Apply the Ice-owned Android home surface to the open game-runtime foundation."""
from pathlib import Path
import shutil
import sys

UPSTREAM_MAIN = Path("app/src/main/java/org/levimc/launcher/ui/activities/MainActivity.java")
ICE_SOURCE = Path("scripts/ice/IceHomeUi.java")
ICE_DEST = Path("app/src/main/java/com/iceclient/launcher/ui/IceHomeUi.java")

def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"Expected one {label} anchor, found {count}")
    return text.replace(old, new, 1)

def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch_ice_original.py <Android-project-root>")
    root = Path(sys.argv[1]).resolve()
    source = Path(__file__).resolve().parent.parent / "scripts" / "ice" / "IceHomeUi.java"
    destination = root / ICE_DEST
    activity = root / UPSTREAM_MAIN
    if not source.is_file() or not activity.is_file():
        raise RuntimeError("Ice UI source or Android MainActivity is missing")
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(source, destination)

    text = activity.read_text(encoding="utf-8")
    import_anchor = "import org.levimc.launcher.ui.activities.BaseActivity;\n"
    if import_anchor not in text:
        import_anchor = "import org.levimc.launcher.databinding.ActivityMainBinding;\n"
    text = replace_once(text, import_anchor, import_anchor + "import com.iceclient.launcher.ui.IceHomeUi;\n",
                        "Ice-owned home UI import")
    text = replace_once(text, "        setContentView(binding.getRoot());",
                        "        setContentView(binding.getRoot());\n        IceHomeUi.install(this);",
                        "Ice home surface install")

    wrapper_anchor = "    private void launchGame() {"
    wrappers = """    // Narrow bridge from the Ice-owned UI into the established Bedrock session engine.
    public void iceLaunchGame() { launchGame(); }
    public void iceOpenMods() { openModsFullscreen(); }
    public void iceOpenContent() { openContentManagement(); }
    public void iceSelectVersion() { showVersionSelectDialog(); }
    public void iceOpenInstanceSettings() { openInstanceSettings(); }

"""
    text = replace_once(text, wrapper_anchor, wrappers + wrapper_anchor, "Ice UI action bridge")
    activity.write_text(text, encoding="utf-8")
    print("Installed Ice-owned home UI and narrow game-session action bridge.")

if __name__ == "__main__":
    main()
