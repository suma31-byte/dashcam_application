/*
 * Dashcam settings from the Figma "Settings: <camera>" flow:
 *   Recording · Safety · Parking · General Settings · Video Stamps · Connectivity · Storage ·
 *   System Settings · User Manual   (Notifications is crossed out in the design - not built).
 *
 * The choices are SAVED IN THE APP. Sending them to the dashcam needs the dashcam's settings
 * API (vendor SDK), which the app doesn't have yet - the save popup says so instead of
 * pretending the camera was updated. Storage / firmware / reset / time sync likewise.
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.drive.LocationTracker
import com.boat.dashcamcompanion.ui.theme.DashArrow
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType

private val Lavender = Color(0xFFB3B0FF)       // toggle knob / radio colour in this design
private val GreenValue = Color(0xFF36EB87)

/** Settings saved in the app (key → value). */
object DashcamSettingsStore {
    private const val PREFS = "dashcam_settings"
    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun bool(c: Context, k: String, def: Boolean) = p(c).getBoolean(k, def)
    fun str(c: Context, k: String, def: String) = p(c).getString(k, def) ?: def
    fun int(c: Context, k: String, def: Int) = p(c).getInt(k, def)
    fun save(c: Context, values: Map<String, Any>) {
        val e = p(c).edit()
        values.forEach { (k, v) -> when (v) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); else -> e.putString(k, v.toString()) } }
        e.apply()
    }
}

// ================================================================== menu

/** "Settings: <camera>" list. [onOpen] gets a section id (recording, safety, parking, …). */
@Composable
fun DashcamSettingsMenu(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val name = remember { KnownCameras.load(context).firstOrNull()?.name ?: SelectedCamera.model }
    val items = listOf(
        Triple("recording", "Recording", "Video resolution, loop recording, audio and driving G-sensor setting"),
        Triple("safety", "Safety", "Collision alerts, speed limit warnings and driver safety features"),
        Triple("parking", "Parking", "Parking mode, event detection and parking mode G-sensor setting"),
        Triple("general", "General Settings", "Screen saver, volume, speed unit, date format, boot-up tone and GPS information"),
        Triple("stamps", "Video Stamps", "Choose the information shown on your recorded videos."),
        Triple("connectivity", "Connectivity", "Wi-Fi, Bluetooth and app pairing settings"),
        Triple("storage", "Storage", "SD card management, formatting and storage usage"),
        Triple("system", "System Settings", "Manage device settings, firmware updates, and system preferences"),
        Triple("manual", "User Manual", "Device instructions and usage guidance")
    )
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.Grey3F).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                DashArrow(DashColors.Accent, rotation = 180f)
            }
            Text("Settings: ", style = DashType.ScreenTitle, modifier = Modifier.padding(start = 12.dp))
            Text(name, style = DashType.ScreenTitle.copy(color = Lavender))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEach { (id, title, sub) ->
                Box(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).clickable { onOpen(id) }
                        .padding(start = 16.dp, end = 56.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = DashType.RowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal))
                        Text(sub, style = DashType.RowSubtitle)
                    }
                    Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).size(40.dp).clip(CircleShape)
                        .background(SetupBlue).clickable { onOpen(id) }, contentAlignment = Alignment.Center) {
                        DashArrow(Color.White, rotation = -45f)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ================================================================== shared building blocks

@Composable
private fun SettingsPage(title: String, intro: String, onBack: () -> Unit, saveLabel: String? = "Save Changes",
                         onSave: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar(title, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(intro, style = DashType.Body.copy(fontSize = 13.sp))
            content()
            Spacer(Modifier.height(12.dp))
        }
        if (saveLabel != null) SetupButton(saveLabel, modifier = Modifier.padding(16.dp), onClick = onSave)
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DashColors.Card).padding(14.dp), content = content)

/** Pill toggle of this design: dark track, lavender knob on the right when on. */
@Composable
private fun PillToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(Modifier.size(width = 64.dp, height = 36.dp).clip(RoundedCornerShape(18.dp)).background(DashColors.SubCard)
        .clickable { onChange(!on) }.padding(4.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) Lavender else DashColors.Grey3F))
    }
}

@Composable
private fun ToggleRow(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal))
            if (sub != null) Text(sub, style = DashType.RowSubtitle, modifier = Modifier.padding(top = 2.dp))
        }
        PillToggle(on, onChange)
    }
}

@Composable
private fun RadioRows(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    options.forEach { o ->
        Row(Modifier.fillMaxWidth().clickable { onSelect(o) }.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(o, style = DashType.Body.copy(color = DashColors.Text, fontSize = 14.sp), modifier = Modifier.weight(1f))
            Box(Modifier.size(16.dp).clip(CircleShape).background(if (o == selected) Lavender else DashColors.Grey3F))
        }
    }
}

@Composable
private fun ValueRow(title: String, sub: String?, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal))
            if (sub != null) Text(sub, style = DashType.RowSubtitle, modifier = Modifier.padding(top = 2.dp))
        }
        Text("$value  ›", style = DashType.Caption.copy(color = GreenValue, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun LevelSlider(value: Int, onChange: (Int) -> Unit, labels: List<String>? = null) {
    Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = 1f..5f, steps = 3,
        colors = SliderDefaults.colors(thumbColor = Lavender, activeTrackColor = Lavender, inactiveTrackColor = DashColors.Grey3F))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (labels ?: listOf("1", "5")).forEach { Text(it, style = DashType.Caption.copy(fontSize = 10.sp)) }
    }
}

/** Bottom-sheet picker ("Video Resolution", "Speed Unit", "Date Format") with Cancel / Set. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSheet(title: String, options: List<Pair<String, String?>>, current: String, onSet: (String) -> Unit, onDismiss: () -> Unit) {
    var choice by remember { mutableStateOf(current) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(title, style = DashType.RowTitle)
            options.forEach { (o, sub) ->
                Row(Modifier.fillMaxWidth().clickable { choice = o }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(o, style = DashType.Body.copy(color = DashColors.Text, fontSize = 15.sp))
                        if (sub != null) Text(sub, style = DashType.Caption.copy(fontSize = 10.sp))
                    }
                    Box(Modifier.size(18.dp).clip(CircleShape).background(if (o == choice) Lavender else DashColors.Grey3F))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(DashColors.Divider))
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(DashColors.Grey3F).clickable(onClick = onDismiss)
                    .padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Text("Cancel", style = DashType.Button) }
                SetupButton("Set", modifier = Modifier.weight(1f)) { onSet(choice); onDismiss() }
            }
        }
    }
}

/** Honest result after "Save Changes": saved in the app, not yet sent to the camera. */
@Composable
private fun SavedPopup(onClose: () -> Unit) = DashPopup(
    title = "Settings saved in the app", tone = PopupTone.SUCCESS,
    message = "Your choices are saved. They will be sent to the dashcam automatically once the dashcam settings connection is available in the app.",
    primary = "Okay", onPrimary = onClose, onDismiss = onClose
)

@Composable
private fun NeedsDashcamPopup(what: String, onClose: () -> Unit) = DashPopup(
    title = what, tone = PopupTone.NORMAL,
    message = "This needs the dashcam's settings connection (vendor SDK), which isn't available in the app yet.",
    primary = "Okay", onPrimary = onClose, onDismiss = onClose
)

// ================================================================== Recording

@Composable
fun RecordingSettingsScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val S = com.boat.dashcamcompanion.dashcam.DashcamSettingsSync
    // options: from the camera's own menu when it offers one, else the usual list
    // same order as the dashcam (cmd 2002 par 0..3), checked against the existing boAt app
    val defaultRes = listOf("3840×2160P 30FPS", "2560×1440P 30FPS", "1920×1080P 60FPS", "1920×1080P 30FPS")
    var resList by remember { mutableStateOf(defaultRes.mapIndexed { i, n -> com.boat.dashcamcompanion.dashcam.DashcamSettingsSync.Option(i, n) }) }
    val resOptions = resList.map { it.name }
    fun nameOf(v: Int) = resList.firstOrNull { it.index == v }?.name ?: "Option $v"
    var fromCamera by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var applying by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var camValues by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    var resIdx by remember { mutableStateOf(DashcamSettingsStore.int(c, "rec.resolutionIdx", 2)) }
    var loop by remember { mutableStateOf(DashcamSettingsStore.bool(c, "rec.loop", true)) }
    var loopLen by remember { mutableStateOf(DashcamSettingsStore.str(c, "rec.loopLen", "1 Min")) }
    var audio by remember { mutableStateOf(DashcamSettingsStore.bool(c, "rec.audio", true)) }
    var gs by remember { mutableStateOf(DashcamSettingsStore.bool(c, "rec.gsensor", false)) }
    var gsLevel by remember { mutableStateOf(DashcamSettingsStore.int(c, "rec.gsensorLevel", 3)) }
    var picker by remember { mutableStateOf(false) }
    var loopNames by remember { mutableStateOf(listOf("Off", "1 Min", "2 Min", "3 Min")) }

    // read what the camera is really set to
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val list = S.resolutions(c)
            if (list.isNotEmpty()) { resList = list; fromCamera = true }
            val menu = S.menu(c)
            menu[S.LOOP]?.let { o -> loopNames = o.sortedBy { it.index }.map { it.name } }
            camValues = S.current(c)
        }
        camValues[S.RESOLUTION]?.let { resIdx = it }
        camValues[S.LOOP]?.let { v -> loop = v != 0; if (v in loopNames.indices && v != 0) loopLen = loopNames[v] }
        camValues[S.AUDIO]?.let { audio = it == 1 }
        camValues[S.GSENSOR]?.let { v -> gs = v != 0; if (v != 0) gsLevel = (v.coerceIn(1, 3) * 2 - 1) }
        loading = false
    }
    val connected = camValues.isNotEmpty()
    val resName = nameOf(resIdx)

    SettingsPage("Recordings", "Video resolution, loop recording, audio and G-Sensor setting.", onBack, onSave = {
        DashcamSettingsStore.save(c, mapOf("rec.resolutionIdx" to resIdx, "rec.loop" to loop, "rec.loopLen" to loopLen,
            "rec.audio" to audio, "rec.gsensor" to gs, "rec.gsensorLevel" to gsLevel))
        if (!connected) { result = false to "Not connected to the dashcam. Connect to its Wi-Fi and open this screen again; your choices are saved in the app."; return@SettingsPage }
        applying = true
        scope.launch {
            val failed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val wanted = linkedMapOf(
                    S.RESOLUTION to resIdx,
                    S.LOOP to (if (!loop) 0 else loopNames.indexOf(loopLen).coerceAtLeast(1)),
                    S.AUDIO to (if (audio) 1 else 0),
                    S.GSENSOR to (if (!gs) 0 else ((gsLevel + 1) / 2).coerceIn(1, 3))
                ).filter { (cmd, v) -> camValues[cmd] != v }         // only what changed
                if (wanted.isEmpty()) return@withContext emptyList<String>()
                val bad = wanted.filter { (cmd, v) -> !S.set(c, cmd, v) }.keys.toList()
                camValues = camValues + wanted.filterKeys { it !in bad }   // the camera accepted these (Status 0)
                bad
            }
            applying = false
            camValues[S.RESOLUTION]?.let { resIdx = it }
            result = if (failed.isEmpty()) true to "Settings applied successfully. The dashcam now records in ${nameOf(resIdx)}."
                     else false to "The dashcam refused: " + failed.joinToString { when (it) { S.RESOLUTION -> "video resolution"; S.LOOP -> "loop recording";
                         S.AUDIO -> "audio recording"; else -> "G-sensor" } } + ". Try again, or check the setting on the dashcam's own menu."
        }
    }) {
        Text(when {
            loading -> "Reading the dashcam's settings…"
            connected && fromCamera -> "Showing the dashcam's current settings."
            connected -> "Showing the dashcam's current settings (resolution names not reported by this camera - check the dashcam's menu)."
            else -> "Not connected to the dashcam - showing the settings saved in the app."
        }, style = DashType.Caption.copy(fontSize = 11.sp, color = if (connected) GreenValue else DashColors.TextSecondary))
        Card { ValueRow("Video Resolution", "Capture every clip in your selected resolution", resName) { picker = true } }
        Card {
            ToggleRow("Loop Recording", "Overwrites oldest clips once storage is full", loop) { loop = it }
            if (loop) RadioRows(loopNames.drop(1), loopLen) { loopLen = it }
        }
        Card { ToggleRow("Audio Recording", "Capture in-cabin audio with every clip", audio) { audio = it } }
        Card {
            ToggleRow("Driving G-Sensor Sensitivity", "How much impact it takes to trigger a recording while driving", gs) { gs = it }
            if (gs) LevelSlider(gsLevel, { gsLevel = it }, listOf("Low", "Medium", "High"))
        }
    }
    // like the existing dashcam app: picking a resolution applies it on the camera straight away
    if (picker) PickerSheet("Video Resolution", resOptions.map { it to null }, resName, { n ->
        val want = resList.firstOrNull { it.name == n }?.index ?: resIdx
        resIdx = want
        DashcamSettingsStore.save(c, mapOf("rec.resolutionIdx" to want))
        if (connected && camValues[S.RESOLUTION] != want) {
            applying = true
            scope.launch {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val r = S.set(c, S.RESOLUTION, want)
                    if (r) camValues = camValues + (S.RESOLUTION to want)
                    r
                }
                applying = false
                resIdx = if (ok) want else camValues[S.RESOLUTION] ?: resIdx
                if (ok) result = true to "Video resolution set to $n."
                if (!ok) result = false to (if (S.lastAccepted) "The dashcam said OK to ${n}, but it still reports ${nameOf(resIdx)}. Please check what the dashcam screen shows.\n\nDashcam reply (send this to support):\n${S.lastReply.trim()}" else "The dashcam didn't accept ${n}. It is still set to ${nameOf(resIdx)}.\n\nDashcam reply (send this to support):\n${S.lastReply.trim()}")
            }
        }
    }) { picker = false }
    if (loading) DashLoadingPopup("Reading the dashcam's settings…")
    if (applying) DashLoadingPopup("Setting…")
    result?.let { (ok, msg) ->
        DashPopup(title = if (ok) "Settings applied" else "Couldn't update device settings", tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
            message = msg, primary = "Okay", onPrimary = { result = null }, onDismiss = { result = null })
    }
}

// ================================================================== Parking

@Composable
fun ParkingSettingsScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    var parking by remember { mutableStateOf(DashcamSettingsStore.bool(c, "park.mode", false)) }
    var mode by remember { mutableStateOf(DashcamSettingsStore.str(c, "park.type", "Time-Lapse")) }
    var gs by remember { mutableStateOf(DashcamSettingsStore.bool(c, "park.gsensor", false)) }
    var gsLevel by remember { mutableStateOf(DashcamSettingsStore.int(c, "park.gsensorLevel", 2)) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    val info = mapOf(
        "Time-Lapse" to ("Moderate Power Consumption" to "Records continuously at a very low frame rate. Battery usage is moderate but may still impact long parking durations."),
        "Motion Detection" to ("High Power Consumption" to "The camera remains active to continuously monitor and record motion while parked. This may significantly drain your car battery if used for long durations."),
        "Collision Detection" to ("Low Power Consumption" to "The camera remains in standby and records only when an impact is detected. Minimal battery usage, suitable for long parking durations.")
    )
    SettingsPage("Parking", "Parking mode, event detection and parking mode G-sensor setting", onBack, onSave = {
        DashcamSettingsStore.save(c, mapOf("park.mode" to parking, "park.type" to mode, "park.gsensor" to gs, "park.gsensorLevel" to gsLevel)); saved = true
    }) {
        Card {
            ToggleRow("Parking Mode", "Enable monitoring while your vehicle is parked", parking) { parking = it }
            if (parking) RadioRows(listOf("Time-Lapse", "Motion Detection", "Collision Detection"), mode) { if (it != mode) confirm = it }
        }
        Card {
            ToggleRow("Parking Mode G-Sensor", "Configure G-sensor settings for parking mode", gs) { gs = it }
            if (gs) LevelSlider(gsLevel, { gsLevel = it })
        }
    }
    confirm?.let { m ->
        val (power, text) = info.getValue(m)
        DashPopup(title = m, message = "$power\n\n$text", tone = PopupTone.SUCCESS, primary = "Confirm", secondary = "Cancel",
            onPrimary = { mode = m; confirm = null }, onDismiss = { confirm = null })
    }
    if (saved) SavedPopup { saved = false }
}

// ================================================================== General

@Composable
fun GeneralSettingsScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    var saver by remember { mutableStateOf(DashcamSettingsStore.bool(c, "gen.saver", true)) }
    var saverMode by remember { mutableStateOf(DashcamSettingsStore.str(c, "gen.saverMode", "Show Clock After 1 Minute")) }
    var vol by remember { mutableStateOf(DashcamSettingsStore.bool(c, "gen.volume", true)) }
    var volLevel by remember { mutableStateOf(DashcamSettingsStore.str(c, "gen.volumeLevel", "Low")) }
    var unit by remember { mutableStateOf(DashcamSettingsStore.str(c, "gen.speedUnit", "KM/H")) }
    var date by remember { mutableStateOf(DashcamSettingsStore.str(c, "gen.dateFormat", "DD/MM/YYYY")) }
    var tone by remember { mutableStateOf(DashcamSettingsStore.bool(c, "gen.bootTone", true)) }
    var picker by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    val gps by LocationTracker.state.collectAsState()
    SettingsPage("General Settings", "Screen saver, volume, speed unit, date format, boot-up tone and GPS information", onBack, onSave = {
        DashcamSettingsStore.save(c, mapOf("gen.saver" to saver, "gen.saverMode" to saverMode, "gen.volume" to vol, "gen.volumeLevel" to volLevel,
            "gen.speedUnit" to unit, "gen.dateFormat" to date, "gen.bootTone" to tone)); saved = true
    }) {
        Card {
            ToggleRow("Screen Saver", "Choose what appears when the screen is idle", saver) { saver = it }
            if (saver) RadioRows(listOf("Show Clock After 1 Minute", "Turn Off Screen After 1 Minute"), saverMode) { saverMode = it }
        }
        Card {
            ToggleRow("Volume", "Adjust the device's audio volume", vol) { vol = it }
            if (vol) RadioRows(listOf("Low", "Medium", "High"), volLevel) { volLevel = it }
        }
        Card { ValueRow("Speed Unit", "Used across dashboard and stamps", unit) { picker = "unit" } }
        Card { ValueRow("Date Format", "Applies to stamps and file names", date) { picker = "date" } }
        Card { ToggleRow("Boot-up Tone", "Play a chime when the camera powers on", tone) { tone = it } }
        Card {
            Text("GPS Information", style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal))
            Text("Location and speed details (from this phone's GPS)", style = DashType.RowSubtitle)
            Spacer(Modifier.height(10.dp))
            Row { GpsCell("Speed", gps.speedKmh?.let { "%.0f KM/H".format(it) } ?: "--"); GpsCell("Status", gps.status) }
            Row {
                GpsCell("Longitude", gps.location?.let { "E%.4f".format(java.util.Locale.US, it.longitude) } ?: "--")
                GpsCell("Latitude", gps.location?.let { "N%.4f".format(java.util.Locale.US, it.latitude) } ?: "--")
            }
        }
    }
    when (picker) {
        "unit" -> PickerSheet("Speed Unit", listOf("KM/H" to null, "MPH" to null), unit, { unit = it }) { picker = null }
        "date" -> PickerSheet("Date Format", listOf("YY/MM/DD" to null, "MM/DD/YY" to null, "DD/MM/YYYY" to null), date, { date = it }) { picker = null }
    }
    if (saved) SavedPopup { saved = false }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.GpsCell(label: String, value: String) {
    Column(Modifier.weight(1f).padding(bottom = 8.dp)) {
        Text(label, style = DashType.Caption.copy(fontSize = 10.sp))
        Text(value, style = DashType.Body.copy(color = DashColors.Text, fontSize = 14.sp))
    }
}

// ================================================================== Video Stamps

@Composable
fun VideoStampsScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val keys = listOf("Date & Time" to true, "Speed" to false, "GPS Coordinates" to true, "Logo & Model" to false)
    val state = remember { keys.map { (k, d) -> k to mutableStateOf(DashcamSettingsStore.bool(c, "stamp.$k", d)) } }
    var saved by remember { mutableStateOf(false) }
    SettingsPage("Video Stamps", "Choose the information shown on your recorded videos.", onBack, onSave = {
        DashcamSettingsStore.save(c, state.associate { (k, s) -> "stamp.$k" to s.value }); saved = true
    }) {
        Card {
            state.forEachIndexed { i, (k, s) ->
                if (i > 0) Spacer(Modifier.height(12.dp))
                ToggleRow(k, null, s.value) { s.value = it }
            }
        }
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, null, tint = DashColors.TextSecondary, modifier = Modifier.size(14.dp))
            Text("Stamps are burned directly into the video and can't be removed after recording.",
                style = DashType.Caption.copy(fontSize = 11.sp), modifier = Modifier.padding(start = 6.dp))
        }
    }
    if (saved) SavedPopup { saved = false }
}

// ================================================================== Connectivity

@Composable
fun ConnectivityScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val cam = remember { KnownCameras.load(c).firstOrNull() }
    var name by remember { mutableStateOf(cam?.name ?: SelectedCamera.model) }
    var ssid by remember { mutableStateOf(cam?.ssid ?: "") }
    var pass by remember { mutableStateOf("") }
    var camSsid by remember { mutableStateOf<String?>(null) }
    var camPass by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamControl.wifiInfo(c) }?.let { (s, p) ->
            camSsid = s; camPass = p; if (!s.isNullOrBlank()) ssid = s; if (!p.isNullOrBlank()) pass = p
        }
    }
    SettingsPage("Connectivity", "Wi-Fi and app pairing settings.", onBack, saveLabel = "Save & Continue", onSave = {
        if (cam != null && name.isNotBlank() && name != cam.name) { KnownCameras.remove(c, cam); KnownCameras.add(c, name.trim(), cam.ssid) }
        val newSsid = ssid.trim().takeIf { it.isNotBlank() && it != camSsid }
        val newPass = pass.takeIf { it.isNotBlank() && it != camPass }
        if (newPass != null && newPass.length < 8) { result = false to "The Wi-Fi password must be at least 8 characters."; return@SettingsPage }
        if (newSsid == null && newPass == null) { result = true to "Saved."; return@SettingsPage }
        busy = true
        scope.launch {
            val err = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamApi.setWifi(c, newSsid, newPass) }
            busy = false
            result = if (err == null) true to "Wi-Fi updated. The dashcam restarts its Wi-Fi - connect your phone to \"${newSsid ?: camSsid ?: ssid}\" again." else false to err
        }
    }) {
        Label("Camera Name"); Field(name, { if (it.length <= 20) name = it }, "${name.length}/20")
        Label("Wi-Fi Name (SSID)"); Field(ssid, { if (it.length <= 32) ssid = it }, if (camSsid != null) "from dashcam" else null, enabled = camSsid != null)
        Label("Wi-Fi Password"); Field(pass, { if (it.length <= 32) pass = it }, if (camSsid != null) "min 8" else null, enabled = camSsid != null)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A2410)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFE0B84B), modifier = Modifier.size(16.dp))
            Text(if (camSsid != null) "Changing Wi-Fi settings restarts your dashcam's Wi-Fi and you would have to connect again."
                 else "Connect to the dashcam's Wi-Fi to see and change its Wi-Fi name and password.",
                style = DashType.Caption.copy(fontSize = 11.sp, color = Color(0xFFE0D2A0)), modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (busy) DashLoadingPopup("Updating Wi-Fi…")
    result?.let { (ok, msg) -> DashPopup(title = if (ok) "Saved" else "Couldn't update device settings", tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
        message = msg, primary = "Okay", onPrimary = { result = null; if (ok) onBack() }, onDismiss = { result = null }) }
}

@Composable
private fun Label(t: String) = Text(t, style = DashType.Caption.copy(color = DashColors.TextPrimary))

@Composable
private fun Field(value: String, onChange: (String) -> Unit, counter: String?, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(DashColors.Card).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(value, onChange, enabled = enabled, singleLine = true, cursorBrush = SolidColor(GreenValue),
            textStyle = DashType.Body.copy(color = if (enabled) DashColors.Text else DashColors.TextSecondary, fontSize = 14.sp), modifier = Modifier.weight(1f))
        if (counter != null) Text(counter, style = DashType.Caption.copy(fontSize = 10.sp))
    }
}

// ================================================================== Storage

@Composable
fun StorageScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var info by remember { mutableStateOf<com.boat.dashcamcompanion.dashcam.DashcamControl.Storage?>(null) }
    var loading by remember { mutableStateOf(true) }
    var format by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    suspend fun load() { loading = true; info = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamControl.storage(c) }; loading = false }
    androidx.compose.runtime.LaunchedEffect(Unit) { load() }
    fun gb(b: Long) = if (b <= 0) "--" else "%.1f GB".format(b / 1024.0 / 1024 / 1024)
    SettingsPage("Storage", "Storage management and usage.", onBack, saveLabel = null) {
        Text("SD Card", style = DashType.RowTitle.copy(color = Lavender))
        Card {
            Row { Text("Used", style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal), modifier = Modifier.weight(1f))
                Text(info?.let { "${gb(it.usedBytes)} of ${gb(it.totalBytes)}" } ?: "-- of --", style = DashType.Caption) }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(DashColors.Grey3F)) {
                Box(Modifier.fillMaxWidth(info?.usedFraction ?: 0f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Lavender))
            }
        }
        Card { Text("Free Space", style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal))
            Text(info?.let { "${gb(it.freeBytes)} available" } ?: "-- available", style = DashType.RowSubtitle) }
        Card { ValueRow("Format SD Card", "Erases every video and photo", "") { format = true } }
        Text(when { loading -> "Reading the SD card…"; info == null -> "Not connected to the dashcam - connect to its Wi-Fi to see the SD card."; else -> "Read from the dashcam." },
            style = DashType.Caption.copy(fontSize = 11.sp))
    }
    if (format) DashPopup(title = "Format SD Card", tone = PopupTone.ERROR,
        message = "All videos and photos will be permanently deleted from the SD card. Are you sure you want to continue?",
        primary = "Confirm", secondary = "Cancel", onPrimary = {
            format = false; busy = true
            scope.launch {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamControl.formatSd(c) }
                busy = false
                result = if (ok) true to "The SD card was formatted." else false to "The dashcam couldn't format the SD card. Check that the phone is connected to the dashcam's Wi-Fi."
                load()
            }
        }, onDismiss = { format = false })
    if (busy) DashLoadingPopup("Formatting SD card…")
    result?.let { (ok, msg) -> DashPopup(title = if (ok) "Done" else "Couldn't format", tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
        message = msg, primary = "Okay", onPrimary = { result = null }, onDismiss = { result = null }) }
}

// ================================================================== System

@Composable
fun SystemSettingsScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val cam = remember { KnownCameras.load(c).firstOrNull()?.name ?: SelectedCamera.model }
    var fw by remember { mutableStateOf<String?>(null) }
    var firmware by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { fw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamControl.firmwareVersion(c) } }
    fun runCam(label: String, block: () -> Boolean, okMsg: String, failMsg: String) {
        busy = label
        scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { try { block() } catch (_: Exception) { false } }
            busy = null
            result = if (ok) true to okMsg else false to failMsg
        }
    }
    SettingsPage("System Settings", "Manage device settings, firmware updates, and system preferences", onBack, saveLabel = null) {
        Card {
            InfoLine("Firmware Version", fw ?: "--")
            InfoLine("Device Name", cam)
            Row(Modifier.fillMaxWidth().clickable { firmware = true }.padding(top = 10.dp)) {
                Text("Firmware Update", style = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.weight(1f))
                Text("Check", style = DashType.Caption.copy(color = GreenValue))
            }
        }
        Card { ValueRow("Device Reset", "Restores factory settings on the camera", "") { reset = true } }
        Card { ValueRow("Synchronize Time", "Match camera clock to your phone", "") {
            runCam("Synchronizing time…", { com.boat.dashcamcompanion.dashcam.DashcamControl.syncTime(c) }, "The dashcam clock now matches your phone.",
                "Couldn't set the dashcam clock. Connect to the dashcam's Wi-Fi and try again.")
        } }
    }
    if (firmware) FirmwareDialog(cam) { firmware = false }
    if (reset) DashPopup(title = "Device Reset", tone = PopupTone.ERROR,
        message = "Are you sure you want to reset all the settings to the default? This action cannot be undone.",
        primary = "Confirm", secondary = "Cancel", onPrimary = {
            reset = false
            runCam("Resetting…", { com.boat.dashcamcompanion.dashcam.DashcamControl.factoryReset(c) }, "The dashcam was reset to factory settings. It may restart; reconnect to its Wi-Fi.",
                "The dashcam didn't accept the reset. Connect to the dashcam's Wi-Fi and try again.")
        }, onDismiss = { reset = false })
    busy?.let { DashLoadingPopup(it) }
    result?.let { (ok, msg) -> DashPopup(title = if (ok) "Done" else "Couldn't update device settings", tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
        message = msg, primary = "Okay", onPrimary = { result = null }, onDismiss = { result = null }) }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, style = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.weight(1f))
        Text(value, style = DashType.Caption.copy(color = GreenValue))
    }
}

/** User Manual: opens the manual on the boAt website (set the final link here). */
const val USER_MANUAL_URL = "https://www.boat-lifestyle.com"

fun openUserManual(c: Context) {
    try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(USER_MANUAL_URL))) } catch (_: Exception) {}
}
