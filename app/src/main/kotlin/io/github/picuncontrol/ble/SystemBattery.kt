package io.github.picuncontrol.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The battery level Android itself received from the headset over the classic
 * Bluetooth audio link (HFP battery indicator), i.e. the value shown in the
 * system Bluetooth settings. Used as a cross-check and fallback for the
 * Picun reply. Read-only; nothing is sent to the device.
 *
 * Android exposes this only through `BluetoothDevice.getBatteryLevel()`
 * (hidden, but public-greylisted) and the `BATTERY_LEVEL_CHANGED` broadcast.
 * Every access is guarded; if a platform does not provide it, the value
 * simply stays null.
 */
@SuppressLint("MissingPermission")
class SystemBattery(private val context: Context) {
  private val _level = MutableStateFlow<Int?>(null)
  val level: StateFlow<Int?> = _level.asStateFlow()

  private var address: String? = null
  private var name: String? = null
  private var registered = false

  private val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      val device = deviceFrom(intent) ?: return
      if (!matches(device)) return
      val value = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
      _level.value = value.takeIf { it in 0..100 }
    }
  }

  /** Starts following the device; [name] is used when the LE and classic addresses differ. */
  fun track(address: String?, name: String?) {
    this.address = address
    this.name = name?.trim()?.takeIf { it.isNotEmpty() }
    if (!registered) {
      runCatching {
        ContextCompat.registerReceiver(
          context,
          receiver,
          IntentFilter(ACTION_BATTERY_LEVEL_CHANGED),
          ContextCompat.RECEIVER_EXPORTED,
        )
        registered = true
      }
    }
    refresh()
  }

  /** Re-reads the current level from the bonded device, if available. */
  fun refresh() {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
    val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
    val device = bonded.firstOrNull { it.address.equals(address, ignoreCase = true) }
      ?: bonded.firstOrNull { matchesName(it) }
      ?: return
    val value = runCatching {
      BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as Int
    }.getOrNull()
    _level.value = value?.takeIf { it in 0..100 }
  }

  fun stop() {
    address = null
    name = null
    _level.value = null
    if (registered) {
      runCatching { context.unregisterReceiver(receiver) }
      registered = false
    }
  }

  private fun matches(device: BluetoothDevice): Boolean =
    device.address.equals(address, ignoreCase = true) || matchesName(device)

  private fun matchesName(device: BluetoothDevice): Boolean {
    val wanted = name ?: return false
    val actual = runCatching { device.name }.getOrNull()?.trim() ?: return false
    return actual.equals(wanted, ignoreCase = true)
  }

  private fun deviceFrom(intent: Intent): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= 33) {
      intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }

  private companion object {
    // Hidden platform constants (stable since Android 8.1).
    const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
  }
}
