package com.iceclient.launcher.ui;

import java.util.List;

/**
 * Narrow boundary between Ice's own launcher interface and its game/session backend.
 * An Ice-owned Activity can implement this without inheriting a third-party launcher UI.
 */
public interface IceLauncherHost {
    void iceLaunchGame();
    void iceSelectVersion();
    void iceImportLevipack();
    void iceOpenContent();
    void iceOpenInstanceSettings();
    List<IceModInfo> iceGetInstalledMods();
    void iceSetModEnabled(String modId, boolean enabled);
}
