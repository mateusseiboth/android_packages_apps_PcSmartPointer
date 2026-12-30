package org.lineageos.pcsmartpointer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Puts the picks on the clipboard. */
object ClipboardWriter {
    private const val TAG = "PcSmartPointer"
    private const val DELAY_MS = 500L

    private val handler = Handler(Looper.getMainLooper())

    /**
     * Once the pointer's window is gone and the app below has the focus back (#732). Set while the pointer had
     * the focus, apps watching the clipboard were refused it ("not in focus") and missed the new clip. The
     * focus returns about a quarter of a second after the window closes. For text and this app's own images.
     */
    fun setAfterClose(context: Context, clip: ClipData) {
        val app = context.applicationContext
        handler.postDelayed({ setNow(app, clip) }, DELAY_MS)
    }

    /**
     * At once, for another app's uri: the clipboard checks the read grant when the clip is set, and the grant
     * this app got with the screen ends with the pointer's window.
     */
    fun setNow(context: Context, clip: ClipData) {
        try {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        } catch (e: SecurityException) {
            Log.w(TAG, "The clipboard refused the clip", e)
        }
    }
}
