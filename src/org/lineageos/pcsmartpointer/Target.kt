package org.lineageos.pcsmartpointer

import android.graphics.RectF
import android.net.Uri

/** What a picked thing is; each kind has its own actions (ActionCatalog). */
enum class TargetKind {
    TEXT,
    LINK,
    IMAGE,
    FILE,

    /** An area dragged over the screen: the screenshot cropped to it. */
    REGION,
}

/**
 * One thing on the screen the person can pick, in screen pixels (the screenshot's coordinates).
 * [bounds] is empty for what the app on screen described without a place (the page it shows, the file
 * it has open): those are offered in the action bar, never under the pointer.
 */
data class Target(
    val kind: TargetKind,
    val bounds: RectF,
    val text: String? = null,
    val url: String? = null,
    val uri: Uri? = null,
    val mimeType: String? = null,
) {
    val area: Float
        get() = bounds.width() * bounds.height()

    fun isPlaced(): Boolean = !bounds.isEmpty

    fun hasPoint(x: Float, y: Float): Boolean = bounds.contains(x, y)
}
