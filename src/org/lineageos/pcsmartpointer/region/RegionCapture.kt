package org.lineageos.pcsmartpointer.region

import android.app.ActivityOptions
import android.app.WindowConfiguration
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManagerGlobal
import android.window.ScreenCaptureInternal
import android.window.ScreenCaptureInternal.CaptureArgs
import java.util.concurrent.Executors
import org.lineageos.pcsmartpointer.PointerActivity

/**
 * The area tool: a picture of the whole display first, then PointerActivity over it, frozen, to drag over
 * an area. The picture is taken before any window of ours is on screen, as the contextual search service
 * does for the pointer, so it holds exactly what the person saw: Android apps and Linux windows alike.
 *
 * The window manager's captureDisplay needs READ_FRAME_BUFFER (a signature permission; this app has the
 * platform certificate). Protected windows (FLAG_SECURE) come out black; the mouse pointer is left out.
 * Works in both editions: it does not use the contextual search service, which the Google apps edition
 * gives to the Google app.
 */
object RegionCapture {
    private const val TAG = "PcSmartPointer"

    /** PointerActivity with the area tool's picture (ScreenSources); only this app starts it. */
    const val ACTION_SHOW = "org.lineageos.pcsmartpointer.action.SHOW_REGION"

    /** android.gui.CompositionFilterFlag.FLAG_MOUSE_CURSOR (frameworks/native libs/gui). */
    private const val EXCLUDE_MOUSE_CURSOR = 1

    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Takes the picture of [displayId] after [delayMs] (time for the shade to close, from the tile) and opens
     * the area tool on it. [onDone] runs afterwards either way, off the main thread.
     */
    fun start(context: Context, displayId: Int, delayMs: Long, onDone: () -> Unit = {}) {
        val app = context.applicationContext
        mainHandler.postDelayed({
            worker.execute {
                captureAndShow(app, displayId)
                onDone()
            }
        }, delayMs)
    }

    private fun captureAndShow(context: Context, displayId: Int) {
        val snapshot = runCatching { capture(displayId) }
            .onFailure { Log.w(TAG, "Could not capture display $displayId", it) }
            .getOrNull()
            ?: return
        SnapshotStore.put(snapshot)
        show(context, displayId)
    }

    /** The display's picture, or null when the window manager gave none (it waits a few seconds at most). */
    private fun capture(displayId: Int): Snapshot? {
        val args = CaptureArgs.Builder()
            .setExclusionMask(EXCLUDE_MOUSE_CURSOR)
            .build()
        val listener = ScreenCaptureInternal.createSyncCaptureListener()
        val windowManager = WindowManagerGlobal.getWindowManagerService() ?: return null
        windowManager.captureDisplay(displayId, args, listener)
        val buffer = listener.getBuffer() ?: return null
        val bitmap = buffer.asBitmap() ?: return null
        return Snapshot(bitmap, buffer.containsSecureLayers())
    }

    /**
     * Full screen on the display it was taken on, with no animation or starting window, like the contextual
     * search service opens the pointer; a desktop window would not line up with the picture. Started from
     * the background (receiver, tile), which START_ACTIVITIES_FROM_BACKGROUND allows.
     */
    private fun show(context: Context, displayId: Int) {
        val intent = Intent(ACTION_SHOW)
            .setClass(context, PointerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeCustomTaskAnimation(context, 0, 0, null, null, null).apply {
            setDisableStartingWindow(true)
            setLaunchDisplayId(displayId)
            setLaunchWindowingMode(WindowConfiguration.WINDOWING_MODE_FULLSCREEN)
        }
        runCatching { context.startActivity(intent, options.toBundle()) }
            .onFailure { Log.w(TAG, "Could not open the area tool", it) }
    }
}
