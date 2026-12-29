package com.boat.dashcamcompanion.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.ui.theme.DashArrow
import com.boat.dashcamcompanion.ui.theme.DashChip
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashPrimaryButton
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType

// ============================================================================ HOME tab

/**
 * HOME tab (Figma "Dashboard – No Camera"): greeting with the user's name, round add button,
 * "No camera added yet" card (or the saved dashcams), "Explore" cards, then the road-safety
 * (pothole) features.
 */
@Composable
fun RoadSafetyHomeScreen(
    onTab: (DashTab) -> Unit,
    onPotholes: () -> Unit,
    onMap: () -> Unit,
    onSafety: () -> Unit,
    onOfflineMap: () -> Unit,
    onTestVideo: () -> Unit,
    onAddDevice: () -> Unit = {},
    onOpenCamera: (name: String, connected: Boolean) -> Unit = { _, _ -> },
    onEvents: () -> Unit = {},
    onCameraSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val name = remember { LocalProfile.name(context).ifBlank { "there" } }
    val cameras = remember { KnownCameras.load(context) }
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) { in 5..11 -> "Good morning!"; in 12..16 -> "Good afternoon!"; else -> "Good evening!" }
    Box(Modifier.fillMaxSize().background(DashColors.Background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(greeting, style = DashType.RowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal))
                    Text(name, style = DashType.Caption)
                }
                if (cameras.isEmpty()) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.Grey3F).clickable(onClick = onAddDevice),
                        contentAlignment = Alignment.Center) { PlusIcon(DashColors.Accent, 20.dp) }
                } else {
                    // design: device grid with the number of dashcams → Devices tab
                    Box(Modifier.size(44.dp)) {
                        Box(Modifier.size(40.dp).align(Alignment.BottomStart).clip(CircleShape).background(DashColors.Grey3F)
                            .clickable { onTab(DashTab.DEVICES) }, contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.GridView, "My dashcams",
                                tint = DashColors.Text, modifier = Modifier.size(20.dp))
                        }
                        Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(Color(0xFFCFCFE8)), contentAlignment = Alignment.Center) {
                            Text("${cameras.size}", style = DashType.Caption.copy(fontSize = 10.sp, color = SetupBlue, fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
            if (cameras.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF20203D))
                        .border(BorderStroke(0.5.dp, Color(0x334B48FF)), RoundedCornerShape(16.dp)).clickable(onClick = onAddDevice),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(DashColors.TextPrimary), contentAlignment = Alignment.Center) {
                        PlusIcon(SetupBlue, 22.dp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("No camera added yet", style = DashType.RowTitle.copy(fontWeight = FontWeight.SemiBold))
                    Spacer(Modifier.height(8.dp))
                    Text("Connect your boAt dashcam to view live\nfootage, events and trips.", style = DashType.Body.copy(fontSize = 13.sp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            } else {
                // dashboard card: connection + SD card status, tap to go live
                DashboardCameraCard(cameras.first(), onSettings = onCameraSettings) { connected -> onOpenCamera(cameras.first().name, connected) }
                cameras.drop(1).take(2).forEach { cam -> FeatureRow(cam.name, "Tap to connect · " + cam.ssid.ifBlank { "saved dashcam" }) { onOpenCamera(cam.name, false) } }
            }
            Text("Explore", style = DashType.RowTitle, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Explore (images from the design); links open boAt's website - set the final URLs in EXPLORE_*_URL
                ExploreImageCard(com.boat.dashcamcompanion.R.drawable.explore_hive, "boAt Hive Dashcam") { openUrl(context, EXPLORE_DASHCAM_URL) }
                ExploreImageCard(com.boat.dashcamcompanion.R.drawable.explore_offer, "20% off accessories") { openUrl(context, EXPLORE_OFFER_URL) }
                Box(Modifier.clickable { openUrl(context, EXPLORE_ADDON_URL) }) { ExploreCard("Add-on\ndashcam", "More views,\nmore protection", null) }
            }
            Text("Road Safety", style = DashType.RowTitle.copy(color = DashColors.Accent), modifier = Modifier.padding(top = 8.dp))
            FeatureRow("Event list", "Pothole events and the dashcam's emergency recordings", onEvents)
            FeatureRow("Potholes found", "Reports with photo, location and details", onPotholes)
            FeatureRow("Pothole map", "Your route and every saved pothole", onMap)
            FeatureRow("Safety", "Pothole alerts, ADAS alerts, voice control", onSafety)
            FeatureRow("Offline map", "Maps to use without internet", onOfflineMap)
            FeatureRow("Test with a video", "Detection on a recorded video", onTestVideo)
        }
        DashTabBar(DashTab.HOME, onTab, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** "Explore" card (marketing images pending - drawn background). */
@Composable
private fun ExploreCard(title: String, subtitle: String, badge: String?) {
    Box(Modifier.size(width = 132.dp, height = 136.dp).clip(RoundedCornerShape(14.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFF2E4A4A), Color(0xFF1A2626))))) {
        if (badge != null) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(8.dp))
            .background(if (badge == "NEW") DashColors.Accent else DashColors.TextPrimary).padding(horizontal = 6.dp, vertical = 2.dp)) {
            Text(badge, style = DashType.Caption.copy(fontSize = 9.sp, color = DashColors.Card, fontWeight = FontWeight.SemiBold))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(title, style = DashType.RowTitle.copy(fontSize = 13.sp, lineHeight = 16.sp))
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = DashType.Caption.copy(fontSize = 10.sp, color = DashColors.TextPrimary))
        }
    }
}

// ============================================================================ PROFILE tab

internal object LocalProfile {
    private const val PREFS = "profile"
    fun name(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("name", "")!!
    fun phone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("phone", "")!!
    fun save(c: Context, name: String, phone: String) =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("name", name.trim()).putString("phone", phone.trim()).apply()
    fun clear(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
}

/** PROFILE tab, from the Figma frame "Me(Profile)". */
@Composable
fun ProfileScreen(onTab: (DashTab) -> Unit, onDownloads: () -> Unit, onOfflineMap: () -> Unit, onHelp: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(LocalProfile.name(context)) }
    var phone by remember { mutableStateOf(LocalProfile.phone(context)) }
    var editing by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val version = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
    }

    Box(Modifier.fillMaxSize().background(DashColors.Background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 104.dp)
        ) {
            // Header: initials circle (72 dp), name, phone, edit button
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(72.dp).clip(CircleShape).background(Color(0xFF5F5F5F)), contentAlignment = Alignment.Center) {
                    Text(initials(name), style = DashType.ScreenTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
                }
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(name.ifBlank { "Your name" }, style = DashType.ScreenTitle)
                    Text(phone.ifBlank { "Add your phone number" }, style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.TextSecondary))
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.Grey3F).clickable { editing = true },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit", tint = DashColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
            SectionTitle("My Data")
            ProfileRow("Downloads", "View and manage your downloaded photos, videos, and others files.", onDownloads)
            ProfileRow("Offline Map", "Download and manage maps for offline use.", onOfflineMap)
            SectionTitle("Support")
            ProfileRow("Help & Support", "Get help with the App, your device or any issues you're facing.", onHelp)
            SectionTitle("More")
            ProfileRow("About", "View App information, terms and privacy policy.") { dialog = "about" }
            ProfileRow("Share this app", "Like the App? Share it with your friends.", share = true) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Try the boAt Dashcam app: https://play.google.com/store/apps/details?id=${context.packageName}")
                context.startActivity(Intent.createChooser(send, "Share this app"))
            }
            Spacer(Modifier.height(32.dp))
            DashPrimaryButton("Logout", onClick = { dialog = "logout" })
            Spacer(Modifier.height(20.dp))
            Text("Delete Account", style = DashType.Body.copy(color = DashColors.Accent, textDecoration = TextDecoration.Underline),
                modifier = Modifier.align(Alignment.CenterHorizontally).clickable { dialog = "delete" })
            Spacer(Modifier.height(8.dp))
            Text("App version $version", style = DashType.Body, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        DashTabBar(DashTab.PROFILE, onTab, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    if (editing) {
        var n by remember { mutableStateOf(name) }
        var p by remember { mutableStateOf(phone) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Edit profile") },
            text = {
                Column {
                    OutlinedTextField(n, { n = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(p, { p = it }, label = { Text("Phone") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { LocalProfile.save(context, n, p); name = n; phone = p; editing = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
    when (dialog) {
        "about" -> InfoDialog("About", "boAt Dashcam Companion · version $version\n\nPothole detection runs on the phone. " +
            "Map data © OpenStreetMap contributors. See the licence notices in the app for third-party components.") { dialog = null }
        "logout" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Logout") },
            text = { Text("Log out of your boAt account on this phone? Your saved potholes and settings stay on the phone.") },
            confirmButton = { TextButton(onClick = {
                com.boat.dashcamcompanion.account.BoatAuth.logout(context); LocalProfile.clear(context); name = ""; phone = ""; dialog = null
            }) { Text("Logout") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        "delete" -> if (!com.boat.dashcamcompanion.account.BoatAuth.isLoggedIn(context)) {
            InfoDialog("Delete Account", "You're not logged in to a boAt account on this phone.") { dialog = null }
        } else {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Delete Account") },
                text = { Text("This permanently deletes your boAt account. This can't be undone.") },
                confirmButton = { TextButton(onClick = {
                    scope.launch {
                        val err = com.boat.dashcamcompanion.account.BoatAuth.deleteAccount(context)
                        android.widget.Toast.makeText(context, err ?: "Account deleted", android.widget.Toast.LENGTH_LONG).show()
                        if (err == null) { LocalProfile.clear(context); name = ""; phone = "" }
                        dialog = null
                    }
                }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
            )
        }
    }
}

private fun initials(name: String) =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = DashType.RowTitle.copy(fontSize = 18.sp, color = DashColors.Accent),
        modifier = Modifier.padding(top = 24.dp, bottom = 12.dp))
}

/** Profile row from the design: card, 18 sp title, 11 sp description, green round arrow (or share). */
@Composable
private fun ProfileRow(title: String, subtitle: String, onClick: () -> Unit) = ProfileRow(title, subtitle, false, onClick)

@Composable
private fun ProfileRow(title: String, subtitle: String, share: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(DashColors.Card).clickable(onClick = onClick)
                .padding(start = 16.dp, end = 56.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = DashType.RowTitle.copy(fontSize = 18.sp, fontWeight = FontWeight.Normal))
            Text(subtitle, style = DashType.RowSubtitle)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).size(40.dp).clip(CircleShape)
            .background(DashColors.Accent).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            if (share) Icon(Icons.Outlined.Share, contentDescription = null, tint = DashColors.Card, modifier = Modifier.size(20.dp))
            else DashArrow(DashColors.Card, rotation = -45f)
        }
    }
}

@Composable
private fun InfoDialog(title: String, text: String, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onClose) { Text("OK") } })
}

// ============================================================================ Feedback

/** "Feedback" screen from the design: issue type chips, email, message, attachments, Submit. */
@Composable
fun FeedbackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val types = listOf("Device Issue", "App Issue", "Account")
    var issueType by remember { mutableStateOf(types[0]) }
    var email by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val attachments = remember { mutableStateListOf<Uri>() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val images = (attachments + uris).filter { context.contentResolver.getType(it)?.startsWith("image") == true }.take(2)
        val video = (attachments + uris).firstOrNull { context.contentResolver.getType(it)?.startsWith("video") == true }
        attachments.clear(); attachments.addAll(images + listOfNotNull(video))
    }

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Feedback", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Please select a feedback type to help us review and resolve the issue.", style = DashType.Body)
            Text("Choose your Issue", style = DashType.Body.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                types.forEach { t -> DashChip(t, t == issueType, onClick = { issueType = t }) }
            }
            Text("Email", style = DashType.Body.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            DashField(email, { email = it }, "your@email.com", singleLine = true)
            Text("Message", style = DashType.Body.copy(fontSize = 15.sp), modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            DashField(message, { if (it.length <= 500) message = it }, "Write a message here", singleLine = false, height = 112)
            Text("${message.length}/500", style = DashType.Caption, modifier = Modifier.align(Alignment.End).padding(top = 6.dp))
            // attachment box
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp).height(120.dp).clip(RoundedCornerShape(16.dp))
                    .background(Color(0x2936EB87)).border(BorderStroke(0.5.dp, Color(0x4036EB87)), RoundedCornerShape(16.dp))
                    .clickable { pick.launch("*/*") },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(DashColors.TextPrimary), contentAlignment = Alignment.Center) {
                    PlusIcon(DashColors.Card, 20.dp)
                }
                Spacer(Modifier.height(10.dp))
                Text(if (attachments.isEmpty()) "Please add an image/video (Optional)" else "${attachments.size} file(s) attached",
                    style = DashType.Body.copy(fontSize = 12.sp, color = DashColors.TextPrimary))
                Text("Max 2 images + 1 video", style = DashType.Caption.copy(fontSize = 10.sp))
            }
            Spacer(Modifier.height(16.dp))
        }
        DashPrimaryButton("Submit", enabled = message.isNotBlank(), modifier = Modifier.padding(16.dp), onClick = {
            // Opens the phone's email app with everything filled in (no feedback server in this version)
            val intent = Intent(if (attachments.isEmpty()) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                setType("message/rfc822")
                putExtra(Intent.EXTRA_SUBJECT, "Dashcam app feedback: $issueType")
                putExtra(Intent.EXTRA_TEXT, "$message\n\nReply to: $email")
                if (attachments.isNotEmpty()) {
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(attachments))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, "Send feedback"))
        })
    }
}

/** Grey input field from the design (radius 12, #3F3F3F). */
@Composable
private fun DashField(value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean, height: Int = 56) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(12.dp)).background(DashColors.Grey3F)
        .padding(horizontal = 16.dp, vertical = 16.dp)) {
        if (value.isEmpty()) Text(hint, style = DashType.Body.copy(fontSize = 16.sp, color = Color(0xFF7A7A7A)))
        BasicTextField(value, onChange, singleLine = singleLine, cursorBrush = SolidColor(DashColors.Accent),
            textStyle = DashType.Body.copy(fontSize = 16.sp, color = DashColors.Text), modifier = Modifier.fillMaxSize())
    }
}


/** Explore links (replace with the final product / offer pages). */
const val EXPLORE_DASHCAM_URL = "https://www.boat-lifestyle.com/search?q=dashcam"
const val EXPLORE_OFFER_URL = "https://www.boat-lifestyle.com/search?q=dashcam%20accessories"
const val EXPLORE_ADDON_URL = "https://www.boat-lifestyle.com/search?q=dashcam"

internal fun openUrl(c: android.content.Context, url: String) {
    try { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    catch (_: Exception) { android.widget.Toast.makeText(c, "No browser found", android.widget.Toast.LENGTH_SHORT).show() }
}

/** Explore card that is a finished design image (text included). */
@Composable
private fun ExploreImageCard(res: Int, label: String, onClick: () -> Unit) {
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), label,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.size(width = 150.dp, height = 155.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick))
}
