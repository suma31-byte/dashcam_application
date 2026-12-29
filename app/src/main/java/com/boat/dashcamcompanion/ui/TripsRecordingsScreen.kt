/*
 * "Trips & Recordings" (Figma: Dashboard section + the "Download video clip" / "Deleting File?" /
 * downloading popups): videos recorded from the live view, each with a timeline showing the
 * potholes found during the recording, a start/end selection to download part of the video,
 * and the list of events ("Pothole detected").
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.boat.dashcamcompanion.detect.PotholeJson
import com.boat.dashcamcompanion.record.ClipExporter
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TripVideo(val file: File, val startMs: Long, val durationMs: Long, val camera: String)

object TripVideos {
    fun dir(c: Context) = File(c.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES), "trips")
    fun load(c: Context): List<TripVideo> = (dir(c).listFiles() ?: emptyArray()).filter { it.name.endsWith(".mp4") }.mapNotNull { f ->
        val meta = File(f.path.removeSuffix(".mp4") + ".json")
        val j = try { JSONObject(meta.readText()) } catch (_: Exception) { null }
        TripVideo(f, j?.optLong("start") ?: f.lastModified(), j?.optLong("duration") ?: 0L, j?.optString("camera").orEmpty())
    }.sortedByDescending { it.startMs }

    fun delete(v: TripVideo) { v.file.delete(); File(v.file.path.removeSuffix(".mp4") + ".json").delete() }
}

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
private val dayFmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
private val Blue = Color(0xFF4B48FF)
private val Red = Color(0xFFE5484D)
private fun dur(ms: Long) = "%02d:%02d".format(ms / 60000, (ms / 1000) % 60)

// ============================================================================ list

@Composable
fun TripsListScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val videos by produceState(emptyList<TripVideo>()) { value = withContext(Dispatchers.IO) { TripVideos.load(context) } }
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Trips & Recordings", onBack)
        if (videos.isEmpty()) Text("No recordings yet. In the live view, tap Record to save the video of a drive.",
            style = DashType.Caption, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos, key = { it.file.name }) { v ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).clickable { onOpen(v.file.name) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Thumb(v.file, Modifier.width(110.dp).height(64.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(dayFmt.format(Date(v.startMs)), style = DashType.RowTitle.copy(fontSize = 15.sp))
                        Text("${timeFmt.format(Date(v.startMs))} – ${timeFmt.format(Date(v.startMs + v.durationMs))} · ${dur(v.durationMs)}",
                            style = DashType.Caption.copy(fontSize = 11.sp))
                        Text("%.1f MB".format(v.file.length() / 1e6) + if (v.camera.isNotBlank()) " · ${v.camera}" else "",
                            style = DashType.Caption.copy(fontSize = 11.sp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Thumb(f: File, modifier: Modifier, atMs: Long = 1000) {
    val bmp by produceState<Bitmap?>(null, f, atMs) {
        value = withContext(Dispatchers.IO) {
            try { MediaMetadataRetriever().run { setDataSource(f.path); val b = getFrameAtTime(atMs * 1000); release(); b } } catch (_: Exception) { null }
        }
    }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(DashColors.SubCard)) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

// ============================================================================ one recording

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(fileName: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val video = remember { TripVideos.load(context).firstOrNull { it.file.name == fileName } }
    if (video == null) { onBack(); return }
    val total = video.durationMs.coerceAtLeast(1)
    // potholes found while this video was recorded
    val potholes by produceState(emptyList<PotholeJson.Saved>()) {
        value = withContext(Dispatchers.IO) {
            PotholeJson.loadAll(context).filter { it.event.firstSeenMs in video.startMs..(video.startMs + total) }.sortedBy { it.event.firstSeenMs }
        }
    }
    var player by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(false) }
    var posMs by remember { mutableStateOf(0L) }
    var range by remember { mutableStateOf(0f..1f) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0) }
    var savedTo by remember { mutableStateOf("") }
    LaunchedEffect(player) { while (true) { player?.let { posMs = it.currentPosition.toLong() }; delay(200) } }
    val selStart = (range.start * total).toLong()
    val selEnd = (range.endInclusive * total).toLong()

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Trips & Recordings", onBack)
        Text(dayFmt.format(Date(video.startMs)), style = DashType.Caption, modifier = Modifier.padding(start = 68.dp).padding(bottom = 8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(DashColors.Card).padding(bottom = 12.dp)) {
                    // video
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                        AndroidView(factory = { ctx -> VideoView(ctx).apply {
                            setVideoPath(video.file.path)
                            setOnPreparedListener { it.isLooping = false; seekTo(1) }
                            setOnCompletionListener { playing = false }
                            player = this
                        } }, modifier = Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99303030))
                            .padding(horizontal = 10.dp, vertical = 3.dp)) {
                            Text(timeFmt.format(Date(video.startMs + posMs)), style = DashType.Caption.copy(color = Color.White, fontSize = 11.sp))
                        }
                        Box(Modifier.align(Alignment.Center).size(52.dp).clip(CircleShape).background(Color(0x66000000))
                            .clickable { player?.let { if (it.isPlaying) { it.pause(); playing = false } else { it.start(); playing = true } } },
                            contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    // timeline: recording (blue), potholes (red), playback position (white)
                    Text(timeFmt.format(Date(video.startMs + posMs)), style = DashType.Caption.copy(color = Color.White, fontSize = 11.sp),
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp))
                    Canvas(Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 12.dp).clickable { }) {
                        val h = size.height * 0.6f
                        val y = (size.height - h) / 2
                        drawRoundRect(Blue, Offset(0f, y), Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(6f))
                        drawRect(Color(0x55FFFFFF), Offset(size.width * range.start, y), Size(size.width * (range.endInclusive - range.start), h))
                        potholes.forEach { p ->
                            val x = size.width * (p.event.firstSeenMs - video.startMs) / total
                            drawRect(Red, Offset(x - 3f, y), Size(6f, h))
                        }
                        val px = size.width * posMs / total
                        drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), strokeWidth = 3f)
                    }
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Legend(Blue, "Recording"); Legend(Red, "Pothole"); Legend(Color(0x99FFFFFF), "Selected")
                    }
                    // start / end selection for the download
                    RangeSlider(value = range, onValueChange = { range = it; player?.seekTo((it.start * total).toInt()) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = DashColors.Accent, inactiveTrackColor = DashColors.Grey3F))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Text("Start ${timeFmt.format(Date(video.startMs + selStart))}", style = DashType.Caption.copy(fontSize = 11.sp), modifier = Modifier.weight(1f))
                        Text("End ${timeFmt.format(Date(video.startMs + selEnd))}", style = DashType.Caption.copy(fontSize = 11.sp))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundAction(Icons.Outlined.Download, "Download") { dialog = "download" }
                        RoundAction(Icons.Outlined.DeleteOutline, "Delete") { dialog = "delete" }
                    }
                }
            }
            item {
                Text("Events (${potholes.size})", style = DashType.RowTitle.copy(color = DashColors.Accent), modifier = Modifier.padding(16.dp))
                if (potholes.isEmpty()) Text("No potholes were detected during this recording.", style = DashType.Caption,
                    modifier = Modifier.padding(horizontal = 16.dp))
            }
            items(potholes, key = { it.event.reportId }) { p ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DashColors.Card)
                    .clickable { player?.seekTo((p.event.firstSeenMs - video.startMs).toInt().coerceAtLeast(0)) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val photo by produceState<Bitmap?>(null, p.photo) {
                        value = withContext(Dispatchers.IO) { p.photo?.let { android.graphics.BitmapFactory.decodeFile(it.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }) } }
                    }
                    Box(Modifier.width(96.dp).height(56.dp).clip(RoundedCornerShape(8.dp)).background(DashColors.SubCard)) {
                        photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Pothole detected", style = DashType.RowTitle.copy(fontSize = 15.sp))
                        Text(timeFmt.format(Date(p.event.firstSeenMs)) + (p.event.place?.let { " · $it" } ?: ""), style = DashType.Caption.copy(fontSize = 11.sp))
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    when (dialog) {
        "download" -> DashPopup(
            title = "Download video clip", tone = PopupTone.SUCCESS,
            message = video.file.name,
            extra = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow("Start Time", dayFmt.format(Date(video.startMs + selStart)) + " " + timeFmt.format(Date(video.startMs + selStart)))
                    InfoRow("End Time", timeFmt.format(Date(video.startMs + selEnd)))
                    InfoRow("Video Duration", dur(selEnd - selStart))
                    InfoRow("Video Size", "≈ %.1f MB".format(video.file.length() / 1e6 * (selEnd - selStart) / total))
                    InfoRow("Video Quality", "Original (live stream)")
                }
            },
            primary = "Download", secondary = "Cancel",
            onPrimary = {
                dialog = "progress"; progress = 0
                scope.launch {
                    savedTo = try {
                        withContext(Dispatchers.IO) { ClipExporter.export(context, video.file, selStart, selEnd) { p -> progress = p } }
                    } catch (e: Exception) { "" }
                    dialog = if (savedTo.isNotBlank()) "done" else "failed"
                }
            },
            onDismiss = { dialog = null }
        )
        "progress" -> DashProgressPopup(progress, "Saving clip to your phone", if (progress < 95) "Copying video…" else "Finishing up…") { }
        "done" -> DashPopup("Download Successful", "The clip was saved to your gallery:\n$savedTo", "Okay",
            tone = PopupTone.SUCCESS, onPrimary = { dialog = null }, onDismiss = { dialog = null })
        "failed" -> DashPopup("Download Failed", "We couldn't save the clip. Please check the free storage on your phone and try again.", "Okay",
            tone = PopupTone.ERROR, onPrimary = { dialog = null }, onDismiss = { dialog = null })
        "delete" -> DashPopup("Deleting File?", "Are you sure you want to delete this recording? This action cannot be undone.", "Delete",
            tone = PopupTone.ERROR, secondary = "Cancel",
            onPrimary = { TripVideos.delete(video); dialog = null; onBack() }, onDismiss = { dialog = null })
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = DashType.Caption.copy(fontSize = 12.sp), modifier = Modifier.weight(1f))
        Text(value, style = DashType.Caption.copy(fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun Legend(c: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
    Text(" $text", style = DashType.Caption.copy(fontSize = 10.sp))
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(DashColors.SubCard), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Text(label, style = DashType.Caption.copy(fontSize = 12.sp, color = Color.White), modifier = Modifier.padding(top = 6.dp))
    }
}
