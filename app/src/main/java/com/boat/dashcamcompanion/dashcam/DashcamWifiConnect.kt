package com.boat.dashcamcompanion.dashcam

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.util.Log

/**
 * Finds boAt dashcams by their Wi-Fi hotspot and connects to one from inside the app
 * (no trip to the phone's Wi-Fi settings): the "Searching… → Camera Found → Connected" flow.
 * Android shows its own small "Connect to device?" confirmation the first time.
 */
object DashcamWifiConnect {
    private const val TAG = "DashcamWifiConnect"
    const val DEFAULT_PASSWORD = "12345678"
    private val NAME_HINTS = listOf("boat", "hive", "dashcam", "carcam", "f1", "cardv", "novatek")

    data class Found(val ssid: String, val signal: Int)

    private var callback: ConnectivityManager.NetworkCallback? = null
    @Volatile var network: Network? = null; private set

    /** Dashcam hotspots seen in the last Wi-Fi scan (needs Location / Nearby devices permission). */
    @SuppressLint("MissingPermission")
    fun scan(c: Context): List<Found> {
        val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        try { @Suppress("DEPRECATION") wm.startScan() } catch (_: Exception) {}
        val results = try { wm.scanResults } catch (e: SecurityException) { Log.w(TAG, "scan not allowed", e); emptyList() }
        return results.mapNotNull { r ->
            @Suppress("DEPRECATION") val ssid = r.SSID?.trim('"').orEmpty()
            if (ssid.isNotBlank() && NAME_HINTS.any { ssid.contains(it, true) }) Found(ssid, r.level) else null
        }.distinctBy { it.ssid }.sortedByDescending { it.signal }
    }

    /**
     * Connects to [ssid] (Android 10+). [onResult] gets the camera's address (gateway) or null.
     * The connection stays until [release] (e.g. when a different camera is chosen).
     */
    fun connect(c: Context, ssid: String, password: String = DEFAULT_PASSWORD, onResult: (String?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) { onResult(null); return }
        release(c)
        val cm = c.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val spec = WifiNetworkSpecifier.Builder().setSsid(ssid).apply { if (password.isNotEmpty()) setWpa2Passphrase(password) }.build()
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
        var answered = false
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) {
                network = n
                cm.bindProcessToNetwork(n)                    // app traffic (RTSP, SD card) goes to the camera
                val gw = cm.getLinkProperties(n)?.routes?.firstOrNull { it.isDefaultRoute && it.gateway != null }
                    ?.gateway?.hostAddress ?: "192.168.1.254"
                DashcamApi.setHost(c, gw)
                if (!answered) { answered = true; onResult(gw) }
            }
            override fun onUnavailable() { if (!answered) { answered = true; onResult(null) } }
            override fun onLost(n: Network) { if (network == n) network = null }
        }
        callback = cb
        try { cm.requestNetwork(req, cb, 30_000) } catch (e: Exception) { Log.w(TAG, "connect failed", e); onResult(null) }
    }

    fun release(c: Context) {
        val cm = c.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        callback?.let { try { cm.unregisterNetworkCallback(it) } catch (_: Exception) {} }
        callback = null; network = null
    }
}
