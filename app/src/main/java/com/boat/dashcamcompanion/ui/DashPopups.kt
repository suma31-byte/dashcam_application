/*
 * Popups and toasts from the Figma section "Popups" (read from the design export):
 * confirm / alert / success / error cards with a grey "Cancel" and a blue arrow button,
 * "Loading…", download progress with "Cancel Download", the share sheet and a toast.
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.boat.dashcamcompanion.ui.theme.DashArrow
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashType
import kotlinx.coroutines.delay

enum class PopupTone(val color: Color) {
    NORMAL(DashColors.Text), SUCCESS(DashColors.Accent), ERROR(Color(0xFFE5484D))
}

/**
 * Card popup: coloured title, message, optional extra content, a grey secondary button
 * ("Cancel") and the blue primary button with the arrow ("Delete", "Okay", "Go to Settings").
 */
@Composable
fun DashPopup(
    title: String,
    message: String,
    primary: String,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit,
    tone: PopupTone = PopupTone.NORMAL,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).padding(20.dp)) {
            Text(title, style = DashType.RowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal, color = tone.color))
            Spacer(Modifier.height(10.dp))
            Text(message, style = DashType.Body.copy(fontSize = 13.sp, color = DashColors.TextPrimary))
            extra?.let { Spacer(Modifier.height(12.dp)); it() }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (secondary != null) {
                    Box(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(DashColors.Grey3F)
                        .clickable { (onSecondary ?: onDismiss)() }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text(secondary, style = DashType.Button)
                    }
                }
                SetupButton(primary, modifier = Modifier.weight(1f), onClick = onPrimary)
            }
        }
    }
}

/** "Loading…" card (design: boAt mark in a spinning ring). */
@Composable
fun DashLoadingPopup(text: String = "Loading...") {
    Dialog(onDismissRequest = {}) {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(DashColors.Card).padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(Modifier.size(44.dp), color = SetupBlue, strokeWidth = 3.dp)
            Spacer(Modifier.height(12.dp))
            Text(text, style = DashType.Body.copy(color = DashColors.Text), textAlign = TextAlign.Center)
        }
    }
}

/** "Downloading file to your phone" with % ring and "Cancel Download". */
@Composable
fun DashProgressPopup(percent: Int, title: String, subtitle: String, onCancel: () -> Unit) {
    Dialog(onDismissRequest = {}) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(52.dp)) {
                    drawCircle(DashColors.Grey3F, style = Stroke(width = 3.dp.toPx()))
                    drawArc(SetupBlue, -90f, 360f * percent / 100f, false, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                }
                Text("$percent%", style = DashType.Caption.copy(color = DashColors.Text, fontSize = 12.sp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = DashType.Body.copy(color = DashColors.Text, fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = DashType.Caption.copy(fontSize = 11.sp), modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(DashColors.Grey3F)
                .clickable(onClick = onCancel).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Cancel Download", style = DashType.Button, modifier = Modifier.weight(1f))
                Box(Modifier.size(36.dp).clip(CircleShape).background(DashColors.Card), contentAlignment = Alignment.Center) {
                    DashArrow(DashColors.Accent, rotation = -45f)
                }
            }
        }
    }
}

/** Dark toast at the bottom of a screen, e.g. "Snapshot is only supported during recording". */
@Composable
fun DashToast(text: String, modifier: Modifier = Modifier, onHide: () -> Unit) {
    LaunchedEffect(text) { delay(2500); onHide() }
    Box(modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xF0303030)).padding(14.dp)) {
        Text(text, style = DashType.Body.copy(fontSize = 13.sp, color = DashColors.Text))
    }
}

/** Share sheet from the design: file name, WhatsApp / Instagram / Mail / More. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashShareSheet(fileName: String, uris: List<Uri>, mime: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DashColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Description, null, tint = DashColors.Text, modifier = Modifier.size(18.dp))
                Text(fileName, style = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.weight(1f).padding(start = 10.dp))
                Icon(Icons.Outlined.Close, "Close", tint = DashColors.Text, modifier = Modifier.clickable(onClick = onDismiss))
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(1.dp).background(DashColors.Divider))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ShareTarget(Icons.Outlined.Sms, "Whatsapp") { share(context, uris, mime, "com.whatsapp"); onDismiss() }
                ShareTarget(Icons.Outlined.PhotoCamera, "Instagram") { share(context, uris, mime, "com.instagram.android"); onDismiss() }
                ShareTarget(Icons.Outlined.Email, "Mail") { share(context, uris, mime, "com.google.android.gm"); onDismiss() }
                ShareTarget(Icons.Outlined.MoreHoriz, "More") { share(context, uris, mime, null); onDismiss() }
            }
        }
    }
}

@Composable
private fun ShareTarget(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp).clickable(onClick = onClick)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(DashColors.Grey3F), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = DashColors.Text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = DashType.Caption.copy(fontSize = 11.sp))
    }
}

/** Opens the chosen app (or the Android chooser for "More" or when the app isn't installed). */
private fun share(c: Context, uris: List<Uri>, mime: String, pkg: String?) {
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                 else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    intent.type = mime
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        if (pkg != null) { c.startActivity(Intent(intent).setPackage(pkg)); return }
    } catch (_: Exception) { /* app not installed: fall back to the chooser */ }
    c.startActivity(Intent.createChooser(intent, "Share"))
}
