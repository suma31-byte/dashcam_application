package com.boat.dashcamcompanion.stream

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.view.Surface
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.net.URI

/**
 * Minimal RTSP client for cheap LIVE555-based IP/dash cams.
 *
 * Written for this project because ExoPlayer's RTSP extension does not follow the
 * server's Content-Base header when the SDP declares session-level aggregate control
 * ("a=control:*"): it keeps sending PLAY to the original request URL instead of the
 * per-session URL the server just handed out in DESCRIBE, so LIVE555 always answers
 * "404 Stream Not Found". This client resolves DESCRIBE/SETUP/PLAY targets the way
 * LIVE555 actually expects, uses RTP-over-RTSP (interleaved TCP) to avoid any UDP/NAT
 * concerns on the camera's own Wi-Fi AP, and depacketizes H264 (single-NAL/STAP-A/FU-A)
 * straight into a MediaCodec decoder pointed at the given Surface.
 */
class RtspH264Client(private val onStatus: (String) -> Unit) {

    @Volatile private var running = false
    @Volatile private var firstFrameLogged = false

    /** Receives every complete video frame (Annex-B bytes) with its RTP timestamp, on the network thread. */
    @Volatile var accessUnitListener: ((ByteArray, Long) -> Unit)? = null

    /**
     * Receives the stream's SPS/PPS (Annex-B bytes) from the SDP once per session, before the
     * first frame. A second decoder (e.g. [AnalysisFrameDecoder] for pothole detection) needs
     * these to decode the frames from [accessUnitListener].
     */
    @Volatile var codecConfigListener: ((ByteArray) -> Unit)? = null
    private var socket: Socket? = null
    @Volatile private var codec: MediaCodec? = null
    private var thread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // Decoupling network reads from the codec's input-buffer availability: the old
    // synchronous path called dequeueInputBuffer with a short timeout and, if no
    // buffer was free right that instant, silently dropped the frame — no retry.
    // That's the "slight break" — an occasional discarded frame whenever the decoder
    // was momentarily busy. The async callback + queue below guarantees every access
    // unit eventually gets fed once a buffer frees up, instead of being lost.
    private data class AccessUnit(val data: ByteArray, val ptsUs: Long)

    private val pendingAccessUnits = java.util.concurrent.ConcurrentLinkedQueue<AccessUnit>()
    private val freeInputBuffers = java.util.concurrent.ConcurrentLinkedQueue<Int>()
    private val feedLock = Any()
    private val maxPendingAccessUnits = 10 // cap so a slow decoder can't build unbounded latency

    // When the decoder falls behind, dropping ONE frame breaks every following P-frame (they
    // depend on it): the picture smears or freezes until the next key frame - the visible
    // "break". Instead the whole backlog is dropped and decoding resumes cleanly at the next
    // key frame. Counters below go to the log every 5 s to diagnose any remaining breaks.
    @Volatile private var waitingForKeyFrame = false
    @Volatile private var statDroppedFrames = 0
    @Volatile private var statLateFrames = 0
    @Volatile private var statRendered = 0
    @Volatile private var statMaxGapMs = 0L

    private fun isKeyFrame(annexB: ByteArray): Boolean {
        var i = 0
        while (i + 4 < annexB.size) {
            if (annexB[i] == 0.toByte() && annexB[i + 1] == 0.toByte() && annexB[i + 2] == 1.toByte()) {
                val t = annexB[i + 3].toInt() and 0x1F
                if (t == 5 || t == 7) return true          // IDR slice or SPS (precedes an IDR)
                i += 3
            } else i++
        }
        return false
    }

    private fun postStatus(message: String) {
        mainHandler.post { onStatus(message) }
    }

    fun start(url: String, surface: Surface) {
        stop()
        running = true
        thread = Thread {
            // Real-time-ish scheduling priority so the OS doesn't deprioritize this
            // thread under load — any scheduling delay here shows up directly as
            // extra glass-to-glass latency on a live feed.
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
            try {
                runSession(url, surface)
            } catch (e: Exception) {
                if (running) postStatus("Error: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                running = false
            }
        }.also { it.name = "RtspH264Client"; it.start() }
    }

    /**
     * Moves the live video to another Surface without restarting the stream - e.g. to an
     * off-screen sink when the screen turns off, and back to the view when it returns, so
     * the stream (and detection) keep running in the background.
     */
    fun setOutputSurface(surface: Surface): Boolean {
        val c = codec ?: return false
        return try {
            c.setOutputSurface(surface)
            true
        } catch (e: Exception) {
            Log.w(TAG, "setOutputSurface not supported by this decoder: ${e.message}")
            false
        }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        try { codec?.stop() } catch (_: Exception) {}
        try { codec?.release() } catch (_: Exception) {}
        codec = null
        pendingAccessUnits.clear()
        freeInputBuffers.clear()
    }

    private fun runSession(urlString: String, surface: Surface) {
        val uri = URI(urlString)
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 554
        postStatus("Connecting to $host:$port…")

        val sock = Socket(host, port)
        sock.soTimeout = 8000
        sock.tcpNoDelay = true // disable Nagle's algorithm — batches/delays small TCP
                                // writes (RTSP commands here) by tens of ms otherwise
        // A bigger receive window gives the kernel more room to absorb Wi-Fi jitter
        // without the single interleaved TCP stream (RTSP + RTP share one connection)
        // stalling — a stall here blocks every later frame behind it, not just one.
        try { sock.receiveBufferSize = 256 * 1024 } catch (_: Exception) {}
        socket = sock
        val input = BufferedInputStream(sock.getInputStream(), 32 * 1024)
        val output = sock.getOutputStream()
        var cseq = 0

        sendRequest(output, "DESCRIBE", urlString, ++cseq, mapOf("Accept" to "application/sdp"))
        val describeResp = readResponse(input)
        if (describeResp.statusCode != 200) {
            postStatus("DESCRIBE failed: RTSP ${describeResp.statusCode}")
            return
        }
        val contentBase = describeResp.headers["content-base"]?.trim()?.trimEnd() ?: urlString
        val sdp = SdpParser.parseSdp(describeResp.body)
        val sprop = sdp.spropParameterSets
        if (sprop == null) {
            postStatus("No H264 video track in SDP")
            return
        }
        if (sdp.videoPayloadType == null) {
            // Without it, video packets are recognised by channel 0 alone (see
            // readInterleavedRtpLoop) - silently wrong for a camera that uses another channel.
            Log.w(TAG, "SDP has no payload type on its m=video line, falling back to channel 0: ${
                describeResp.body.lines().firstOrNull { it.trim().startsWith("m=video") }}")
        }

        val aggregateUrl = SdpParser.resolveControlUrl(contentBase, sdp.aggregateControl)
        val trackUrl = SdpParser.resolveControlUrl(aggregateUrl, sdp.trackControl)

        sendRequest(
            output, "SETUP", trackUrl, ++cseq,
            mapOf("Transport" to "RTP/AVP/TCP;unicast;interleaved=0-1")
        )
        val setupResp = readResponse(input)
        if (setupResp.statusCode != 200) {
            postStatus("SETUP failed: RTSP ${setupResp.statusCode}")
            return
        }
        val session = setupResp.headers["session"]?.split(";")?.first()?.trim()
        if (session == null) {
            postStatus("SETUP response had no session id")
            return
        }

        // PLAY targets the aggregate (session) URL, not the original request URL —
        // this is the exact step ExoPlayer's RtspClient gets wrong against LIVE555.
        sendRequest(
            output, "PLAY", aggregateUrl, ++cseq,
            mapOf("Session" to session, "Range" to "npt=0.000-")
        )
        val playResp = readResponse(input)
        if (playResp.statusCode != 200) {
            postStatus("PLAY failed: RTSP ${playResp.statusCode}")
            return
        }

        postStatus("Streaming")

        val paramSets = sprop.split(",").mapNotNull {
            try { H264Utils.stripStartCode(Base64.decode(it, Base64.DEFAULT)) } catch (e: Exception) { null }
        }
        firstFrameLogged = false
        waitingForKeyFrame = false
        Log.i(TAG, "SDP: aggregate=$aggregateUrl track=$trackUrl session=$session paramSetSizes=${paramSets.map { it.size }}")
        val mediaCodec = MediaCodec.createDecoderByType("video/avc")
        val format = MediaFormat.createVideoFormat("video/avc", 1280, 720)
        // Request the decoder's low-latency path: on Android 11+ (API 30) with a
        // supporting codec, this skips the frame-reordering buffer hardware decoders
        // normally hold to smooth out playback, which is exactly what causes the
        // "slight delay" on a live feed where every frame should hit the screen
        // as soon as it's decoded rather than being queued up first.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        }
        // Real-time priority hints the codec to favor immediate output over
        // throughput/battery efficiency — default is already 0 (realtime), set
        // explicitly so a future default change doesn't silently reintroduce lag.
        format.setInteger(MediaFormat.KEY_PRIORITY, 0)
        // Cheap dashcam encoders often skip proper rate control, so I-frames can run
        // well past MediaCodec's default input-buffer guess for this resolution. When
        // that happened, buffer.put(data) below threw, the generic catch swallowed it,
        // and that whole frame silently vanished — a stutter with no visible error.
        // Sizing this generously up front avoids ever hitting that path.
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 512 * 1024)
        // The real picture size comes from the stream's own SPS (the F1 Pro sends 960x544, not
        // 1280x720). Declaring a generous maximum lets the decoder switch to it on its own.
        format.setInteger(MediaFormat.KEY_MAX_WIDTH, 1920)
        format.setInteger(MediaFormat.KEY_MAX_HEIGHT, 1088)
        mediaCodec.configure(format, surface, null, 0)
        mediaCodec.setCallback(object : MediaCodec.Callback() {
            override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {
                freeInputBuffers.add(index)
                pumpPendingAccessUnits(codec)
            }

            override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
                if (!firstFrameLogged) {
                    firstFrameLogged = true
                    Log.i(TAG, "first decoded frame (size=${info.size} flags=${info.flags})")
                }
                // Render at the scheduled time (derived from the camera's own RTP clock), so
                // network jitter doesn't reach the screen. A frame whose time has already
                // passed (it arrived late, e.g. after a Wi-Fi hiccup) is shown NOW: released
                // with a past timestamp, Android silently drops it, and a burst of late frames
                // after a stall would then show as a frozen picture.
                try {
                    val renderNs = info.presentationTimeUs * 1000
                    if (renderNs <= System.nanoTime() + 2_000_000L) { statLateFrames++; codec.releaseOutputBuffer(index, true) }
                    else codec.releaseOutputBuffer(index, renderNs)
                    statRendered++
                } catch (e: Exception) {
                    Log.w(TAG, "releaseOutputBuffer failed", e)
                }
            }

            override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
                Log.w(TAG, "MediaCodec error: ${e.diagnosticInfo}", e)
            }

            override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                Log.i(TAG, "decoder output format: $format")
            }
        })
        mediaCodec.start()
        codec = mediaCodec

        if (paramSets.isNotEmpty()) codecConfigListener?.invoke(buildAnnexB(paramSets))

        if (paramSets.isNotEmpty()) {
            // Config-only NALs carry no picture, so their timestamp doesn't matter —
            // feed them at pts 0, well before the first real frame's scheduled time.
            feedAccessUnit(mediaCodec, AccessUnit(buildAnnexB(paramSets), 0L))
        }

        readInterleavedRtpLoop(input, mediaCodec, sdp.videoPayloadType) {
            // RTSP keep-alive: tells the server the session is still in use. Without it, servers
            // that enforce the session timeout (e.g. MediaMTX for PC bench tests, 60 s) drop us.
            try { sendRequest(output, "GET_PARAMETER", aggregateUrl, ++cseq, mapOf("Session" to session)) }
            catch (e: Exception) { Log.w(TAG, "keep-alive failed: ${e.message}") }
        }
    }

    /**
     * Cameras do not always send video on the interleaved channel they agreed to in SETUP (the
     * boAt Hive F1 Pro replies "interleaved=0-1" but sends the video on channel 2, next to audio
     * it was never asked for). Video is therefore recognised by the RTP payload type from the SDP;
     * only if the SDP gave none do we fall back to channel 0.
     */
    private fun readInterleavedRtpLoop(
        input: InputStream,
        mediaCodec: MediaCodec,
        videoPayloadType: Int?,
        sendKeepAlive: () -> Unit = {}
    ) {
        var lastKeepAliveMs = android.os.SystemClock.elapsedRealtime()
        val nalAccumulator = mutableListOf<ByteArray>()
        var fuBuffer: ByteArrayOutputStream? = null
        var fuNalHeader = 0

        // Maps the camera's own RTP capture clock onto our local playback clock, so
        // frames get displayed at the same relative spacing they were captured with —
        // instead of whatever spacing the network happened to deliver them in.
        val timestampScheduler = RtpTimestampScheduler()
        fun scheduledPtsUs(rawTimestamp: Long): Long = timestampScheduler.scheduledPtsUs(rawTimestamp)

        // Counters for the log, so "connected but black" can be diagnosed from adb logcat.
        var packetCount = 0
        var otherChannelPackets = 0
        var accessUnitCount = 0
        var lastStatsMs = android.os.SystemClock.elapsedRealtime()
        var lastAuCount = 0
        // Once a packet is matched by payload type, its channel is locked in: a later packet on a
        // DIFFERENT channel that happens to carry the same payload-type byte (e.g. an RTCP report)
        // is then rejected instead of being accepted as video.
        var videoChannel: Int? = null

        while (running) {
            val nowMs = android.os.SystemClock.elapsedRealtime()
            if (nowMs - lastKeepAliveMs >= KEEP_ALIVE_MS) {
                lastKeepAliveMs = nowMs
                sendKeepAlive() // the reply arrives as text between '$' frames and is skipped below
            }
            if (nowMs - lastStatsMs >= 5000) {
                val secs = (nowMs - lastStatsMs) / 1000.0
                lastStatsMs = nowMs
                // fps in = frames received; shown = frames rendered; late = shown immediately because
                // they arrived late; dropped = skipped to resync at a key frame; maxGap = longest wait
                // for data from the camera (Wi-Fi stall if >500 ms)
                Log.i(TAG, "stream: in %.1f fps, shown %.1f fps, late %d, dropped %d, maxGap %d ms, queue %d".format(
                    (accessUnitCount - lastAuCount) / secs, statRendered / secs, statLateFrames, statDroppedFrames,
                    statMaxGapMs, pendingAccessUnits.size))
                lastAuCount = accessUnitCount
                statRendered = 0; statLateFrames = 0; statDroppedFrames = 0; statMaxGapMs = 0
            }
            val readStart = android.os.SystemClock.elapsedRealtime()
            val marker = input.read()
            val gap = android.os.SystemClock.elapsedRealtime() - readStart
            if (gap > statMaxGapMs) statMaxGapMs = gap
            if (gap > 700) Log.w(TAG, "no data from the camera for $gap ms (Wi-Fi stall)")
            if (marker == -1) break
            if (marker != 0x24) continue // '$' marks an interleaved binary frame

            val channel = input.read()
            val lenHi = input.read()
            val lenLo = input.read()
            if (channel == -1 || lenHi == -1 || lenLo == -1) break
            val length = (lenHi shl 8) or lenLo
            val packet = ByteArray(length)
            var readCount = 0
            while (readCount < length) {
                val r = input.read(packet, readCount, length - readCount)
                if (r == -1) break
                readCount += r
            }
            if (readCount < length || packet.size < 12) continue
            val payloadType = packet[1].toInt() and 0x7F
            val isVideo = when {
                videoPayloadType != null -> payloadType == videoPayloadType && (videoChannel == null || channel == videoChannel)
                else -> channel == 0
            }
            if (!isVideo) { // audio, RTCP reports, anything else
                otherChannelPackets++
                continue
            }
            if (packetCount == 0) {
                videoChannel = channel
                Log.i(TAG, "video arrives on interleaved channel $channel, payload type $payloadType")
            }
            packetCount++

            val vpxcc = packet[0].toInt() and 0xFF
            val csrcCount = vpxcc and 0x0F
            val hasExtension = (vpxcc and 0x10) != 0
            val markerBit = (packet[1].toInt() and 0x80) != 0
            // RTP header bytes 4-7: 32-bit capture timestamp, 90kHz clock for H264.
            val rawTimestamp = (
                ((packet[4].toInt() and 0xFF).toLong() shl 24) or
                ((packet[5].toInt() and 0xFF).toLong() shl 16) or
                ((packet[6].toInt() and 0xFF).toLong() shl 8) or
                (packet[7].toInt() and 0xFF).toLong()
            )
            var offset = 12 + csrcCount * 4
            if (hasExtension && offset + 4 <= packet.size) {
                val extLen = ((packet[offset + 2].toInt() and 0xFF) shl 8) or (packet[offset + 3].toInt() and 0xFF)
                offset += 4 + extLen * 4
            }
            if (offset >= packet.size) continue
            val payload = packet.copyOfRange(offset, packet.size)
            if (payload.isEmpty()) continue

            val nalHeaderByte = payload[0].toInt() and 0xFF
            val nalType = nalHeaderByte and 0x1F

            when {
                nalType in 1..23 -> nalAccumulator.add(payload)
                nalType == 24 -> { // STAP-A: aggregated NAL units
                    var p = 1
                    while (p + 2 <= payload.size) {
                        val size = ((payload[p].toInt() and 0xFF) shl 8) or (payload[p + 1].toInt() and 0xFF)
                        p += 2
                        if (p + size > payload.size) break
                        nalAccumulator.add(payload.copyOfRange(p, p + size))
                        p += size
                    }
                }
                nalType == 28 -> { // FU-A: fragmented NAL unit
                    if (payload.size >= 2) {
                        val fuHeader = payload[1].toInt() and 0xFF
                        val start = (fuHeader and 0x80) != 0
                        val end = (fuHeader and 0x40) != 0
                        val originalType = fuHeader and 0x1F
                        if (start) {
                            fuBuffer = ByteArrayOutputStream()
                            fuNalHeader = (nalHeaderByte and 0xE0) or originalType
                        }
                        fuBuffer?.write(payload, 2, payload.size - 2)
                        val completedBuffer = fuBuffer
                        if (end && completedBuffer != null) {
                            val body = completedBuffer.toByteArray()
                            val nal = ByteArray(1 + body.size)
                            nal[0] = fuNalHeader.toByte()
                            System.arraycopy(body, 0, nal, 1, body.size)
                            nalAccumulator.add(nal)
                            fuBuffer = null
                        }
                    }
                }
            }

            if (markerBit && nalAccumulator.isNotEmpty()) {
                if (accessUnitCount == 0) {
                    Log.i(TAG, "first access unit NAL types=${nalAccumulator.map { it[0].toInt() and 0x1F }}")
                }
                accessUnitCount++
                val annexB = buildAnnexB(nalAccumulator)
                accessUnitListener?.invoke(annexB, rawTimestamp)
                feedAccessUnit(mediaCodec, AccessUnit(annexB, scheduledPtsUs(rawTimestamp)))
                nalAccumulator.clear()
            }
        }
    }

    private fun buildAnnexB(nals: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for (nal in nals) {
            out.write(byteArrayOf(0, 0, 0, 1))
            out.write(nal)
        }
        return out.toByteArray()
    }

    private fun feedAccessUnit(mediaCodec: MediaCodec, unit: AccessUnit) {
        // Drop the oldest queued frame, not the newest, if the decoder falls behind —
        // keeps us feeding the freshest available frame instead of letting a backlog
        // of stale ones grow into a widening lag.
        if (waitingForKeyFrame) {
            if (unit.ptsUs != 0L && !isKeyFrame(unit.data)) { statDroppedFrames++; return }
            waitingForKeyFrame = false
            Log.i(TAG, "resumed at key frame")
        }
        if (pendingAccessUnits.size >= maxPendingAccessUnits) {
            // decoder fell behind: drop the whole backlog and restart cleanly at the next key frame
            statDroppedFrames += pendingAccessUnits.size
            pendingAccessUnits.clear()
            if (!isKeyFrame(unit.data)) {
                waitingForKeyFrame = true; statDroppedFrames++
                Log.w(TAG, "decoder fell behind - waiting for the next key frame")
                return
            }
        }
        pendingAccessUnits.add(unit)
        pumpPendingAccessUnits(mediaCodec)
    }

    private fun pumpPendingAccessUnits(mediaCodec: MediaCodec) {
        synchronized(feedLock) {
            while (true) {
                val bufferIndex = freeInputBuffers.poll() ?: break
                val unit = pendingAccessUnits.poll()
                if (unit == null) {
                    freeInputBuffers.add(bufferIndex) // no data yet — give the buffer back
                    break
                }
                try {
                    val buffer = mediaCodec.getInputBuffer(bufferIndex)
                    buffer?.clear()
                    buffer?.put(unit.data)
                    mediaCodec.queueInputBuffer(bufferIndex, 0, unit.data.size, unit.ptsUs, 0)
                } catch (e: Exception) {
                    Log.w(TAG, "queueInputBuffer failed", e)
                }
            }
        }
    }

    private fun sendRequest(
        output: OutputStream,
        method: String,
        url: String,
        cseq: Int,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val sb = StringBuilder()
        sb.append("$method $url RTSP/1.0\r\n")
        sb.append("CSeq: $cseq\r\n")
        sb.append("User-Agent: DashcamCompanion\r\n")
        for ((k, v) in extraHeaders) sb.append("$k: $v\r\n")
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private data class RtspResponse(val statusCode: Int, val headers: Map<String, String>, val body: String)

    private fun readResponse(input: InputStream): RtspResponse {
        val statusLine = readLine(input)
        val statusCode = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLine(input)
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        val bodyBytes = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val r = input.read(bodyBytes, read, contentLength - read)
            if (r == -1) break
            read += r
        }
        return RtspResponse(statusCode, headers, String(bodyBytes, Charsets.UTF_8))
    }

    private fun readLine(input: InputStream): String {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1 || b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    companion object {
        private const val TAG = "RtspH264Client"
        /** RTSP session keep-alive interval; well under the usual 60 s session timeout. */
        private const val KEEP_ALIVE_MS = 20_000L
    }
}
