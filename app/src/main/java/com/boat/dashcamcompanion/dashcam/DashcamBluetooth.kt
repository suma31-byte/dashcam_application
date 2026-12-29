package com.boat.dashcamcompanion.dashcam

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Bluetooth state of dashcams that have Bluetooth (dashboard "BT Turned off / Disconnected /
 * Reconnecting… / Reconnected"). Watches the phone's Bluetooth and the connection to a paired
 * device whose name looks like a boAt dashcam. NONE = no such device paired (Wi-Fi-only models).
 */
object DashcamBluetooth {
    enum class State { NONE, TURNED_OFF, DISCONNECTED, RECONNECTING, CONNECTED }

    private val NAME_HINTS = listOf("boat", "hive", "dashcam", "cardv")
    private val _state = MutableStateFlow(State.NONE)
    val state: StateFlow<State> = _state
    private var registered = false
    private val handler = Handler(Looper.getMainLooper())

    private fun allowed(c: Context) = Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun dashcamPaired(c: Context): BluetoothDevice? {
        if (!allowed(c)) return null
        val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return null
        return try { adapter.bondedDevices?.firstOrNull { d -> NAME_HINTS.any { d.name?.contains(it, true) == true } } } catch (_: SecurityException) { null }
    }

    private fun isDashcam(d: BluetoothDevice?, c: Context): Boolean {
        if (d == null || !allowed(c)) return false
        @SuppressLint("MissingPermission") val n = try { d.name } catch (_: SecurityException) { null }
        return NAME_HINTS.any { n?.contains(it, true) == true }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> refresh(c)
                BluetoothDevice.ACTION_ACL_CONNECTED ->
                    if (isDashcam(i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE), c)) _state.value = State.CONNECTED
                BluetoothDevice.ACTION_ACL_DISCONNECTED ->
                    if (isDashcam(i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE), c)) {
                        // the dashcam usually reconnects by itself within a few seconds
                        _state.value = State.RECONNECTING
                        handler.postDelayed({ if (_state.value == State.RECONNECTING) _state.value = State.DISCONNECTED }, 15_000)
                    }
            }
        }
    }

    /** Start watching (call once, e.g. from Home). */
    fun start(c: Context) {
        val app = c.applicationContext
        if (!registered) {
            val f = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            ContextCompat.registerReceiver(app, receiver, f, ContextCompat.RECEIVER_EXPORTED)
            registered = true
        }
        refresh(app)
    }

    private fun refresh(c: Context) {
        val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        val paired = dashcamPaired(c)
        _state.value = when {
            paired == null && _state.value != State.CONNECTED -> State.NONE
            adapter == null || !adapter.isEnabled -> State.TURNED_OFF
            _state.value == State.CONNECTED -> State.CONNECTED
            else -> State.DISCONNECTED
        }
    }

    fun enableIntent() = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
    fun settingsIntent() = Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
}
