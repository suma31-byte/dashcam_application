/*
 * Home = the "Devices" screen of the Figma design (DashCam Final Designs, frame "Device",
 * node 3543:126351): "Devices" title with a round add button, "My Vehicle", the green
 * "Add Device" card and the floating bottom tab bar (HOME, DOWNLOADS, DEVICES, PROFILE).
 * Add Device starts the dashcam setup (unchanged); the pothole features live on the HOME tab.
 */
package com.boat.dashcamcompanion.ui

import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.ui.theme.DashArrow
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashType

@Composable
fun HomeScreen(
    onAddDashCam: () -> Unit,
    onTestVideo: (() -> Unit)? = null,
    onPotholes: (() -> Unit)? = null,
    onMap: (() -> Unit)? = null,
    onPotholeSafety: (() -> Unit)? = null,
    onOfflineMap: (() -> Unit)? = null,
    onTab: (DashTab) -> Unit = {},
    onConnectCamera: (String) -> Unit = { onAddDashCam() }
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var cameras by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(KnownCameras.load(context)) }
    Box(Modifier.fillMaxSize().background(DashColors.Background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp)   // room for the tab bar
        ) {
            // Title row: "Devices" (24 sp) + round grey add button (40 dp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Devices", style = DashType.ScreenTitle, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(DashColors.Grey3F).clickable(onClick = onAddDashCam),
                    contentAlignment = Alignment.Center
                ) { PlusIcon(Color.White, 22.dp) }
            }
            Spacer(Modifier.height(20.dp))
            Text("My Vehicle", style = DashType.RowTitle)
            Spacer(Modifier.height(16.dp))
            // saved dashcams, two per row (design: device cards above "Add Device")
            cameras.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { cam ->
                        DeviceCard(cam, Modifier.weight(1f), onConnect = { onConnectCamera(cam.name) },
                            onRemoved = { cameras = KnownCameras.load(context) })
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            // "Add Device" card: green-tinted, thin green border, white round + icon
            Column(
                Modifier.fillMaxWidth().height(155.dp).clip(RoundedCornerShape(16.dp))
                    .background(Color(0x2936EB87))
                    .border(BorderStroke(0.5.dp, Color(0x4036EB87)), RoundedCornerShape(16.dp))
                    .clickable(onClick = onAddDashCam),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(DashColors.TextPrimary), contentAlignment = Alignment.Center) {
                    PlusIcon(DashColors.Card, 18.dp)
                }
                Spacer(Modifier.height(8.dp))
                Text("Add Device", style = DashType.Button.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    color = DashColors.Accent))
            }

        }

        DashTabBar(DashTab.DEVICES, onTab, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** Card row: title, subtitle and a green round arrow (as the design's Profile rows). */
@Composable
internal fun FeatureRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card)
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = DashType.RowTitle)
            Text(subtitle, style = DashType.RowSubtitle)
        }
        Box(Modifier.size(28.dp).clip(CircleShape).background(DashColors.Accent), contentAlignment = Alignment.Center) {
            DashArrow(DashColors.Card, rotation = -45f, size = 16.dp)
        }
    }
}

/** The design's "+" (two crossing strokes). */
@Composable
internal fun PlusIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.08f
        drawLine(color, Offset(w / 2, w * 0.12f), Offset(w / 2, w * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.12f, w / 2), Offset(w * 0.88f, w / 2), strokeWidth = sw, cap = StrokeCap.Round)
    }
}
