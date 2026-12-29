/*
 * Device-related parts of the Figma "New theme" screens:
 *  - saved dashcams (shown as cards on Devices, chosen in "Choose Cameras")
 *  - "Choose Cameras" bottom sheet (frame "Camera switch")
 *  - "New Firmware Available" popup (frame "Firmware Update-02") - design only until the
 *    dashcam vendor's update API is available.
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.ui.theme.DashCheckbox
import com.boat.dashcamcompanion.ui.theme.DashChip
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashPrimaryButton
import com.boat.dashcamcompanion.ui.theme.DashType
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class KnownCamera(val name: String, val ssid: String, val lastConnectedMs: Long)

/** Dashcams this phone has connected to (saved when the Add Device flow succeeds). */
object KnownCameras {
    private const val PREFS = "known_cameras"
    fun load(c: Context): List<KnownCamera> {
        val arr = try { JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).map { i -> arr.getJSONObject(i).let { KnownCamera(it.getString("name"), it.optString("ssid"), it.optLong("last")) } }
    }
    private fun save(c: Context, list: List<KnownCamera>) {
        val arr = JSONArray().apply { list.forEach { put(JSONObject().put("name", it.name).put("ssid", it.ssid).put("last", it.lastConnectedMs)) } }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
    }
    fun add(c: Context, name: String, ssid: String?) {
        val key = ssid?.takeIf { it.isNotBlank() } ?: name
        val rest = load(c).filter { (it.ssid.ifBlank { it.name }) != key }
        save(c, listOf(KnownCamera(name, ssid ?: "", System.currentTimeMillis())) + rest)
    }
    fun remove(c: Context, cam: KnownCamera) = save(c, load(c).filter { it != cam })
}

/** Device card for the Devices screen: camera icon, name, last connection, menu. */
@Composable
fun DeviceCard(cam: KnownCamera, modifier: Modifier, onConnect: () -> Unit, onRemoved: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var firmware by remember { mutableStateOf(false) }
    Column(
        modifier.height(155.dp).clip(RoundedCornerShape(16.dp)).background(DashColors.Card).clickable(onClick = onConnect).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF244A34)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Videocam, null, tint = DashColors.Text, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.weight(1f))
            Box {
                Text("⋮", style = DashType.RowTitle, modifier = Modifier.clickable { menu = true }.padding(horizontal = 6.dp))
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Connect") }, onClick = { menu = false; onConnect() })
                    DropdownMenuItem(text = { Text("Firmware update") }, onClick = { menu = false; firmware = true })
                    DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; KnownCameras.remove(context, cam); onRemoved() })
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(cam.name, style = DashType.RowTitle.copy(fontSize = 15.sp))
        Spacer(Modifier.height(4.dp))
        Text("Last connected " + SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(cam.lastConnectedMs)),
            style = DashType.Caption.copy(fontSize = 10.sp))
        if (cam.ssid.isNotBlank()) Text(cam.ssid, style = DashType.Caption.copy(fontSize = 10.sp, color = DashColors.TextSecondary))
    }
    if (firmware) FirmwareDialog(cam.name) { firmware = false }
}

/** "Choose Cameras" bottom sheet (Figma frame "Camera switch"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseCamerasSheet(selected: Set<String>, onDismiss: () -> Unit, onSelect: (Set<String>) -> Unit) {
    val context = LocalContext.current
    val cams = remember { KnownCameras.load(context) }
    var chosen by remember { mutableStateOf(selected) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Choose Cameras", style = DashType.RowTitle.copy(fontSize = 18.sp, color = DashColors.Accent))
            Text("Select the cameras you want to view", style = DashType.Caption)
            Spacer(Modifier.height(16.dp))
            Text("Available Cameras (${cams.size})", style = DashType.Body.copy(color = DashColors.Accent, fontSize = 13.sp))
            Spacer(Modifier.height(8.dp))
            if (cams.isEmpty()) Text("No dashcams added yet. Use Add Device on the Devices tab.", style = DashType.Caption)
            cams.forEach { cam ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).clickable {
                    chosen = if (cam.name in chosen) chosen - cam.name else chosen + cam.name
                }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Videocam, null, tint = DashColors.TextSecondary, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(cam.name, style = DashType.RowTitle.copy(fontSize = 15.sp))
                        Text(if (cam.ssid.isNotBlank()) cam.ssid else "Saved", style = DashType.Caption.copy(fontSize = 10.sp, color = DashColors.Accent))
                    }
                    DashCheckbox(cam.name in chosen, { chosen = if (it) chosen + cam.name else chosen - cam.name })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${chosen.size} Selected", style = DashType.Caption, modifier = Modifier.weight(1f))
                DashChip("Clear", false, onClick = { chosen = emptySet() })
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(DashColors.Grey3F).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center) { Text("Cancel", style = DashType.Button) }
                DashPrimaryButton("Select", onClick = { onSelect(chosen); onDismiss() }, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** "New Firmware Available" popup - design only until the vendor's update API exists. */
@Composable
fun FirmwareDialog(cameraName: String, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = DashColors.Card,
        icon = {
            Box(Modifier.size(56.dp).clip(CircleShape).background(DashColors.Accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = DashColors.Card, modifier = Modifier.size(30.dp))
            }
        },
        title = { Text("New Firmware Available", color = DashColors.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("A firmware update for $cameraName is recommended for your dashcam.", color = DashColors.TextPrimary)
                FirmwareTip(Icons.Outlined.Wifi, "Make sure the device is within range of the phone and connected to its Wi-Fi.")
                FirmwareTip(Icons.Outlined.BatteryChargingFull, "Ensure the battery level of both the device and your phone is at least 30%.")
                FirmwareTip(Icons.Outlined.PhonelinkLock, "Do not close the app or turn off the device until the update is complete.")
            }
        },
        confirmButton = {
            DashPrimaryButton("Update Now", onClick = {
                Toast.makeText(context, "Firmware updates will be available once the dashcam supports them in the app", Toast.LENGTH_LONG).show()
                onClose()
            })
        },
        dismissButton = {
            Icon(Icons.Outlined.Close, "Close", tint = DashColors.TextSecondary, modifier = Modifier.clickable(onClick = onClose))
        }
    )
}

@Composable
private fun FirmwareTip(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = DashColors.TextSecondary, modifier = Modifier.size(18.dp))
        Text(text, style = DashType.Caption.copy(fontSize = 12.sp), modifier = Modifier.padding(start = 10.dp))
    }
}
