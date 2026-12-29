/*
 * "Offline Map lists" screen from the Figma design (DashCam Final Designs, node 3543:126445):
 * green "Download Offline Maps" banner, "Downloaded (N)" title in green, and one card per saved
 * map area (map thumbnail 86x63, name, size, three-dot menu).
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import org.json.JSONArray
import org.json.JSONObject

/** A saved offline map area (name, size on the phone). */
data class OfflineArea(val name: String, val sizeBytes: Long)

/** Saved offline map areas, stored on the phone. */
object OfflineAreas {
    private const val PREFS = "offline_map_areas"

    /**
     * Design preview: shows the three sample areas from the Figma frame when nothing is saved,
     * to compare the screen with the design. Keep false in real builds.
     */
    const val PREVIEW_SAMPLE = false
    private val sample = listOf(
        OfflineArea("Jayanagar", 7_900_000), OfflineArea("HSR Layout", 10_500_000), OfflineArea("Mysore", 11_200_000)
    )

    fun load(c: Context): List<OfflineArea> {
        val arr = try { JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("areas", "[]")) } catch (_: Exception) { JSONArray() }
        val list = (0 until arr.length()).map { i -> arr.getJSONObject(i).let { OfflineArea(it.getString("name"), it.optLong("size")) } }
        return if (list.isEmpty() && PREVIEW_SAMPLE) sample else list
    }

    fun remove(c: Context, name: String) {
        val kept = load(c).filter { it.name != name && !(PREVIEW_SAMPLE && it in sample) }
        val arr = JSONArray().apply { kept.forEach { put(JSONObject().put("name", it.name).put("size", it.sizeBytes)) } }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("areas", arr.toString()).apply()
    }
}

@Composable
fun OfflineMapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var areas by remember { mutableStateOf(OfflineAreas.load(context)) }
    var showDownloadInfo by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Offline Map", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DownloadBanner(onClick = { showDownloadInfo = true })
            Text("Downloaded (${areas.size})", style = DashType.RowTitle.copy(fontSize = 18.sp, color = DashColors.Accent),
                modifier = Modifier.padding(top = 4.dp))
            if (areas.isEmpty()) {
                Text("No offline maps yet. Downloaded areas will appear here.", style = DashType.Caption)
            }
            areas.forEach { area ->
                AreaCard(area, onDelete = { OfflineAreas.remove(context, area.name); areas = OfflineAreas.load(context) })
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDownloadInfo) {
        AlertDialog(
            onDismissRequest = { showDownloadInfo = false },
            title = { Text("Download offline maps") },
            text = {
                Text("Downloading map areas needs a map provider that allows offline use. " +
                    "The free OpenStreetMap server used for the map today does not allow bulk downloads, " +
                    "so this will be enabled once the map provider is decided.")
            },
            confirmButton = { TextButton(onClick = { showDownloadInfo = false }) { Text("OK") } }
        )
    }
}

/** Green gradient banner (343 x 70, radius 16) with download icon, title, subtitle and chevron. */
@Composable
private fun DownloadBanner(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(16.dp))
            .background(DashColors.Card)
            .background(Brush.horizontalGradient(
                0f to Color(0xFD36EB87), 0.5f to Color(0xFD36EB87), 1f to Color(0x808A8A8A)
            ))
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.Card), contentAlignment = Alignment.Center) {
                DownloadIcon(Color.White)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Download Offline Maps", style = DashType.RowTitle)
                Text("Save maps to navigate without internet later", style = DashType.RowSubtitle.copy(color = DashColors.TextSecondary),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ChevronRight(Color.White)
        }
    }
}

/** Card (343 x 87, radius 16): map thumbnail, area name, size, three-dot menu. */
@Composable
private fun AreaCard(area: OfflineArea, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(87.dp).clip(RoundedCornerShape(16.dp)).background(DashColors.Card).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MapThumbnail(Modifier.width(86.dp).height(63.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(area.name, style = DashType.RowTitle.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("%.1f MB".format(area.sizeBytes / 1_000_000.0), style = DashType.Caption.copy(fontSize = 10.sp,
                color = Color(0xFF5F5F5F), letterSpacing = 0.2.sp))
        }
        Box {
            Column(
                Modifier.clickable { menu = true }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.7.dp)
            ) { repeat(3) { Box(Modifier.size(4.dp).background(Color.White)) } }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

/** Dark map-style thumbnail (radius 12) - streets and a location pin. */
@Composable
private fun MapThumbnail(modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B2A3D))) {
        val road = Color(0xFF3A5272)
        for (i in 1..3) drawLine(road, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f - 6f), strokeWidth = 3f)
        for (i in 1..3) drawLine(road, Offset(size.width * i / 4f, 0f), Offset(size.width * i / 4f + 8f, size.height), strokeWidth = 3f)
        drawLine(Color(0xFF5B7DA6), Offset(0f, size.height * 0.62f), Offset(size.width, size.height * 0.38f), strokeWidth = 6f)
        val c = Offset(size.width * 0.62f, size.height * 0.42f)
        drawCircle(Color(0xFFEF8A5B), radius = 7f, center = c)
        drawCircle(Color.White, radius = 3f, center = c)
    }
}

@Composable
private fun DownloadIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val s = size.width / 20f
        val st = Stroke(width = 1.6f * s, cap = StrokeCap.Round)
        drawLine(color, Offset(10f * s, 3f * s), Offset(10f * s, 12.5f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Round)
        drawPath(Path().apply { moveTo(6.5f * s, 9.5f * s); lineTo(10f * s, 13f * s); lineTo(13.5f * s, 9.5f * s) }, color, style = st)
        drawPath(Path().apply {
            moveTo(3.5f * s, 12.5f * s); lineTo(3.5f * s, 16.5f * s); lineTo(16.5f * s, 16.5f * s); lineTo(16.5f * s, 12.5f * s)
        }, color, style = st)
    }
}

@Composable
private fun ChevronRight(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.width / 24f
        drawPath(Path().apply { moveTo(9f * s, 6f * s); lineTo(15f * s, 12f * s); lineTo(9f * s, 18f * s) }, color,
            style = Stroke(width = 2f * s, cap = StrokeCap.Round))
    }
}
