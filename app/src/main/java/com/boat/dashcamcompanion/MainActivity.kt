package com.boat.dashcamcompanion

import android.Manifest
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.boat.dashcamcompanion.drive.PotholeAlerts
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.boat.dashcamcompanion.ui.ConnectScreen
import com.boat.dashcamcompanion.ui.HomeScreen
import com.boat.dashcamcompanion.ui.InstallScreen
import com.boat.dashcamcompanion.ui.LiveViewScreen
import com.boat.dashcamcompanion.ui.MapScreen
import com.boat.dashcamcompanion.ui.PotholeDetailScreen
import com.boat.dashcamcompanion.ui.PotholeListScreen
import com.boat.dashcamcompanion.ui.VideoTestScreen
import com.boat.dashcamcompanion.ui.theme.DashcamCompanionTheme
import com.boat.dashcamcompanion.wifi.DashcamWifiManager

class MainActivity : ComponentActivity() {
    /** Picture-in-picture (live view): the live view shows only the video while in the small window. */
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.boat.dashcamcompanion.ui.PipState.active.value = isInPictureInPictureMode
    }

    /**
     * Back-stack root for the main screens: Home if it's in the stack (normal case), otherwise
     * the start of the graph. Keeps tabs and setup screens from piling up.
     */
    private fun androidx.navigation.NavOptionsBuilder.popToHome(nav: androidx.navigation.NavHostController) {
        val homeInStack = runCatching { nav.getBackStackEntry("tab_home") }.isSuccess
        if (homeInStack) popUpTo("tab_home") else popUpTo(nav.graph.findStartDestination().id)
    }

    /** Ends onboarding: marks it done and opens Home (or the next screen, e.g. pairing). */
    private fun finishOnboarding(nav: androidx.navigation.NavHostController, next: String?) {
        com.boat.dashcamcompanion.ui.Onboarding.setDone(this)
        nav.navigate("tab_home") { popUpTo(nav.graph.id) { inclusive = true } }
        if (next != null) nav.navigate(next)
    }

    /** Report to open when the app is started from a "Pothole detected" notification. */
    private var openReportId by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openReportId = intent.getStringExtra(PotholeAlerts.EXTRA_REPORT_ID)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openReportId = intent?.getStringExtra(PotholeAlerts.EXTRA_REPORT_ID)

        val wifiManager = DashcamWifiManager(this)

        setContent {
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { /* no-op: SSID/gateway reads just return null until granted */ }

            LaunchedEffect(Unit) {
                // Android hides the connected Wi-Fi name unless Location is granted, even on
                // Android 13+, so ask for it everywhere and add Nearby devices where it exists.
                val permissions = buildList {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.NEARBY_WIFI_DEVICES)
                        add(Manifest.permission.POST_NOTIFICATIONS) // drive-mode notification
                    }
                }
                permissionLauncher.launch(permissions.toTypedArray())
            }

            DashcamCompanionTheme {
                val nav = rememberNavController()
                // Switch between the four main tabs without stacking them up
                val goTab: (com.boat.dashcamcompanion.ui.DashTab) -> Unit = { tab ->
                    nav.navigate(tab.route) {
                        popToHome(nav)
                        launchSingleTop = true
                    }
                }
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    NavHost(
                        navController = nav,
                        startDestination = if (com.boat.dashcamcompanion.ui.Onboarding.done(this@MainActivity)) "tab_home" else "splash",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        // A live camera feed should snap in immediately, not crossfade —
                        // the default crossfade briefly blends both screens' content together.
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None }
                    ) {
                        composable("home") {
                            HomeScreen(
                                onAddDashCam = { nav.navigate("install") },
                                onTestVideo = { nav.navigate("videotest") },
                                onPotholes = { nav.navigate("potholes") },
                                onMap = { nav.navigate("map") },
                                onPotholeSafety = { nav.navigate("pothole_safety") },
                                onOfflineMap = { nav.navigate("offline_map") },
                                onTab = { goTab(it) },
                                onConnectCamera = { name ->
                                    com.boat.dashcamcompanion.ui.SelectedCamera.model = name
                                    nav.navigate("connect?next=live")
                                }
                            )
                        }
                        // ---- onboarding (Figma "Onboarding"), shown on first start
                        composable("splash") {
                            com.boat.dashcamcompanion.ui.SplashScreen(onDone = {
                                nav.navigate("welcome") { popUpTo("splash") { inclusive = true } }
                            })
                        }
                        composable("welcome") {
                            com.boat.dashcamcompanion.ui.WelcomeScreen(onSignIn = { nav.navigate("onboarding") })
                        }
                        composable("onboarding") {
                            com.boat.dashcamcompanion.ui.PhoneNumberScreen(
                                onContinue = { phone -> nav.navigate("otp/$phone") },
                                onChangeLocation = { nav.navigate("country") },
                                onSkip = { finishOnboarding(nav, null) },
                                onEmail = { nav.navigate("email/India") }
                            )
                        }
                        composable("country") {
                            com.boat.dashcamcompanion.ui.ChooseCountryScreen(
                                onBack = { nav.popBackStack() },
                                onIndia = { nav.popBackStack("onboarding", inclusive = false) },
                                onOther = { c -> nav.navigate("email/$c") }
                            )
                        }
                        composable("email/{country}") { entry ->
                            com.boat.dashcamcompanion.ui.EmailScreen(
                                country = entry.arguments?.getString("country") ?: "",
                                onBack = { nav.popBackStack() },
                                onContinue = { email -> nav.navigate("otp/" + android.net.Uri.encode(email)) },
                                onChangeLocation = { nav.navigate("country") }
                            )
                        }
                        composable("otp/{target}") { entry ->
                            val target = entry.arguments?.getString("target") ?: ""
                            com.boat.dashcamcompanion.ui.OtpScreen(target, onBack = { nav.popBackStack() }, onVerified = {
                                val p = com.boat.dashcamcompanion.ui.LocalProfile
                                p.save(this@MainActivity, p.name(this@MainActivity),
                                    if (target.contains("@")) target else "+91 $target")
                                nav.navigate("verified")
                            })
                        }
                        composable("verified") {
                            com.boat.dashcamcompanion.ui.VerifiedScreen(
                                onPair = { finishOnboarding(nav, "install") },
                                onSkip = { finishOnboarding(nav, null) }
                            )
                        }
                        // ---- tabs and screens from the Figma design
                        composable("tab_home") {
                            com.boat.dashcamcompanion.ui.RoadSafetyHomeScreen(
                                onTab = { goTab(it) },
                                onPotholes = { nav.navigate("potholes") },
                                onMap = { nav.navigate("map") },
                                onSafety = { nav.navigate("pothole_safety") },
                                onOfflineMap = { nav.navigate("offline_map") },
                                onTestVideo = { nav.navigate("videotest") },
                                onAddDevice = { nav.navigate("install") },
                                onOpenCamera = { name, connected ->
                                    com.boat.dashcamcompanion.ui.SelectedCamera.model = name
                                    // already connected → straight to the live stream; otherwise connect first
                                    if (connected) nav.navigate("live/" + (com.boat.dashcamcompanion.dashcam.DashcamApi.host(this@MainActivity) ?: "192.168.1.254"))
                                    else nav.navigate("connect?next=live")
                                },
                                onEvents = { nav.navigate("events") },
                                onCameraSettings = { nav.navigate("dashcam_settings") }
                            )
                        }
                        composable("downloads") {
                            com.boat.dashcamcompanion.ui.RecordingsScreen(onTab = { goTab(it) }, onBack = { goTab(com.boat.dashcamcompanion.ui.DashTab.DEVICES) },
                                onOpenVideo = { f -> nav.navigate("clip/" + android.net.Uri.encode(f.absolutePath)) })
                        }
                        composable("profile") {
                            com.boat.dashcamcompanion.ui.ProfileScreen(
                                onTab = { goTab(it) },
                                onDownloads = { goTab(com.boat.dashcamcompanion.ui.DashTab.DOWNLOADS) },
                                onOfflineMap = { nav.navigate("offline_map") },
                                onHelp = { nav.navigate("feedback") }
                            )
                        }
                        composable("clip/{path}") { entry ->
                            com.boat.dashcamcompanion.ui.ClipEditorScreen(
                                path = android.net.Uri.decode(entry.arguments?.getString("path") ?: ""),
                                onBack = { nav.popBackStack() }
                            )
                        }
                        // ---- dashcam settings (Figma "Settings: <camera>")
                        composable("dashcam_settings") {
                            com.boat.dashcamcompanion.ui.DashcamSettingsMenu(onBack = { nav.popBackStack() }, onOpen = { id ->
                                when (id) {
                                    "safety" -> nav.navigate("pothole_safety")
                                    "manual" -> com.boat.dashcamcompanion.ui.openUserManual(this@MainActivity)
                                    else -> nav.navigate("ds/$id")
                                }
                            })
                        }
                        composable("ds/{section}") { entry ->
                            val back = { nav.popBackStack(); Unit }
                            when (entry.arguments?.getString("section")) {
                                "recording" -> com.boat.dashcamcompanion.ui.RecordingSettingsScreen(back)
                                "parking" -> com.boat.dashcamcompanion.ui.ParkingSettingsScreen(back)
                                "general" -> com.boat.dashcamcompanion.ui.GeneralSettingsScreen(back)
                                "stamps" -> com.boat.dashcamcompanion.ui.VideoStampsScreen(back)
                                "connectivity" -> com.boat.dashcamcompanion.ui.ConnectivityScreen(back)
                                "storage" -> com.boat.dashcamcompanion.ui.StorageScreen(back)
                                "system" -> com.boat.dashcamcompanion.ui.SystemSettingsScreen(back)
                            }
                        }
                        composable("downloads_sd") {
                            // Recordings opened on the dashcam's SD card (live view → Downloads)
                            com.boat.dashcamcompanion.ui.RecordingsScreen(onTab = { goTab(it) }, onBack = { nav.popBackStack() },
                                onOpenVideo = { f -> nav.navigate("clip/" + android.net.Uri.encode(f.absolutePath)) },
                                startOnSdCard = true)
                        }
                        composable("events") {
                            com.boat.dashcamcompanion.ui.EventListScreen(onBack = { nav.popBackStack() }, onOpenFile = { f ->
                                try {
                                    val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, packageName + ".fileprovider", f)
                                    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg")
                                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                } catch (_: Exception) {}
                            })
                        }
                        composable("feedback") {
                            com.boat.dashcamcompanion.ui.FeedbackScreen(onBack = { nav.popBackStack() })
                        }
                        composable("offline_map") {
                            com.boat.dashcamcompanion.ui.OfflineMapScreen(onBack = { nav.popBackStack() })
                        }
                        composable("pothole_safety") {
                            com.boat.dashcamcompanion.ui.PotholeSafetyScreen(onBack = { nav.popBackStack() })
                        }
                        composable("map") {
                            MapScreen(
                                onBack = { nav.popBackStack() },
                                onOpenReport = { reportId -> nav.navigate("pothole/$reportId") }
                            )
                        }
                        composable("potholes") {
                            PotholeListScreen(
                                onBack = { nav.popBackStack() },
                                onOpen = { reportId -> nav.navigate("pothole/$reportId") }
                            )
                        }
                        composable("pothole/{reportId}") { entry ->
                            PotholeDetailScreen(
                                reportId = entry.arguments?.getString("reportId") ?: "",
                                onClose = { nav.popBackStack() }
                            )
                        }
                        composable("videotest") {
                            VideoTestScreen(onBack = { nav.popBackStack() })
                        }
                        // Add Device flow (Figma "Add Device"): Select Camera → setup steps → connect Wi-Fi
                        composable("install") {
                            // permissions first (only when something is missing), then Select Camera
                            var asked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                            if (!asked && !com.boat.dashcamcompanion.ui.hasSetupPermissions(this@MainActivity)) {
                                com.boat.dashcamcompanion.ui.PermissionsScreen(onDone = { asked = true })
                            } else {
                                com.boat.dashcamcompanion.ui.SelectCameraScreen(
                                    onBack = { nav.popBackStack() },
                                    onContinue = { nav.navigate("setup") }
                                )
                            }
                        }
                        composable("setup") {
                            com.boat.dashcamcompanion.ui.SetupStepsScreen(
                                onBack = { nav.popBackStack() },
                                onDone = { nav.navigate("search") },
                                onTroubleshoot = { nav.navigate("troubleshoot") }
                            )
                        }
                        // Searching → Camera Found → Connected (in-app Wi-Fi connect), manual fallback
                        composable("search") {
                            com.boat.dashcamcompanion.ui.SearchCameraScreen(
                                onBack = { nav.popBackStack() },
                                onConnected = { nav.navigate("customise") { popToHome(nav) } },
                                onManual = { nav.navigate("connect?next=customise") },
                                onNotFound = { nav.navigate("conn_problem/notfound") }
                            )
                        }
                        composable("troubleshoot") {
                            com.boat.dashcamcompanion.ui.TroubleshootingScreen(
                                onBack = { nav.popBackStack() },
                                onSupport = { nav.navigate("feedback") },
                                onInstallGuide = { nav.navigate("install_guide") }
                            )
                        }
                        composable("install_guide") {
                            com.boat.dashcamcompanion.ui.InstallationGuideScreen(onBack = { nav.popBackStack() })
                        }
                        composable("conn_problem/{kind}") { entry ->
                            com.boat.dashcamcompanion.ui.ConnectionProblemScreen(
                                kind = entry.arguments?.getString("kind") ?: "failed",
                                onBack = { nav.popBackStack() },
                                onRetry = { nav.popBackStack() }
                            )
                        }
                        composable("disconnected") {
                            com.boat.dashcamcompanion.ui.DashcamDisconnectedScreen(
                                onBack = { nav.popBackStack() },
                                onReconnect = { wifiManager.openSystemWifiSettings() }
                            )
                        }
                        composable("customise") {
                            com.boat.dashcamcompanion.ui.CustomiseScreen(
                                onBack = { goTab(com.boat.dashcamcompanion.ui.DashTab.HOME) },
                                onDone = { goTab(com.boat.dashcamcompanion.ui.DashTab.HOME) }
                            )
                        }
                        composable(
                            "connect?next={next}",
                            arguments = listOf(androidx.navigation.navArgument("next") { defaultValue = "live" })
                        ) { entry ->
                            val next = entry.arguments?.getString("next") ?: "live"
                            com.boat.dashcamcompanion.ui.ConnectWifiScreen(
                                wifiManager = wifiManager,
                                // setup flow → "Couldn't Connect" screen; saved dashcam → "Connection Failed" popup
                                onFailed = if (next == "customise") ({ nav.navigate("conn_problem/failed") }) else null,
                                onTroubleshoot = { nav.navigate("troubleshoot") },
                                onBack = { nav.popBackStack() },
                                // Remove the setup screens from the back stack: Back from the live
                                // view then returns to Devices instead of re-running the connection.
                                onConnected = { gatewayIp ->
                                    // new dashcam (Add Device flow) → Customise; saved dashcam → live view
                                    if (next == "customise") nav.navigate("customise") { popToHome(nav) }
                                    else nav.navigate("live/$gatewayIp") { popToHome(nav) }
                                }
                            )
                        }
                        composable("live/{gatewayIp}") { backStackEntry ->
                            val gatewayIp = backStackEntry.arguments?.getString("gatewayIp") ?: "192.168.1.254"
                            LiveViewScreen(gatewayIp = gatewayIp, onBack = { nav.popBackStack() },
                                onTroubleshoot = { nav.navigate("disconnected") },
                                onRecordings = { nav.navigate("downloads") },
                                onDashcamSettings = { nav.navigate("dashcam_settings") },
                                onDownloads = { nav.navigate("downloads_sd") })
                            // Leaving the live view: release the app's binding to the camera Wi-Fi
                            // (no internet), so the map, addresses etc. use the phone's internet again.
                            DisposableEffect(Unit) { onDispose { wifiManager.unbind() } }
                        }
                    }
                    // Opened from a "Pothole detected" notification: show that report
                    // (after the NavHost above has set up its routes).
                    val reportToOpen = openReportId
                    LaunchedEffect(reportToOpen) {
                        if (reportToOpen != null) {
                            // During a drive, just bring the app back: leaving the live view
                            // would end the drive. The report is in "Potholes found" afterwards.
                            if (!com.boat.dashcamcompanion.drive.TripRecorder.isActive) {
                                nav.navigate("pothole/$reportToOpen")
                            }
                            openReportId = null
                        }
                    }
                }
            }
        }
    }
}