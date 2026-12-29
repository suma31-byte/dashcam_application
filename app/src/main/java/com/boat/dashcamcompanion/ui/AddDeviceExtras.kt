/*
 * More screens from the Figma "Add Device" section (read from the design export):
 * permissions, Troubleshooting Guide, Couldn't Connect / No Device Found, Dashcam Disconnected,
 * Customise (camera name, Wi-Fi details) and Installation Guide.
 */
package com.boat.dashcamcompanion.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType

private val Red = Color(0xFFE5484D)

// ============================================================================ Permissions

/** Runtime permissions the dashcam setup really needs on this phone's Android version. */
fun setupPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)   // dashcams with Bluetooth
    if (Build.VERSION.SDK_INT >= 33) {
        add(Manifest.permission.NEARBY_WIFI_DEVICES)
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

fun hasSetupPermissions(c: Context) = setupPermissions().all {
    ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED
}

/** "Provide access for the best experience" (shown only if something is missing). */
@Composable
fun PermissionsScreen(onDone: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    val items = listOf(
        Triple(Icons.Outlined.LocationOn, "Location Permission", "Allow location access to detect nearby Bluetooth and Wi-Fi signals and connect to your device's Wi-Fi network during setup and pairing process."),
        Triple(Icons.Outlined.Bluetooth, "Bluetooth Permission", "Allow Bluetooth access to connect and communicate with your device."),
        Triple(Icons.Outlined.Wifi, "Nearby device", "Allow access to detect and connect to nearby devices."),
        Triple(Icons.Outlined.Save, "Storage", "Allow storage access to save and manage photos, recordings captured by your device."),
        Triple(Icons.Outlined.NotificationsNone, "Enable Notifications", "Get notifications to stay informed on important updates, device connectivity and more. You can change this anytime in settings.")
    )
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Provide access for the best\nexperience", style = DashType.ScreenTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
                modifier = Modifier.padding(top = 32.dp, bottom = 20.dp))
            items.forEachIndexed { i, (icon, title, body) ->
                Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(DashColors.Card), contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = DashColors.Accent, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(title, style = DashType.RowTitle.copy(fontWeight = FontWeight.Normal))
                        Spacer(Modifier.height(4.dp))
                        Text(body, style = DashType.Body.copy(fontSize = 13.sp))
                    }
                }
                if (i < items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(DashColors.Divider))
            }
        }
        SetupButton("Grant Permission", modifier = Modifier.padding(16.dp)) { launcher.launch(setupPermissions()) }
    }
}

// ============================================================================ Troubleshooting Guide

@Composable
fun TroubleshootingScreen(onBack: () -> Unit, onSupport: () -> Unit, onInstallGuide: () -> Unit) {
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Troubleshooting Guide", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            GuideBlock("Using a Wi-Fi Dash Cam?", listOf(
                "Make sure the camera's Wi-Fi is turned on and the dashcam screen shows its Wi-Fi name.",
                "Stay within 3 feet of the camera; its hotspot range is short.",
                "Only one phone can pair at a time — disconnect any other device first.",
                "Turn off mobile data or VPN if the phone keeps leaving the dashcam Wi-Fi.",
                "Restart the camera, then restart the app, and scan again."))
            GuideBlock("Using a Cloud Dash Cam?", listOf(
                "Confirm the camera has an active SIM with signal.",
                "Check the cloud status LED is solid green (online).",
                "Make sure it's registered under Settings → Linked Devices."))
            Text("Watch the installation guide", style = DashType.Body.copy(color = DashColors.Accent),
                modifier = Modifier.padding(top = 8.dp).clickable(onClick = onInstallGuide))
            Text("Still stuck? Contact Support", style = DashType.Body.copy(color = DashColors.Accent, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 24.dp).clickable(onClick = onSupport))
        }
    }
}

@Composable
private fun GuideBlock(title: String, tips: List<String>) {
    Text(title, style = DashType.RowTitle.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 16.dp, bottom = 12.dp))
    Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.Center) { DashcamPicture(Modifier.width(150.dp).height(110.dp)) }
    tips.forEach { Text("•  $it", style = DashType.Body.copy(fontSize = 13.sp), modifier = Modifier.padding(vertical = 4.dp)) }
}

// ============================================================================ Couldn't Connect / No Device Found / Disconnected

/** [kind] = "failed" (Couldn't Connect) or "notfound" (No Device Found). */
@Composable
fun ConnectionProblemScreen(kind: String, onBack: () -> Unit, onRetry: () -> Unit) {
    val failed = kind == "failed"
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar(if (failed) "Connection Failed" else "Searching", onBack)
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            ProblemIcon()
            Spacer(Modifier.height(28.dp))
            Text(if (failed) "Couldn't Connect" else "No Device Found", style = DashType.ScreenTitle.copy(color = Red, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(14.dp))
            Text(if (failed) "We found your device, but couldn't connect to it.\nPlease try again."
                 else "We are unable to find your device.\nPlease search again.\n\nMake sure your phone is close to the dashcam and its Wi-Fi is on.",
                style = DashType.Body.copy(fontSize = 14.sp), textAlign = TextAlign.Center)
        }
        SetupButton(if (failed) "Try Again" else "Search Again", modifier = Modifier.padding(16.dp), onClick = onRetry)
    }
}

@Composable
fun DashcamDisconnectedScreen(onBack: () -> Unit, onReconnect: () -> Unit) {
    val steps = listOf("Keep your phone close to the dashcam.", "Make sure the camera's Wi-Fi is turned on.",
        "Make sure Location and Nearby Devices permissions are enabled. If any are off, enable them and follow the on-screen instructions to reconnect.",
        "Turn off wireless CarPlay or Android Auto in your car.", "Turn off cellular data on your phone.",
        "Turn off any mobile VPN.", "Turn Wi-Fi off, then back on.")
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Dashcam Disconnected", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { ProblemIcon() }
            Text("Your phone is not\nconnected to the\nDashcam Wi-Fi", style = DashType.ScreenTitle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp))
            Text("Try the following steps:", style = DashType.Body, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
            steps.forEachIndexed { i, s ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text("${i + 1}", style = DashType.Caption.copy(color = DashColors.Accent), modifier = Modifier.width(20.dp))
                    Text(s, style = DashType.Body.copy(fontSize = 13.sp, color = DashColors.TextPrimary))
                }
            }
        }
        SetupButton("Reconnect", modifier = Modifier.padding(16.dp), onClick = onReconnect)
    }
}

@Composable
private fun ProblemIcon() {
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(200.dp)) {
            listOf(0.98f, 0.76f, 0.56f).forEach { f -> drawCircle(Red.copy(alpha = 0.35f), radius = size.minDimension / 2 * f, style = Stroke(width = 1.dp.toPx())) }
        }
        Box(Modifier.size(84.dp).clip(CircleShape).background(Red), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.VideocamOff, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
    }
}

// ============================================================================ Customise

/** "Customise": camera name (saved), Wi-Fi name/password (changing them needs dashcam support). */
@Composable
fun CustomiseScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val cam = remember { KnownCameras.load(context).firstOrNull() }
    var name by remember { mutableStateOf(cam?.name ?: SelectedCamera.model) }
    var ssid by remember { mutableStateOf(cam?.ssid ?: "") }
    var password by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Customise", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("This step is optional, you can always change these later.", style = DashType.Body.copy(fontSize = 13.sp))
            FieldLabel("Camera Name")
            InputBox(name, { if (it.length <= 20) name = it }, counter = "${name.length}/20")
            FieldLabel("Wi-Fi Name (SSID)")
            InputBox(ssid, { if (it.length <= 28) ssid = it.filter { ch -> ch.isLetterOrDigit() || ch == '-' || ch == '_' } }, counter = "${ssid.length}/28")
            Text("3–28 characters: letters, numbers, \"-\" and \"_\" only.", style = DashType.Caption.copy(fontSize = 10.sp))
            FieldLabel("Change Wi-Fi Password (leave empty to keep)")
            InputBox(password, { if (it.length <= 12) password = it }, counter = "${password.length}/12")
            Text("8–12 characters.", style = DashType.Caption.copy(fontSize = 10.sp))
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A2410)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFFE0B84B), modifier = Modifier.size(18.dp))
                Text("Changing Wi-Fi settings restarts your dashcam's Wi-Fi and you would have to pair again.",
                    style = DashType.Caption.copy(fontSize = 11.sp, color = Color(0xFFE0D2A0)), modifier = Modifier.padding(start = 10.dp))
            }
        }
        SetupButton("Save & Continue", modifier = Modifier.padding(horizontal = 16.dp)) {
            val newSsid = ssid.trim().takeIf { cam != null && it.length >= 3 && it != cam.ssid }
            val newPw = password.takeIf { it.isNotEmpty() }
            if (newPw != null && newPw.length < 8) { result = "The password must have 8–12 characters."; return@SetupButton }
            if (cam != null && name.isNotBlank()) {
                KnownCameras.remove(context, cam); KnownCameras.add(context, name.trim(), newSsid ?: cam.ssid)
            }
            if (newSsid == null && newPw == null) { onDone(); return@SetupButton }
            saving = true
            scope.launch {
                val err = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.boat.dashcamcompanion.dashcam.DashcamApi.setWifi(context, newSsid, newPw)
                }
                saving = false
                if (err == null) {
                    val finalSsid = newSsid ?: cam?.ssid.orEmpty()
                    if (finalSsid.isNotBlank()) WifiPasswords.set(context, finalSsid, newPw ?: WifiPasswords.get(context, cam?.ssid.orEmpty()))
                    result = "OK"
                } else {
                    // name change not applied on the camera: keep the old SSID in the app
                    if (cam != null) { KnownCameras.load(context).firstOrNull()?.let { KnownCameras.remove(context, it) }; KnownCameras.add(context, name.trim(), cam.ssid) }
                    result = err
                }
            }
        }
        Text("Skip", style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.TextPrimary),
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onDone).padding(18.dp))
    }
    if (saving) DashLoadingPopup("Applying settings…")
    result?.let { r ->
        if (r == "OK") DashPopup(title = "Settings applied successfully", tone = PopupTone.SUCCESS,
            message = "The dashcam restarts its Wi-Fi with the new details. Reconnect to it (Home → your camera) with the new name and password.",
            primary = "Okay", onPrimary = { result = null; onDone() }, onDismiss = { result = null; onDone() })
        else DashPopup(title = "Couldn't update device settings", tone = PopupTone.ERROR, message = r,
            primary = "Okay", onPrimary = { result = null }, onDismiss = { result = null })
    }
}

@Composable
private fun FieldLabel(text: String) = Text(text, style = DashType.Caption.copy(fontSize = 12.sp, color = DashColors.TextPrimary),
    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))

@Composable
private fun InputBox(value: String, onChange: (String) -> Unit, enabled: Boolean = true, counter: String? = null) {
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(DashColors.Card).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(value, onChange, enabled = enabled, singleLine = true, cursorBrush = SolidColor(DashColors.Accent),
            textStyle = DashType.Body.copy(fontSize = 14.sp, color = if (enabled) DashColors.Text else DashColors.TextSecondary),
            modifier = Modifier.weight(1f))
        if (counter != null) Text(counter, style = DashType.Caption.copy(fontSize = 10.sp))
    }
}

// ============================================================================ Installation Guide

@Composable
fun InstallationGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Installation Guide", onBack)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Please select your device below to watch a quick setup walkthrough.", style = DashType.Body.copy(fontSize = 13.sp))
            listOf("boAt Hive Dashcam M1", "boAt Hive Dashcam E1", "boAt Hive Dashcam F1").forEach { model ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DashColors.Card)
                    .clickable { Toast.makeText(context, "Setup video for $model: coming soon", Toast.LENGTH_SHORT).show() }
                    .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    DashcamPicture(Modifier.width(64.dp).height(44.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(model, style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal))
                        Text("Quick setup walkthrough", style = DashType.Caption.copy(fontSize = 11.sp))
                    }
                    Icon(Icons.Outlined.PlayCircleOutline, null, tint = DashColors.Accent, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

// ============================================================================ Search & connect (Wi-Fi)

/**
 * "Searching… → Camera Found → Connected": finds the dashcam's Wi-Fi hotspot and connects to it
 * from inside the app. (The design shows Bluetooth search; this dashcam pairs over Wi-Fi.)
 */
@Composable
fun SearchCameraScreen(onBack: () -> Unit, onConnected: (gateway: String) -> Unit, onManual: () -> Unit, onNotFound: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var found by remember { mutableStateOf<List<com.boat.dashcamcompanion.dashcam.DashcamWifiConnect.Found>>(emptyList()) }
    var searching by remember { mutableStateOf(true) }
    var connecting by remember { mutableStateOf<String?>(null) }
    var connected by remember { mutableStateOf<Pair<String, String>?>(null) }   // ssid to gateway
    var failed by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(round) {
        searching = true
        repeat(10) {                                   // ~20 s of scanning
            found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.boat.dashcamcompanion.dashcam.DashcamWifiConnect.scan(context)
            }
            if (found.isNotEmpty()) { searching = false; return@LaunchedEffect }
            kotlinx.coroutines.delay(2000)
        }
        searching = false
        if (found.isEmpty()) onNotFound()
    }

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("", onBack)
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(220.dp)) {
                    listOf(0.98f, 0.74f, 0.5f).forEach { f -> drawCircle(SetupBlue.copy(alpha = 0.35f), radius = size.minDimension / 2 * f,
                        style = Stroke(width = 1.dp.toPx())) }
                }
                Box(Modifier.size(84.dp).clip(CircleShape).background(SetupBlue), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Wifi, null, tint = Color.White, modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(if (searching) "Searching for your\ndashcam…" else "Camera Found",
                style = DashType.ScreenTitle.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text("Keep your phone close to the dashcam and make sure the dashcam's Wi-Fi is on.",
                style = DashType.Body.copy(fontSize = 14.sp), textAlign = TextAlign.Center)
        }
        Text("Can't find your camera? Connect manually", style = DashType.Body.copy(color = DashColors.Accent),
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onManual).padding(20.dp))
    }

    // "Camera Found: choose a device to be managed by boAt Hive"
    if (!searching && found.isNotEmpty() && connecting == null && connected == null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).padding(20.dp)) {
                Text("Choose a device to be managed by boAt Hive", style = DashType.RowTitle)
                Spacer(Modifier.height(12.dp))
                found.forEach { f ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        connecting = f.ssid
                        com.boat.dashcamcompanion.dashcam.DashcamWifiConnect.connect(context, f.ssid,
                            WifiPasswords.get(context, f.ssid)) { gw ->
                            connecting = null
                            if (gw != null) {
                                KnownCameras.add(context, SelectedCamera.model, f.ssid)
                                connected = f.ssid to gw
                            } else failed = true
                        }
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Wifi, null, tint = DashColors.Accent, modifier = Modifier.size(20.dp))
                        Text(f.ssid, style = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.weight(1f).padding(start = 10.dp))
                        Text("Connect", style = DashType.Button.copy(color = SetupBlue))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Search again", style = DashType.Caption.copy(color = DashColors.TextSecondary),
                    modifier = Modifier.clickable { found = emptyList(); round++ }.padding(vertical = 8.dp))
            }
        }
    }
    connecting?.let { DashLoadingPopup("Connecting to $it…") }
    connected?.let { (ssid, gw) ->
        DashPopup(title = "Dashcam Connected!", tone = PopupTone.SUCCESS,
            message = "Your dashcam ($ssid) is now connected and ready to use.\n\nYour phone is directly connected to the Dashcam Wi-Fi. Internet access may be unavailable while connected.",
            primary = "Okay", onPrimary = { connected = null; onConnected(gw) }, onDismiss = { connected = null; onConnected(gw) })
    }
    if (failed) DashPopup(title = "Couldn't Connect", tone = PopupTone.ERROR,
        message = "We found your device, but couldn't connect to it. If you changed the dashcam's Wi-Fi password, connect manually once with the new password.",
        primary = "Try Again", secondary = "Connect manually",
        onPrimary = { failed = false; found = emptyList(); round++ }, onSecondary = { failed = false; onManual() }, onDismiss = { failed = false })
}

/** Wi-Fi passwords per dashcam hotspot (default 12345678; updated when changed in Customise). */
object WifiPasswords {
    private const val PREFS = "dashcam_wifi_passwords"
    fun get(c: Context, ssid: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(ssid, com.boat.dashcamcompanion.dashcam.DashcamWifiConnect.DEFAULT_PASSWORD)!!
    fun set(c: Context, ssid: String, pw: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ssid, pw).apply()
}
