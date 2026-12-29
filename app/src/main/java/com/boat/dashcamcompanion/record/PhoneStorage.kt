package com.boat.dashcamcompanion.record

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.OutputStream

/**
 * Saves videos and photos to the PHONE's shared storage, where Gallery and Files apps see them:
 *   Movies/boAt Dashcam   (videos)      Pictures/boAt Dashcam   (photos)
 * Android 10+: through MediaStore (no permission needed). Android 8-9: the public folder directly
 * (needs WRITE_EXTERNAL_STORAGE, declared up to SDK 28).
 */
object PhoneStorage {
    private const val TAG = "PhoneStorage"
    const val FOLDER = "boAt Dashcam"

    fun isVideo(name: String) = name.substringAfterLast('.').lowercase() in listOf("mp4", "mov", "ts", "avi", "h264")
    fun mime(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "ts" -> "video/mp2t"; "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"; else -> "video/mp4"
    }
    fun folderLabel(name: String) = (if (isVideo(name)) "Movies/" else "Pictures/") + FOLDER

    /**
     * Creates a file in phone storage and lets [write] fill it. Returns the content Uri (or a file Uri
     * on Android 8-9), or null on failure; a failed or cancelled write leaves nothing behind.
     */
    fun save(c: Context, displayName: String, write: (OutputStream) -> Boolean): Uri? {
        val video = isVideo(displayName)
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime(displayName))
                    put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/" + FOLDER)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val coll = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                           else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = c.contentResolver.insert(coll, values) ?: return null
                val ok = c.contentResolver.openOutputStream(uri)?.use { write(it) } == true
                if (!ok) { c.contentResolver.delete(uri, null, null); return null }
                c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(
                    if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), FOLDER).apply { mkdirs() }
                val f = File(dir, displayName)
                val ok = f.outputStream().use { write(it) }
                if (!ok) { f.delete(); return null }
                MediaScannerConnection.scanFile(c, arrayOf(f.absolutePath), arrayOf(mime(displayName)), null)
                Uri.fromFile(f)
            }
        } catch (e: Exception) {
            Log.w(TAG, "save $displayName failed", e); null
        }
    }

    /** Copies an app file (recording, clip, snapshot) to phone storage. */
    fun copy(c: Context, src: File, displayName: String = src.name, progress: (Float) -> Unit = {}): Uri? =
        save(c, displayName) { out ->
            val total = src.length().coerceAtLeast(1)
            src.inputStream().use { input ->
                val buf = ByteArray(256 * 1024); var done = 0L
                while (true) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); done += n; progress(done.toFloat() / total) }
            }
            true
        }
}
