/*
 * Parts of the Figma "User Flow" / dashboard section:
 *  - Dashboard camera card: Connected / Not connected, SD card OK / Full / Error
 *  - Event list with date picker and empty state (pothole events + dashcam emergency files)
 *  - Manage SD card: delete all files / format, with progress and result popups
 *  - Picture-in-picture state for the live view
 */
package com.boat.dashcamcompanion.ui

import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.dashcam.DashcamApi
import com.boat.dashcamcompanion.ui.theme.DashArrow
import com.boat.dashcamcompanion.ui.theme.DashChip
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Picture-in-picture: set by MainActivity, read by the live view (shows only the video then). */
object PipState { val active = mutableStateOf(false) }

// ================================================================== dashboard camera card

/** Big camera card on Home: photo, name, Connected / Not connected, SD card status, arrow to go live. */
@Composable
fun DashboardCameraCard(cam: KnownCamera, onSettings: () -> Unit = {}, onOpen: (connected: Boolean) -> Unit) {
    val context = LocalContext.current
    var connected by remember { mutableStateOf<Boolean?>(null) }
    var sd by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(cam.ssid) {
        withContext(Dispatchers.IO) {
            val ok = DashcamApi.reachable(context)
            connected = ok
            if (ok) sd = DashcamApi.sdInfo(context)
        }
    }
    // Bluetooth dashcams: status banner (NONE = Wi-Fi-only model, nothing shown)
    LaunchedEffect(Unit) { com.boat.dashcamcompanion.dashcam.DashcamBluetooth.start(context) }
    val bt by com.boat.dashcamcompanion.dashcam.DashcamBluetooth.state.collectAsState()
    val sdFull = sd?.let { (total, free) -> free in 0..(200L shl 20) || (total > 0 && free * 100 / total < 2) } == true
    val sdError = connected == true && sd == null
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(DashColors.Card)
        .clickable { onOpen(connected == true) }.padding(12.dp)) {
        Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
            Image(androidx.compose.ui.res.painterResource(com.boat.dashcamcompanion.R.drawable.home_cameras), "boAt dashcams",
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            // settings (gear) and go-live arrow, as in the design
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape).background(Color(0xCC2A2A2A))
                .clickable(onClick = onSettings), contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Settings, "Dashcam settings", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(40.dp).clip(CircleShape).background(Color(0xCC111111))
                .clickable { onOpen(connected == true) }, contentAlignment = Alignment.Center) { DashArrow(DashColors.Accent, rotation = 0f) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(cam.name, style = DashType.RowTitle, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.Wifi, null, tint = if (connected == true) DashColors.Accent else DashColors.TextSecondary, modifier = Modifier.size(14.dp))
            Text(when (connected) { true -> " Connected"; false -> " Not connected"; null -> " Checking…" },
                style = DashType.Caption.copy(color = if (connected == true) DashColors.Accent else DashColors.TextSecondary))
        }
        BluetoothBanner(bt)
        if (sdFull || sdError) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x33E5484D)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, null, tint = Color(0xFFE5484D), modifier = Modifier.size(16.dp))
                Text(if (sdFull) "  SD Card Full - recordings may stop. Free up space or format the card."
                     else "  SD Card Error - no card detected or the card can't be read.",
                    style = DashType.Caption.copy(fontSize = 11.sp, color = DashColors.Text))
            }
        } else sd?.let { (total, free) ->
            Text(if (total > 0) "SD card: ${"%.1f".format((total - free) / 1e9)} GB used of ${"%.1f".format(total / 1e9)} GB"
                 else "SD card: ${"%.1f".format(free / 1e9)} GB free",
                style = DashType.Caption.copy(fontSize = 11.sp), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ================================================================== event list

data class EventItem(val title: String, val timeMs: Long, val file: File?, val sd: DashcamApi.SdFile?)

/** "Event list": pothole events saved by the app + the dashcam's emergency (locked) recordings. */
@Composable
fun EventListScreen(onBack: () -> Unit, onOpenFile: (File) -> Unit) {
    val context = LocalContext.current
    var events by remember { mutableStateOf<List<EventItem>?>(null) }
    var day by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        events = withContext(Dispatchers.IO) {
            val out = ArrayList<EventItem>()
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "potholes") }?.listFiles()?.forEach { dir ->
                dir.listFiles()?.filter { it.name.startsWith("frame_") && it.name.endsWith(".jpg") }
                    ?.forEach { out += EventItem("Pothole detected", it.lastModified(), it, null) }
            }
            if (DashcamApi.reachable(context)) {
                DashcamApi.listFiles(context).filter { it.folder == "emr" || it.folder == "event" }
                    .forEach { out += EventItem("Emergency recording (dashcam)", it.timeMs, null, it) }
                DashcamApi.exitPlayback(context)
            }
            out.sortedByDescending { it.timeMs }
        }
    }
    val dayFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val shown = events.orEmpty().filter { e -> day == null || dayFmt.format(Date(e.timeMs)) == dayFmt.format(Date(day!!)) }
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Event list", onBack)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashChip(day?.let { dayFmt.format(Date(it)) } ?: "All dates", day != null, onClick = {
                val cal = Calendar.getInstance()
                android.app.DatePickerDialog(context, { _, y, m, d ->
                    day = Calendar.getInstance().apply { set(y, m, d, 12, 0) }.timeInMillis
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            })
            if (day != null) DashChip("Clear", false, onClick = { day = null })
        }
        when {
            events == null -> Text("Loading events…", style = DashType.Caption, modifier = Modifier.padding(16.dp))
            shown.isEmpty() -> Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No events", style = DashType.RowTitle)
                Text(if (day != null) "No events on this date." else "Detected potholes and emergency recordings appear here.",
                    style = DashType.Caption, modifier = Modifier.padding(top = 6.dp))
            }
            else -> LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                items(shown.size) { i ->
                    val e = shown[i]
                    val thumb = remember(e.file) { e.file?.let { f ->
                        android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }) } }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(DashColors.Card)
                        .clickable { e.file?.let(onOpenFile) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 96.dp, height = 60.dp).clip(RoundedCornerShape(10.dp)).background(DashColors.SubCard)) {
                            if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(e.title, style = DashType.RowTitle.copy(fontSize = 15.sp))
                            Text("${dayFmt.format(Date(e.timeMs))} · ${timeFmt.format(Date(e.timeMs))}", style = DashType.Caption.copy(fontSize = 11.sp))
                        }
                    }
                }
            }
        }
    }
}

// ================================================================== manage SD card

/** "Manage SD card" menu with delete-all and format, progress and result popups (Novatek commands). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageSdCardSheet(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<String?>(null) }   // "delete" or "format"
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Manage SD card", style = DashType.RowTitle.copy(color = DashColors.Accent))
            Text("Delete all files", style = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.fillMaxWidth().clickable { confirm = "delete" }.padding(vertical = 12.dp))
            Text("Format SD card", style = DashType.Body.copy(color = Color(0xFFE5484D)), modifier = Modifier.fillMaxWidth().clickable { confirm = "format" }.padding(vertical = 12.dp))
            Text("Locked (emergency) files are kept by \"Delete all\"; formatting erases everything.", style = DashType.Caption.copy(fontSize = 11.sp))
        }
    }
    confirm?.let { what ->
        DashPopup(
            title = if (what == "format") "Format SD Card" else "Delete All Files", tone = PopupTone.ERROR,
            message = if (what == "format") "All videos and photos will be permanently deleted from the SD card. Are you sure you want to continue?"
                      else "All unlocked videos and photos on the SD card will be deleted. This action cannot be undone.",
            primary = "Confirm", secondary = "Cancel",
            onPrimary = {
                confirm = null; busy = if (what == "format") "Formatting SD card…" else "Deleting files…"
                scope.launch {
                    val err = withContext(Dispatchers.IO) { if (what == "format") DashcamApi.formatSd(context) else DashcamApi.deleteAll(context) }
                    busy = null
                    result = if (err == null) true to (if (what == "format") "SD Card Formatted Successfully" else "SD Card files deleted")
                             else false to err
                    if (err == null) onChanged()
                }
            },
            onDismiss = { confirm = null }
        )
    }
    busy?.let { DashLoadingPopup(it) }
    result?.let { (ok, text) ->
        DashPopup(title = if (ok) text else "Failed", tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
            message = if (ok) "Done. The dashcam continues recording to the card." else "$text\nPlease try again, or check the SD card in the dashcam.",
            primary = "Okay", onPrimary = { result = null; onDismiss() }, onDismiss = { result = null })
    }
}


/** Dashboard Bluetooth states from the design: Turned off / Disconnected / Reconnecting… / Connected. */
@Composable
private fun BluetoothBanner(state: com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State) {
    val context = LocalContext.current
    val (text, action, intent) = when (state) {
        com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State.NONE -> return
        com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State.TURNED_OFF -> Triple("Bluetooth is turned off. Turn it on to stay connected to your dashcam.", "Turn on",
            com.boat.dashcamcompanion.dashcam.DashcamBluetooth.enableIntent())
        com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State.DISCONNECTED -> Triple("Dashcam Bluetooth disconnected.", "Settings", com.boat.dashcamcompanion.dashcam.DashcamBluetooth.settingsIntent())
        com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State.RECONNECTING -> Triple("Reconnecting to your dashcam via Bluetooth…", null, null)
        com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State.CONNECTED -> Triple("Bluetooth connected", null, null)
    }
    val ok = state == com.boat.dashcamcompanion.dashcam.DashcamBluetooth.State.CONNECTED
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
        .background(if (ok) Color(0x2236EB87) else Color(0x33E5A13B)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = DashType.Caption.copy(fontSize = 11.sp, color = DashColors.Text), modifier = Modifier.weight(1f))
        if (action != null && intent != null) Text(action, style = DashType.Caption.copy(color = DashColors.Accent, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.clickable { try { context.startActivity(intent) } catch (_: Exception) {} }.padding(start = 8.dp))
    }
}
