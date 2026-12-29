package com.boat.dashcamcompanion.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Divider
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.foundation.layout.width
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import com.boat.dashcamcompanion.detect.DetectionStats
import com.boat.dashcamcompanion.detect.TflitePotholeDetector
import com.boat.dashcamcompanion.detect.FrameDetectionLoop
import com.boat.dashcamcompanion.detect.PotholeDetector
import com.boat.dashcamcompanion.detect.PotholeConfirmer
import com.boat.dashcamcompanion.detect.PotholeEventLog
import com.boat.dashcamcompanion.detect.RoadBand
import com.boat.dashcamcompanion.stream.AnalysisFrameDecoder
import com.boat.dashcamcompanion.stream.BackgroundSurfaceSink
import com.boat.dashcamcompanion.drive.DriveService
import com.boat.dashcamcompanion.drive.VoiceAlerts
import com.boat.dashcamcompanion.drive.LocationTracker
import com.boat.dashcamcompanion.drive.TripRecorder
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalView
import com.boat.dashcamcompanion.record.RecordFormat
import com.boat.dashcamcompanion.record.StreamRecorder
import com.boat.dashcamcompanion.stream.RtspH264Client
import com.boat.dashcamcompanion.stream.StreamCandidates
import com.boat.dashcamcompanion.stream.YiZhiHandshake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiveViewScreen(
    gatewayIp: String,
    onBack: () -> Unit,
    /**
     * false = bench test with an RTSP stream from a PC (no dashcam): skip the camera auto-detect
     * and open the manual-URL panel instead.
     */
    autoConnect: Boolean = true,
    /** Opens the "Dashcam Disconnected" help screen (design) when the stream fails. */
    onTroubleshoot: (() -> Unit)? = null,
    /** Opens Recordings (the app's saved videos, with clip download). */
    onRecordings: (() -> Unit)? = null,
    /** Opens the dashcam settings (Recording, Parking, General, …). */
    onDashcamSettings: (() -> Unit)? = null,
    /** Opens Recordings on the dashcam's SD card (download files to the phone). */
    onDownloads: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var manualUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Not connected") }
    var surface by remember { mutableStateOf<Surface?>(null) }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var autoDetectJob by remember { mutableStateOf<Job?>(null) }
    var log by remember { mutableStateOf(listOf<String>()) }
    var showAdvanced by remember { mutableStateOf(!autoConnect) }

    val recorder = remember { StreamRecorder(context.applicationContext) }
    // Second decoder that gives the detector the camera's own frames (does nothing while AI is off).
    // Takes the live video while the screen is off, so the stream keeps running in the background.
    val backgroundSink = remember { BackgroundSurfaceSink() }
    val analysisDecoder = remember { AnalysisFrameDecoder(RoadBand.TOP_FRACTION, context.applicationContext) }
    // Playable MP4 of the recording (video.mp4), used by Recordings for playback and clip download.
    val mp4Writer = remember { com.boat.dashcamcompanion.record.Mp4StreamWriter() }
    val writeExecutor = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    val client = remember {
        RtspH264Client { message -> status = message }.also { c ->
            c.accessUnitListener = { frame, rtpTimestamp ->
                // file writing runs on its own thread, so a slow phone storage can never hold up
                // reading the stream (that stalled the video while recording)
                if (!writeExecutor.isShutdown) writeExecutor.execute {   // both do nothing unless recording
                    recorder.writeAccessUnit(frame, rtpTimestamp)
                    mp4Writer.write(frame, rtpTimestamp)
                }
                analysisDecoder.feed(frame)                   // does nothing unless AI detection is on
            }
            c.codecConfigListener = { config -> analysisDecoder.setCodecConfig(config); mp4Writer.setCodecConfig(config) }
        }
    }
    val isStreaming = status.startsWith("Streaming")

    // Recording the live stream (video + GPS) to collect training data.
    var recording by remember { mutableStateOf(false) }
    var recordStats by remember { mutableStateOf(StreamRecorder.Stats()) }
    var lastSavedFolder by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(recording) {
        while (recording) {
            recordStats = recorder.stats()
            if (!recorder.isRecording) { // stopped by itself, e.g. the phone's storage is full
                recording = false
                lastSavedFolder = recorder.directory?.absolutePath
                val reason = recorder.error?.let { ": $it" } ?: ""
                Toast.makeText(context, "Recording stopped$reason", Toast.LENGTH_LONG).show()
            }
            delay(1000)
        }
    }

    // AI pothole detection with the fine-tuned YOLO11n model (assets/pothole_fp32.tflite):
    // background-decoded frames -> quality check -> model -> 2-of-3 frame confirmation -> GPS log.
    var aiEnabled by remember { mutableStateOf(false) }
    // Full-screen panel over the live view: "list", "map" or "report:<reportId>" (null = none).
    var panel by remember { mutableStateOf<String?>(null) }
    // Dashcam road band (a phone video in the video test may have changed it)
    remember { RoadBand.reset(); true }
    val potholeDetector: PotholeDetector = remember {
        TflitePotholeDetector(context.applicationContext, modelAsset = "pothole_int8.tflite")
    }
    DisposableEffect(potholeDetector) { onDispose { potholeDetector.close() } }
    val potholeLog = remember {
        PotholeEventLog(context.applicationContext).apply {
            captureSource = if (autoConnect) com.boat.dashcamcompanion.detect.CaptureSource.LIVE_DASHCAM
                else com.boat.dashcamcompanion.detect.CaptureSource.PC_STREAM
            modelName = "YOLO11n INT8 (pothole_int8.tflite)"
        }
    }
    val detectionLoop = remember(potholeDetector) {
        FrameDetectionLoop(
            detector = potholeDetector,
            confirmer = PotholeConfirmer(),   // 2-of-3 confirmation (relaxed at speed)
            eventLog = potholeLog
        )
    }
    val detections by detectionLoop.detections.collectAsState()
    val detectionStats by detectionLoop.stats.collectAsState()
    val detectionOk by detectionLoop.detectionOk.collectAsState()
    // Spoken once per failure (not on every recomposition while it stays down); clears itself so
    // a later failure is announced again.
    var detectionWarned by remember { mutableStateOf(false) }
    LaunchedEffect(detectionOk) {
        if (!detectionOk) {
            if (!detectionWarned) {
                detectionWarned = true
                if (VoiceAlerts.isEnabled(context)) VoiceAlerts.say(context, "Pothole detection not working")
            }
        } else {
            detectionWarned = false
        }
    }
    val activeSurfaceView = surfaceView
    // A "drive" runs while AI detection is on and the stream plays: trip log + GPS, and a
    // foreground service that keeps everything running with the screen off.
    val driveActive = aiEnabled && isStreaming
    DisposableEffect(driveActive) {
        if (driveActive) {
            TripRecorder.start(context.applicationContext)
            DriveService.start(context.applicationContext)
        }
        onDispose {
            if (driveActive) {
                TripRecorder.stop()
                DriveService.stop(context.applicationContext)
            }
        }
    }
    val gps by LocationTracker.state.collectAsState()
    val trip by TripRecorder.stats.collectAsState()

    LaunchedEffect(aiEnabled, isStreaming, activeSurfaceView) {
        if (aiEnabled && isStreaming && activeSurfaceView != null) {
            // Decoder frames, with automatic fallback to screen capture on phones whose
            // decoder can't deliver them - so detection works on every phone.
            if (USE_DECODER_FRAMES) detectionLoop.run(analysisDecoder, activeSurfaceView)
            else detectionLoop.run(activeSurfaceView)
        }
    }

    // Keep the screen on while the live view is open: a sleeping phone would drop the recording.
    val hostView = LocalView.current
    DisposableEffect(Unit) {
        hostView.keepScreenOn = true
        // Wi-Fi lock for the whole live view: without it the phone's Wi-Fi power saving and
        // background scans pause the stream for a moment now and then (visible breaks)
        val wm = context.applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as android.net.wifi.WifiManager
        @Suppress("DEPRECATION")
        val wifiLock = wm.createWifiLock(
            if (android.os.Build.VERSION.SDK_INT >= 29) android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            else android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "DashcamCompanion:liveview"
        ).apply { setReferenceCounted(false); try { acquire() } catch (_: Exception) {} }
        onDispose {
            try { if (wifiLock.isHeld) wifiLock.release() } catch (_: Exception) {}
            client.stop()
            writeExecutor.shutdown()
            recorder.stop()
            mp4Writer.stop()
            analysisDecoder.release()
            backgroundSink.release()
            hostView.keepScreenOn = false
        }
    }

    fun toggleRecording() {
        if (recording) {
            val folder = recorder.stop()
            mp4Writer.stop()
            recordStats = recorder.stats()
            recording = false
            lastSavedFolder = folder?.absolutePath
            Toast.makeText(context, "Recording saved", Toast.LENGTH_LONG).show()
        } else {
            val folder = recorder.start()
            if (folder == null) {
                Toast.makeText(context, "Couldn't create the recording folder", Toast.LENGTH_LONG).show()
            } else {
                mp4Writer.start(java.io.File(folder, "video.mp4"))
                recording = true
                lastSavedFolder = null
            }
        }
    }

    // keepAutoDetect: auto-detect calls this for every address it tries, so it must not cancel
    // itself (before this, it stopped after its first address).
    fun play(url: String, keepAutoDetect: Boolean = false) {
        val currentSurface = surface
        if (currentSurface == null) {
            status = "Surface not ready yet, try again"
            return
        }
        if (!keepAutoDetect) autoDetectJob?.cancel()
        // A typed-in address that isn't the dashcam is a test stream: its potholes are saved, but
        // never used for driving warnings.
        potholeLog.captureSource =
            if (keepAutoDetect) com.boat.dashcamcompanion.detect.CaptureSource.LIVE_DASHCAM
            else com.boat.dashcamcompanion.detect.CaptureSource.forManualUrl(
                url, listOfNotNull(gatewayIp, com.boat.dashcamcompanion.dashcam.DashcamApi.host(context), "192.168.1.254", "192.168.169.1"))
        status = "Connecting to $url…"
        client.start(url, currentSurface)
    }

    fun autoDetect() {
        autoDetectJob?.cancel()
        log = emptyList()
        autoDetectJob = scope.launch {
            // Some cameras (e.g. boAt Hive F1 Pro) keep RTSP closed until they are asked over HTTP
            // to enter recorder mode, so wake the camera first and try the address it reports.
            status = "Waking camera…"
            val handshake = withContext(Dispatchers.IO) { YiZhiHandshake.enter(gatewayIp) }
            if (handshake != null) {
                log = log + "Camera ${handshake.model ?: "?"} is awake — stream ${handshake.rtspUrl}"
                // remember the camera's address for the SD-card / settings API
                com.boat.dashcamcompanion.dashcam.DashcamApi.setHost(context, gatewayIp)
            }
            val candidates = (listOfNotNull(handshake?.rtspUrl) + StreamCandidates.rtspCandidates(gatewayIp)).distinct()
            for (candidate in candidates) {
                if (!isActive) return@launch
                play(candidate, keepAutoDetect = true)
                val streaming = withTimeoutOrNull(4000) {
                    while (!status.startsWith("Streaming")) delay(100)
                    true
                }
                if (streaming == true) {
                    log = log + "$candidate — OK"
                    return@launch
                } else {
                    log = log + "$candidate — $status"
                    client.stop()
                }
            }
            status = "No RTSP stream found automatically — try a manual URL below"
        }
    }

    fun takeSnapshot() {
        val view = surfaceView ?: run {
            Toast.makeText(context, "Nothing to capture yet", Toast.LENGTH_SHORT).show()
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(view, bitmap, { result ->
            if (result == PixelCopy.SUCCESS) {
                val saved = saveSnapshot(context, bitmap)
                val message = if (saved) "Snapshot saved" else "Couldn't save snapshot"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Couldn't capture frame", Toast.LENGTH_SHORT).show()
            }
        }, Handler(Looper.getMainLooper()))
    }

    fun comingSoon(feature: String) {
        Toast.makeText(context, "$feature coming soon", Toast.LENGTH_SHORT).show()
    }

    var hasAutoStarted by remember { mutableStateOf(false) }
    LaunchedEffect(surface) {
        if (surface != null && !hasAutoStarted && autoConnect) {
            hasAutoStarted = true
            autoDetect()
        }
    }

    // ---------------- Layout from the Figma live view: video card, speed panel, action grid ----------------
    val cameraName = remember { KnownCameras.load(context).firstOrNull()?.name ?: SelectedCamera.model }
    var showSettings by remember { mutableStateOf(false) }
    var switchSheet by remember { mutableStateOf(false) }
    // Dashcam itself (same commands as the boAt app): video mode + time sync on connect,
    // recording / mic state, rear camera, and the camera's GPS + collision messages (port 3333).
    val cam by com.boat.dashcamcompanion.dashcam.DashcamControl.state.collectAsState()
    val camGps by com.boat.dashcamcompanion.dashcam.DashcamControl.gps.collectAsState()
    val collisionAt by com.boat.dashcamcompanion.dashcam.DashcamControl.collision.collectAsState()
    var camBusy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamControl.onConnected(context) }
        com.boat.dashcamcompanion.dashcam.DashcamControl.startListening(context.applicationContext)
    }
    DisposableEffect(Unit) { onDispose { com.boat.dashcamcompanion.dashcam.DashcamControl.stopListening() } }
    fun camAction(label: String, block: () -> Boolean, okMsg: String, failMsg: String) {
        if (camBusy) return
        camBusy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { try { block() } catch (_: Exception) { false } }
            camBusy = false
            Toast.makeText(context, if (ok) okMsg else failMsg, Toast.LENGTH_SHORT).show()
        }
    }
    var fullscreenWish by remember { mutableStateOf(false) }
    // picture-in-picture: only the video is shown in the small window
    val pip = PipState.active.value
    val fullscreen = fullscreenWish || pip
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(com.boat.dashcamcompanion.ui.theme.DashColors.Background)
            .verticalScroll(rememberScrollState())
    ) {
        if (!fullscreen) LiveHeader(cameraName, isStreaming, status, onBack = onBack, onMenu = { showSettings = true })

        // video card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (fullscreen) 0.dp else 12.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(if (fullscreen) 0.dp else 18.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                // Screen back on: move the running stream back onto the view.
                                if (status.startsWith("Streaming")) client.setOutputSurface(holder.surface)
                                surface = holder.surface
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                // Screen off / app in background: keep the stream running off-screen.
                                if (status.startsWith("Streaming")) client.setOutputSurface(backgroundSink.surface)
                                surface = null
                            }
                        })
                        surfaceView = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (aiEnabled && isStreaming) {
                DetectionOverlay(detections, modifier = Modifier.fillMaxSize())
            }
            if (aiEnabled && isStreaming && !detectionOk) {
                Text(
                    "Pothole detection not working",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Color(0xFFB00020))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (isStreaming) {
                // "● Live", time | date, boAt mark, full-screen button
                Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE5484D)))
                    Text(if (recording) " Rec" else " Live", color = Color(0xFFE5484D), style = MaterialTheme.typography.labelMedium)
                }
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(0x99303030)).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(now)),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(14.dp).background(Color(0x88FFFFFF)))
                    Text(java.text.SimpleDateFormat("dd-MM-yyyy", java.util.Locale.getDefault()).format(java.util.Date(now)),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
                Text("boAt", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
            } else {
                BoatHiveLogoPlaceholder(status = status, modifier = Modifier.align(Alignment.Center))
            }
            if (!pip && android.os.Build.VERSION.SDK_INT >= 26) Icon(
                Icons.Filled.PictureInPictureAlt, "Picture in picture", tint = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).size(24.dp).clickable {
                    (context as? android.app.Activity)?.enterPictureInPictureMode(
                        android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build())
                }
            )
            if (!pip) Icon(
                if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Full screen", tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(26.dp).clickable { fullscreenWish = !fullscreenWish }
            )
        }

        if (!fullscreen) {
            if (status.startsWith("Error") || status.startsWith("No RTSP")) {
                Text(status, color = Color(0xFFE5484D), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                if (onTroubleshoot != null) {
                    TextButton(onClick = onTroubleshoot, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Not connected? Troubleshoot") }
                }
            }

            // speed panel: latitude · speed gauge · longitude
            Divider(Modifier.padding(top = 14.dp))
            val camFix = camGps?.takeIf { now - it.timeMs < 5000 }
            SpeedPanel(
                speedKmh = camFix?.speedKmh ?: gps.speedKmh,
                lat = camFix?.lat ?: gps.location?.latitude,
                lon = camFix?.lon ?: gps.location?.longitude,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
            )
            Divider()

            // pothole detection strip (our feature, in the same style)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(14.dp))
                    .background(com.boat.dashcamcompanion.ui.theme.DashColors.Card).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("AI pothole detection", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Text(
                        if (driveActive) "%d potholes · %.1f km".format(detectionStats.loggedPotholes, trip.distanceM / 1000)
                        else if (aiEnabled) "Waiting for the video" else "Off",
                        style = MaterialTheme.typography.bodySmall, color = com.boat.dashcamcompanion.ui.theme.DashColors.TextSecondary
                    )
                }
                Text("List", color = com.boat.dashcamcompanion.ui.theme.DashColors.Accent, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable { panel = "list" }.padding(horizontal = 10.dp, vertical = 6.dp))
                Switch(checked = aiEnabled, onCheckedChange = { aiEnabled = it })
            }

            // action grid (design: Stop · Snapshot · Mic · Switch Cam / Trips · Recordings · Downloads · Settings)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                LiveAction(if (cam.recording) "Stop" else "Record", null, recordDot = true, recordOn = cam.recording, enabled = cam.reachable && !camBusy) {
                    val on = !cam.recording
                    camAction("Record", { com.boat.dashcamcompanion.dashcam.DashcamControl.setRecording(context, on) },
                        if (on) "Dashcam recording started" else "Dashcam recording stopped", "The dashcam didn't respond")
                }
                LiveAction("Snapshot", Icons.Outlined.PhotoCamera, enabled = !camBusy) {
                    takeSnapshot()                                         // copy of the frame on the phone
                    if (cam.reachable) camAction("Snapshot", { com.boat.dashcamcompanion.dashcam.DashcamControl.takePhoto(context) != null },
                        "Photo taken by the dashcam (saved on its SD card)", "The dashcam couldn't take a photo")
                }
                LiveAction(if (cam.micOn) "Mic On" else "Mic Off", if (cam.micOn) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                    enabled = cam.reachable && !camBusy) {
                    val on = !cam.micOn
                    camAction("Mic", { com.boat.dashcamcompanion.dashcam.DashcamControl.setMic(context, on) },
                        if (on) "Audio recording on" else "Audio recording off", "The dashcam didn't change the microphone")
                }
                LiveAction("Switch Cam", Icons.Outlined.Cameraswitch) {
                    if (cam.reachable && !cam.hasRearCam) Toast.makeText(context, "No rear camera connected to this dashcam", Toast.LENGTH_SHORT).show()
                    else switchSheet = true
                }
            }
            Divider(Modifier.padding(horizontal = 16.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                LiveAction("Trips", Icons.Outlined.Map) { panel = "map" }
                LiveAction("Recordings", Icons.Outlined.VideoLibrary) { if (onRecordings != null) onRecordings() else panel = "list" }
                LiveAction("Downloads", Icons.Outlined.Download) { if (onDownloads != null) onDownloads() else comingSoon("Downloads from the dashcam") }
                // Settings = dashcam settings (design); the live view's own options stay in the header menu
                LiveAction("Settings", Icons.Outlined.Settings) { if (onDashcamSettings != null) onDashcamSettings() else showSettings = true }
            }
            if (isStreaming || recording || lastSavedFolder != null) {
                RecordControl(isStreaming = isStreaming, recording = recording, stats = recordStats,
                    savedFolder = lastSavedFolder, onToggle = { toggleRecording() })
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    // Camera switch (dual / triple channel dashcams): Front / Rear / Both / Cabin
    if (switchSheet) {
        CameraSwitchSheet(onDismiss = { switchSheet = false }) { which, label ->
            switchSheet = false
            scope.launch {
                val ok = withContext(Dispatchers.IO) { com.boat.dashcamcompanion.dashcam.DashcamControl.switchCamera(context, which) || com.boat.dashcamcompanion.dashcam.DashcamApi.switchCamera(context, which) }
                if (ok) {
                    android.widget.Toast.makeText(context, "Switched to $label", android.widget.Toast.LENGTH_SHORT).show()
                    client.stop(); autoDetect()               // reconnect: the camera changes the stream
                } else android.widget.Toast.makeText(context,
                    "This dashcam doesn't support switching cameras (front camera only, or not supported by its firmware)",
                    android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    // Collision / impact reported by the dashcam (G-sensor) - the camera saves an event video
    if (collisionAt != null) com.boat.dashcamcompanion.ui.DashPopup(
        title = "Collision detected", tone = com.boat.dashcamcompanion.ui.PopupTone.ERROR,
        message = "Your dashcam detected an impact at " + java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(collisionAt!!)) +
            ". The event video is saved on the dashcam's SD card (Recordings → Dashcam SD card).",
        primary = "Okay", onPrimary = { com.boat.dashcamcompanion.dashcam.DashcamControl.dismissCollision() }, onDismiss = { com.boat.dashcamcompanion.dashcam.DashcamControl.dismissCollision() },
        secondary = if (onDownloads != null) "View" else null, onSecondary = { com.boat.dashcamcompanion.dashcam.DashcamControl.dismissCollision(); onDownloads?.invoke() })

    // Settings sheet: the live view's options (pothole alerts, map, connection details)
    if (showSettings) {
        LiveSettingsSheet(
            onDismiss = { showSettings = false },
            aiEnabled = aiEnabled, onAi = { aiEnabled = it },
            onPotholes = { showSettings = false; panel = "list" },
            onMap = { showSettings = false; panel = "map" },
            status = "$gatewayIp · $status",
            manualUrl = manualUrl, onManualUrl = { manualUrl = it },
            onConnectManual = { if (manualUrl.isNotBlank()) play(manualUrl) },
            onReconnect = { if (isStreaming) { client.stop(); status = "Stopped" } else autoDetect() },
            isStreaming = isStreaming,
            log = log
        )
    }

    // Panels over the live view (Dialog keeps the live view - and the drive - running underneath).
    panel?.let { current ->
        Dialog(
            onDismissRequest = { panel = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                when {
                    current == "list" -> PotholeListScreen(
                        onBack = { panel = null },
                        onOpen = { id -> panel = "report:$id" }
                    )
                    current == "map" -> MapScreen(
                        onBack = { panel = null },
                        onOpenReport = { id -> panel = "report:$id" }
                    )
                    current.startsWith("report:") -> PotholeDetailScreen(
                        reportId = current.removePrefix("report:"),
                        onClose = { panel = "list" }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveViewTopBar(onBack: () -> Unit, onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary)
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Text(
            "Live Video Preview",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center
        )
        IconButton(onClick = onSettingsClick) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Color.White)
        }
    }
}

/**
 * true  = detector gets the camera's own frames from [AnalysisFrameDecoder] (works whatever is on screen).
 * false = detector reads the on-screen video with PixelCopy (the original method).
 */
private const val USE_DECODER_FRAMES = true

/** On/off switch for pothole detection, with a live read-out of how fast it is running. */
@Composable
private fun AiToggle(
    enabled: Boolean,
    isStreaming: Boolean,
    stats: DetectionStats,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val detail = when {
        !enabled -> "Off"
        !isStreaming -> "Waiting for video…"
        stats.framesPerSecond <= 0f -> "Starting…"
        else -> "%.1f checks/s · %d ms each · %d potholes logged".format(
            stats.framesPerSecond, stats.inferenceMs, stats.loggedPotholes
        )
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = enabled, onCheckedChange = onToggle)
        Column(modifier = Modifier.padding(start = 10.dp)) {
            Text("AI pothole detection", style = MaterialTheme.typography.labelLarge)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Starts and stops saving the live video and GPS on the phone, for building a training set. */
@Composable
private fun RecordControl(
    isStreaming: Boolean,
    recording: Boolean,
    stats: StreamRecorder.Stats,
    savedFolder: String?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val detail = when {
        recording -> "${RecordFormat.duration(stats.elapsedMs)} · ${RecordFormat.megabytes(stats.bytes)} · " +
            "GPS: ${stats.gpsStatus} (${stats.gpsFixes} fixes)"
        savedFolder != null -> "Saved: $savedFolder"
        !isStreaming -> "Open the live video first"
        else -> "Saves video and GPS on this phone"
    }
    Column(modifier = modifier) {
        Button(
            onClick = onToggle,
            enabled = isStreaming || recording,
            colors = ButtonDefaults.buttonColors(containerColor = if (recording) Color(0xFF424242) else Color(0xFFD32F2F)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(if (recording) "Stop recording" else "Record for training", color = Color.White)
        }
        Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun RecBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xCC1A1A1A))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            "REC",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

/** Idle placeholder shown in the video area before a stream is connected, echoing the
 *  boAt Hive Cam app's own branded loading screen. */
@Composable
private fun BoatHiveLogoPlaceholder(status: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HexagonMark(color = Color(0xFF2ECC71), size = 48.dp)
        Text(
            "boAt",
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            "HIVE",
            color = Color(0xFF2ECC71),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            status,
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
internal fun HexagonMark(color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val path = Path()
        for (i in 0 until 6) {
            val angle = Math.PI / 180.0 * (60 * i - 90)
            val point = Offset(
                x = center.x + (radius * cos(angle)).toFloat(),
                y = center.y + (radius * sin(angle)).toFloat()
            )
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        path.close()
        drawPath(path, color = color)
    }
}

@Composable
private fun FloatingCircleButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, Color.LightGray, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
            Icon(icon, contentDescription = contentDescription, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun BottomToolbar(
    isStreaming: Boolean,
    onPlaybackClick: () -> Unit,
    onRecordToggle: () -> Unit,
    onSnapshotClick: () -> Unit,
    onFoldClick: () -> Unit,
    onDownloadedFilesClick: () -> Unit,
    onAudioRecordingClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            FramedToolbarAction(icon = Icons.Filled.Image, label = "Playback", onClick = onPlaybackClick)
            ToolbarAction(
                icon = if (isStreaming) Icons.Filled.FiberManualRecord else Icons.Outlined.FiberManualRecord,
                label = if (isStreaming) "Stop" else "Play",
                tint = MaterialTheme.colorScheme.primary,
                onClick = onRecordToggle
            )
            FramedToolbarAction(icon = Icons.Filled.PhotoCamera, label = "Snapshot", onClick = onSnapshotClick)
            FramedToolbarAction(icon = Icons.Filled.ExpandMore, label = "Fold", onClick = onFoldClick)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            FramedToolbarAction(icon = Icons.Filled.FileDownload, label = "Downloaded Files", onClick = onDownloadedFilesClick)
            ToolbarAction(icon = Icons.Filled.Mic, label = "Audio Recording", onClick = onAudioRecordingClick)
            FramedToolbarAction(
                icon = Icons.Filled.Cameraswitch,
                label = "Switch Camera",
                enabled = false,
                onClick = {}
            )
        }
    }
}

@Composable
private fun ToolbarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, tint = tint)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun FramedToolbarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, tint.copy(alpha = if (enabled) 0.4f else 0.2f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            IconButton(onClick = onClick, enabled = enabled) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            textAlign = TextAlign.Center
        )
    }
}

private fun saveSnapshot(context: Context, bitmap: Bitmap): Boolean {
    return try {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return false
        val file = File(dir, "dashcam_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        true
    } catch (e: Exception) {
        false
    }
}


// ============================================================ live view parts (Figma design)

@Composable
private fun LiveHeader(name: String, streaming: Boolean, status: String, onBack: () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(com.boat.dashcamcompanion.ui.theme.DashColors.Grey3F).clickable(onClick = onBack),
            contentAlignment = Alignment.Center) { com.boat.dashcamcompanion.ui.theme.DashArrow(Color.White, rotation = 180f) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Wifi, null, tint = if (streaming) com.boat.dashcamcompanion.ui.theme.DashColors.Accent else Color.Gray,
                    modifier = Modifier.size(14.dp))
                Text(if (streaming) " Connected" else " " + status.take(28), style = MaterialTheme.typography.labelSmall,
                    color = if (streaming) com.boat.dashcamcompanion.ui.theme.DashColors.Accent else Color.Gray)
            }
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(com.boat.dashcamcompanion.ui.theme.DashColors.Grey3F).clickable(onClick = onMenu),
            contentAlignment = Alignment.Center) { Icon(Icons.Outlined.GridView, "Options", tint = Color.White, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
private fun SpeedPanel(speedKmh: Float?, lat: Double?, lon: Double?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(60.dp))
            .background(com.boat.dashcamcompanion.ui.theme.DashColors.Card), verticalAlignment = Alignment.CenterVertically) {
            Coordinate(Icons.Outlined.Navigation, lat?.let { "%.6f N".format(java.util.Locale.US, it) } ?: "--", Modifier.weight(1f))
            Spacer(Modifier.width(150.dp))
            Coordinate(Icons.Outlined.NearMe, lon?.let { "%.6f E".format(java.util.Locale.US, it) } ?: "--", Modifier.weight(1f))
        }
        Box(Modifier.size(150.dp).clip(CircleShape).background(Color(0xFF26264A)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(132.dp)) {
                val sw = 3.dp.toPx()
                drawArc(Color(0xFFDDDDDD), 135f, 270f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                val r = size.minDimension / 2
                for (i in 0..8) {
                    val a = Math.toRadians((135 + i * 270.0 / 8))
                    val c = center
                    drawLine(Color(0xFFDDDDDD),
                        androidx.compose.ui.geometry.Offset(c.x + (r - 14f) * Math.cos(a).toFloat(), c.y + (r - 14f) * Math.sin(a).toFloat()),
                        androidx.compose.ui.geometry.Offset(c.x + (r - 4f) * Math.cos(a).toFloat(), c.y + (r - 4f) * Math.sin(a).toFloat()),
                        strokeWidth = 2.dp.toPx())
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(speedKmh?.let { "%.0f".format(it) } ?: "--", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                Text("KM/H", color = Color(0xFF9A9AB0), style = MaterialTheme.typography.labelSmall)
                Text("Speed", color = Color(0xFFCCCCCC), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun Coordinate(icon: ImageVector, text: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(com.boat.dashcamcompanion.ui.theme.DashColors.SubCard), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun LiveAction(label: String, icon: ImageVector?, recordDot: Boolean = false, recordOn: Boolean = false,
                       enabled: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.width(84.dp).clickable(enabled = enabled, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(com.boat.dashcamcompanion.ui.theme.DashColors.Card), contentAlignment = Alignment.Center) {
            if (recordDot) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0x55E5484D)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (recordOn) 10.dp else 14.dp).clip(if (recordOn) RoundedCornerShape(2.dp) else CircleShape)
                        .background(Color(0xFFE5484D)))
                }
            } else if (icon != null) Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Text(label, color = if (enabled) Color.White else Color.Gray, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveSettingsSheet(
    onDismiss: () -> Unit, aiEnabled: Boolean, onAi: (Boolean) -> Unit, onPotholes: () -> Unit, onMap: () -> Unit,
    status: String, manualUrl: String, onManualUrl: (String) -> Unit, onConnectManual: () -> Unit,
    onReconnect: () -> Unit, isStreaming: Boolean, log: List<String>
) {
    val context = LocalContext.current
    var voiceOn by remember { mutableStateOf(VoiceAlerts.isEnabled(context)) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.boat.dashcamcompanion.ui.theme.DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text("Settings", style = MaterialTheme.typography.titleMedium, color = com.boat.dashcamcompanion.ui.theme.DashColors.Accent)
            SettingRow("AI pothole detection", aiEnabled, onAi)
            SettingRow("Voice alerts (\"Pothole ahead\")", voiceOn) { voiceOn = it; VoiceAlerts.setEnabled(context, it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onPotholes) { Text("Potholes") }
                OutlinedButton(onClick = onMap) { Text("Pothole map") }
                OutlinedButton(onClick = onReconnect) { Text(if (isStreaming) "Stop video" else "Reconnect") }
            }
            Text("Connection", style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(top = 16.dp))
            Text(status, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            OutlinedTextField(value = manualUrl, onValueChange = onManualUrl, label = { Text("Manual RTSP URL") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Button(onClick = onConnectManual, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Connect to manual URL") }
            if (log.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().heightIn(max = 140.dp).padding(top = 12.dp).verticalScroll(rememberScrollState())) {
                    log.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray) }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraSwitchSheet(onDismiss: () -> Unit, onPick: (Int, String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.boat.dashcamcompanion.ui.theme.DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Camera Switch", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text("Available on dashcams with a rear or cabin camera.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            listOf(0 to "Front Cam", 1 to "Rear Cam", 2 to "Front + Rear", 3 to "Cabin Cam").forEach { (i, label) ->
                Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White,
                    modifier = Modifier.fillMaxWidth().clickable { onPick(i, label) }.padding(vertical = 14.dp))
            }
        }
    }
}
