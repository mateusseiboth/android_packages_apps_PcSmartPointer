package org.lineageos.pcsmartpointer

import android.app.Activity
import android.app.contextualsearch.CallbackToken
import android.app.contextualsearch.ContextualSearchManager
import android.app.contextualsearch.ContextualSearchState
import android.content.Intent
import android.graphics.Bitmap
import android.os.OutcomeReceiver
import android.util.Log
import org.lineageos.pcsmartpointer.region.RegionCapture
import org.lineageos.pcsmartpointer.region.Snapshot
import org.lineageos.pcsmartpointer.region.SnapshotStore

/**
 * Where the frozen screen of [PointerActivity] comes from: the contextual search service (the pointer)
 * or this app's own capture (the area tool, [RegionCapture]).
 */
interface ScreenSource {
    val screenshot: Bitmap?

    /** Protected windows came out black. */
    val isSecure: Boolean

    /** The area tool keeps one area at a time; the pointer picks up to ten things. */
    val isSingleRegion: Boolean

    val hintRes: Int

    /** The things on screen; may call back more than once (once per window), on the main thread. */
    fun requestTargets(activity: Activity, onTargets: (List<Target>) -> Unit)
}

object ScreenSources {
    private val BY_ACTION: Map<String, (Intent) -> ScreenSource> = mapOf(
        RegionCapture.ACTION_SHOW to { _: Intent -> CapturedScreen(SnapshotStore.take()) },
    )

    fun create(intent: Intent): ScreenSource =
        intent.action?.let(BY_ACTION::get)?.invoke(intent) ?: ContextualSearchScreen(intent)
}

/** The pointer: the service's screenshot and the text of the windows on screen. */
private class ContextualSearchScreen(private val intent: Intent) : ScreenSource {
    override val screenshot: Bitmap? =
        intent.getParcelableExtra(ContextualSearchManager.EXTRA_SCREENSHOT, Bitmap::class.java)

    override val isSecure: Boolean =
        intent.getBooleanExtra(ContextualSearchManager.EXTRA_FLAG_SECURE_FOUND, false)

    override val isSingleRegion: Boolean = false

    override val hintRes: Int = HINTS.getValue(isSecure)

    override fun requestTargets(activity: Activity, onTargets: (List<Target>) -> Unit) {
        val token = intent.getParcelableExtra(ContextualSearchManager.EXTRA_TOKEN, CallbackToken::class.java)
            ?: return
        token.getContextualSearchState(activity.mainExecutor, object : OutcomeReceiver<ContextualSearchState, Throwable> {
            override fun onResult(state: ContextualSearchState) = onTargets(TargetFinder.findTargets(state))

            override fun onError(error: Throwable) {
                Log.w(TAG, "No text from the windows on screen", error)
            }
        })
    }

    companion object {
        private const val TAG = "PcSmartPointer"

        /** Protected windows come out black in the screenshot: the hint says so. */
        private val HINTS = mapOf(false to R.string.hint, true to R.string.hint_secure)
    }
}

/** The area tool: only the picture, so the person drags over an area of it. */
private class CapturedScreen(snapshot: Snapshot?) : ScreenSource {
    override val screenshot: Bitmap? = snapshot?.bitmap

    override val isSecure: Boolean = snapshot?.isSecure == true

    override val isSingleRegion: Boolean = true

    override val hintRes: Int = HINTS.getValue(isSecure)

    override fun requestTargets(activity: Activity, onTargets: (List<Target>) -> Unit) = Unit

    companion object {
        private val HINTS = mapOf(false to R.string.region_hint, true to R.string.hint_secure)
    }
}
