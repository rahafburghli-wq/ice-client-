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

        IceHostApplication.recordHostStage("component_factory.begin")
        try {
            val gameClassLoader = IceHostApplication.requireGameClassLoader()
            IceHostApplication.recordHostStage("component_factory.class_initialization")
            val activityClass = Class.forName(className, true, gameClassLoader)
            IceHostApplication.recordHostStage("component_factory.class_initialized")
            if (!Activity::class.java.isAssignableFrom(activityClass)) {
                throw InstantiationException("$className is not an Android Activity")
            }

            val constructor = activityClass.getDeclaredConstructor()
            constructor.isAccessible = true
            val activity = constructor.newInstance() as Activity
            IceHostApplication.recordHostStage("component_factory.activity_instantiated")
            return activity
        } catch (error: Throwable) {
            IceHostApplication.recordHostFailure("component_factory.instantiate_activity", error)
            throw error
        }
    }
}
