package org.lineageos.pcsmartpointer

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The app is in both editions; the pointer only in the microG edition. The system tells which one this is:
 * the microG edition's overlay (device/pc/pc_x86_64 editions/PcSmartPointerFrameworkOverlay) makes this app
 * the contextual search app, the Google apps edition makes it the Google app. The area tool works in both.
 */
object Edition {
    /** Settings shows Smart pointer in the Mouse and the Touchpad pages only where this screen resolves. */
    private val POINTER_SCREENS = listOf(SettingsActivity::class.java)

    private val SCREEN_STATES = mapOf(
        true to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
        false to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
    )

    fun hasPointer(context: Context): Boolean =
        context.resources.getString(com.android.internal.R.string.config_defaultContextualSearchPackageName) ==
            context.packageName

    /** Hides the pointer's settings in the Google apps edition, so two pointers never answer one gesture. */
    fun applyScreens(context: Context) {
        val state = SCREEN_STATES.getValue(hasPointer(context))
        POINTER_SCREENS.forEach {
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, it),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
