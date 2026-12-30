package org.lineageos.pcsmartpointer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * At boot and after an update of this app, for each user: shows or hides the pointer's settings by edition
 * ([Edition]). Installing or removing the Google apps add-on reboots, so the next boot puts it right.
 */
class EditionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Edition.applyScreens(context)
}
