package org.lineageos.pcsmartpointer.region

import android.graphics.Bitmap

/** One picture of a display; [isSecure] when protected windows came out black in it. */
class Snapshot(val bitmap: Bitmap, val isSecure: Boolean)

/**
 * Hands the area tool's picture from [RegionCapture] to PointerActivity, in the same process: too big for
 * an intent extra, and gone once read so the process does not keep a screen's worth of pixels.
 */
object SnapshotStore {
    @Volatile
    private var last: Snapshot? = null

    fun put(snapshot: Snapshot) {
        last = snapshot
    }

    fun take(): Snapshot? = last.also { last = null }
}
