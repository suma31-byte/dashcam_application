/*
 * Onboarding flow from the Figma design (section "Onboarding", exported frames):
 *   Splash (boAt) → Welcome "A smarter way to stay connected." [Sign In]
 *   → "What's your phone number?" (IN +91, Change Location, T&C) → OTP Verification
 *     (4 boxes, "Resend OTP in 00:50", wrong-OTP red boxes, retry-limit banner)
 *   → "Verification Successful" [Continue to Pairing] / Skip → Home
 *   Outside India: Choose Country → "What's your email ID?" (Google / Apple) → OTP via email.
 * Uses the boAt login API (BoatAuth) when configured in local.properties; otherwise design-only.
 */
package com.boat.dashcamcompanion.ui

import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boat.dashcamcompanion.account.BoatAuth
import com.boat.dashcamcompanion.ui.theme.DashCheckbox
import com.boat.dashcamcompanion.ui.theme.DashColors
import com.boat.dashcamcompanion.ui.theme.DashTopBar
import com.boat.dashcamcompanion.ui.theme.DashType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Onboarding {
    private const val PREFS = "onboarding"
    fun done(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
    fun setDone(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply()
}

private val ErrorRed = Color(0xFFE5484D)
private val BoxGrey = Color(0xFF242424)
private val LinkBlue = SetupBlue

// ============================================================================ Splash + Welcome

@Composable
fun SplashScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) { delay(1200); onDone() }
    Box(Modifier.fillMaxSize().background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
        Text(buildAnnotatedString {
            append("bo"); withStyle(SpanStyle(color = Color(0xFFE5232B))) { append("A") }; append("t")
        }, style = DashType.ScreenTitle.copy(fontSize = 44.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
fun WelcomeScreen(onSignIn: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF0E0E0E))) {
        // product picture area (final product image pending from marketing, as noted in Figma)
        Box(Modifier.fillMaxWidth().weight(1f).background(
            Brush.verticalGradient(listOf(Color(0xFF203C45), Color(0xFF1A2B30), Color(0xFF0E0E0E)))),
            contentAlignment = Alignment.Center) {
            DashcamPicture(Modifier.fillMaxWidth(0.9f).height(300.dp), screen = true)
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
            Text("A smarter way to stay\nconnected.", style = DashType.ScreenTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp))
            Spacer(Modifier.height(12.dp))
            Text("View live footage, stay on top of alerts and access your recordings anytime. Sign in or create an account to get started.",
                style = DashType.Body.copy(fontSize = 14.sp))
            Spacer(Modifier.height(32.dp))
            SetupButton("Sign In", onClick = onSignIn)
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ============================================================================ Phone number

@Composable
fun PhoneNumberScreen(onContinue: (String) -> Unit, onChangeLocation: () -> Unit, onSkip: () -> Unit, onEmail: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = phone.length == 10 && agreed && !busy
    Column(Modifier.fillMaxSize().background(DashColors.Background).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
            Text("Skip", style = DashType.Body.copy(color = DashColors.TextSecondary), modifier = Modifier.clickable(onClick = onSkip).padding(8.dp))
        }
        Text("What's your phone\nnumber?", style = DashType.ScreenTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
            modifier = Modifier.padding(top = 8.dp, bottom = 28.dp))
        Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(BoxGrey),
            verticalAlignment = Alignment.CenterVertically) {
            Text("🇮🇳  IN ⌄  +91", style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.Text), modifier = Modifier.padding(start = 14.dp))
            Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(24.dp).background(DashColors.Grey3F))
            Box(Modifier.weight(1f)) {
                if (phone.isEmpty()) Text("Phone Number", style = DashType.Body.copy(fontSize = 15.sp, color = Color(0xFF6A6A6A)))
                BasicTextField(phone, { v -> phone = v.filter { it.isDigit() }.take(10) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), cursorBrush = SolidColor(DashColors.Accent),
                    textStyle = DashType.Body.copy(fontSize = 15.sp, color = DashColors.Text, letterSpacing = 1.sp), modifier = Modifier.fillMaxWidth())
            }
        }
        Text("A 4 digit OTP will be sent to verify your profile", style = DashType.Caption.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 16.dp))
        error?.takeUnless { isNetworkError(it) }?.let { Text(it, style = DashType.Caption.copy(color = ErrorRed), modifier = Modifier.padding(top = 8.dp)) }
        if (error?.let { isNetworkError(it) } == true) NetworkAlert { error = null }
        LocationRow("Not in India?", onChangeLocation, Modifier.padding(top = 24.dp))
        // login with email ID instead of the phone number (design "What's your email ID?")
        Row(Modifier.padding(top = 18.dp).clickable(onClick = onEmail), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(BoxGrey), contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Email, null, tint = DashColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            Text("  Prefer email? ", style = DashType.Caption.copy(fontSize = 12.sp))
            Text("Login with email ID  ›", style = DashType.Caption.copy(fontSize = 12.sp, color = DashColors.Accent, textDecoration = TextDecoration.Underline))
        }
        Spacer(Modifier.weight(1f))
        TermsRow(agreed) { agreed = it }
        SetupButton(if (busy) "Sending OTP…" else "Continue", enabled = valid, color = if (valid) SetupBlue else BoxGrey,
            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)) {
            if (!BoatAuth.configured) { onContinue(phone); return@SetupButton }
            busy = true; error = null
            scope.launch {
                val err = BoatAuth.sendOtp(context, phone)
                busy = false
                if (err == null) onContinue(phone) else error = err
            }
        }
    }
}

// ============================================================================ Choose Country + Email

private val countries = listOf("🇮🇳" to ("India" to "+91"), "🇧🇩" to ("Bangladesh" to "+880"), "🇳🇵" to ("Nepal" to "+977"),
    "🇲🇾" to ("Malaysia" to "+60"), "🇦🇪" to ("UAE" to "+971"))

@Composable
fun ChooseCountryScreen(onBack: () -> Unit, onIndia: () -> Unit, onOther: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Choose Country", onBack)
        Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Text("Choose your location", style = DashType.Body, modifier = Modifier.padding(bottom = 14.dp))
            Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(DashColors.Grey3F),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(4.dp).size(36.dp).clip(CircleShape).background(DashColors.Card), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Search, null, tint = DashColors.Text, modifier = Modifier.size(20.dp))
                }
                Box(Modifier.weight(1f).padding(start = 8.dp)) {
                    if (q.isEmpty()) Text("Search", style = DashType.Body)
                    BasicTextField(q, { q = it }, singleLine = true, cursorBrush = SolidColor(DashColors.Accent),
                        textStyle = DashType.Body.copy(color = DashColors.Text), modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.height(14.dp))
            countries.filter { it.second.first.contains(q, true) }.forEach { (flag, nc) ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(DashColors.Card)
                    .clickable { if (nc.first == "India") onIndia() else onOther(nc.first) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(flag, fontSize = 26.sp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(nc.first, style = DashType.RowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal))
                        Text(nc.second, style = DashType.Caption)
                    }
                }
            }
        }
    }
}

@Composable
fun EmailScreen(country: String, onBack: () -> Unit, onContinue: (String) -> Unit, onChangeLocation: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() && agreed && !busy
    Column(Modifier.fillMaxSize().background(DashColors.Background).padding(horizontal = 20.dp)) {
        Text("What's your\nemail ID?", style = DashType.ScreenTitle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
            modifier = Modifier.padding(top = 56.dp, bottom = 28.dp))
        Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(DashColors.Grey3F).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart) {
            if (email.isEmpty()) Text("Enter Email Id", style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.TextPrimary))
            BasicTextField(email, { email = it.trim() }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                cursorBrush = SolidColor(DashColors.Accent), textStyle = DashType.Body.copy(fontSize = 15.sp, color = DashColors.Text),
                modifier = Modifier.fillMaxWidth())
        }
        Text("A 4 digit OTP will be sent to verify your profile", style = DashType.Caption.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 12.dp))
        error?.takeUnless { isNetworkError(it) }?.let { Text(it, style = DashType.Caption.copy(color = ErrorRed), modifier = Modifier.padding(top = 8.dp)) }
        if (error?.let { isNetworkError(it) } == true) NetworkAlert { error = null }
        Spacer(Modifier.height(28.dp))
        listOf("Continue with Google", "Continue with Apple").forEach { label ->
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp).height(50.dp).clip(RoundedCornerShape(25.dp)).background(DashColors.Card)
                .border(BorderStroke(1.dp, DashColors.Grey3F), RoundedCornerShape(25.dp))
                .clickable { Toast.makeText(context, "$label: coming soon", Toast.LENGTH_SHORT).show() },
                contentAlignment = Alignment.Center) {
                Text(label, style = DashType.Button.copy(fontWeight = FontWeight.SemiBold))
            }
        }
        Spacer(Modifier.weight(1f))
        LocationRow("Country  $country\nNot here?", onChangeLocation, Modifier)
        Spacer(Modifier.height(16.dp))
        TermsRow(agreed) { agreed = it }
        SetupButton(if (busy) "Sending OTP…" else "Continue", enabled = valid, color = if (valid) SetupBlue else BoxGrey,
            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)) {
            if (!BoatAuth.configured) { onContinue(email); return@SetupButton }
            busy = true; error = null
            scope.launch {
                val err = BoatAuth.sendEmailOtp(context, email)
                busy = false
                if (err == null) onContinue(email) else error = err
            }
        }
    }
}

// ============================================================================ OTP Verification

/** [target] is the phone number (10 digits) or an email address. */
@Composable
fun OtpScreen(target: String, onBack: () -> Unit, onVerified: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEmail = target.contains("@")
    val live = BoatAuth.configured
    var otp by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var attempts by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var countdown by remember { mutableStateOf(50) }
    LaunchedEffect(countdown) { if (countdown > 0) { delay(1000); countdown-- } }
    val locked = attempts >= 3
    val canVerify = otp.length == 4 && !busy && !locked

    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("OTP Verification", onBack)
        Column(Modifier.padding(horizontal = 20.dp).weight(1f)) {
            Spacer(Modifier.height(40.dp))
            Box {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    repeat(4) { i ->
                        Box(Modifier.size(width = 44.dp, height = 52.dp).clip(RoundedCornerShape(10.dp)).background(BoxGrey)
                            .border(1.dp, if (wrong) ErrorRed else Color.Transparent, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center) {
                            Text(otp.getOrNull(i)?.toString() ?: "", style = DashType.RowTitle.copy(fontSize = 20.sp), textAlign = TextAlign.Center)
                        }
                    }
                }
                BasicTextField(otp, { v -> otp = v.filter { it.isDigit() }.take(4); wrong = false },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    textStyle = DashType.Body.copy(color = Color.Transparent), cursorBrush = SolidColor(Color.Transparent),
                    modifier = Modifier.fillMaxWidth().height(52.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(buildAnnotatedString {
                append("OTP sent to ")
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = DashColors.Text)) { append(if (isEmail) target else "(+91 ) $target") }
                append(" via ")
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = DashColors.Text)) { append(if (isEmail) "Email" else "SMS") }
            }, style = DashType.Body.copy(fontSize = 13.sp))
            Spacer(Modifier.height(12.dp))
            if (countdown > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Resend OTP in ", style = DashType.Caption.copy(fontSize = 11.sp))
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(DashColors.Grey3F).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("00:%02d".format(countdown), style = DashType.Caption.copy(fontSize = 11.sp, color = DashColors.Text))
                    }
                }
            } else {
                Row {
                    Text("Resend OTP", style = DashType.Caption.copy(fontSize = 11.sp, color = DashColors.Text, fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline), modifier = Modifier.clickable {
                        countdown = 50; otp = ""; wrong = false
                        if (live) scope.launch {
                            val err = if (isEmail) BoatAuth.sendEmailOtp(context, target) else BoatAuth.sendOtp(context, target)
                            Toast.makeText(context, err ?: "OTP sent again", Toast.LENGTH_SHORT).show()
                        }
                    })
                    Text(" via ${if (isEmail) "Email" else "SMS"}", style = DashType.Caption.copy(fontSize = 11.sp))
                }
            }
            if (!live) Text("Design-only build: the login server isn't configured, so any 4 digits continue.",
                style = DashType.Caption.copy(fontSize = 11.sp, color = Color(0xFF8A8A8A)), modifier = Modifier.padding(top = 24.dp))
        }
        val banner = when {
            locked -> "Retry limit exceeded. Please try again after some time."
            else -> message?.takeUnless { isNetworkError(it) }
        }
        if (message?.let { isNetworkError(it) } == true) NetworkAlert { message = null }
        banner?.let {
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DashColors.Card).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = DashColors.Text, modifier = Modifier.size(20.dp))
                Text(it, style = DashType.Body.copy(fontSize = 12.sp, color = DashColors.Text), modifier = Modifier.padding(start = 10.dp))
            }
        }
        SetupButton(if (busy) "Verifying…" else "Verify OTP", enabled = canVerify, color = if (canVerify) SetupBlue else BoxGrey,
            modifier = Modifier.padding(16.dp)) {
            if (!live) { onVerified(); return@SetupButton }
            busy = true; message = null
            scope.launch {
                val r = if (isEmail) BoatAuth.verifyEmailOtp(context, target, otp) else BoatAuth.verifyOtp(context, target, otp)
                busy = false
                when (r) {
                    is BoatAuth.Result.Ok -> {
                        // fill the local profile with the name stored in the boAt account (if any)
                        BoatAuth.profile(context)?.let { (name, _) ->
                            if (name.isNotBlank()) LocalProfile.save(context, name, LocalProfile.phone(context))
                        }
                        onVerified()
                    }
                    is BoatAuth.Result.Failed -> {
                        if (r.message.startsWith("Wrong OTP")) { wrong = true; attempts++ } else message = r.message
                    }
                }
            }
        }
    }
}

// ============================================================================ Verification Successful

@Composable
fun VerifiedScreen(onPair: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxSize().background(DashColors.Background)) {
        DashTopBar("Verification Successful", onBack = null)
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(96.dp)) {
                val w = size.width
                drawCircle(SetupBlue, radius = w / 2 - 3, style = Stroke(width = 3.dp.toPx()))
                drawCircle(Color(0xFFB9B6FF), radius = w * 0.14f, center = Offset(w / 2, w * 0.38f))
                drawArc(Color(0xFFB9B6FF), 180f, 180f, true, topLeft = Offset(w * 0.27f, w * 0.52f),
                    size = androidx.compose.ui.geometry.Size(w * 0.46f, w * 0.36f))
                drawCircle(SetupBlue, radius = w * 0.11f, center = Offset(w * 0.68f, w * 0.66f))
                drawLine(Color.White, Offset(w * 0.63f, w * 0.66f), Offset(w * 0.67f, w * 0.70f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.67f, w * 0.70f), Offset(w * 0.73f, w * 0.62f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            Spacer(Modifier.height(28.dp))
            Text("Your profile has been successfully\nverified.", style = DashType.Body.copy(fontSize = 14.sp, color = DashColors.TextPrimary),
                textAlign = TextAlign.Center)
        }
        SetupButton("Continue to Pairing", modifier = Modifier.padding(horizontal = 16.dp), onClick = onPair)
        Text("Skip", style = DashType.Body.copy(fontSize = 15.sp, color = DashColors.TextPrimary),
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onSkip).padding(20.dp))
    }
}

// ============================================================================ shared parts

@Composable
private fun LocationRow(label: String, onChange: () -> Unit, modifier: Modifier) {
    Row(modifier.clickable(onClick = onChange), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(BoxGrey), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.LocationOn, null, tint = DashColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
        Text("  $label ", style = DashType.Caption.copy(fontSize = 12.sp))
        Text("Change Location  ›", style = DashType.Caption.copy(fontSize = 12.sp, color = DashColors.Accent, textDecoration = TextDecoration.Underline))
    }
}

@Composable
private fun TermsRow(agreed: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        DashCheckbox(agreed, onChange)
        Text(buildAnnotatedString {
            append("By continuing, you agree to the ")
            withStyle(SpanStyle(color = LinkBlue)) { append("T&C") }
            append(" and ")
            withStyle(SpanStyle(color = LinkBlue)) { append("Privacy Policy") }
        }, style = DashType.Caption.copy(fontSize = 12.sp), modifier = Modifier.padding(start = 10.dp))
    }
}

/** Network failures are shown as the design's "Alert" popup instead of a line of red text. */
internal fun isNetworkError(msg: String) =
    msg.startsWith("No internet") || msg.startsWith("No connection") || msg.contains("not answering")

@Composable
internal fun NetworkAlert(onClose: () -> Unit) = DashPopup(
    title = "Alert", tone = PopupTone.ERROR,
    message = "Internet not accessible. Check your connection, switch to Wi-Fi or mobile network.",
    primary = "Okay", onPrimary = onClose, onDismiss = onClose
)
