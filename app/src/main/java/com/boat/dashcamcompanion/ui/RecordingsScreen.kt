/*
 * DOWNLOADS tab = "Recordings" screen from the Figma design (frames "Recordings",
 * "Delete file confirmation", "gallery-Filter"): type chips (All, Events, Video, Photo, Timelapse),
 * files grouped by date in a 3-column grid with type badge, time and select boxes, a filter,
 * and a bottom bar "(N) SELECTED · size · Free Up Space" with a delete confirmation.
 *
 * Files shown are the ones saved on THIS PHONE by the app: snapshots (Photo), pothole photos
 * (Events) and "Record for training" recordings (Video). Browsing the dashcam's own SD card is
 * a separate feature (not in this version).
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.core.content.FileProvider
import com.boat.dashcamcompanion.ui.theme.DashCheckbox
import com.boat.dashcamcompanion.ui.theme.DashChip
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashPrimaryButton
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MediaKind(val badge: String, val chip: String) { EVENT("E", "Events"), VIDEO("V", "Video"), PHOTO("P", "Photo") }

data class MediaItem(val file: File, val kind: MediaKind, val timeMs: Long, val sizeBytes: Long)

private object LocalMedia {
    fun load(c: Context): List<MediaItem> {
        val out = ArrayList<MediaItem>()
        c.getExternalFilesDir(Environment.DIRECTORY_PICTURES)?.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") }
            ?.forEach { out += MediaItem(it, MediaKind.PHOTO, it.lastModified(), it.length()) }
        c.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "potholes") }?.listFiles()?.forEach { dir ->
            dir.listFiles()?.filter { it.name.startsWith("frame_") && it.name.endsWith(".jpg") }
                ?.forEach { out += MediaItem(it, MediaKind.EVENT, it.lastModified(), it.length()) }
        }
        c.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.listFiles()?.forEach { dir ->
            if (dir.name == "clips" || dir.name == "dashcam") {
                // clips downloaded from a recording (start-end time)
                dir.listFiles()?.forEach { f ->
                    when (f.extension.lowercase()) {
                        "mp4", "ts", "mov" -> out += MediaItem(f, MediaKind.VIDEO, f.lastModified(), f.length())
                        "jpg" -> out += MediaItem(f, MediaKind.PHOTO, f.lastModified(), f.length())
                    }
                }
            } else {
                // a recording: the playable video.mp4 when there is one, else the raw stream
                val f = File(dir, "video.mp4").takeIf { it.exists() && it.length() > 0 } ?: File(dir, "video.h264").takeIf { it.exists() }
                f?.let { out += MediaItem(it, MediaKind.VIDEO, it.lastModified(), it.length()) }
            }
        }
        return out.sortedByDescending { it.timeMs }
    }
}

private sealed class RecRow {
    data class Header(val day: String, val first: Boolean) : RecRow()
    data class Tiles(val items: List<MediaItem>) : RecRow()
}

/** Small thumbnails kept in memory, so scrolling back doesn't decode the photos again. */
private object ThumbCache : android.util.LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

private enum class DateFilter(val label: String, val days: Int?) {
    ALL("All time", null), TODAY("Today", 0), WEEK("Last 7 Days", 7), MONTH("Last 30 Days", 30), CUSTOM("Custom Range", null)
}

@Composable
fun RecordingsScreen(onTab: (DashTab) -> Unit, onBack: () -> Unit, onOpenVideo: (File) -> Unit = {}, startOnSdCard: Boolean = false) {
    val context = LocalContext.current
    var reload by remember { mutableStateOf(0) }
    var all by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    LaunchedEffect(reload) { all = withContext(Dispatchers.IO) { LocalMedia.load(context) } }

    var kind by remember { mutableStateOf<MediaKind?>(null) }
    var source by remember { mutableStateOf(if (startOnSdCard) "sd" else "phone") }          // null = All
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<File>()) }
    var showFilter by remember { mutableStateOf(false) }
    var showCameras by remember { mutableStateOf(false) }
    var cameraSel by remember { mutableStateOf(setOf<String>()) }
    var channels by remember { mutableStateOf(setOf("All")) }
    var customFrom by remember { mutableStateOf<Long?>(null) }
    var customTo by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var shareItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var saving by remember { mutableStateOf<Int?>(null) }
    var savedMsg by remember { mutableStateOf<String?>(null) }
    val saveScope = androidx.compose.runtime.rememberCoroutineScope()

    val dayFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val now = System.currentTimeMillis()
    val shown = all.filter { kind == null || it.kind == kind }.filter { m ->
        if (dateFilter == DateFilter.CUSTOM) {
            val from = customFrom ?: return@filter true
            val to = (customTo ?: from) + 86_400_000L
            return@filter m.timeMs in from until to
        }
        val d = dateFilter.days ?: return@filter true
        if (d == 0) dayFmt.format(Date(m.timeMs)) == dayFmt.format(Date(now)) else now - m.timeMs <= d * 86_400_000L
    }
    val groups = shown.groupBy { dayFmt.format(Date(it.timeMs)) }
    val selectedItems = all.filter { it.file in selected }

    Box(Modifier.fillMaxSize().background(DashColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            DashTopBar("Recordings", onBack, action = {
                Box(Modifier.padding(end = 8.dp).size(40.dp).clip(CircleShape).background(DashColors.Grey3F).clickable { showCameras = true },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Videocam, contentDescription = "Choose cameras", tint = DashColors.Text, modifier = Modifier.size(22.dp))
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.Grey3F).clickable { showFilter = true },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Tune, contentDescription = "Filter", tint = DashColors.Text, modifier = Modifier.size(22.dp))
                }
            })
            // source: files on this phone, or on the dashcam's SD card
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DashChip("On this phone", source == "phone", onClick = { source = "phone" })
                DashChip("Dashcam SD card", source == "sd", onClick = { source = "sd" })
            }
            if (source == "sd") {
                DashcamSdPanel(Modifier.weight(1f), onDownloaded = { reload++ })
            } else {
            // type chips in a dark pill
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(100.dp)).background(DashColors.SubCard)
                    .horizontalScroll(rememberScrollState()).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DashChip("All", kind == null, onClick = { kind = null })
                MediaKind.values().forEach { k -> DashChip(k.chip, kind == k, onClick = { kind = k }) }
                DashChip("Timelapse", false, onClick = { Toast.makeText(context, "No timelapse files on this phone", Toast.LENGTH_SHORT).show() })
            }
            // LazyColumn: only the rows on screen are built (there can be thousands of files -
            // building them all at once froze the app).
            val rows = remember(groups) {
                buildList {
                    groups.entries.forEachIndexed { gi, (day, items) ->
                        add(RecRow.Header(day, gi == 0))
                        items.chunked(3).forEach { add(RecRow.Tiles(it)) }
                    }
                }
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp)
            ) {
                if (shown.isEmpty()) item {
                    Text("No files yet. Snapshots, pothole photos and recordings made with the app appear here.",
                        style = DashType.Caption, modifier = Modifier.padding(top = 24.dp))
                }
                items(rows.size) { idx ->
                    when (val r = rows[idx]) {
                        is RecRow.Header -> Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.day, style = DashType.DateHeader.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
                            if (r.first) {
                                if (selecting) {
                                    Text("✕", style = DashType.RowTitle, modifier = Modifier.clickable { selecting = false; selected = emptySet() }.padding(horizontal = 12.dp))
                                    DashChip("All", false, onClick = { selected = shown.map { it.file }.toSet() })
                                    Spacer(Modifier.size(8.dp))
                                }
                                DashChip("Select", selecting, onClick = { selecting = true })
                            }
                        }
                        is RecRow.Tiles -> Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            r.items.forEach { m ->
                                MediaTile(m, timeFmt.format(Date(m.timeMs)), selecting, m.file in selected, Modifier.weight(1f)) {
                                    if (selecting) selected = if (m.file in selected) selected - m.file else selected + m.file
                                    else if (m.kind == MediaKind.VIDEO && m.file.extension.lowercase() in listOf("mp4", "ts", "mov")) onOpenVideo(m.file)
                                    else open(context, m)
                                }
                            }
                            repeat(3 - r.items.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            }   // end of "On this phone"
        }

        if (selecting && selected.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(72.dp)
                    .clip(RoundedCornerShape(45.dp)).background(Color(0xE6242424)).padding(start = 24.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("(${selected.size}) SELECTED", style = DashType.Body.copy(color = DashColors.Text))
                    Text(sizeText(selectedItems.sumOf { it.sizeBytes }), style = DashType.Body.copy(color = DashColors.Text))
                }
                // design "Recording - multiple selection": text actions on the right
                Text("SAVE", style = DashType.Button.copy(color = DashColors.Accent), modifier = Modifier.clickable {
                    val items = selectedItems.filter { it.kind != MediaKind.VIDEO || !it.file.name.endsWith(".h264") }
                    if (items.isEmpty()) { Toast.makeText(context, "Raw .h264 recordings can't be saved - select MP4 videos or photos", Toast.LENGTH_SHORT).show(); return@clickable }
                    saving = 0
                    saveScope.launch {
                        var ok = 0
                        withContext(Dispatchers.IO) {
                            items.forEachIndexed { i, m ->
                                // recordings are all called video.mp4: name them after their date
                                val name = if (m.file.name == "video.mp4") "recording_" +
                                    SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(m.timeMs)) + ".mp4" else m.file.name
                                if (com.boat.dashcamcompanion.record.PhoneStorage.copy(context, m.file, name) { p ->
                                        saving = ((i + p) * 100 / items.size).toInt() } != null) ok++
                            }
                        }
                        saving = null
                        savedMsg = "$ok of ${items.size} saved to your phone storage (Movies / Pictures → boAt Dashcam)."
                        selected = emptySet(); selecting = false
                    }
                }.padding(horizontal = 12.dp, vertical = 10.dp))
                Box(Modifier.width(1.dp).height(28.dp).background(DashColors.Grey3F))
                Text("SHARE", style = DashType.Button.copy(color = DashColors.Text), modifier = Modifier.clickable {
                    val shareable = selectedItems.filter { it.kind != MediaKind.VIDEO || it.file.name.endsWith(".mp4") }
                    if (shareable.isEmpty()) Toast.makeText(context, "Raw recordings can't be shared - select photos or MP4 videos", Toast.LENGTH_SHORT).show()
                    else shareItems = shareable
                }.padding(horizontal = 14.dp, vertical = 10.dp))
                Box(Modifier.width(1.dp).height(28.dp).background(DashColors.Grey3F))
                Text("DELETE", style = DashType.Button.copy(color = Color(0xFFE5484D)), modifier = Modifier.clickable { confirmDelete = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp))
            }
        } else {
            DashTabBar(DashTab.DOWNLOADS, onTab, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }

    if (showFilter) {
        FilterSheet(
            dateFilter, channels, customFrom, customTo,
            onDismiss = { showFilter = false },
            onApply = { f, ch, from, to -> dateFilter = f; channels = ch; customFrom = from; customTo = to; showFilter = false }
        )
    }
    if (showCameras) {
        ChooseCamerasSheet(cameraSel, onDismiss = { showCameras = false }, onSelect = { cameraSel = it })
    }
    if (confirmDelete) {
        DashPopup(
            title = if (selected.size == 1) "Deleting File?" else "Deleting ${selected.size} Files?",
            message = "Are you sure you want to delete ${if (selected.size == 1) "this file" else "these files"}? This action cannot be undone." +
                "\nFrees ${sizeText(selectedItems.sumOf { it.sizeBytes })}.",
            primary = "Delete", tone = PopupTone.ERROR, secondary = "Cancel",
            onPrimary = {
                selectedItems.forEach { it.file.delete() }
                selected = emptySet(); selecting = false; confirmDelete = false; reload++
            },
            onDismiss = { confirmDelete = false }
        )
    }
    saving?.let { DashProgressPopup(it, "Saving to your phone", "Copying to Movies / Pictures → boAt Dashcam…", onCancel = {}) }
    savedMsg?.let { m -> DashPopup(title = "Saved to Phone", tone = PopupTone.SUCCESS, message = m, primary = "Okay",
        onPrimary = { savedMsg = null }, onDismiss = { savedMsg = null }) }
    shareItems?.let { items ->
        val uris = items.map { FileProvider.getUriForFile(context, context.packageName + ".fileprovider", it.file) }
        val mime = when {
            items.all { it.file.name.endsWith(".mp4") } -> "video/mp4"
            items.none { it.file.name.endsWith(".mp4") } -> "image/jpeg"
            else -> "*/*"
        }
        DashShareSheet(if (items.size == 1) items[0].file.name else "${items.size} files", uris, mime) { shareItems = null }
    }
}

/** Tile (radius 12): thumbnail, type badge top-left, time at the bottom, check box when selecting. */
@Composable
private fun MediaTile(m: MediaItem, time: String, selecting: Boolean, checked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val thumb by produceState<Bitmap?>(ThumbCache.get(m.file.path), m.file) {
        if (value == null && (m.kind != MediaKind.VIDEO || m.file.name.endsWith(".mp4"))) {
            value = withContext(Dispatchers.IO) { thumbnail(m.file)?.also { ThumbCache.put(m.file.path, it) } }
        }
    }
    Box(modifier.aspectRatio(110f / 105f).clip(RoundedCornerShape(12.dp)).background(DashColors.SubCard).clickable(onClick = onClick)) {
        val t = thumb
        if (t != null) Image(t.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Outlined.Videocam, null, tint = DashColors.TextSecondary, modifier = Modifier.align(Alignment.Center).size(28.dp))
        Box(Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xCC1D1D1D))
            .padding(horizontal = 5.dp, vertical = 1.dp)) {
            Text(m.kind.badge, style = DashType.Caption.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                color = if (m.kind == MediaKind.EVENT) DashColors.Accent else DashColors.Text))
        }
        if (selecting) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { DashCheckbox(checked, { onClick() }) }
        Text(time, style = DashType.Caption.copy(fontSize = 10.sp, color = DashColors.Text),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
    }
}

private fun thumbnail(f: File): Bitmap? = if (f.name.endsWith(".mp4")) videoThumb(f) else try {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, b)
    var s = 1
    while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= 200) s *= 2
    BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
} catch (_: Exception) { null }

private fun videoThumb(f: File): Bitmap? = try {
    val r = android.media.MediaMetadataRetriever()
    r.setDataSource(f.absolutePath)
    val b = r.getFrameAtTime(1_000_000)
    r.release()
    b?.let { Bitmap.createScaledBitmap(it, 256, (256f * it.height / it.width).toInt().coerceAtLeast(1), true) }
} catch (_: Exception) { null }

private fun sizeText(bytes: Long) = if (bytes >= 1_000_000_000) "%.1f GB".format(bytes / 1e9) else "%.1f MB".format(bytes / 1e6)

private fun open(c: Context, m: MediaItem) {
    if (m.kind == MediaKind.VIDEO) {
        Toast.makeText(c, "Raw dashcam stream (H.264) - copy to a PC to play it", Toast.LENGTH_LONG).show()
        return
    }
    try {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".fileprovider", m.file)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (e: Exception) {
        Toast.makeText(c, "No app to open the photo", Toast.LENGTH_SHORT).show()
    }
}

/** "Filter by" bottom sheet (Figma frame "gallery-Filter"): date range + camera channel. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    current: DateFilter, currentChannels: Set<String>, from0: Long?, to0: Long?,
    onDismiss: () -> Unit, onApply: (DateFilter, Set<String>, Long?, Long?) -> Unit
) {
    val context = LocalContext.current
    var f by remember { mutableStateOf(current) }
    var ch by remember { mutableStateOf(currentChannels) }
    var from by remember { mutableStateOf(from0) }
    var to by remember { mutableStateOf(to0) }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    fun pick(start: Boolean) {
        val cal = java.util.Calendar.getInstance()
        android.app.DatePickerDialog(context, { _, y, m, d ->
            val c = java.util.Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }
            if (start) { from = c.timeInMillis; if (to == null || to!! < c.timeInMillis) to = c.timeInMillis } else to = c.timeInMillis
            f = DateFilter.CUSTOM
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Filter by", style = DashType.RowTitle.copy(fontSize = 18.sp, color = DashColors.Accent))
            Text("Refine what you want to see", style = DashType.Caption)
            Spacer(Modifier.size(16.dp))
            Text("Date Range", style = DashType.Body.copy(color = DashColors.Accent, fontSize = 13.sp))
            Spacer(Modifier.size(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DateFilter.TODAY, DateFilter.WEEK, DateFilter.MONTH).forEach { d -> DashChip(d.label, f == d, onClick = { f = d }) }
            }
            Spacer(Modifier.size(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(100.dp)).background(if (f == DateFilter.CUSTOM) DashColors.Accent else DashColors.SubCard)
                .clickable { pick(true) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val label = if (f == DateFilter.CUSTOM && from != null) "${fmt.format(Date(from!!))} – ${fmt.format(Date(to ?: from!!))}" else "Custom Range"
                Text(label, style = DashType.Button.copy(fontSize = 13.sp, color = if (f == DateFilter.CUSTOM) DashColors.SubCard else DashColors.TextSecondary),
                    modifier = Modifier.weight(1f))
                Text("›", style = DashType.RowTitle.copy(color = if (f == DateFilter.CUSTOM) DashColors.SubCard else DashColors.TextSecondary))
            }
            if (f == DateFilter.CUSTOM && from != null) {
                Text("Change end date", style = DashType.Caption.copy(color = DashColors.Accent),
                    modifier = Modifier.padding(top = 6.dp).clickable { pick(false) })
            }
            Spacer(Modifier.size(16.dp))
            Text("Camera Channel", style = DashType.Body.copy(color = DashColors.Accent, fontSize = 13.sp))
            Spacer(Modifier.size(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Front Cam", "Rear Cam", "Cabin Cam").forEach { c ->
                    DashChip(c, c in ch, onClick = {
                        ch = if (c == "All") setOf("All") else (ch - "All").let { if (c in it) it - c else it + c }.ifEmpty { setOf("All") }
                    })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${ch.size} Selected · applies to dashcam recordings", style = DashType.Caption, modifier = Modifier.weight(1f))
                DashChip("Clear", false, onClick = { ch = setOf("All") })
            }
            Spacer(Modifier.size(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(DashColors.Grey3F)
                    .clickable { onApply(DateFilter.ALL, setOf("All"), null, null) }, contentAlignment = Alignment.Center) {
                    Text("Clear All", style = DashType.Button)
                }
                DashPrimaryButton("Apply", onClick = { onApply(f, ch, from, to) }, modifier = Modifier.weight(1f))
            }
        }
    }
}


/** Files on the dashcam's SD card (read over the dashcam Wi-Fi), with download to the phone. */
@Composable
private fun DashcamSdPanel(modifier: Modifier, onDownloaded: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var files by remember { mutableStateOf<List<com.boat.dashcamcompanion.dashcam.DashcamApi.SdFile>?>(null) }
    var space by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var probe by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var done by remember { mutableStateOf<Boolean?>(null) }
    var savedTo by remember { mutableStateOf("") }
    var reloadSd by remember { mutableStateOf(0) }
    var manage by remember { mutableStateOf(false) }
    LaunchedEffect(reloadSd) {
        loading = true
        withContext(Dispatchers.IO) {
            space = com.boat.dashcamcompanion.dashcam.DashcamApi.sdInfo(context)
            files = com.boat.dashcamcompanion.dashcam.DashcamApi.listFiles(context)
        }
        loading = false
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { Thread { com.boat.dashcamcompanion.dashcam.DashcamApi.exitPlayback(context.applicationContext) }.start() }
    }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()) }
    androidx.compose.foundation.lazy.LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp)) {
        item {
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DashChip("Manage SD card", false, onClick = { manage = true })
                DashChip("Refresh", false, onClick = { reloadSd++ })
            }
            space?.let { (total, free) ->
                Text(if (total > 0) "SD card: ${sizeText(total - free)} used of ${sizeText(total)}" else "SD card: ${sizeText(free)} free",
                    style = DashType.Caption, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        val list = files.orEmpty()
        if (!loading && list.isEmpty()) item {
            Column(Modifier.padding(top = 16.dp)) {
                Text("No files found on the dashcam's SD card.", style = DashType.RowTitle.copy(fontSize = 15.sp))
                Text("Make sure the phone is connected to the dashcam's Wi-Fi and an SD card is inserted. " +
                    "If it still stays empty, tap \"Test dashcam connection\" and send the result to the developer.",
                    style = DashType.Caption, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashChip("Try again", false, onClick = { reloadSd++ })
                    DashChip("Test dashcam connection", false, onClick = {
                        scope.launch { probe = withContext(Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamApi.probe(context) } }
                    })
                }
            }
        }
        items(list.size) { i ->
            val f = list[i]
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(DashColors.Card).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = DashType.Body.copy(color = DashColors.Text, fontSize = 13.sp), maxLines = 1)
                    Text(listOfNotNull(f.folder.uppercase(), f.timeMs.takeIf { it > 0 }?.let { fmt.format(Date(it)) },
                        f.sizeBytes.takeIf { it > 0 }?.let { sizeText(it) }).joinToString(" · "), style = DashType.Caption.copy(fontSize = 11.sp))
                }
                Text("Download", style = DashType.Button.copy(color = DashColors.Accent), modifier = Modifier.clickable {
                    progress = 0
                    scope.launch {
                        // straight into the phone's storage (Gallery / Files: Movies/boAt Dashcam)
                        val uri = withContext(Dispatchers.IO) {
                            com.boat.dashcamcompanion.dashcam.DashcamApi.downloadToPhone(context, f) { p -> progress = (p * 100).toInt() }
                        }
                        progress = null; savedTo = com.boat.dashcamcompanion.record.PhoneStorage.folderLabel(f.name); done = uri != null
                        if (uri != null) onDownloaded()
                    }
                }.padding(8.dp))
            }
        }
    }
    if (loading) DashLoadingPopup("Reading the SD card…")
    if (manage) ManageSdCardSheet(onDismiss = { manage = false }, onChanged = { reloadSd++ })
    progress?.let { DashProgressPopup(it, "Downloading file to your phone", "Transferring from the dashcam…", onCancel = {}) }
    done?.let { ok ->
        DashPopup(title = if (ok) "Download Successful" else "Download Failed", tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
            message = if (ok) "Saved to your phone storage: $savedTo. Open it in Gallery or Files."
                      else "The download didn't complete (the dashcam Wi-Fi connection dropped). Keep the phone close to the dashcam and try again.",
            primary = "Okay", onPrimary = { done = null }, onDismiss = { done = null })
    }
    probe?.let { text ->
        DashPopup(title = "Dashcam connection test", message = text.take(1500), primary = "Copy",
            onPrimary = {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("dashcam test", text)); probe = null
                Toast.makeText(context, "Copied - paste it into the chat", Toast.LENGTH_SHORT).show()
            },
            secondary = "Close", onDismiss = { probe = null })
    }
}
