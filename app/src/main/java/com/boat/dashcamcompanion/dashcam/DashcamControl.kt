package com.boat.dashcamcompanion.dashcam

import android.content.Context
import android.util.Log
import com.boat.dashcamcompanion.net.LogRedact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.Calendar

/**
 * Dashcam controls, using the same Novatek commands and order as the official boAt app
 * (com.boat.unify, SdkCameraManager / NovaManager):
 *
 *   on connect      3001 par 1 (video mode) · 3005 str=Y-M-D + 3006 str=H:M:S (time sync)
 *   state           3014 (2001 recording, 2007 mic; cmd 3028 present = rear camera available)
 *   record          2001 par 1 / 0
 *   mic             2007 par 1 / 0, then 2015 par 1 (live view back on)
 *   photo           2017 while recording, 1001 when not recording
 *   switch camera   3028 par <channel>
 *   SD card         6825 total · 3017 free · 3010 par 1 format
 *   factory reset   3011 par 1
 *   firmware        3012 · Wi-Fi name/password 3029
 *   delete          4003 str=<path>; locked files: 4005 par 0 str=<path> (unlock) then 4003 again
 *   GPS / crash     TCP 192.168.1.254:3333 pushes XML: <Latitude> <Longitude> <Speed>,
 *                   <EVENT>COLLISION|IMPACT|EMERGENCY</EVENT>
 *
 * All calls block: run them on Dispatchers.IO.
 */
object DashcamControl {
    private const val TAG = "DashcamControl"

    private fun cmd(c: Context, cmd: Int, par: Int? = null, str: String? = null, timeoutMs: Int = 4000): String? {
        val path = "/?custom=1&cmd=$cmd" + (par?.let { "&par=$it" } ?: "") + (str?.let { "&str=" + URLEncoder.encode(it, "UTF-8") } ?: "")
        val r = DashcamApi.get(c, path, timeoutMs)
        Log.d(TAG, "${LogRedact.path(path).substringAfter("cmd=")} → ${r?.first} ${LogRedact.reply(path, r?.second).replace(Regex("\\s+"), " ").take(200)}")
        return r?.takeIf { it.first in 200..299 }?.second
    }
    private fun ok(xml: String?) = xml != null && tag(xml, "Status")?.trim() == "0"
    private fun tag(xml: String, t: String) =
        Regex("<$t>(.*?)</$t>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(xml)?.groupValues?.get(1)?.trim()

    // ------------------------------------------------------------------ state

    data class State(val reachable: Boolean = false, val recording: Boolean = false, val micOn: Boolean = false,
                     val hasRearCam: Boolean = false, val values: Map<String, Int> = emptyMap())

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /** Reads the camera's current state (cmd 3014). */
    fun refresh(c: Context): State {
        val xml = cmd(c, 3014) ?: return State().also { _state.value = it }
        val values = Regex("<Cmd>(\\d+)</Cmd>\\s*<Status>(-?\\d+)</Status>", RegexOption.IGNORE_CASE).findAll(xml)
            .associate { it.groupValues[1] to it.groupValues[2].toInt() }
        val s = State(true, values["2001"] == 1, values["2007"] == 1, values.containsKey("3028"), values)
        _state.value = s
        return s
    }

    /** What the boAt app does right after connecting: video mode, clock sync, read state. */
    fun onConnected(c: Context) {
        cmd(c, 3001, 1)
        syncTime(c)
        refresh(c)
    }

    // ------------------------------------------------------------------ controls

    fun syncTime(c: Context): Boolean {
        val k = Calendar.getInstance()
        val d = cmd(c, 3005, str = "${k.get(Calendar.YEAR)}-${k.get(Calendar.MONTH) + 1}-${k.get(Calendar.DAY_OF_MONTH)}")
        val t = cmd(c, 3006, str = "${k.get(Calendar.HOUR_OF_DAY)}:${k.get(Calendar.MINUTE)}:${k.get(Calendar.SECOND)}")
        return ok(d) && ok(t)
    }

    fun setRecording(c: Context, on: Boolean): Boolean {
        val r = ok(cmd(c, 2001, if (on) 1 else 0))
        refresh(c)
        return r && _state.value.recording == on
    }

    fun setMic(c: Context, on: Boolean): Boolean {
        val r = ok(cmd(c, 2007, if (on) 1 else 0))
        cmd(c, 2015, 1)                              // the boAt SDK turns the live view back on after this
        refresh(c)
        return r
    }

    /** Takes a full-resolution photo on the dashcam (saved on its SD card). Returns the camera's file path or "" if accepted without one; null on failure. */
    fun takePhoto(c: Context): String? {
        val recording = _state.value.recording || refresh(c).recording
        val xml = cmd(c, if (recording) 2017 else 1001, timeoutMs = 8000) ?: return null
        if (!ok(xml) && tag(xml, "FPATH") == null) return null
        return tag(xml, "FPATH") ?: ""
    }

    fun switchCamera(c: Context, channel: Int): Boolean = ok(cmd(c, 3028, channel))

    // ------------------------------------------------------------------ SD card / system

    data class Storage(val totalBytes: Long, val freeBytes: Long) {
        val usedBytes get() = (totalBytes - freeBytes).coerceAtLeast(0)
        val usedFraction get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
    }

    /** SD card size: total (cmd 6825) and free (cmd 3017), as the boAt app reads them. */
    fun storage(c: Context): Storage? {
        val total = cmd(c, 6825)?.let { capacity(it) }
        val free = cmd(c, 3017)?.let { capacity(it) }
        if (total == null && free == null) return null
        return Storage(total ?: 0, free ?: 0)
    }

    /** Reads <Value> (or the first number) as bytes; understands "29.7GB", "512MB" and raw byte counts. */
    private fun capacity(xml: String): Long? {
        val raw = tag(xml, "Value") ?: tag(xml, "String") ?: return null
        val m = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([KMGT]?B?)", RegexOption.IGNORE_CASE).find(raw) ?: return null
        val n = m.groupValues[1].toDouble()
        val mult = when (m.groupValues[2].uppercase().firstOrNull()) {
            'K' -> 1024.0; 'M' -> 1024.0 * 1024; 'G' -> 1024.0 * 1024 * 1024; 'T' -> 1024.0 * 1024 * 1024 * 1024; else -> 1.0 }
        return (n * mult).toLong()
    }

    fun formatSd(c: Context): Boolean { cmd(c, 3001, 2); val r = ok(cmd(c, 3010, 1, timeoutMs = 20000)); cmd(c, 3001, 1); return r }

    fun factoryReset(c: Context): Boolean = ok(cmd(c, 3011, 1, timeoutMs = 10000))

    fun firmwareVersion(c: Context): String? = cmd(c, 3012)?.let { tag(it, "String") ?: tag(it, "Value") }

    /** Wi-Fi name and password as the camera reports them (cmd 3029). */
    fun wifiInfo(c: Context): Pair<String?, String?>? {
        val xml = cmd(c, 3029) ?: return null
        val ssid = tag(xml, "SSID") ?: tag(xml, "Ssid") ?: tag(xml, "String")?.substringBefore(":")
        val pass = tag(xml, "PASSPHRASE") ?: tag(xml, "Password") ?: tag(xml, "String")?.substringAfter(":", "")?.ifBlank { null }
        return ssid to pass
    }

    /** Deletes a file; if the camera refuses (locked/protected), unlocks it first like the boAt app (4005 par 0) and retries. */
    fun delete(c: Context, path: String): Boolean {
        if (ok(cmd(c, 4003, str = path))) return true
        cmd(c, 4005, 0, str = path)
        return ok(cmd(c, 4003, str = path))
    }

    // ------------------------------------------------------------------ GPS + collision (port 3333)

    data class CamGps(val lat: Double, val lon: Double, val speedKmh: Float, val timeMs: Long)

    private val _gps = MutableStateFlow<CamGps?>(null)
    /** Latest GPS from the dashcam's own receiver (null until it sends one). */
    val gps: StateFlow<CamGps?> = _gps

    private val _collision = MutableStateFlow<Long?>(null)
    /** Time of the last collision / impact event pushed by the dashcam (null = none). */
    val collision: StateFlow<Long?> = _collision
    fun dismissCollision() { _collision.value = null }

    @Volatile private var listening = false
    private var thread: Thread? = null

    /** Listens on 192.168.1.254:3333 for the camera's GPS and collision messages; reconnects by itself. */
    fun startListening(c: Context) {
        if (listening) return
        listening = true
        val host = DashcamApi.host(c) ?: "192.168.1.254"
        thread = Thread({
            val buf = ByteArray(4096)
            while (listening) {
                try {
                    Socket().use { s ->
                        DashcamWifiBinder.bind(c, s)
                        s.connect(InetSocketAddress(host, 3333), 4000)
                        s.soTimeout = 8000
                        val input = s.getInputStream()
                        while (listening && !s.isClosed) {
                            val n = try { input.read(buf) } catch (_: java.net.SocketTimeoutException) { continue }
                            if (n < 0) break
                            if (n > 0) parse(String(buf, 0, n, Charsets.UTF_8))
                        }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "socket 3333: ${e.javaClass.simpleName} ${e.message}")
                }
                if (listening) try { Thread.sleep(2500) } catch (_: InterruptedException) { break }
            }
        }, "DashcamSocket3333").apply { isDaemon = true; start() }
    }

    fun stopListening() { listening = false; thread?.interrupt(); thread = null }

    private fun parse(msg: String) {
        val up = msg.uppercase()
        if (listOf("<EVENT>COLLISION</EVENT>", "<EVENT>IMPACT</EVENT>", "<EVENT>EMERGENCY</EVENT>").any { up.contains(it) } ||
            (up.contains("GSENSOR") && up.contains("EVENT"))) {
            Log.w(TAG, "collision event: ${msg.take(200)}")
            _collision.value = System.currentTimeMillis()
        }
        val lat = coord(tag(msg, "Latitude") ?: tag(msg, "lat"))
        val lon = coord(tag(msg, "Longitude") ?: tag(msg, "lng"))
        if (lat != null && lon != null && !(lat == 0.0 && lon == 0.0)) {
            val speed = (tag(msg, "Speed") ?: tag(msg, "speed"))?.let { Regex("-?[0-9]+(\\.[0-9]+)?").find(it)?.value?.toFloatOrNull() } ?: 0f
            _gps.value = CamGps(lat, lon, speed, System.currentTimeMillis())
        }
    }

    /** "12.9716", "N12.9716", "1258.2960N" (NMEA ddmm.mmmm) → decimal degrees. */
    private fun coord(s: String?): Double? {
        if (s.isNullOrBlank()) return null
        val neg = s.contains('S', true) || s.contains('W', true) || s.trim().startsWith("-")
        val num = Regex("[0-9]+(\\.[0-9]+)?").find(s)?.value?.toDoubleOrNull() ?: return null
        val deg = if (num > 180) { val d = (num / 100).toInt(); d + (num - d * 100) / 60 } else num
        return if (neg) -deg else deg
    }
}

/** Routes a socket over the dashcam's Wi-Fi network (the phone may also be on mobile data). */
object DashcamWifiBinder {
    fun bind(c: Context, s: Socket) {
        try {
            val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val wifi = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
            wifi?.bindSocket(s)
        } catch (_: Exception) { }
    }
}
