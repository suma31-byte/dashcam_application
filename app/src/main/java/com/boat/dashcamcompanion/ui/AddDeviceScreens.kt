/*
 * "Add Device" flow from the Figma design (DashCam Final Designs, section "Add Device"):
 *   Select Camera  →  setup steps (Install · Power on · Turn on Wi-Fi, "1/3")  →
 *   Connect To Your Dashcam WiFi (SSID / password card, Open WiFi Settings)  →
 *   searching  →  "Dashcam Connected!"  →  Live view.
 * Connecting uses the app's existing Wi-Fi logic (DashcamWifiManager), unchanged.
 * Product photos are drawn placeholders until the marketing images arrive (as noted in Figma).
 */
package com.boat.dashcamcompanion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.ui.theme.DashArrow
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import com.boat.dashcamcompanion.wifi.DashcamWifiManager

/** Blue CTA used by the Add Device screens in the design. */
internal val SetupBlue = Color(0xFF4B48FF)   // measured from the design export

/** Camera models offered on "Select Camera" (images: marketing assets pending). */
object SelectedCamera {
    val models = listOf("Hive Cam F1", "HiveCam F1 Pro", "HiveCam E1", "HiveCam S1")
    var model: String = models[0]
}

// ============================================================================ Select Camera

@Composable
fun SelectCameraScreen(onBack: () -> Unit, onContinue: () -> Unit) {
    var selected by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(DashColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            DashTopBar("Select Camera", onBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SelectedCamera.models.forEach { m ->
                    val isSel = m == selected
                    Row(
                        Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF262626), Color(0xFF1E1E1E))))
                            .border(BorderStroke(if (isSel) 1.5.dp else 0.dp, if (isSel) DashColors.Accent else Color.Transparent), RoundedCornerShape(16.dp))
                            .clickable { selected = m },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(m.replace("HiveCam ", "HiveCam\n").let { if (m.startsWith("Hive Cam")) m else it },
                            style = DashType.RowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal),
                            modifier = Modifier.weight(1f).padding(start = 20.dp))
                        DashcamPicture(Modifier.width(170.dp).fillMaxHeight().padding(vertical = 8.dp))
                    }
                }
            }
        }
        SetupButton("Continue", enabled = selected != null, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            color = if (selected != null) DashColors.Accent else DashColors.SubCard) {
            SelectedCamera.model = selected ?: return@SetupButton
            onContinue()
        }
    }
}

// ============================================================================ Setup steps (1/3 … 3/3)

private data class SetupStep(val title: String, val body: String)

private val steps = listOf(
    SetupStep("Install Your\nDashcam", "Mount your dashcam securely on the windshield and adjust the camera for a clear view of the road."),
    SetupStep("Power On Your\nDashcam", "Power on your dashcam and make sure WiFi is turned on. Then connect your phone to the dashcam WiFi."),
    SetupStep("Enable Your Phone\nWiFi", "Your dashcam connects over a Wi-Fi hotspot, so it needs to stay on during setup.")
)

@Composable
fun SetupStepsScreen(onBack: () -> Unit, onDone: () -> Unit, onTroubleshoot: (() -> Unit)? = null) {
    var index by remember { mutableStateOf(0) }
    var trouble by remember { mutableStateOf(false) }
    val step = steps[index]
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("", onBack = { if (index > 0) index-- else onBack() })
        // product pictures from the Figma page "UI/UX 25 Nov - with images"
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            when (index) {
                0 -> {
                    // full-width photo fading into the dark background, as in the design
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(com.boat.dashcamcompanion.R.drawable.setup_install), "Dashcam on the windshield",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.7f to Color.Transparent, 1f to DashColors.Background)))
                }
                1 -> androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.boat.dashcamcompanion.R.drawable.setup_power_on), "Dashcam power button",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.fillMaxWidth(0.6f).fillMaxHeight(0.9f))
                else -> DashcamPicture(Modifier.fillMaxWidth(0.8f).height(220.dp))   // phone Wi-Fi image: not exported yet
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(step.title, style = DashType.ScreenTitle.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp))
            Spacer(Modifier.height(12.dp))
            Text(step.body, style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.TextPrimary))
            Spacer(Modifier.height(28.dp))
            TroubleLink { if (onTroubleshoot != null) onTroubleshoot() else trouble = true }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}/${steps.size}", style = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.weight(1f))
                Box(Modifier.size(48.dp).clip(CircleShape).background(DashColors.Grey3F)
                    .clickable { if (index < steps.lastIndex) index++ else onDone() }, contentAlignment = Alignment.Center) {
                    DashArrow(DashColors.Accent, rotation = 0f)
                }
            }
        }
    }
    if (trouble) TroubleDialog { trouble = false }
}

// ============================================================================ Connect to the dashcam Wi-Fi

@Composable
fun ConnectWifiScreen(
    wifiManager: DashcamWifiManager,
    onBack: () -> Unit,
    onConnected: (gatewayIp: String) -> Unit,
    onFailed: (() -> Unit)? = null,
    onTroubleshoot: (() -> Unit)? = null
) {
    val link by wifiManager.linkInfo.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var trouble by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("waiting") }        // waiting → searching → connected / failed
    var gateway by remember { mutableStateOf("192.168.1.254") }
    var alreadyKnown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { wifiManager.pollCurrentWifi() }

    val linked = link.ssid != null || link.gatewayIp != null
    val looksLikeCamera = link.ssid?.lowercase()?.let { it.contains("dashcam") || it.contains("hive") || it.contains("boat") || it.contains("cam") }
        ?: (link.gatewayIp != null)

    // As soon as the phone is on the dashcam's Wi-Fi: search for the device (bind to the network)
    LaunchedEffect(linked && looksLikeCamera) {
        if (linked && looksLikeCamera && phase == "waiting") {
            phase = "searching"
            wifiManager.bindToCurrentWifi { ok ->
                gateway = wifiManager.linkInfo.value.gatewayIp ?: "192.168.1.254"
                if (ok) {
                    val ssid = wifiManager.linkInfo.value.ssid
                    // design "Already Connected": this dashcam was added before (setup flow only)
                    alreadyKnown = onFailed != null && ssid != null && KnownCameras.load(context).any { it.ssid == ssid }
                    KnownCameras.add(context, SelectedCamera.model, ssid)
                }
                phase = if (ok) "connected" else "failed"
            }
        }
    }

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            // camera card
            Row(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(16.dp)).background(DashColors.Card),
                verticalAlignment = Alignment.CenterVertically) {
                Text(SelectedCamera.model, style = DashType.RowTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f).padding(start = 16.dp))
                DashcamPicture(Modifier.width(130.dp).fillMaxHeight())
            }
            Text("Details are also shown on your dashcam screen.", style = DashType.Caption.copy(fontSize = 11.sp),
                modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).padding(16.dp)) {
                Text("Wi-Fi Name (SSID)", style = DashType.Caption)
                Text(link.ssid ?: "Shown on your dashcam screen", style = DashType.RowTitle.copy(fontSize = 14.sp))
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(DashColors.Divider))
                Text("Password", style = DashType.Caption)
                Text("12345678 (default)", style = DashType.RowTitle.copy(fontSize = 14.sp))
            }
            Text("Connect To Your\nDashcam WiFi", style = DashType.ScreenTitle.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp),
                modifier = Modifier.padding(top = 36.dp, bottom = 12.dp))
            Text("In your phone WiFi setting find and select the hotspot details as mentioned above.\n" +
                "Use the default password to connect to the WiFi. You can change the hotspot details post connecting.",
                style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.TextPrimary))
            Spacer(Modifier.height(24.dp))
            TroubleLink { if (onTroubleshoot != null) onTroubleshoot() else trouble = true }
            Spacer(Modifier.height(16.dp))
        }
        SetupButton("Open WiFi Settings", modifier = Modifier.padding(16.dp)) { wifiManager.openSystemWifiSettings() }
    }

    when (phase) {
        "searching" -> DashLoadingPopup("Searching for ${SelectedCamera.model}…")
        "connected" -> if (alreadyKnown) DashPopup(
            title = "Already Connected", tone = PopupTone.SUCCESS,
            message = "This dashcam is already connected to your account.",
            primary = "Okay", onPrimary = { onConnected(gateway) }, onDismiss = { onConnected(gateway) }
        ) else ConnectedDialog(onOk = { onConnected(gateway) })
        "failed" -> if (onFailed != null) { androidx.compose.runtime.LaunchedEffect(Unit) { phase = "waiting"; onFailed() } } else DashPopup(
            title = "Connection Failed", tone = PopupTone.ERROR,
            message = "Couldn't connect to your dashcam. Let's get you connected. Please check the following:",
            extra = {
                Column {
                    Text("1. Make sure your phone is connected to the dashcam's Wi-Fi.", style = DashType.Body.copy(fontSize = 13.sp, color = DashColors.TextPrimary))
                    Spacer(Modifier.height(6.dp))
                    Text("2. Turn off mobile data on your phone, as it may interfere with the connection to the dashcam.",
                        style = DashType.Body.copy(fontSize = 13.sp, color = DashColors.TextPrimary))
                }
            },
            primary = "Go to Settings", onPrimary = { phase = "waiting"; wifiManager.openSystemWifiSettings() },
            secondary = "Okay", onSecondary = { phase = "waiting" }, onDismiss = { phase = "waiting" }
        )
    }
    if (trouble) TroubleDialog { trouble = false }
}

/** "Dashcam Connected!" card from the design: green check, text, Okay button. */
@Composable
private fun ConnectedDialog(onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onOk,
        containerColor = DashColors.Card,
        icon = {
            Canvas(Modifier.size(56.dp)) {
                drawCircle(DashColors.Accent, style = Stroke(width = 3.dp.toPx()))
                val w = size.width
                drawLine(DashColors.Accent, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.68f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawLine(DashColors.Accent, Offset(w * 0.44f, w * 0.68f), Offset(w * 0.74f, w * 0.36f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            }
        },
        title = { Text("Dashcam Connected!", color = DashColors.Accent) },
        text = {
            Column {
                Text("Your dashcam is now connected and ready to use.", color = DashColors.TextPrimary)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.clip(RoundedCornerShape(12.dp)).background(DashColors.SubCard).padding(12.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Outlined.Wifi, null, tint = DashColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Text("Your phone is directly connected to the Dashcam Wi-Fi. Internet access may be unavailable while connected. " +
                        "This is expected and does not indicate a problem with your dashcam or phone.",
                        style = DashType.Caption.copy(fontSize = 11.sp), modifier = Modifier.padding(start = 10.dp))
                }
            }
        },
        confirmButton = { SetupButton("Okay", color = DashColors.Accent, onClick = onOk) }
    )
}

@Composable
private fun TroubleLink(onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onClick)) {
        Icon(Icons.Outlined.Build, null, tint = DashColors.Accent, modifier = Modifier.size(20.dp))
        Text("Having trouble pairing?", style = DashType.Body.copy(color = DashColors.Accent, fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline), modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun TroubleDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Troubleshoot") },
        text = {
            Text("• Make sure the dashcam is switched on and its WiFi is turned on.\n" +
                "• Keep the phone close to the dashcam.\n" +
                "• Use the WiFi name and password shown on the dashcam screen.\n" +
                "• Turn off mobile data if the phone keeps leaving the dashcam WiFi.\n" +
                "• Restart the dashcam and try again.")
        },
        confirmButton = { TextButton(onClick = onClose) { Text("OK") } }
    )
}

/** Pill CTA (48 dp, radius 24) with the dark arrow circle - blue in the Add Device screens. */
@Composable
internal fun SetupButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = SetupBlue, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(color)
            .clickable(enabled = enabled, onClick = onClick).padding(start = 24.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text, style = DashType.Button.copy(color = if (enabled) DashColors.Text else Color(0xFF6A6A6A)))
        Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.Card), contentAlignment = Alignment.Center) {
            DashArrow(DashColors.Accent, rotation = -45f)
        }
    }
}

/**
 * The boAt Hive dashcam product photo (res/drawable-nodpi/hive_cam.png, cut out of the Figma
 * "Select Camera" export). [screen] is kept for the callers; the same photo is used everywhere
 * until marketing provides per-screen images.
 */
@Composable
internal fun DashcamPicture(modifier: Modifier, screen: Boolean = false) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(com.boat.dashcamcompanion.R.drawable.hive_cam),
        contentDescription = "boAt Hive dashcam",
        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        modifier = modifier
    )
}
