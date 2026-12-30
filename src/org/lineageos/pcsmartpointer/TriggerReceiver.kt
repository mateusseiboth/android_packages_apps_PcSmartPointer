package org.lineageos.pcsmartpointer

import android.app.contextualsearch.ContextualSearchConfig
import android.app.contextualsearch.ContextualSearchManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.Display

/**
 * SystemUI's call on a pointer shake or Meta+G, sent in the person's user with where the pointer is.
 *
 * It asks the contextual search service to open [PointerActivity]: the service takes the screenshot and
 * the text of the windows on screen as the system, which no app can do by itself. The call is made here,
 * in the person's user, because the service opens the activity in the caller's user and SystemUI runs in
 * the headless system user. A trampoline activity would not do: it would be the window in front when the
 * service looks at the screen.
 *
 * The same trigger while the pointer is open closes it, like on a Googlebook. Ignored in the Google apps
 * edition ([Edition]), where the contextual search service would open the Google app instead.
 */
class TriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!PointerSettings.isEnabled(context) || !Edition.hasPointer(context)) return
        if (PointerActivity.closeShowing()) return
        val manager = context.getSystemService(ContextualSearchManager::class.java) ?: return
        val entrypoint = intent.getIntExtra(EXTRA_ENTRYPOINT, ContextualSearchManager.ENTRYPOINT_SYSTEM_ACTION)
        try {
            manager.startContextualSearch(entrypoint, buildConfig(intent))
        } catch (e: SecurityException) {
            Log.w(TAG, "The contextual search service refused the call", e)
        }
    }

    private fun buildConfig(intent: Intent): ContextualSearchConfig {
        val displayId = intent.getIntExtra(EXTRA_DISPLAY_ID, Display.DEFAULT_DISPLAY)
        val x = intent.getIntExtra(EXTRA_X, NO_POSITION)
        val y = intent.getIntExtra(EXTRA_Y, NO_POSITION)
        val extras = Bundle().apply {
            putInt(EXTRA_X, x)
            putInt(EXTRA_Y, y)
        }
        return ContextualSearchConfig.Builder()
            .setDisplayId(displayId)
            .setSourceBounds(buildPointerBounds(x, y))
            .setIntentExtras(extras)
            .build()
    }

    /** The pixel under the pointer, which PointerActivity preselects; none when SystemUI did not know. */
    private fun buildPointerBounds(x: Int, y: Int): Rect? =
        Rect(x, y, x + 1, y + 1).takeIf { x != NO_POSITION && y != NO_POSITION }

    companion object {
        private const val TAG = "PcSmartPointer"

        /** Sent by SystemUI's ContextualCursorLauncher; the names must match it. */
        const val ACTION_TRIGGER = "org.lineageos.pcsmartpointer.action.TRIGGER"
        const val EXTRA_X = "org.lineageos.pcsmartpointer.extra.X"
        const val EXTRA_Y = "org.lineageos.pcsmartpointer.extra.Y"
        const val EXTRA_DISPLAY_ID = "org.lineageos.pcsmartpointer.extra.DISPLAY_ID"
        const val EXTRA_ENTRYPOINT = "org.lineageos.pcsmartpointer.extra.ENTRYPOINT"
        const val NO_POSITION = Int.MIN_VALUE
    }
}
