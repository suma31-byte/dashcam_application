package com.boat.dashcamcompanion.record

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

/**
 * Cuts the part [startMs, endMs] out of a recording (no re-encoding: starts at the key frame
 * just before startMs) and saves it to the phone's gallery: Movies/boAt Dashcam.
 */
object ClipExporter {
    /** Returns where the clip was saved (shown to the user). Throws on failure. */
    fun export(context: Context, src: File, startMs: Long, endMs: Long, onProgress: (Int) -> Unit): String {
        val tmp = File(context.cacheDir, "clip_${System.currentTimeMillis()}.mp4")
        val ex = MediaExtractor()
        ex.setDataSource(src.path)
        val trackIdx = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
        ex.selectTrack(trackIdx)
        val format = ex.getTrackFormat(trackIdx)
        val mux = MediaMuxer(tmp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val out = mux.addTrack(format)
        mux.start()
        val buf = ByteBuffer.allocate(4 * 1024 * 1024)
        val info = MediaCodec.BufferInfo()
        val startUs = startMs * 1000
        val endUs = endMs * 1000
        ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        var first = -1L
        while (true) {
            val size = ex.readSampleData(buf, 0)
            if (size < 0) break
            val t = ex.sampleTime
            if (t > endUs) break
            if (first < 0) first = t
            info.set(0, size, t - first, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            mux.writeSampleData(out, buf, info)
            onProgress((((t - startUs).coerceAtLeast(0) * 100) / (endUs - startUs).coerceAtLeast(1)).toInt().coerceIn(0, 99))
            ex.advance()
        }
        mux.stop(); mux.release(); ex.release()
        val name = src.nameWithoutExtension + "_" + (startMs / 1000) + "-" + (endMs / 1000) + "s.mp4"
        val where = save(context, tmp, name)
        tmp.delete()
        onProgress(100)
        return where
    }

    private fun save(context: Context, tmp: File, name: String): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/boAt Dashcam")
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create the file in the gallery")
            context.contentResolver.openOutputStream(uri)!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
            return "Movies/boAt Dashcam/$name"
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "exports").apply { mkdirs() }
        tmp.copyTo(File(dir, name), overwrite = true)
        return dir.path + "/" + name
    }
}
