package com.boat.dashcamcompanion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashType

/** The four main tabs of the Figma design. */
enum class DashTab(val label: String, val route: String, val icon: ImageVector) {
    HOME("HOME", "tab_home", Icons.Outlined.Home),
    DOWNLOADS("DOWNLOADS", "downloads", Icons.Outlined.PhotoLibrary),
    DEVICES("DEVICES", "home", Icons.Outlined.Videocam),      // "home" = the Devices screen (start screen)
    PROFILE("PROFILE", "profile", Icons.Outlined.AccountCircle)
}

/** Floating tab bar from the design: 72 dp pill, radius 45, icon + 10 sp label, selected tab green. */
@Composable
fun DashTabBar(selected: DashTab, onSelect: (DashTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(45.dp))
            .background(Color(0xE6242424))
            .border(BorderStroke(0.5.dp, Color(0x33FFFFFF)), RoundedCornerShape(45.dp)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DashTab.values().forEach { tab ->
            val isSel = tab == selected
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { if (!isSel) onSelect(tab) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(tab.icon, contentDescription = tab.label,
                    tint = if (isSel) DashColors.Accent else DashColors.TextMuted, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(6.dp))
                Text(tab.label, style = DashType.Caption.copy(fontSize = 10.sp,
                    color = if (isSel) DashColors.Accent else DashColors.TextSecondary,
                    fontWeight = if (isSel) FontWeight.Normal else FontWeight.Light))
            }
        }
    }
}
