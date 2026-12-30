package org.lineageos.pcsmartpointer

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri

/** What the actions need from the screen that shows them. */
interface ActionHost {
    val activity: Activity

    /** The screenshot under a target, for images and areas; null when the screen was protected there. */
    fun cropImage(target: Target): Bitmap?

    /** A content uri other apps may read, for an image this app made. */
    fun shareImage(bitmap: Bitmap): Uri?

    /** A content uri for the clipboard, which SystemUI in another user reads too ([ImageStore.writeClipboard]). */
    fun clipImage(bitmap: Bitmap): Uri?

    fun showMessage(resId: Int)

    fun openAssistant(selection: List<Target>)

    fun close()
}
