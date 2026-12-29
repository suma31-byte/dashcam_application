package com.boat.dashcamcompanion.data

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONArray
import org.json.JSONObject

/** A dashcam the phone has connected to (saved when the live view is opened after pairing). */
data class SavedDevice(val name: String, val ssid: String?, val gatewayIp: String, val lastConnectedMs: Long)

/** Paired dashcams, stored on the phone - shown as cards on the Devices tab. */
object DeviceStore {
    private const val PREFS = "devices"

    fun all(c: Context): List<SavedDevice> {
        val arr = try { JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let {
                SavedDevice(it.optString("name", "boAt Dash Cam"), it.optString("ssid").ifBlank { null },
                    it.optString("ip"), it.optLong("last"))
            }
        }.sortedByDescending { it.lastConnectedMs }
    }

    /** Called when a dashcam was connected: adds it, or updates the one with the same Wi-Fi name. */
    fun remember(c: Context, ssid: String?, gatewayIp: String) {
        val list = all(c).filter { it.ssid != ssid || ssid == null && it.gatewayIp != gatewayIp }.toMutableList()
        val name = ssid?.let { prettyName(it) } ?: "boAt Dash Cam"
        list.add(0, SavedDevice(name, ssid, gatewayIp, System.currentTimeMillis()))
        save(c, list)
    }

    fun remove(c: Context, device: SavedDevice) = save(c, all(c).filter { it != device })

    /** True when the phone is on this dashcam's Wi-Fi right now. */
    fun isConnected(c: Context, device: SavedDevice): Boolean {
        val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val current = wm.connectionInfo?.ssid?.trim('"')
        return device.ssid != null && current == device.ssid
    }

    private fun prettyName(ssid: String) = when {
        ssid.contains("F1", true) && ssid.contains("PRO", true) -> "Hive F1 Pro"
        ssid.contains("F1", true) -> "Hive F1"
        else -> ssid
    }

    private fun save(c: Context, list: List<SavedDevice>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("name", it.name).put("ssid", it.ssid ?: "").put("ip", it.gatewayIp).put("last", it.lastConnectedMs)) }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
    }
}

/** The user's name and phone number shown on the Profile tab (stored on the phone only). */
object ProfileStore {
    private const val PREFS = "profile"
    fun name(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("name", "")!!
    fun phone(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("phone", "")!!
    fun email(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("email", "")!!
    fun save(c: Context, name: String, phone: String, email: String) =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", name.trim()).putString("phone", phone.trim()).putString("email", email.trim()).apply()
    fun clear(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
}
