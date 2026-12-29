package org.lineageos.pcsmartpointer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** Where the picked images go: Pictures for keeping, the cache for handing them to another app. */
object ImageStore {
    private const val TAG = "PcSmartPointer"
    private const val AUTHORITY = "org.lineageos.pcsmartpointer.files"
    private const val SHARED_DIR = "shared"
    private const val FOLDER = "Smart pointer"

    /** Pictures/Smart pointer, as a PNG; false when the storage refused it. */
    fun saveToPictures(context: Context, bitmap: Bitmap): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, buildName())
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
        } catch (e: IOException) {
            Log.w(TAG, "Could not save the image", e)
            resolver.delete(uri, null, null)
            false
        }
    }

    /**
     * A file in the cache other apps read through the FileProvider (clipboard, share sheet). One file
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

    private fun buildName(): String = "smart-pointer-${System.currentTimeMillis()}.png"
}
