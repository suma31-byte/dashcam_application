package com.boat.dashcamcompanion.record

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

/**
 * Saves the live stream as a normal, playable MP4 (video.mp4 in the recording folder) next to the
 * raw video.h264 used for training. The camera's H.264 frames are stored as they are (no
 * re-encoding), with timestamps taken from the RTP clock (90 kHz).
 */
class Mp4StreamWriter {
    private val lock = Any()
    private var muxer: MediaMuxer? = null
    private var track = -1
    private var file: File? = null
    private var config: ByteArray? = null
    private var firstRtp = -1L
    private var lastRtp = 0L
    private var rtpOffset = 0L
    private var samples = 0

    /** Latest SPS/PPS from the stream (Annex B); needed before the file can be started. */
    fun setCodecConfig(annexB: ByteArray) { synchronized(lock) { config = annexB } }

    fun start(target: File) {
        synchronized(lock) {
            stopLocked()
            file = target; firstRtp = -1; rtpOffset = 0; samples = 0
        }
    }

    /** One complete frame (Annex B) with its RTP timestamp. Frames before the first key frame are skipped. */
    fun write(annexB: ByteArray, rtpTimestamp: Long) {
        synchronized(lock) { writeLocked(annexB, rtpTimestamp) }
    }

    private fun writeLocked(annexB: ByteArray, rtpTimestamp: Long) {
        val target = file ?: return
        val key = H264.isKeyFrame(annexB)
        if (muxer == null) {
            if (!key) return                                   // start cleanly on a key frame
            val cfg = config ?: H264.configFrom(annexB) ?: return
            val sps = H264.nals(cfg).firstOrNull { H264.type(it) == 7 } ?: return
            val pps = H264.nals(cfg).firstOrNull { H264.type(it) == 8 } ?: return
            val (w, h) = H264.spsSize(sps) ?: (1920 to 1080)
            val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(H264.START + sps))
                setByteBuffer("csd-1", ByteBuffer.wrap(H264.START + pps))
            }
            try {
                muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also {
                    track = it.addTrack(fmt); it.start()
                }
            } catch (e: Exception) {
                Log.w(TAG, "could not start MP4", e); muxer = null; return
            }
        }
        // RTP timestamps are 32-bit: handle the wrap-around
        if (firstRtp < 0) { firstRtp = rtpTimestamp; lastRtp = rtpTimestamp }
        if (rtpTimestamp < lastRtp && lastRtp - rtpTimestamp > 0x7FFFFFFFL) rtpOffset += 0x100000000L
        lastRtp = rtpTimestamp
        val ptsUs = (rtpTimestamp + rtpOffset - firstRtp) * 1_000_000L / 90_000L
        val info = MediaCodec.BufferInfo().apply {
            set(0, annexB.size, ptsUs, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
        }
        try {
            muxer?.writeSampleData(track, ByteBuffer.wrap(annexB), info); samples++
        } catch (e: Exception) { Log.w(TAG, "write failed", e) }
    }

    fun stop(): File? = synchronized(lock) { stopLocked() }

    private fun stopLocked(): File? {
        val f = file
        try { muxer?.stop() } catch (e: Exception) { Log.w(TAG, "stop failed", e) }
        try { muxer?.release() } catch (_: Exception) {}
        muxer = null; file = null
        if (f != null && samples == 0) f.delete()
        return f?.takeIf { it.exists() }
    }

    private companion object { const val TAG = "Mp4StreamWriter" }
}

/** Cutting a part out of a recording, without re-encoding. */
object ClipCutter {
    /** Length of a video file in ms (0 if unknown). */
    fun durationMs(file: File): Long = try {
        MediaMetadataRetriever().run {
            setDataSource(file.absolutePath)
            val d = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            release(); d
        }
    } catch (_: Exception) { 0L }

    /**
     * Copies [startMs]..[endMs] of [src] into [dst]. The clip starts at the key frame at or before
     * [startMs] (a cut can only start on a key frame without re-encoding). Returns true on success.
     */
    fun cut(src: File, dst: File, startMs: Long, endMs: Long, progress: (Float) -> Unit = {}): Boolean {
        val ex = MediaExtractor()
        var mux: MediaMuxer? = null
        return try {
            ex.setDataSource(src.absolutePath)
            val trackIn = (0 until ex.trackCount).first {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            val format = ex.getTrackFormat(trackIn)
            ex.selectTrack(trackIn)
            mux = MediaMuxer(dst.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackOut = mux.addTrack(format)
            mux.start()
            ex.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buf = ByteBuffer.allocate(if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1 shl 20) else 4 shl 20)
            val info = MediaCodec.BufferInfo()
            val endUs = endMs * 1000
            var first = -1L
            var written = 0
            while (true) {
                val size = ex.readSampleData(buf, 0)
                if (size < 0) break
                val t = ex.sampleTime
                if (t > endUs) break
                if (first < 0) first = t
                val flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0, size, t - first, flags)
                mux.writeSampleData(trackOut, buf, info)
                written++
                if (endUs > startMs * 1000) progress(((t - startMs * 1000).toFloat() / (endUs - startMs * 1000)).coerceIn(0f, 1f))
                ex.advance()
            }
            mux.stop()
            written > 0
        } catch (e: Exception) {
            Log.w("ClipCutter", "cut failed", e); dst.delete(); false
        } finally {
            try { mux?.release() } catch (_: Exception) {}
            ex.release()
        }
    }
}

/** Small H.264 helpers (Annex B). */
internal object H264 {
    val START = byteArrayOf(0, 0, 0, 1)

    fun nals(annexB: ByteArray): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var i = 0; var start = -1
        while (i + 3 <= annexB.size) {
            val sc3 = annexB[i] == 0.toByte() && annexB[i + 1] == 0.toByte() && annexB[i + 2] == 1.toByte()
            if (sc3) {
                if (start >= 0) {
                    var end = i
                    if (end > start && annexB[end - 1] == 0.toByte()) end--   // 4-byte start code
                    out += annexB.copyOfRange(start, end)
                }
                start = i + 3; i += 3
            } else i++
        }
        if (start in 0 until annexB.size) out += annexB.copyOfRange(start, annexB.size)
        return out.filter { it.isNotEmpty() }
    }

    fun type(nal: ByteArray) = nal[0].toInt() and 0x1F
    fun isKeyFrame(annexB: ByteArray) = nals(annexB).any { type(it) == 5 }
    fun configFrom(annexB: ByteArray): ByteArray? {
        val n = nals(annexB)
        val sps = n.firstOrNull { type(it) == 7 } ?: return null
        val pps = n.firstOrNull { type(it) == 8 } ?: return null
        return START + sps + START + pps
    }

    /** Width and height from an SPS NAL (without start code). */
    fun spsSize(sps: ByteArray): Pair<Int, Int>? = try {
        val rbsp = ArrayList<Byte>(sps.size)
        var zeros = 0
        for (b in sps) {
            if (zeros >= 2 && b == 3.toByte()) { zeros = 0; continue }
            zeros = if (b == 0.toByte()) zeros + 1 else 0
            rbsp += b
        }
        val r = Bits(rbsp.toByteArray())
        r.u(8)                                   // NAL header
        val profile = r.u(8); r.u(8); r.u(8); r.ue()
        if (profile in intArrayOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            val chroma = r.ue(); if (chroma == 3) r.u(1)
            r.ue(); r.ue(); r.u(1)
            if (r.u(1) == 1) {
                for (i in 0 until (if (chroma != 3) 8 else 12)) if (r.u(1) == 1) {
                    var last = 8; var next = 8
                    for (j in 0 until (if (i < 6) 16 else 64)) {
                        if (next != 0) next = (last + r.se() + 256) % 256
                        if (next != 0) last = next
                    }
                }
            }
        }
        r.ue()
        val poc = r.ue()
        if (poc == 0) r.ue() else if (poc == 1) { r.u(1); r.se(); r.se(); repeat(r.ue()) { r.se() } }
        r.ue(); r.u(1)
        val wMbs = r.ue() + 1; val hMap = r.ue() + 1
        val frameMbsOnly = r.u(1)
        if (frameMbsOnly == 0) r.u(1)
        r.u(1)
        var cl = 0; var cr = 0; var ct = 0; var cb = 0
        if (r.u(1) == 1) { cl = r.ue(); cr = r.ue(); ct = r.ue(); cb = r.ue() }
        val w = wMbs * 16 - (cl + cr) * 2
        val h = (2 - frameMbsOnly) * hMap * 16 - (ct + cb) * 2 * (2 - frameMbsOnly)
        if (w > 0 && h > 0) w to h else null
    } catch (_: Exception) { null }

    private class Bits(val d: ByteArray) {
        var pos = 0
        fun u(n: Int): Int { var v = 0; repeat(n) { v = (v shl 1) or ((d[pos shr 3].toInt() shr (7 - (pos and 7))) and 1); pos++ }; return v }
        fun ue(): Int { var z = 0; while (u(1) == 0) z++; return (1 shl z) - 1 + (if (z > 0) u(z) else 0) }
        fun se(): Int { val k = ue(); return if (k and 1 == 1) (k + 1) / 2 else -(k / 2) }
    }
}
