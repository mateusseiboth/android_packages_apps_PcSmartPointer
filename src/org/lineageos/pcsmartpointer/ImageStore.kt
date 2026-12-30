package org.lineageos.pcsmartpointer

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.UserHandle
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/**
 * Where the picked images go: Pictures for keeping and for the clipboard, the cache for handing them to
 * another app.
 */
object ImageStore {
    private const val TAG = "PcSmartPointer"
    private const val AUTHORITY = "org.lineageos.pcsmartpointer.files"
    private const val SHARED_DIR = "shared"
    private const val FOLDER = "Smart pointer"
    private const val CLIPBOARD_FOLDER = "$FOLDER/Clipboard"
    private const val PNG_MIME = "image/png"

    /** Copied images kept in [CLIPBOARD_FOLDER]: enough for a clipboard history, never more. */
    private const val CLIPBOARD_KEPT = 10

    private val IMAGES: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    /** Pictures/Smart pointer, as a PNG; false when the storage refused it. */
    fun saveToPictures(context: Context, bitmap: Bitmap): Boolean =
        insertPng(context.contentResolver, bitmap, FOLDER) != null

    /**
     * The image for the clipboard (#732): a PNG in Pictures/Smart pointer/Clipboard, its MediaStore uri with
     * the person's user in it. SystemUI shows the clipboard preview from user 0, where this app's cache
     * FileProvider (user 10) is out of reach: the preview stayed empty and a click on it crashed SystemUI.
     * MediaStore items it opens and hands to the editor, as with screenshots. Only the newest
     * [CLIPBOARD_KEPT] stay; null when the storage refused it.
     */
    fun writeClipboard(context: Context, bitmap: Bitmap): Uri? {
        val resolver = context.contentResolver
        val uri = insertPng(resolver, bitmap, CLIPBOARD_FOLDER) ?: return null
        deleteOldClipboardImages(resolver)
        return ContentProvider.maybeAddUserId(uri, UserHandle.myUserId())
    }

    /**
     * A file in the cache other apps read through the FileProvider (share sheet, Lens, PcViewer). One file
     * at a time: the previous one is replaced, so the cache never grows.
     */
    fun writeShared(context: Context, bitmap: Bitmap): Uri? {
        val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach(File::delete)
        val file = File(dir, buildName())
        return try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, AUTHORITY, file)
        } catch (e: IOException) {
            Log.w(TAG, "Could not write the image", e)
            null
        }
    }

    /** Pending until the PNG is written, so no app sees half a picture; null when the storage refused it. */
    private fun insertPng(resolver: ContentResolver, bitmap: Bitmap, folder: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, buildName())
            put(MediaStore.Images.Media.MIME_TYPE, PNG_MIME)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(IMAGES, values) ?: return null
        if (!writePng(resolver, uri, bitmap)) {
            resolver.delete(uri, null, null)
            return null
        }
        val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        return uri.takeIf { resolver.update(uri, published, null, null) > 0 }
    }

    private fun writePng(resolver: ContentResolver, uri: Uri, bitmap: Bitmap): Boolean =
        try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
        } catch (e: IOException) {
            Log.w(TAG, "Could not save the image", e)
            false
        }

    /** This app's own items in the clipboard folder, newest first, past the [CLIPBOARD_KEPT] newest. */
    private fun deleteOldClipboardImages(resolver: ContentResolver) {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val args = arrayOf("${Environment.DIRECTORY_PICTURES}/$CLIPBOARD_FOLDER/")
        val old = resolver.query(IMAGES, projection, selection, args, "${MediaStore.MediaColumns._ID} DESC")
            ?.use { cursor -> generateSequence { cursor.takeIf { it.moveToNext() }?.getLong(0) }.toList() }
            .orEmpty()
            .drop(CLIPBOARD_KEPT)
        old.forEach { resolver.delete(ContentUris.withAppendedId(IMAGES, it), null, null) }
    }

    private fun buildName(): String = "smart-pointer-${System.currentTimeMillis()}.png"
}
