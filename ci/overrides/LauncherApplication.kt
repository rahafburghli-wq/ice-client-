package org.levimc.launcher.core.minecraft

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.PreferenceManager
import org.levimc.launcher.core.crash.CrashReporter
import org.levimc.launcher.core.discord.DiscordPresence
import org.levimc.launcher.core.packages.PackageService
import org.levimc.launcher.core.news.NewsNotificationHelper
import org.levimc.launcher.settings.FeatureSettings
import org.levimc.launcher.ui.dialogs.LogcatOverlayManager

/**
 * Ice compatibility bridge.
 *
 * The launcher shell must remain usable even if an optional upstream service
 * cannot initialize on a particular Android device. Each service is isolated
 * so a failure in crash reporting, notifications, package discovery, or the
 * optional log overlay does not abort Application startup.
 */
open class LauncherApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        context = applicationContext

        initializeSafely("FeatureSettings") {
            FeatureSettings.init(applicationContext)
        }
        initializeSafely("CrashReporter") {
            CrashReporter.init(this)
        }

        val processName = try {
            Application.getProcessName()
        } catch (error: Throwable) {
            Log.w(TAG, "Could not resolve process name; continuing with launcher startup.", error)
            ""
        }
        if (processName.endsWith(":crash")) return

        initializeSafely("PackageService") {
            PackageService.init(this)
        }
        initializeSafely("NewsNotificationHelper") {
            NewsNotificationHelper.initialize(this)
        }
        initializeSafely("DefaultPreferences") {
            preferences = PreferenceManager.getDefaultSharedPreferences(this)
        }
        initializeSafely("LogcatOverlayManager") {
            LogcatOverlayManager.init(this)
        }
        initializeSafely("DiscordPresence") {
            DiscordPresence.initialize(this)
        }
    }

    private inline fun initializeSafely(name: String, operation: () -> Unit) {
        try {
            operation()
        } catch (error: Throwable) {
            Log.e(TAG, "Optional launcher service failed to initialize: $name", error)
        }
    }

    companion object {
        private const val TAG = "IceLauncherBridge"

        @JvmStatic
        lateinit var context: Context
            private set

        @JvmStatic
        lateinit var preferences: SharedPreferences
            private set
    }
}
