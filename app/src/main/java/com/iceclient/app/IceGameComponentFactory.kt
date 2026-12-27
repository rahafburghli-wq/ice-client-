package com.iceclient.app

import android.app.Activity
import android.app.AppComponentFactory
import android.content.Intent

/**
 * Resolves the official Minecraft Activity from the installed game's class loader.
 *
 * The Activity component itself is declared by Ice in AndroidManifest.xml, so Android
 * starts it in Ice's :minecraft process. No external Minecraft Activity is started.
 */
class IceGameComponentFactory : AppComponentFactory() {
    override fun instantiateActivity(
        classLoader: ClassLoader,
        className: String,
        intent: Intent?
    ): Activity {
        if (className != IceMinecraftRuntime.MAIN_ACTIVITY_CLASS) {
            return super.instantiateActivity(classLoader, className, intent)
        }

        val gameClassLoader = IceHostApplication.requireGameClassLoader()
        val activityClass = Class.forName(className, true, gameClassLoader)
        if (!Activity::class.java.isAssignableFrom(activityClass)) {
            throw InstantiationException("$className is not an Android Activity")
        }

        return try {
            val constructor = activityClass.getDeclaredConstructor()
            constructor.isAccessible = true
            constructor.newInstance() as Activity
        } catch (error: ReflectiveOperationException) {
            val failure = InstantiationException("Unable to create the installed Minecraft Activity: ${error.message}")
            failure.initCause(error)
            throw failure
        }
    }
}
