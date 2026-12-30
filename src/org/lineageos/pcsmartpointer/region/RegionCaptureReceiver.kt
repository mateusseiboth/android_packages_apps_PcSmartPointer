package org.lineageos.pcsmartpointer.region

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.Display
import org.lineageos.pcsmartpointer.PointerActivity
import org.lineageos.pcsmartpointer.TriggerReceiver

/**
 * The keyboard shortcut (Meta+Shift+S): frameworks KeyGestureController sends this in the person's user
 * with the display the key was pressed on. Always available, in both editions; nothing runs until it
 * comes. The same shortcut while the area tool (or the pointer) is open closes it.
 */
class RegionCaptureReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (PointerActivity.closeShowing()) return
        val displayId = intent.getIntExtra(EXTRA_DISPLAY_ID, Display.DEFAULT_DISPLAY)
            .takeIf { it != Display.INVALID_DISPLAY }
            ?: Display.DEFAULT_DISPLAY
        val pending = goAsync()
        RegionCapture.start(context, displayId, delayMs = 0) { pending.finish() }
    }

    companion object {
        /** Sent by frameworks KeyGestureController (KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA); must match it. */
        const val ACTION_CAPTURE = "org.lineageos.pcsmartpointer.action.CAPTURE_REGION"
        const val EXTRA_DISPLAY_ID = TriggerReceiver.EXTRA_DISPLAY_ID
    }
}
