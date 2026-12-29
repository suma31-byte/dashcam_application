package com.boat.dashcamcompanion.record

import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Records the dashcam's live H.264 stream straight into a playable MP4 (no re-encoding) for
 * "Trips & Recordings". Next to each video, a small JSON file stores the wall-clock start time,
 * so the timeline can show real times and the potholes found during the recording.
 *   Movies/trips/trip_yyyyMMdd_HHmmss.mp4 (+ .json)
 */
class Mp4Recorder(context: Context) {
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "trips")

    private var muxer: MediaMuxer? = null
    private var file: File? = null
    private var track = -1
    private var started = false
    private var sps: ByteArray? = null
    private var pps: ByteArray? = null
    private var firstRtp = 0L
    private var lastPtsUs = -1L
    private var startWallMs = 0L
    private var firstFrameWallMs = 0L

    val isRecording: Boolean @Synchronized get() = muxer != null

    @Synchronized
    fun start(cameraName: String): File? = try {
        dir.mkdirs()
        val f = File(dir, "trip_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4")
        muxer = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        file = f; started = false; track = -1; lastPtsUs = -1; startWallMs = System.currentTimeMillis()
        this.cameraName = cameraName
        f
    } catch (e: Exception) {
        Log.w(TAG, "start failed", e); muxer = null; null
    }

    private var cameraName = ""

    /** One access unit (Annex-B, as received from the camera) with its 90 kHz RTP timestamp. */
    @Synchronized
    fun writeAccessUnit(au: ByteArray, rtpTimestamp: Long) {
        val m = muxer ?: return
        try {
            val nals = splitAnnexB(au)
            var key = false
            for (n in nals) when (n[0].toInt() and 0x1F) {
                7 -> sps = n
                8 -> pps = n
                5 -> key = true
            }
            if (!started) {
                val s = sps ?: return
                val p = pps ?: return
                if (!key) return                                   // start with a key frame
                val (w, h) = SpsSize.parse(s) ?: (960 to 544)
                val fmt = MediaFormat.createVideoFormat("video/avc", w, h)
                fmt.setByteBuffer("csd-0", ByteBuffer.wrap(START + s))
                fmt.setByteBuffer("csd-1", ByteBuffer.wrap(START + p))
                track = m.addTrack(fmt)
                m.start()
                started = true
                firstRtp = rtpTimestamp
                firstFrameWallMs = System.currentTimeMillis()
            }
            var pts = ((rtpTimestamp - firstRtp) and 0xFFFFFFFFL) * 1_000_000L / 90_000L
            if (pts <= lastPtsUs) pts = lastPtsUs + 1_000
            lastPtsUs = pts
            val info = MediaCodec.BufferInfo().apply { set(0, au.size, pts, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0) }
            m.writeSampleData(track, ByteBuffer.wrap(au), info)
        } catch (e: Exception) {
            Log.w(TAG, "write failed, stopping", e)
            stop()
        }
    }

    /** Finishes the MP4; returns it, or null if nothing was recorded. */
    @Synchronized
    fun stop(): File? {
        val m = muxer ?: return null
        val f = file
        try { if (started) m.stop() } catch (e: Exception) { Log.w(TAG, "stop failed", e) }
        try { m.release() } catch (_: Exception) {}
        muxer = null
        if (!started || f == null) { f?.delete(); return null }
        val durationMs = lastPtsUs / 1000
        File(f.path.removeSuffix(".mp4") + ".json").writeText(JSONObject()
            .put("start", firstFrameWallMs).put("duration", durationMs).put("camera", cameraName).toString())
        return f
    }

    companion object {
        private const val TAG = "Mp4Recorder"
        private val START = byteArrayOf(0, 0, 0, 1)

        /** NAL units (without start codes) of an Annex-B buffer. */
        fun splitAnnexB(b: ByteArray): List<ByteArray> {
            val out = ArrayList<ByteArray>()
            var i = 0
            var start = -1
            while (i + 3 <= b.size) {
                val sc3 = b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 1
                val sc4 = i + 4 <= b.size && b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 0 && b[i + 3].toInt() == 1
                if (sc3 || sc4) {
                    if (start >= 0) out.add(b.copyOfRange(start, i))
                    i += if (sc4) 4 else 3
                    start = i
                } else i++
            }
            if (start >= 0 && start < b.size) out.add(b.copyOfRange(start, b.size))
            else if (start < 0 && b.isNotEmpty()) out.add(b)
            return out.filter { it.isNotEmpty() }.map { trimTrailingZeros(it) }
        }

        private fun trimTrailingZeros(n: ByteArray): ByteArray {
            var e = n.size
            while (e > 1 && n[e - 1].toInt() == 0) e--
            return if (e == n.size) n else n.copyOf(e)
        }
    }
}

/** Width and height from an H.264 SPS (cropping applied). */
object SpsSize {
    fun parse(nal: ByteArray): Pair<Int, Int>? = try {
        val rbsp = ArrayList<Byte>()
        var zeros = 0
        for (i in 1 until nal.size) {                          // skip NAL header, remove emulation bytes
            val v = nal[i].toInt() and 0xFF
            if (zeros >= 2 && v == 3) { zeros = 0; continue }
            zeros = if (v == 0) zeros + 1 else 0
            rbsp.add(nal[i])
        }
        val r = BitReader(rbsp.toByteArray())
        val profile = r.u(8); r.u(8); r.u(8); r.ue()
        var chroma = 1
        if (profile in listOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            chroma = r.ue()
            if (chroma == 3) r.u(1)
            r.ue(); r.ue(); r.u(1)
            if (r.u(1) == 1) {
                for (i in 0 until if (chroma != 3) 8 else 12) if (r.u(1) == 1) {
                    var last = 8; var next = 8
                    for (j in 0 until if (i < 6) 16 else 64) {
                        if (next != 0) next = (last + r.se() + 256) % 256
                        last = if (next == 0) last else next
                    }
                }
            }
        }
        r.ue()
        when (r.ue()) {
            0 -> r.ue()
            1 -> { r.u(1); r.se(); r.se(); repeat(r.ue()) { r.se() } }
        }
        r.ue(); r.u(1)
        val wMbs = r.ue() + 1
        val hMaps = r.ue() + 1
        val frameMbsOnly = r.u(1)
        if (frameMbsOnly == 0) r.u(1)
        r.u(1)
        var cl = 0; var cr = 0; var ct = 0; var cb = 0
        if (r.u(1) == 1) { cl = r.ue(); cr = r.ue(); ct = r.ue(); cb = r.ue() }
        val cropX = if (chroma == 0) 1 else 2
        val cropY = (if (chroma == 1) 2 else 1) * (2 - frameMbsOnly)
        (wMbs * 16 - (cl + cr) * cropX) to ((2 - frameMbsOnly) * hMaps * 16 - (ct + cb) * cropY)
    } catch (e: Exception) { null }

    private class BitReader(val b: ByteArray) {
        var pos = 0
        fun u(n: Int): Int { var v = 0; repeat(n) { v = (v shl 1) or bit() }; return v }
        fun bit(): Int { val v = (b[pos / 8].toInt() shr (7 - pos % 8)) and 1; pos++; return v }
        fun ue(): Int { var z = 0; while (bit() == 0) z++; return (1 shl z) - 1 + u(z) }
        fun se(): Int { val k = ue(); return if (k % 2 == 1) (k + 1) / 2 else -(k / 2) }
    }
}
