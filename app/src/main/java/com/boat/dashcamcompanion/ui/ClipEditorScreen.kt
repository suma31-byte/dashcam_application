/*
 * Trips & Recordings - recording player with a start/end range: download only the chosen part
 * (saved to Movies/clips, shown in Recordings), optionally deleting the rest of the recording.
 * Popups as in the Figma "Popups" section ("Download video clip", progress, success/failed).
 */
package com.boat.dashcamcompanion.ui

import android.widget.VideoView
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.boat.dashcamcompanion.record.ClipCutter
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipEditorScreen(path: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember { File(path) }
    val durationMs = remember { ClipCutter.durationMs(file).coerceAtLeast(1L) }
    var range by remember { mutableStateOf(0f..durationMs.toFloat()) }
    var positionMs by remember { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<VideoView?>(null) }
    var askDownload by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var keepOnly by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val started = remember { Date(file.lastModified() - durationMs) }
    // resolution of the recording ("540P" for the dashcam's live stream, which is 960 x 544)
    val quality = remember {
        try {
            val r = android.media.MediaMetadataRetriever().apply { setDataSource(path) }
            val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            r.release()
            val p = minOf(w, h)
            if (p == 0) "Original" else "${(p + 8) / 16 * 16 / 10 * 10}P".replace("550P", "540P")
        } catch (_: Exception) { "Original" }
    }

    // follow the playback position; stop at the end of the chosen range
    LaunchedEffect(playing) {
        while (playing) {
            video?.let { v ->
                positionMs = v.currentPosition.toFloat()
                if (positionMs >= range.endInclusive) { v.pause(); playing = false }
            }
            delay(200)
        }
    }
    DisposableEffect(Unit) { onDispose { video?.stopPlayback() } }

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Trips & Recordings", onBack)
        Text(SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(started), style = DashType.Caption,
            modifier = Modifier.padding(start = 68.dp, bottom = 8.dp))

        Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(DashColors.Card).padding(12.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
                AndroidView(factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoPath(path)
                        setOnPreparedListener { it.isLooping = false; seekTo(1) }
                        video = this
                    }
                }, modifier = Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(Color(0x88000000))
                    .clickable {
                        val v = video ?: return@clickable
                        if (playing) { v.pause(); playing = false }
                        else {
                            if (v.currentPosition < range.start || v.currentPosition >= range.endInclusive) v.seekTo(range.start.toInt())
                            v.start(); playing = true
                        }
                    }, contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Choose the part to keep", style = DashType.Caption)
            RangeSlider(
                value = range,
                onValueChange = { r ->
                    val startMoved = r.start != range.start
                    range = r
                    video?.seekTo((if (startMoved) r.start else r.endInclusive).toInt())
                    positionMs = if (startMoved) r.start else r.endInclusive
                },
                valueRange = 0f..durationMs.toFloat(),
                colors = SliderDefaults.colors(activeTrackColor = SetupBlue, thumbColor = Color.White, inactiveTrackColor = DashColors.Grey3F)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TimeLabel("Start", clockAt(started, range.start))
                TimeLabel("Length", hms(range.endInclusive - range.start))
                TimeLabel("End", clockAt(started, range.endInclusive))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ActionIcon(Icons.Outlined.Download, "Download") { keepOnly = false; askDownload = true }
                ActionIcon(Icons.Outlined.Download, "Keep only") { keepOnly = true; askDownload = true }
                ActionIcon(Icons.Outlined.Delete, "Delete") { askDelete = true }
            }
        }
        Text("“Download” saves the chosen part as a new clip in Recordings. “Keep only” also deletes the rest of this recording.",
            style = DashType.Caption.copy(fontSize = 11.sp), modifier = Modifier.padding(16.dp))
    }

    val sizeMb = file.length() / 1e6 * ((range.endInclusive - range.start) / durationMs)
    if (askDownload) {
        DashPopup(
            title = "Download video clip", tone = PopupTone.SUCCESS,
            message = file.parentFile?.name ?: file.name,
            extra = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow("Start Time", clockAt(started, range.start))
                    InfoRow("End Time", clockAt(started, range.endInclusive))
                    InfoRow("Video Duration", hms(range.endInclusive - range.start))
                    InfoRow("Video Size", "%.1f MB".format(sizeMb))
                    InfoRow("Video Quality", "$quality (original)")
                    if (keepOnly) Text("The rest of the recording will be deleted.", style = DashType.Caption.copy(color = PopupTone.ERROR.color))
                }
            },
            primary = "Download", secondary = "Cancel",
            onPrimary = {
                askDownload = false
                progress = 0
                scope.launch {
                    val outDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES), "clips").apply { mkdirs() }
                    val out = File(outDir, "clip_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(started.time + range.start.toLong())) + ".mp4")
                    val ok = withContext(Dispatchers.IO) {
                        ClipCutter.cut(file, out, range.start.toLong(), range.endInclusive.toLong()) { f -> progress = (f * 100).toInt() }
                    }
                    // the clip also goes to the phone's storage, so it's in Gallery / Files
                    if (ok) withContext(Dispatchers.IO) { com.boat.dashcamcompanion.record.PhoneStorage.copy(context, out) }
                    if (ok && keepOnly) file.parentFile?.let { dir -> File(dir, "video.mp4").delete(); File(dir, "video.h264").delete() }
                    progress = null
                    result = ok
                }
            },
            onDismiss = { askDownload = false }
        )
    }
    progress?.let { p ->
        DashProgressPopup(p, "Saving clip to your phone", "Cutting ${hms(range.endInclusive - range.start)} of video…", onCancel = {})
    }
    result?.let { ok ->
        DashPopup(
            title = if (ok) "Download Successful" else "Download Failed",
            tone = if (ok) PopupTone.SUCCESS else PopupTone.ERROR,
            message = if (ok) "Your clip has been saved to your phone storage (Movies → boAt Dashcam) and in Recordings." else "We couldn't save the clip. Please try again.",
            primary = "Okay",
            onPrimary = { result = null; if (ok && keepOnly) onBack() },
            onDismiss = { result = null }
        )
    }
    if (askDelete) {
        DashPopup(
            title = "Deleting File?", tone = PopupTone.ERROR,
            message = "Are you sure you want to delete this recording? This action cannot be undone.",
            primary = "Delete", secondary = "Cancel",
            onPrimary = { file.delete(); file.parentFile?.let { File(it, "video.h264").delete() }; askDelete = false; onBack() },
            onDismiss = { askDelete = false }
        )
    }
}

@Composable
private fun TimeLabel(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = DashType.Caption.copy(fontSize = 10.sp))
        Text(value, style = DashType.Body.copy(color = DashColors.Text, fontSize = 13.sp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = DashType.Caption, modifier = Modifier.weight(1f))
        Text(value, style = DashType.Body.copy(color = DashColors.Text, fontSize = 13.sp))
    }
}

@Composable
private fun ActionIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(8.dp)) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp))
        Text(label, style = DashType.Caption.copy(fontSize = 11.sp, color = DashColors.Text), modifier = Modifier.padding(top = 4.dp))
    }
}

private fun hms(ms: Float): String {
    val s = (ms / 1000).toInt()
    return "%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

private fun clockAt(start: Date, offsetMs: Float) =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(start.time + offsetMs.toLong()))
