package io.github.picuncontrol.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.annotation.RequiresPermission
import androidx.core.util.size
import io.github.picuncontrol.protocol.AdvertInfo
import io.github.picuncontrol.protocol.Advertisement
import io.github.picuncontrol.protocol.Protocol
import io.github.picuncontrol.protocol.Protocol.Reply
import io.github.picuncontrol.protocol.toHex
import io.github.picuncontrol.R
import io.github.picuncontrol.text.UiText
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plain Android BLE transport: scan, connect, discover ECD0, enable ECD1
 * notifications, serialize writes, reconnect with backoff.
 *
 * Deliberately dependency-free (no BLE library) and offline.
 */
@SuppressLint("MissingPermission")
class PicunConnection(private val context: Context) {
  sealed interface State {
    data object Idle : State
    data object Connecting : State
    data object Discovering : State
    data object Ready : State
    data class Reconnecting(val attempt: Int) : State
    data class Disconnected(val reason: UiText?) : State
    data class Failed(val message: UiText) : State

    val isReady: Boolean get() = this is Ready
  }

  data class ScanDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val advert: AdvertInfo?,
    val hasPicunService: Boolean,
  )

  enum class LogDirection { TX, RX, INFO }

  data class LogEntry(
    val direction: LogDirection,
    val hex: String,
    val note: UiText? = null,
    val at: Long = System.currentTimeMillis(),
  )

  private val main = Handler(Looper.getMainLooper())
  private val adapter: BluetoothAdapter? =
    context.getSystemService(BluetoothManager::class.java)?.adapter

  private val _state = MutableStateFlow<State>(State.Idle)
  val state: StateFlow<State> = _state.asStateFlow()

  private val _scanning = MutableStateFlow(false)
  val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

  private val _devices = MutableStateFlow<List<ScanDevice>>(emptyList())
  val devices: StateFlow<List<ScanDevice>> = _devices.asStateFlow()

  private val _replies = MutableSharedFlow<Reply>(extraBufferCapacity = 64)
  val replies: SharedFlow<Reply> = _replies.asSharedFlow()

  private val _log = MutableSharedFlow<LogEntry>(extraBufferCapacity = 128)
  val log: SharedFlow<LogEntry> = _log.asSharedFlow()

  /** Level from the standard Battery Service, when the device offers one (null otherwise). */
  private val _standardBattery = MutableStateFlow<Int?>(null)
  val standardBattery: StateFlow<Int?> = _standardBattery.asStateFlow()

  private var gatt: BluetoothGatt? = null
  private var batteryChar: BluetoothGattCharacteristic? = null

  /** Read-only snapshot of what the device exposes, for identifying chip and update paths. */
  data class DeviceAnalysis(
    /** One line per GATT service: "180A: 2A29 [read], 2A26 [read]". */
    val services: List<String> = emptyList(),
    /** Device Information fields that the device answered (characteristic UUID -> text). */
    val info: Map<java.util.UUID, String> = emptyMap(),
    val running: Boolean = false,
  )

  private val _analysis = MutableStateFlow(DeviceAnalysis())
  val analysis: StateFlow<DeviceAnalysis> = _analysis.asStateFlow()
  private val infoQueue = ArrayDeque<BluetoothGattCharacteristic>()
  private var writeChar: BluetoothGattCharacteristic? = null
  private var notifyChar: BluetoothGattCharacteristic? = null
  private var notificationsRequested = false

  private var desiredAddress: String? = null
  private var manualDisconnect = true
  private var reconnectAttempt = 0

  /**
   * Bumped on every connect/disconnect. Delayed callbacks (timeouts, reconnects)
   * capture it and bail out if a newer session started in the meantime.
   */
  private var session = 0

  // Scan results arrive many times per second; collect them here and publish in batches.
  private val scanResults = LinkedHashMap<String, ScanDevice>()
  private var scanPublishPending = false

  // GATT allows one outstanding operation. We serialize writes and pace them.
  private val ops = ArrayDeque<ByteArray>()
  private var currentOp: ByteArray? = null
  private var currentAttempt = 0
  /**
   * Writes given up in a row without any success or reply in between. A link where the
   * Bluetooth stack rejects everything (seen on the F8 Max after it dropped the BLE link
   * silently) is dead even though Android still reports it connected: reconnect then.
   */
  private var failedOpsInARow = 0
  private var currentNoResponse = false
  private var writing = false
  private var writeToken = 0
  private var lastWriteAt = 0L

  fun bluetoothEnabled(): Boolean = adapter?.isEnabled == true

  // ------------------------------------------------------------------ scan

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  fun startScan() {
    val scanner = adapter?.bluetoothLeScanner ?: run {
      emitInfo(UiText.Res(R.string.ble_scanner_unavailable))
      return
    }
    if (!bluetoothEnabled()) {
      emitInfo(UiText.Res(R.string.bt_off_title))
      return
    }
    // Starting twice with the same callback fails with SCAN_FAILED_ALREADY_STARTED.
    if (_scanning.value) runCatching { scanner.stopScan(scanCallback) }
    scanResults.clear()
    _devices.value = emptyList()
    _scanning.value = true
    val settings = ScanSettings.Builder()
      .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
      .build()
    runCatching { scanner.startScan(emptyList(), settings, scanCallback) }
      .onFailure {
        _scanning.value = false
        emitInfo(UiText.Res(R.string.ble_scan_start_failed, it.message.orEmpty()))
      }
    main.removeCallbacks(scanTimeout)
    main.postDelayed(scanTimeout, SCAN_MILLIS)
  }

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  fun stopScan() {
    main.removeCallbacks(scanTimeout)
    if (_scanning.value) {
      runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
      _scanning.value = false
    }
  }

  private val scanTimeout = Runnable {
    stopScan()
    emitInfo(UiText.Res(R.string.ble_scan_finished))
  }

  private val scanCallback = object : ScanCallback() {
    override fun onScanResult(callbackType: Int, result: ScanResult) {
      handleScanResult(result)
    }

    override fun onBatchScanResults(results: MutableList<ScanResult>) {
      results.forEach(::handleScanResult)
    }

    override fun onScanFailed(errorCode: Int) {
      main.post {
        main.removeCallbacks(scanTimeout)
        _scanning.value = false
        emitInfo(UiText.Res(R.string.ble_scan_failed_code, errorCode))
      }
    }
  }

  private fun handleScanResult(result: ScanResult) {
    val record = result.scanRecord
    val name = record?.deviceName?.trim().orEmpty()
      .ifEmpty { runCatching { result.device.name }.getOrNull().orEmpty().trim() }
    val hasService = record?.serviceUuids?.contains(ParcelUuid(Protocol.SERVICE)) == true

    var advert: AdvertInfo? = null
    val msd = record?.manufacturerSpecificData
    if (msd != null) {
      for (i in 0 until msd.size) {
        advert = Advertisement.parseManufacturer(msd.keyAt(i), msd.valueAt(i))
        if (advert != null) break
      }
    }

    val picunLike = advert != null || hasService || name.contains("picun", ignoreCase = true)
    if (!picunLike) return

    val address = result.device.address
    val device = ScanDevice(
      // Empty = unknown; the UI shows a localized placeholder.
      name = name,
      address = address,
      rssi = result.rssi,
      advert = advert,
      hasPicunService = hasService,
    )
    main.post {
      if (!_scanning.value) return@post
      val old = scanResults[address]
      scanResults[address] = if (old == null) {
        device
      } else {
        device.copy(
          name = device.name.ifEmpty { old.name },
          advert = device.advert ?: old.advert,
          hasPicunService = device.hasPicunService || old.hasPicunService,
        )
      }
      schedulePublish()
    }
  }

  /** Coalesces bursts of scan results into one sorted list update every [SCAN_PUBLISH_MS]. */
  private fun schedulePublish() {
    if (scanPublishPending) return
    scanPublishPending = true
    main.postDelayed({
      scanPublishPending = false
      _devices.value = scanResults.values.sortedWith(SCAN_ORDER)
    }, SCAN_PUBLISH_MS)
  }

  // ------------------------------------------------------------------ connect

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  fun connect(address: String) {
    stopScan()
    session++
    manualDisconnect = false
    desiredAddress = address
    reconnectAttempt = 0
    openGatt(address)
  }

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  private fun openGatt(address: String) {
    closeGatt()
    ops.clear()
    currentOp = null
    currentAttempt = 0
    failedOpsInARow = 0
    currentNoResponse = false
    writing = false
    writeChar = null
    notifyChar = null
    notificationsRequested = false
    batteryChar = null
    _standardBattery.value = null
    infoQueue.clear()
    _analysis.value = DeviceAnalysis()
    _state.value = State.Connecting
    emitInfo(UiText.Res(R.string.ble_connecting_to, address))
    val device: BluetoothDevice = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
      ?: run {
        fail(UiText.Res(R.string.ble_invalid_address))
        return
      }
    val newGatt = runCatching {
      @Suppress("DEPRECATION")
      device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }.getOrNull()
    gatt = newGatt
    if (newGatt == null) {
      fail(UiText.Res(R.string.ble_connect_start_failed))
      return
    }
    main.postDelayed({
      if (gatt === newGatt && !_state.value.isReady) {
        dropConnection(UiText.Res(R.string.ble_timeout), 0)
      }
    }, CONNECT_TIMEOUT_MS)
  }

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  fun disconnect() {
    session++
    manualDisconnect = true
    desiredAddress = null
    reconnectAttempt = 0
    closeGatt()
    ops.clear()
    currentOp = null
    writing = false
    writeChar = null
    notifyChar = null
    notificationsRequested = false
    batteryChar = null
    _standardBattery.value = null
    infoQueue.clear()
    _analysis.value = DeviceAnalysis()
    _state.value = State.Idle
    emitInfo(UiText.Res(R.string.conn_disconnected))
  }

  fun close() {
    stopScan()
    session++
    manualDisconnect = true
    desiredAddress = null
    closeGatt()
    ops.clear()
    currentOp = null
    writing = false
    main.removeCallbacksAndMessages(null)
    _state.value = State.Idle
  }

  private fun closeGatt() {
    runCatching { gatt?.close() }
    gatt = null
  }

  private fun enableNotifications(g: BluetoothGatt) {
    if (g !== gatt || notificationsRequested) return
    val notify = notifyChar ?: return
    notificationsRequested = true
    if (!g.setCharacteristicNotification(notify, true)) {
      fail(UiText.Res(R.string.ble_notify_failed))
      return
    }
    val cccd = notify.getDescriptor(Protocol.CCCD)
    if (cccd == null) {
      fail(UiText.Res(R.string.ble_cccd_missing))
      return
    }
    val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
    val ok = if (Build.VERSION.SDK_INT >= 33) {
      g.writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
    } else {
      @Suppress("DEPRECATION")
      run {
        cccd.value = value
        g.writeDescriptor(cccd)
      }
    }
    if (!ok) fail(UiText.Res(R.string.ble_subscribe_failed))
  }

  private val gattCallback = object : BluetoothGattCallback() {
    override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
      main.post {
        if (g !== gatt) return@post
        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
          reconnectAttempt = 0
          _state.value = State.Discovering
          emitInfo(UiText.Res(R.string.ble_discovering))
          if (!runCatching { g.discoverServices() }.getOrDefault(false)) {
            dropConnection(UiText.Res(R.string.ble_discovery_start_failed), status)
          }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
          val reason = when (status) {
            BluetoothGatt.GATT_SUCCESS -> null
            133 -> UiText.Res(R.string.ble_lost_133)
            else -> UiText.Res(R.string.ble_disconnected_status, status)
          }
          dropConnection(reason, status)
        }
      }
    }

    override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
      main.post {
        if (g !== gatt) return@post
        if (status != BluetoothGatt.GATT_SUCCESS) {
          fail(UiText.Res(R.string.ble_discovery_failed, status))
          return@post
        }
        val service = g.getService(Protocol.SERVICE)
        if (service == null) {
          fail(UiText.Res(R.string.ble_no_service))
          return@post
        }
        val write = service.getCharacteristic(Protocol.WRITE)
        val notify = service.getCharacteristic(Protocol.NOTIFY)
        if (write == null || notify == null) {
          fail(UiText.Res(R.string.ble_no_chars))
          return@post
        }
        writeChar = write
        notifyChar = notify
        _analysis.value = DeviceAnalysis(services = describeServices(g))
        batteryChar = g.getService(Protocol.BATTERY_SERVICE)?.getCharacteristic(Protocol.BATTERY_LEVEL)
          ?.takeIf { it.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0 }
        // Family B rename packets can exceed the default 20-byte ATT payload.
        val mtuRequested = runCatching { g.requestMtu(DESIRED_MTU) }.getOrDefault(false)
        if (!mtuRequested) {
          enableNotifications(g)
        } else {
          // Some stacks never deliver onMtuChanged; don't block the session on it.
          main.postDelayed({
            if (g === gatt && _state.value !is State.Ready) enableNotifications(g)
          }, MTU_TIMEOUT_MS)
        }
      }
    }

    override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
      main.post {
        if (g !== gatt) return@post
        if (status == BluetoothGatt.GATT_SUCCESS) emitInfo(UiText.Res(R.string.ble_mtu, mtu))
        enableNotifications(g)
      }
    }

    override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
      main.post {
        if (g !== gatt) return@post
        if (descriptor.uuid != Protocol.CCCD) return@post
        if (status == BluetoothGatt.GATT_SUCCESS) {
          _state.value = State.Ready
          emitInfo(UiText.Res(R.string.ble_ready))
          requestStandardBattery()
        } else {
          fail(UiText.Res(R.string.ble_subscribe_failed_status, status))
        }
      }
    }

    override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
      main.post {
        if (g !== gatt) return@post
        if (currentNoResponse && status == BluetoothGatt.GATT_SUCCESS) {
          // Fire-and-forget writes are advanced by the timeout in pump().
          return@post
        }
        val op = currentOp
        if (status == BluetoothGatt.GATT_SUCCESS) {
          failedOpsInARow = 0
          currentOp = null
          currentAttempt = 0
          currentNoResponse = false
          writing = false
          lastWriteAt = SystemClock.elapsedRealtime()
          pump()
        } else {
          emitInfo(UiText.Res(R.string.ble_write_failed, status))
          retryOrDrop(op)
        }
      }
    }

    @Deprecated("Pre-Android 13 callback")
    override fun onCharacteristicRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
      if (Build.VERSION.SDK_INT >= 33) return
      @Suppress("DEPRECATION")
      onRead(g, characteristic, characteristic.value, status)
    }

    override fun onCharacteristicRead(
      g: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      value: ByteArray,
      status: Int,
    ) {
      onRead(g, characteristic, value, status)
    }

    @Deprecated("Pre-Android 13 callback")
    override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
      if (Build.VERSION.SDK_INT >= 33) return
      @Suppress("DEPRECATION")
      onNotification(g, characteristic.value)
    }

    override fun onCharacteristicChanged(
      g: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      value: ByteArray,
    ) {
      onNotification(g, value)
    }
  }

  private fun onRead(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray?, status: Int) {
    val raw = value?.copyOf()
    main.post {
      if (g !== gatt) return@post
      if (characteristic.uuid == Protocol.BATTERY_LEVEL && status == BluetoothGatt.GATT_SUCCESS) {
        val level = Protocol.parseBatteryLevel(raw)
        if (raw != null) _log.tryEmit(LogEntry(LogDirection.RX, raw.toHex(), UiText.Res(R.string.ble_battery_service)))
        if (level != null) _standardBattery.value = level
      } else if (characteristic.service?.uuid == Protocol.DEVICE_INFO_SERVICE) {
        val text = if (status == BluetoothGatt.GATT_SUCCESS) Protocol.parseInfoString(raw) else null
        if (text != null) {
          _analysis.value = _analysis.value.copy(info = _analysis.value.info + (characteristic.uuid to text))
          _log.tryEmit(
            LogEntry(LogDirection.INFO, "", UiText.Raw("${Protocol.shortUuid(characteristic.uuid)}: $text")),
          )
        }
      }
      if (currentOp === READ_BATTERY || currentOp === READ_INFO) {
        if (currentOp === READ_INFO && infoQueue.isEmpty()) _analysis.value = _analysis.value.copy(running = false)
        currentOp = null
        currentAttempt = 0
        writing = false
        lastWriteAt = SystemClock.elapsedRealtime()
        pump()
      }
    }
  }

  /**
   * Read-only device analysis: lists services (already captured on connect) and reads the
   * standard Device Information fields. Never writes anything to the device.
   */
  fun analyzeDevice() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      main.post { analyzeDevice() }
      return
    }
    val g = gatt ?: return
    if (_state.value !is State.Ready) return
    _analysis.value = DeviceAnalysis(services = describeServices(g), running = true)
    emitInfo(UiText.Res(R.string.ble_analysis_started))
    infoQueue.clear()
    val dis = g.getService(Protocol.DEVICE_INFO_SERVICE)
    listOf(
      Protocol.MANUFACTURER_NAME,
      Protocol.MODEL_NUMBER,
      Protocol.FIRMWARE_REVISION,
      Protocol.HARDWARE_REVISION,
      Protocol.SOFTWARE_REVISION,
    ).mapNotNull { dis?.getCharacteristic(it) }
      .filter { it.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0 }
      .forEach { infoQueue.addLast(it) }
    if (infoQueue.isEmpty()) {
      _analysis.value = _analysis.value.copy(running = false)
      return
    }
    repeat(infoQueue.size) { ops.addLast(READ_INFO) }
    pump()
  }

  private fun describeServices(g: BluetoothGatt): List<String> =
    runCatching {
      g.services.map { service ->
        val chars = service.characteristics.joinToString(", ") { c ->
          "${Protocol.shortUuid(c.uuid)} [${propertiesOf(c.properties)}]"
        }
        "${Protocol.shortUuid(service.uuid)}: $chars"
      }
    }.getOrDefault(emptyList())

  private fun propertiesOf(p: Int): String = buildList {
    if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("read")
    if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("write")
    if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("write-nr")
    if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("notify")
    if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("indicate")
  }.joinToString("/")

  /** Queues a read of the standard Battery Level characteristic, if the device has one. */
  fun requestStandardBattery() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      main.post { requestStandardBattery() }
      return
    }
    if (_state.value !is State.Ready || batteryChar == null) return
    if (currentOp === READ_BATTERY || ops.any { it === READ_BATTERY }) return
    ops.addLast(READ_BATTERY)
    pump()
  }

  private fun onNotification(g: BluetoothGatt, value: ByteArray?) {
    if (value == null || value.isEmpty()) return
    val raw = value.copyOf()
    val reply = Protocol.parse(raw)
    main.post {
      if (g !== gatt) return@post
      failedOpsInARow = 0
      _log.tryEmit(LogEntry(LogDirection.RX, raw.toHex()))
      if (reply == null) {
        emitInfo(UiText.Res(R.string.ble_bad_packet))
      } else {
        _replies.tryEmit(reply)
      }
    }
  }

  private fun dropConnection(reason: UiText?, status: Int) {
    closeGatt()
    writeChar = null
    notifyChar = null
    notificationsRequested = false
    batteryChar = null
    _standardBattery.value = null
    infoQueue.clear()
    _analysis.value = DeviceAnalysis()
    ops.clear()
    currentOp = null
    currentNoResponse = false
    writing = false
    val address = desiredAddress
    if (manualDisconnect || address == null) {
      _state.value = State.Disconnected(reason)
      return
    }
    if (reconnectAttempt >= RECONNECT_DELAYS_MS.size) {
      _state.value = State.Failed(reason ?: UiText.Res(R.string.ble_connection_lost))
      desiredAddress = null
      return
    }
    reconnectAttempt += 1
    val delay = RECONNECT_DELAYS_MS[reconnectAttempt - 1]
    _state.value = State.Reconnecting(reconnectAttempt)
    emitInfo(UiText.Res(R.string.ble_retrying, reason ?: UiText.Res(R.string.ble_connection_lost), (delay / 1000).toInt()))
    val token = session
    main.postDelayed({
      if (token == session && !manualDisconnect && desiredAddress == address) openGatt(address)
    }, delay)
  }

  private fun fail(message: UiText) {
    manualDisconnect = true
    desiredAddress = null
    closeGatt()
    writeChar = null
    notifyChar = null
    notificationsRequested = false
    batteryChar = null
    _standardBattery.value = null
    infoQueue.clear()
    _analysis.value = DeviceAnalysis()
    ops.clear()
    currentOp = null
    currentNoResponse = false
    writing = false
    _state.value = State.Failed(message)
    emitInfo(message)
  }

  private fun retryOrDrop(op: ByteArray?) {
    if (op == null) {
      writing = false
      pump()
      return
    }
    currentAttempt += 1
    if (currentAttempt > MAX_WRITE_RETRIES) {
      emitInfo(UiText.Res(R.string.ble_giving_up, MAX_WRITE_RETRIES + 1))
      currentOp = null
      currentAttempt = 0
      writing = false
      failedOpsInARow += 1
      if (failedOpsInARow >= STALE_LINK_FAILED_OPS) {
        failedOpsInARow = 0
        emitInfo(UiText.Res(R.string.ble_link_stale))
        dropConnection(UiText.Res(R.string.ble_link_stale), STALE_LINK_STATUS)
        return
      }
      pump()
      return
    }
    currentOp = op
    writing = false
    // The op was popped when it was sent; put it back at the front for the retry.
    ops.addFirst(op)
    lastWriteAt = SystemClock.elapsedRealtime()
    main.postDelayed({ pump() }, RETRY_DELAY_MS)
  }

  // ------------------------------------------------------------------ writes

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  /**
   * Queues a write. With [coalesce], an identical packet that is still waiting in
   * the queue is not queued twice: use it for idempotent queries/settings, never
   * for media keys or other commands whose repetition is meaningful.
   */
  fun send(bytes: ByteArray, coalesce: Boolean = false) {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      val copy = bytes.copyOf()
      main.post { send(copy, coalesce) }
      return
    }
    if (_state.value !is State.Ready) {
      emitInfo(UiText.Res(R.string.ble_not_connected_cmd))
      return
    }
    if (coalesce && ops.any { it !== READ_BATTERY && it !== READ_INFO && it.contentEquals(bytes) }) return
    if (ops.size >= MAX_QUEUED_OPS) {
      emitInfo(UiText.Res(R.string.ble_queue_full))
      ops.removeFirst()
    }
    ops.addLast(bytes.copyOf())
    pump()
  }

  @RequiresPermission(allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT])
  private fun pump() {
    if (writing || ops.isEmpty()) return
    val now = SystemClock.elapsedRealtime()
    val wait = (WRITE_GAP_MS - (now - lastWriteAt)).coerceAtLeast(0)
    if (wait > 0) {
      main.postDelayed({ pump() }, wait)
      return
    }
    val op = ops.removeFirst()
    val g = gatt
    val characteristic = writeChar
    if (g == null || characteristic == null) {
      ops.clear()
      return
    }
    currentOp = op
    writing = true
    lastWriteAt = now
    val token = ++writeToken
    if (op === READ_INFO) {
      val target = infoQueue.removeFirstOrNull()
      val ok = target != null && runCatching { g.readCharacteristic(target) }.getOrDefault(false)
      if (!ok) {
        currentOp = null
        writing = false
        if (infoQueue.isEmpty()) _analysis.value = _analysis.value.copy(running = false)
        pump()
        return
      }
      main.postDelayed({
        if (writing && token == writeToken) {
          currentOp = null
          writing = false
          if (infoQueue.isEmpty()) _analysis.value = _analysis.value.copy(running = false)
          lastWriteAt = SystemClock.elapsedRealtime()
          pump()
        }
      }, WRITE_TIMEOUT_MS)
      return
    }
    if (op === READ_BATTERY) {
      val battery = batteryChar
      val ok = battery != null && runCatching { g.readCharacteristic(battery) }.getOrDefault(false)
      if (!ok) {
        // Optional source: never retry, just move on.
        currentOp = null
        writing = false
        pump()
        return
      }
      main.postDelayed({
        if (writing && token == writeToken) {
          currentOp = null
          writing = false
          lastWriteAt = SystemClock.elapsedRealtime()
          pump()
        }
      }, WRITE_TIMEOUT_MS)
      return
    }
    _log.tryEmit(LogEntry(LogDirection.TX, op.toHex()))
    val type = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
      BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    } else {
      BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
    }
    currentNoResponse = type == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
    val ok = runCatching {
      if (Build.VERSION.SDK_INT >= 33) {
        g.writeCharacteristic(characteristic, op, type) == BluetoothStatusCodes.SUCCESS
      } else {
        @Suppress("DEPRECATION")
        run {
          characteristic.writeType = type
          characteristic.value = op
          g.writeCharacteristic(characteristic)
        }
      }
    }.getOrDefault(false)
    if (!ok) {
      emitInfo(UiText.Res(R.string.ble_write_rejected))
      retryOrDrop(op)
      return
    }
    // No-response writes do not always get onCharacteristicWrite. Never wedge the queue.
    val timeout = if (currentNoResponse) NO_RESPONSE_ADVANCE_MS else WRITE_TIMEOUT_MS
    main.postDelayed({
      if (writing && token == writeToken) {
        currentOp = null
        currentAttempt = 0
        currentNoResponse = false
        writing = false
        lastWriteAt = SystemClock.elapsedRealtime()
        pump()
      }
    }, timeout)
  }

  private fun emitInfo(note: UiText) {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      main.post { emitInfo(note) }
      return
    }
    _log.tryEmit(LogEntry(LogDirection.INFO, "", note))
  }

  private companion object {
    /** Queue marker for "read the standard battery level"; compared by identity, never sent. */
    val READ_BATTERY = ByteArray(0)

    /** Queue marker for "read the next Device Information field" (see [infoQueue]). */
    val READ_INFO = ByteArray(0)
    const val SCAN_MILLIS = 15_000L
    const val CONNECT_TIMEOUT_MS = 15_000L
    const val DESIRED_MTU = 64
    const val MTU_TIMEOUT_MS = 1_500L
    const val WRITE_GAP_MS = 60L
    const val WRITE_TIMEOUT_MS = 3_000L
    const val NO_RESPONSE_ADVANCE_MS = 120L
    const val RETRY_DELAY_MS = 300L
    const val MAX_WRITE_RETRIES = 2
    /** Two commands given up in a row (each after all retries) means the link is dead. */
    const val STALE_LINK_FAILED_OPS = 2
    const val STALE_LINK_STATUS = -1
    const val MAX_QUEUED_OPS = 64
    const val SCAN_PUBLISH_MS = 250L
    /**
     * Identified devices first, then first-seen order. Sorting by RSSI made rows jump
     * around while the user was trying to tap one; the sort is stable.
     */
    val SCAN_ORDER: Comparator<ScanDevice> =
      compareByDescending<ScanDevice> { it.advert != null }
        .thenByDescending { it.hasPicunService || it.name.contains("picun", ignoreCase = true) }
    val RECONNECT_DELAYS_MS = longArrayOf(1_000, 2_000, 4_000, 8_000, 15_000)
  }
}
