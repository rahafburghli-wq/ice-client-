package org.levimc.launcher.core.minecraft

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Ice-specific modification of LeviLauncher's Android runtime return bridge.
 * Changed: return to Ice Client instead of launching LeviLauncher's own launcher.
 */
object MinecraftProcessRestarter {
    fun restartLauncherAfterMinecraftExit(context: Context) {
        val intent = Intent().setClassName(context, "com.iceclient.app.MainActivity").apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            if (context is Activity) context.finish()
        }
    }
}
