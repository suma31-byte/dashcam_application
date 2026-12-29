package com.boat.dashcamcompanion.dashcam

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.boat.dashcamcompanion.net.LogRedact
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The dashcam's HTTP "app" API (same family as the /app/getmediainfo call the live view already
 * uses successfully). Used to read the SD card: file list, card space, downloads.
 *
 * Endpoint names follow this camera platform's usual app API; the exact answers can differ per
 * firmware, so parsing is tolerant and every answer is logged with passwords masked (Logcat tag "DashcamApi").
 * Requests go over the dashcam's Wi-Fi network even if Android prefers mobile data.
 */
object DashcamApi {
    private const val TAG = "DashcamApi"
    private const val PREFS = "dashcam_api"
    val FOLDERS = listOf("loop", "emr", "event", "park", "photo")

    data class SdFile(
        val path: String,          // as the camera reports it, e.g. /mnt/card/video_front/20261120_014059_f.ts
        val name: String,
        val folder: String,
        val sizeBytes: Long,
        val timeMs: Long,          // 0 if unknown
        val durationS: Int
    ) { val isPhoto get() = name.endsWith(".jpg", true) }

    fun host(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("host", null)
    fun setHost(c: Context, ip: String) { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("host", ip).apply() }
    private fun hosts(c: Context) = listOfNotNull(host(c), "192.168.169.1", "192.168.1.254").distinct()

    /** Opens a connection over the Wi-Fi network (the dashcam), not mobile data. */
    private fun open(c: Context, url: String): HttpURLConnection {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifi = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        val u = URL(url)
        return ((wifi?.openConnection(u)) ?: u.openConnection()) as HttpURLConnection
    }

    /** GET http://<camera><path>; returns (code, body) or null when unreachable. */
    fun get(c: Context, path: String, timeoutMs: Int = 4000): Pair<Int, String>? {
        for (h in hosts(c)) {
            try {
                val conn = open(c, "http://$h$path").apply { connectTimeout = timeoutMs; readTimeout = timeoutMs * 2 }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
                conn.disconnect()
                Log.d(TAG, "GET $h${LogRedact.path(path)} → $code ${LogRedact.reply(path, body).take(300).replace('\n', ' ')}")
                if (host(c) != h) setHost(c, h)
                return code to body
            } catch (e: Exception) {
                Log.d(TAG, "GET $h${LogRedact.path(path)} failed: ${e.javaClass.simpleName}")
            }
        }
        return null
    }

    /** SD card (total, free) in bytes, or null. Tries the platform's usual endpoints. */
    fun sdInfo(c: Context): Pair<Long, Long>? {
        // Novatek command set (boAt Hive F1 Pro at 192.168.1.254 answers 404 to the /app/ API):
        // cmd=3017 → free space in bytes. The total isn't reported, so it's returned as 0.
        // total = cmd 6825, free = cmd 3017 (as the boAt app reads them)
        DashcamControl.storage(c)?.let { if (it.totalBytes > 0 || it.freeBytes > 0) { novatek = true; return it.totalBytes to it.freeBytes } }
        nova(c, "3017")?.let { xml -> tag(xml, "Value")?.toLongOrNull()?.let { free -> return 0L to free } }
        for (p in listOf("/app/getsdinfo", "/app/getstorageinfo")) {
            val body = get(c, p)?.takeIf { it.first in 200..299 }?.second ?: continue
            val j = try { JSONObject(body) } catch (_: Exception) { continue }
            val total = num(j, "total", "totalspace", "total_space", "capacity")
            val free = num(j, "free", "freespace", "free_space", "remain")
            if (total != null && total > 0) return scale(total) to scale(free ?: 0)
        }
        return null
    }

    /** All files on the SD card (newest first). Enters playback mode first, as these cameras require. */
    fun listFiles(c: Context): List<SdFile> {
        // 1) Novatek: switch to playback mode (cmd=3001 par=2), then cmd=3015 lists every file as XML
        nova(c, "3001", "2")
        nova(c, "3015")?.let { xml ->
            val files = novatekFiles(xml)
            if (files.isNotEmpty() || xml.contains("<LIST", true)) return files
        }
        // 2) "/app/" API
        get(c, "/app/playback?param=enter")
        val out = LinkedHashMap<String, SdFile>()
        for (folder in FOLDERS) {
            var start = 0
            while (start < 2000) {
                val body = get(c, "/app/getfilelist?folder=$folder&start=$start&end=${start + 99}")?.second ?: break
                val before = out.size
                collect(try { JSONObject(body) } catch (_: Exception) { null }, folder, out)
                if (out.size - before < 100) break
                start += 100
            }
        }
        return out.values.sortedByDescending { it.timeMs }
    }

    /** Leave playback mode so the camera goes back to recording. Call when leaving the SD card view. */
    fun exitPlayback(c: Context) {
        if (novatek == true) nova(c, "3001", "1")              // back to movie (recording) mode
        else if (novatek == false) get(c, "/app/playback?param=exit")
    }

    fun thumbnailUrl(c: Context, f: SdFile) = "http://${hosts(c).first()}/app/getthumbnail?file=" + URLEncoder.encode(f.path, "UTF-8")

    /** Downloads a file into [dst]; [progress] 0..1. Returns true on success. */
    fun download(c: Context, f: SdFile, dst: File, progress: (Float) -> Unit): Boolean {
        dst.parentFile?.mkdirs()
        val ok = dst.outputStream().use { out -> downloadTo(c, f, out, progress) }
        if (!ok) dst.delete()
        return ok
    }

    /** Downloads straight into the phone's storage (Movies or Pictures / boAt Dashcam). */
    fun downloadToPhone(c: Context, f: SdFile, progress: (Float) -> Unit): android.net.Uri? =
        com.boat.dashcamcompanion.record.PhoneStorage.save(c, f.name) { out -> downloadTo(c, f, out, progress) }

    /**
     * Streams a file from the SD card into [out]. Survives short Wi-Fi drops: it continues where it
     * stopped (HTTP Range) up to 5 times, and only reports success when the whole file arrived.
     */
    private fun downloadTo(c: Context, f: SdFile, out: java.io.OutputStream, progress: (Float) -> Unit): Boolean {
        val p0 = f.path.replace('\\', '/').let { if (it.length > 1 && it[1] == ':') it.substring(2) else it }
        val path = if (p0.startsWith("/")) p0 else "/$p0"
        val host = hosts(c).firstOrNull { h ->
            try { open(c, "http://$h/").apply { connectTimeout = 3000; readTimeout = 3000 }.let { it.responseCode; it.disconnect() }; true }
            catch (_: Exception) { false }
        } ?: hosts(c).first()
        var done = 0L
        var total = f.sizeBytes
        var attempts = 0
        val buf = ByteArray(256 * 1024)
        while (attempts < 6) {
            attempts++
            try {
                val conn = open(c, "http://$host$path").apply {
                    connectTimeout = 8000; readTimeout = 30000
                    if (done > 0) setRequestProperty("Range", "bytes=$done-")
                }
                val code = conn.responseCode
                if (code !in 200..299) { Log.w(TAG, "download $path → HTTP $code"); conn.disconnect(); return false }
                if (done > 0 && code != 206) {                 // camera ignored Range: can't resume safely
                    Log.w(TAG, "download $path: camera can't resume"); conn.disconnect(); return false
                }
                if (done == 0L) conn.contentLengthLong.takeIf { it > 0 }?.let { total = it }
                conn.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
                conn.disconnect()
                if (total <= 0 || done >= total) { out.flush(); return done > 0 }
                Log.w(TAG, "download $path stopped at $done of $total bytes - resuming")
            } catch (e: Exception) {
                Log.w(TAG, "download $path interrupted at $done bytes (attempt $attempts): ${e.message}")
                try { Thread.sleep(1500) } catch (_: InterruptedException) { return false }
            }
        }
        return false
    }

    /**
     * Changes the dashcam's Wi-Fi name and/or password (Novatek cmd 3003 / 3004, then 3018 to restart
     * Wi-Fi). The camera drops the connection afterwards; the phone has to reconnect with the new
     * details. Returns null on success, or a reason.
     */
    fun setWifi(c: Context, ssid: String?, password: String?): String? {
        if (ssid == null && password == null) return null
        nova(c, "3016") ?: return "The dashcam didn't answer (Wi-Fi settings command not supported or not connected)."
        if (ssid != null && nova(c, "3003", null, "&str=" + URLEncoder.encode(ssid, "UTF-8"))?.let { tag(it, "Status") } != "0")
            return "The dashcam refused the new Wi-Fi name."
        if (password != null && nova(c, "3004", null, "&str=" + URLEncoder.encode(password, "UTF-8"))?.let { tag(it, "Status") } != "0")
            return "The dashcam refused the new password."
        nova(c, "3018")                                         // restart Wi-Fi with the new details
        return null
    }

    /** Formats the SD card (Novatek cmd 3010 par=1). Returns null on success, or a reason. */
    fun formatSd(c: Context): String? {
        nova(c, "3001", "2")
        val xml = nova(c, "3010", "1") ?: return "The dashcam didn't answer the format command."
        return if (tag(xml, "Status") == "0") null else "The dashcam couldn't format the SD card (status ${tag(xml, "Status")})."
    }

    /** Deletes all (unlocked) files on the SD card (Novatek cmd 4004). Returns null on success, or a reason. */
    fun deleteAll(c: Context): String? {
        nova(c, "3001", "2")
        val xml = nova(c, "4004") ?: return "The dashcam didn't answer the delete command."
        return if (tag(xml, "Status") == "0") null else "The dashcam couldn't delete the files (status ${tag(xml, "Status")})."
    }

    /**
     * Live view camera on dual/triple-channel dashcams: 0 = front, 1 = rear, 2 = both (picture in
     * picture), 3 = cabin. Tries the Novatek command, then the "/app/" API. Returns true if accepted;
     * single-camera models (or firmware without the command) return false.
     */
    fun switchCamera(c: Context, which: Int): Boolean {
        nova(c, "3028", which.toString())?.let { if (tag(it, "Status") == "0") return true }
        val v = when (which) { 0 -> "front"; 1 -> "rear"; 2 -> "pip"; else -> "inside" }
        return get(c, "/app/setparamvalue?param=switchcam&value=$which")?.let { it.first in 200..299 && !it.second.contains("\"result\":-") } == true ||
            get(c, "/app/setparamvalue?param=camera&value=$v")?.let { it.first in 200..299 && !it.second.contains("\"result\":-") } == true
    }

    /** True when the phone currently reaches the dashcam (quick heartbeat). */
    fun reachable(c: Context): Boolean = nova(c, "3016") != null || get(c, "/app/getmediainfo", 1500)?.first in 200..299

    fun delete(c: Context, f: SdFile): Boolean =
        if (novatek == true) DashcamControl.delete(c, f.path)          // unlocks protected files first if needed (boAt app: 4005)
        else get(c, "/app/deletefile?file=" + URLEncoder.encode(f.path, "UTF-8"))?.first in 200..299

    /** Diagnostic: calls the usual endpoints and returns their raw answers (for adapting to this firmware). */
    fun probe(c: Context): String = buildString {
        for (cmd in listOf("3016", "3012", "3014", "3029", "3030", "3031", "6825", "3017", "3015")) {
            val path = "/?custom=1&cmd=$cmd"
            val r = get(c, path)
            appendLine("Novatek cmd=$cmd → ${r?.first ?: "no answer"} ${LogRedact.reply(path, r?.second).take(400)}")
        }
        for (p in listOf("/app/getproductinfo", "/app/getdeviceattr", "/app/getmediainfo", "/app/getsdinfo",
                "/app/getstorageinfo", "/app/playback?param=enter", "/app/getfilelist?folder=loop&start=0&end=9",
                "/app/getfilelist?folder=emr&start=0&end=9", "/app/getparamvalue?param=all", "/app/playback?param=exit")) {
            val r = get(c, p)
            appendLine("$p → ${r?.first ?: "no answer"} ${LogRedact.reply(p, r?.second).take(400)}")
        }
    }

    // ---------------------------------------------------------------- Novatek command set
    /** null = not known yet, true = camera speaks Novatek "?custom=1&cmd=", false = "/app/" API. */
    @Volatile private var novatek: Boolean? = null

    /** GET /?custom=1&cmd=<cmd>[&par=<par>]; returns the XML or null (also remembers which API works). */
    private fun nova(c: Context, cmd: String, par: String? = null, extra: String = ""): String? {
        if (novatek == false) return null
        val r = get(c, "/?custom=1&cmd=$cmd" + (par?.let { "&par=$it" } ?: "") + extra) ?: return null
        val ok = r.first in 200..299 && (r.second.contains("<Function", true) || r.second.contains("<LIST", true))
        if (ok) novatek = true else if (r.first == 404 && novatek == null) novatek = false
        return if (ok) r.second else null
    }

    private fun tag(xml: String, name: String) =
        Regex("<$name>(.*?)</$name>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(xml)?.groupValues?.get(1)?.trim()

    /** <File><NAME>…</NAME><FPATH>A:\CARDV\MOVIE\….MP4</FPATH><SIZE>…</SIZE><TIME>2026/11/20 01:40:59</TIME></File> */
    private fun novatekFiles(xml: String): List<SdFile> {
        val fmt = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss", java.util.Locale.US)
        return Regex("<File>(.*?)</File>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).mapNotNull { m ->
            val b = m.groupValues[1]
            val fpath = tag(b, "FPATH") ?: return@mapNotNull null
            val name = tag(b, "NAME") ?: fpath.substringAfterLast('\\')
            val folder = when {
                fpath.contains("\\RO\\", true) || fpath.contains("EMR", true) -> "emr"
                fpath.contains("PARK", true) -> "park"
                fpath.contains("PHOTO", true) -> "photo"
                else -> "loop"
            }
            val time = tag(b, "TIME")?.let { t -> try { fmt.parse(t)?.time } catch (_: Exception) { null } } ?: timeFromName(name)
            SdFile(fpath, name, folder, tag(b, "SIZE")?.toLongOrNull() ?: 0L, time, 0)
        }.sortedByDescending { it.timeMs }.toList()
    }

    // ---------------------------------------------------------------- parsing helpers
    private fun collect(o: Any?, folder: String, out: MutableMap<String, SdFile>) {
        when (o) {
            is JSONObject -> {
                val name = o.optString("name", "").ifBlank { o.optString("file", "").ifBlank { o.optString("path", "") } }
                if (name.contains('.') && name.substringAfterLast('.').lowercase() in listOf("mp4", "ts", "mov", "avi", "jpg")) {
                    val size = o.optLong("size", 0L)
                    val time = o.optLong("createtime", o.optLong("time", 0L)).let { if (it in 1..9_999_999_999L) it * 1000 else it }
                    val f = SdFile(name, name.substringAfterLast('/'), o.optString("folder", folder).ifBlank { folder },
                        size, if (time > 0) time else timeFromName(name), o.optInt("duration", 0))
                    out[name] = f
                } else o.keys().forEach { k -> collect(o.opt(k), folder, out) }
            }
            is JSONArray -> for (i in 0 until o.length()) collect(o.opt(i), folder, out)
        }
    }

    /** "20261120_014059" style names → time. */
    private fun timeFromName(n: String): Long = Regex("(20\\d{6})[_-]?(\\d{6})").find(n)?.let { m ->
        try { java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US).parse(m.groupValues[1] + m.groupValues[2])?.time ?: 0 } catch (_: Exception) { 0L }
    } ?: 0L

    private fun num(o: Any?, vararg keys: String): Long? {
        when (o) {
            is JSONObject -> {
                for (k in keys) if (o.has(k)) o.optString(k).filter { it.isDigit() }.toLongOrNull()?.let { return it }
                for (k in o.keys()) num(o.opt(k), *keys)?.let { return it }
            }
            is JSONArray -> for (i in 0 until o.length()) num(o.opt(i), *keys)?.let { return it }
        }
        return null
    }

    /** Cameras report space in KB or MB; turn plausible small numbers into bytes. */
    private fun scale(v: Long): Long = when {
        v < 1_000_000L -> v * 1024 * 1024        // MB
        v < 1_000_000_000L -> v * 1024           // KB
        else -> v
    }
}
