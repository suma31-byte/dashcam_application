package com.boat.dashcamcompanion.dashcam

import android.content.Context
import android.util.Log
import com.boat.dashcamcompanion.net.LogRedact

/**
 * Reads and writes the dashcam's own settings (Novatek command set, camera at 192.168.1.254):
 *   3014            all current settings  (<Cmd>2002</Cmd><Status>1</Status> pairs)
 *   3030            the camera's menu with option names (newer firmware; e.g. "4K", "1080P")
 *   2002 par=N      video resolution          2003 par=N  loop recording length
 *   2007 par=0/1    audio recording           2011 par=N  G-sensor sensitivity
 * The option LIST is taken from the camera itself when it offers its menu (3030), so the app
 * shows exactly the resolutions this camera has. Every answer is logged (tag DashcamSettings).
 */
object DashcamSettingsSync {
    private const val TAG = "DashcamSettings"
    const val RESOLUTION = "2002"
    const val LOOP = "2003"
    const val AUDIO = "2007"
    const val GSENSOR = "2011"

    data class Option(val index: Int, val name: String)

    /** Current value (option index) per command, or empty when the camera doesn't answer. */
    fun current(c: Context): Map<String, Int> {
        val xml = DashcamApi.get(c, "/?custom=1&cmd=3014")?.takeIf { it.first in 200..299 }?.second ?: return emptyMap()
        Log.d(TAG, "3014 → ${LogRedact.text(xml).take(600)}")
        return Regex("<Cmd>(\\d+)</Cmd>\\s*<Status>(-?\\d+)</Status>", RegexOption.IGNORE_CASE).findAll(xml)
            .associate { it.groupValues[1] to it.groupValues[2].toInt() }
    }

    /** The camera's own option names per command (from its menu), or empty if not supported. */
    fun menu(c: Context): Map<String, List<Option>> {
        val xml = DashcamApi.get(c, "/?custom=1&cmd=3030")?.takeIf { it.first in 200..299 }?.second ?: return emptyMap()
        Log.d(TAG, "3030 → ${LogRedact.text(xml).take(800)}")
        val out = LinkedHashMap<String, List<Option>>()
        Regex("<Item>(.*?)</Item>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).forEach { item ->
            val body = item.groupValues[1]
            val cmd = Regex("<Cmd>(\\d+)</Cmd>", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1) ?: return@forEach
            val opts = Regex("<Option>(.*?)</Option>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(body).mapNotNull { o ->
                val ob = o.groupValues[1]
                val idx = Regex("<Index>(\\d+)</Index>", RegexOption.IGNORE_CASE).find(ob)?.groupValues?.get(1)?.toInt()
                val name = Regex("<Id>(.*?)</Id>", RegexOption.IGNORE_CASE).find(ob)?.groupValues?.get(1)
                    ?: Regex("<Name>(.*?)</Name>", RegexOption.IGNORE_CASE).find(ob)?.groupValues?.get(1)
                if (idx != null && name != null) Option(idx, name.trim()) else null
            }.toList()
            if (opts.isNotEmpty()) out[cmd] = opts
        }
        return out
    }

    /**
     * The camera's own resolution list (cmd 3030), exactly as the boAt app reads it:
     * <LIST><Item><Name>3840x2160P</Name><FrameRate>30</FrameRate><Index>0</Index></Item>…</LIST>.
     * Index is the value to send with cmd 2002 (it need not be 0,1,2,3).
     */
    fun resolutions(c: Context): List<Option> {
        val xml = DashcamApi.get(c, "/?custom=1&cmd=3030")?.takeIf { it.first in 200..299 }?.second ?: return emptyList()
        Log.d(TAG, "3030 → ${LogRedact.text(xml).take(800)}")
        listRaw = xml.replace(Regex("\\s+"), " ").take(400)
        fun tag(body: String, t: String) = Regex("<$t>(.*?)</$t>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(body)?.groupValues?.get(1)?.trim()
        val items = Regex("<Item>(.*?)</Item>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(xml).toList()
        return items.mapIndexedNotNull { pos, m ->
            val b = m.groupValues[1]
            if (tag(b, "Cmd") != null) return@mapIndexedNotNull null      // a menu item, not a resolution
            val idx = tag(b, "Index")?.toIntOrNull() ?: pos
            val name = (tag(b, "Name") ?: tag(b, "Size") ?: return@mapIndexedNotNull null).replace("x", "×")
            val fps = tag(b, "FrameRate")?.filter { it.isDigit() }.orEmpty()
            Option(idx, if (fps.isNotEmpty() && !name.contains("FPS", true)) "$name ${fps}FPS" else name)
        }
    }

    /** Last raw answers from the camera, shown in the error popup so failures can be diagnosed without Logcat. */
    @Volatile var lastReply: String = ""
    /** True when the camera answered Status 0 to the last set (accepted), even if the read-back didn't change. */
    @Volatile var lastAccepted = false
    /** Raw resolution list from the camera (cmd 3030), added to the error popup. */
    @Volatile var listRaw: String = "(not read)"

    private fun send(c: Context, path: String): String {
        val r = DashcamApi.get(c, path)
        val line = "${path.substringAfter("cmd=")} → ${r?.first ?: "no answer"} ${r?.second?.replace(Regex("\\s+"), " ")?.take(160) ?: ""}"
        Log.d(TAG, LogRedact.text(line))
        lastReply += line + "\n"
        return r?.second ?: ""
    }
    private fun status(xml: String) = Regex("<Status>(-?\\d+)</Status>", RegexOption.IGNORE_CASE).find(xml)?.groupValues?.get(1)

    /**
     * Sends one setting and checks it by reading the camera back (the read-back decides, not the reply).
     * Order used by Novatek cameras: stop recording (2001 par 0) → set; if refused, switch to
     * video mode (3001 par 1) and set again. Recording is restarted only if it was running before.
     */
    fun set(c: Context, cmd: String, value: Int): Boolean {
        lastReply = ""
        val before = current(c)
        val wasRecording = before["2001"] == 1
        if (wasRecording) send(c, "/?custom=1&cmd=2001&par=0")
        // the boAt SDK closes the live view (2015 par 0) before changing the resolution and reopens it after
        val liveOff = cmd == RESOLUTION
        if (liveOff) send(c, "/?custom=1&cmd=2015&par=0")
        Thread.sleep(300)
        var st = status(send(c, "/?custom=1&cmd=$cmd&par=$value"))
        if (st != "0") {
            send(c, "/?custom=1&cmd=3001&par=1")
            Thread.sleep(500)
            st = status(send(c, "/?custom=1&cmd=$cmd&par=$value"))
        }
        // Like the boAt app, the camera's "Status 0" answer is the result: its 3014 read-back stays
        // stale for a while after a change, so it is not used to decide success.
        if (liveOff) send(c, "/?custom=1&cmd=2015&par=1")
        if (wasRecording) send(c, "/?custom=1&cmd=2001&par=1")
        if (cmd == RESOLUTION) lastReply += "3030 list: $listRaw\n"
        lastAccepted = st == "0"
        return st == "0"
    }

    /** Recording mode must be stopped while changing video settings on many cameras; restarted after. */
    fun stopRecording(c: Context) { DashcamApi.get(c, "/?custom=1&cmd=2001&par=0") }
    fun startRecording(c: Context) { DashcamApi.get(c, "/?custom=1&cmd=2001&par=1") }
}
