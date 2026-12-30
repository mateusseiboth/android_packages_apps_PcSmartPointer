package org.lineageos.pcsmartpointer

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Where "Search image" sends a picture.
 *
 * - Google Lens, when an app has it: the Google app (Google apps edition) or the Google Lens app takes the
 *   picture straight from a share (ACTION_SEND, image/png), so the search opens on it at once.
 * - Otherwise (the microG edition has no Lens): the picture goes to the clipboard and [WEB_URL] opens in
 *   the default browser, where Ctrl+V searches it. No web search takes a picture in a link, and uploading it
 *   from here would send it somewhere the person did not pick.
 */
object ImageSearch {
    private val LENS_PACKAGES = listOf(
        "com.google.android.googlequicksearchbox",
        "com.google.ar.lens",
    )

    /** The Google app shares to several of its screens; Lens is the one with this in its class name. */
    private const val LENS_NAME = "lens"

    const val WEB_URL = "https://images.google.com/"

    val webUri: Uri = Uri.parse(WEB_URL)

    /** Lens' share screen, or null where no app has it. */
    fun findLens(pm: PackageManager): ComponentName? =
        LENS_PACKAGES.firstNotNullOfOrNull { findLensIn(pm, it) }

    private fun findLensIn(pm: PackageManager, packageName: String): ComponentName? =
        pm.queryIntentActivities(
            Intent(Intent.ACTION_SEND).setType("image/png").setPackage(packageName),
            PackageManager.ResolveInfoFlags.of(0),
        )
            .map { it.activityInfo }
            .firstOrNull { it.name.contains(LENS_NAME, ignoreCase = true) }
            ?.let { ComponentName(it.packageName, it.name) }
}
