package io.github.picuncontrol.ui

import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.picuncontrol.R
import io.github.picuncontrol.audio.Ambient
import io.github.picuncontrol.audio.AmbientSettings
import io.github.picuncontrol.ble.PicunConnection
import io.github.picuncontrol.ble.SystemBattery
import io.github.picuncontrol.text.UiText
import io.github.picuncontrol.ble.PicunConnection.ScanDevice
import io.github.picuncontrol.data.EqLevels
import io.github.picuncontrol.data.EqPreset
import io.github.picuncontrol.data.Prefs
import io.github.picuncontrol.model.Feature
import io.github.picuncontrol.model.Features
import io.github.picuncontrol.model.ModelRepository
import io.github.picuncontrol.model.PicunModel
import io.github.picuncontrol.protocol.AdvertInfo
import io.github.picuncontrol.protocol.Commands
import io.github.picuncontrol.protocol.Commands.NoiseMode
import io.github.picuncontrol.protocol.Protocol.Family
import io.github.picuncontrol.protocol.Protocol.Reply
import io.github.picuncontrol.protocol.Replies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Last known values reported by the earbuds. All of these come from replies. */
data class DeviceValues(
  val battery: Replies.Battery? = null,
  val gameMode: Boolean? = null,
  val noise: Replies.Noise? = null,
  val eqEnabled: Boolean? = null,
  val eqGains: List<Int> = List(10) { 0 },
  val eqPresetId: Int? = null,
  val volume: Int? = null,
  val spatial: Boolean? = null,
  val english: Boolean? = null,
  val micMode: Int? = null,
  val volumeLimit: Int? = null,
  val leakMode: Int? = null,
  val lightMode: Int? = null,
  val heating: Replies.Heating? = null,
  val somatosensory: Boolean? = null,
  val headTracking: Boolean? = null,
  val touchControls: Int? = null,
  val wearDetection: Boolean? = null,
  val windproof: Boolean? = null,
  val ldac: Boolean? = null,
  val bassBoost: Boolean? = null,
  val sleep: Boolean? = null,
  val wallpaper: Int? = null,
  val adaptiveLevel: Int? = null,
  val playState: Boolean? = null,
  val deviceName: String? = null,
  val beeping: Boolean = false,
)

data class AppUiState(
  val connection: PicunConnection.State = PicunConnection.State.Idle,
  /** Standard Bluetooth Battery Service level, if the device offers it. */
  val standardBattery: Int? = null,
  /** Level Android received over the classic audio link (system Bluetooth settings). */
  val systemBattery: Int? = null,
  /** Read-only GATT/Device Information snapshot for the diagnostics page. */
  val analysis: PicunConnection.DeviceAnalysis = PicunConnection.DeviceAnalysis(),
  val scanning: Boolean = false,
  val scanDevices: List<ScanDevice> = emptyList(),
  /** Catalogue match per scanned address, resolved once per scan update. */
  val scanModels: Map<String, PicunModel> = emptyMap(),
  val activeAddress: String? = null,
  val advertisedName: String = "",
  val advert: AdvertInfo? = null,
  val model: PicunModel? = null,
  val family: Family? = null,
  val features: Set<Feature> = emptySet(),
  val modelKnown: Boolean = true,
  val controlsEnabled: Boolean = true,
  val protocolDetected: Boolean = false,
  val probeFailed: Boolean = false,
  val values: DeviceValues = DeviceValues(),
  /** Gains that will be sent: [eqBase] plus the overall/bass offsets, clamped to ±6 dB. */
  val eqDraft: List<Int> = List(10) { 0 },
  /** The user's curve without offsets, so sliders never destroy it. */
  val eqBase: List<Int> = List(10) { 0 },
  /** Overall level offset in dB (−6…+6). */
  val eqMaster: Int = 0,
  /** Bass offset in dB (−6…+6); only used when [eqBassLinked] is false. */
  val eqBass: Int = 0,
  val eqBassLinked: Boolean = true,
  val eqDirty: Boolean = false,
  val customPresets: List<EqPreset> = emptyList(),
  val autoApplyGameMode: Boolean = false,
  val adaptiveDetecting: Boolean = false,
  /**
   * Transparency level last sent. Shown only when the device's reply does not carry
   * a level (some models answer 0), and labelled as "last sent" in the UI.
   */
  val sentTransparencyLevel: Int? = null,
  /**
   * True once the device stored transparency level 0 after we sent a real level: the model has
   * a single, fixed transparency level (hardware-confirmed on the Picun F8 Max), so no selector.
   */
  val transparencyLevelFixed: Boolean = false,
  /** ANC level last sent; same purpose as [sentTransparencyLevel]. */
  val sentAncLevel: Int? = null,
  /** Head tracking state we asked for and are waiting to see confirmed. */
  val requestedHeadTracking: Boolean? = null,
  /** True when the device answered with the opposite of what was requested. */
  val headTrackingNotApplied: Boolean = false,
  val log: List<PicunConnection.LogEntry> = emptyList(),
  val showAdvanced: Boolean = false,
  val showSettings: Boolean = false,
  val lastDevice: Pair<String, String>? = null,
  val repositoryLoaded: Boolean = false,
  val demo: Boolean = false,
) {
  val isReady: Boolean get() = connection.isReady
  /** Best known name, or null; the UI substitutes a localized placeholder. */
  val titleOrNull: String?
    get() = values.deviceName ?: model?.name?.ifBlank { null } ?: model?.bluetoothName?.ifBlank { null }
      ?: advertisedName.ifBlank { null }

  fun has(feature: Feature): Boolean = feature in features
}

/**
 * Owns the BLE session and turns replies into UI state. Nothing is shown as
 * "on" until the earbuds confirmed it, except local EQ editing and the
 * find-my-earbuds beep (which has no reply in the protocol).
 */
// The Compose screen requests and verifies BLUETOOTH_SCAN/BLUETOOTH_CONNECT before any
// transport call. The transport itself is also annotated and permission-checked at runtime.
@SuppressLint("MissingPermission")
class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val prefs = Prefs(app)
  private val connection = PicunConnection(app)
  private val systemBattery = SystemBattery(app)
  private var batteryJob: Job? = null
  private var beepJob: Job? = null
  private var repository = ModelRepository.empty()

  private val _state = MutableStateFlow(
    AppUiState(
      lastDevice = prefs.lastDevice(),
      autoApplyGameMode = prefs.autoApplyGameMode,
      eqBassLinked = prefs.eqBassLinked,
    ),
  )
  val state: StateFlow<AppUiState> = _state.asStateFlow()

  private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 8)
  val messages: SharedFlow<UiText> = _messages.asSharedFlow()

  private var receivedReply = false
  private var sessionStarted = false
  private var probeJob: Job? = null
  private var adaptiveJob: Job? = null

  init {
    Ambient.update(AmbientSettings(gainDb = prefs.ambientGainDb, speech = prefs.ambientSpeech))
    collectConnection()
    loadRepository()
  }

  private fun collectConnection() {
    viewModelScope.launch {
      connection.state.collect { connectionState ->
        _state.update { it.copy(connection = connectionState) }
        when (connectionState) {
          is PicunConnection.State.Ready -> onReady()
          is PicunConnection.State.Reconnecting -> {
            endSession()
            _messages.tryEmit(UiText.Res(R.string.msg_reconnecting, connectionState.attempt))
          }
          is PicunConnection.State.Failed -> {
            endSession()
            _messages.tryEmit(connectionState.message)
          }
          is PicunConnection.State.Disconnected -> endSession()
          else -> Unit
        }
      }
    }
    viewModelScope.launch {
      connection.replies.collect { reply -> handleReply(reply) }
    }
    viewModelScope.launch {
      connection.standardBattery.collect { level -> _state.update { it.copy(standardBattery = level) } }
    }
    viewModelScope.launch {
      systemBattery.level.collect { level -> _state.update { it.copy(systemBattery = level) } }
    }
    viewModelScope.launch {
      connection.analysis.collect { analysis -> _state.update { it.copy(analysis = analysis) } }
    }
    viewModelScope.launch {
      connection.devices.collect { devices ->
        val models = devices.mapNotNull { device -> knownModel(device)?.let { device.address to it } }.toMap()
        _state.update { it.copy(scanDevices = devices, scanModels = models) }
      }
    }
    viewModelScope.launch {
      connection.scanning.collect { scanning -> _state.update { it.copy(scanning = scanning) } }
    }
    viewModelScope.launch {
      connection.log.collect { entry ->
        _state.update { st ->
          val keep = st.log.size.coerceAtMost(MAX_LOG_LINES - 1)
          val next = ArrayList<PicunConnection.LogEntry>(keep + 1)
          next += entry
          next.addAll(st.log.subList(0, keep))
          st.copy(log = next)
        }
      }
    }
  }

  private fun loadRepository() {
    viewModelScope.launch {
      val repo = withContext(Dispatchers.IO) {
        runCatching {
          val text = getApplication<Application>().assets.open("models.json")
            .bufferedReader().use { it.readText() }
          ModelRepository.parse(text)
        }.getOrElse {
          _messages.tryEmit(UiText.Res(R.string.msg_db_failed))
          ModelRepository.empty()
        }
      }
      repository = repo
      _state.update { st ->
        st.copy(
          repositoryLoaded = true,
          scanModels = st.scanDevices.mapNotNull { device -> knownModel(device)?.let { device.address to it } }.toMap(),
        )
      }
      // If a device was selected while the catalogue was loading, resolve it now.
      val current = _state.value
      if (current.activeAddress != null && current.model == null) {
        val model = repository.findByProduct(current.advert?.productType, current.advert?.productNumber)
          ?: repository.findByBluetoothName(current.advertisedName)
        if (model != null) applyModel(model)
      }
    }
  }

  // ------------------------------------------------------------- scanning

  fun startScan() {
    runCatching { connection.startScan() }
      .onFailure { _messages.tryEmit(UiText.Res(R.string.msg_scan_failed, it.message?.let(UiText::Raw) ?: UiText.Res(R.string.msg_permission_denied))) }
  }

  fun stopScan() = connection.stopScan()

  fun knownModel(device: ScanDevice): PicunModel? =
    repository.findByProduct(device.advert?.productType, device.advert?.productNumber)
      ?: repository.findByBluetoothName(device.name)

  fun selectDevice(device: ScanDevice) {
    val model = knownModel(device)
    val family = device.advert?.family ?: model?.family
    val controls = model != null || prefs.experimentalControls(device.address)
    receivedReply = false
    sessionStarted = false
    probeJob?.cancel()
    adaptiveJob?.cancel()

    _state.update {
      it.copy(
        activeAddress = device.address,
        advertisedName = device.name,
        advert = device.advert,
        model = model,
        modelKnown = model != null,
        family = family,
        features = if (model != null) {
          Features.filterForFamily(Features.forModel(model), family ?: Family.A)
        } else {
          Features.unknown(family)
        },
        controlsEnabled = controls,
        protocolDetected = family != null,
        probeFailed = false,
        values = DeviceValues(),
        eqDraft = List(10) { 0 },
        eqBase = List(10) { 0 },
        eqMaster = 0,
        eqBass = 0,
        eqDirty = false,
        customPresets = prefs.customPresets(device.address),
        adaptiveDetecting = false,
        showAdvanced = false,
        showSettings = false,
        sentTransparencyLevel = null,
        transparencyLevelFixed = false,
        sentAncLevel = null,
        requestedHeadTracking = null,
        headTrackingNotApplied = false,
        log = emptyList(),
        demo = false,
      )
    }
    prefs.setLastDevice(device.address, device.name)
    systemBattery.track(device.address, device.name.ifBlank { model?.bluetoothName })
    val advert = device.advert
    when {
      advert != null -> prefs.setLastProduct(advert.productType, advert.productNumber)
      model != null -> prefs.setLastProduct(model.deviceModel, model.deviceNo)
      else -> prefs.clearLastProduct()
    }
    _state.update { it.copy(lastDevice = device.address to device.name) }
    runCatching { connection.connect(device.address) }
      .onFailure { _messages.tryEmit(UiText.Res(R.string.msg_connect_failed, it.message?.let(UiText::Raw) ?: UiText.Res(R.string.msg_permission_denied))) }
  }

  fun connectLast() {
    val last = _state.value.lastDevice ?: return
    val product = prefs.lastProduct()
    val advert = product?.let { (type, number) ->
      AdvertInfo(
        family = if (type == "01") Family.B else Family.A,
        productType = type,
        productNumber = number,
      )
    }
    selectDevice(ScanDevice(last.second, last.first, 0, advert, false))
  }

  fun reconnect() {
    if (_state.value.demo) {
      _messages.tryEmit(UiText.Res(R.string.msg_demo))
      return
    }
    val address = _state.value.activeAddress ?: return
    receivedReply = false
    sessionStarted = false
    _state.update { it.copy(probeFailed = false) }
    runCatching { connection.connect(address) }
      .onFailure { _messages.tryEmit(UiText.Res(R.string.msg_reconnect_failed, it.message?.let(UiText::Raw) ?: UiText.Res(R.string.msg_permission_denied))) }
  }

  fun disconnect() {
    probeJob?.cancel()
    adaptiveJob?.cancel()
    batteryJob?.cancel()
    systemBattery.stop()
    connection.disconnect()
    sessionStarted = false
    _state.update {
      it.copy(
        activeAddress = null,
        advert = null,
        model = null,
        family = null,
        features = emptySet(),
        values = DeviceValues(),
        eqDraft = List(10) { 0 },
        eqBase = List(10) { 0 },
        eqMaster = 0,
        eqBass = 0,
        eqDirty = false,
        protocolDetected = false,
        probeFailed = false,
        adaptiveDetecting = false,
        showAdvanced = false,
        showSettings = false,
        sentTransparencyLevel = null,
        transparencyLevelFixed = false,
        sentAncLevel = null,
        requestedHeadTracking = null,
        headTrackingNotApplied = false,
        demo = false,
      )
    }
  }

  fun setAdvanced(open: Boolean) {
    _state.update { it.copy(showAdvanced = open) }
  }

  fun setSettings(open: Boolean) {
    _state.update { it.copy(showSettings = open) }
  }

  /** Forgets the "last device" shortcut on the scan screen. */
  fun forgetLastDevice() {
    prefs.forgetLastDevice()
    _state.update { it.copy(lastDevice = null) }
    _messages.tryEmit(UiText.Res(R.string.msg_last_forgotten))
  }

  /** Deletes all locally stored app data (presets, last device, preferences). */
  fun clearAllData() {
    prefs.clearAll()
    _state.update {
      it.copy(
        customPresets = emptyList(),
        lastDevice = null,
        autoApplyGameMode = false,
      )
    }
    setEqBassLinked(true)
    _messages.tryEmit(UiText.Res(R.string.msg_data_cleared))
  }

  // ------------------------------------------------------------- session

  /** Transport went away: stop timers and forget transient state that needs a live link. */
  private fun endSession() {
    sessionStarted = false
    receivedReply = false
    probeJob?.cancel()
    adaptiveJob?.cancel()
    batteryJob?.cancel()
    _state.update { it.copy(adaptiveDetecting = false, values = it.values.copy(beeping = false)) }
  }

  private fun onReady() {
    val st = _state.value
    if (st.activeAddress == null) return
    if (probeJob?.isActive == true) return
    if (st.family == null) {
      probeProtocol()
    } else {
      beginSession()
    }
  }

  private fun probeProtocol() {
    probeJob?.cancel()
    _state.update { it.copy(probeFailed = false) }
    _messages.tryEmit(UiText.Res(R.string.status_detecting))
    connection.send(Commands.queryGameMode(Family.A))
    probeJob = viewModelScope.launch {
      delay(1_200)
      if (_state.value.family == null && _state.value.isReady) {
        connection.send(Commands.queryGameMode(Family.B))
        delay(1_400)
        if (_state.value.family == null) {
          _state.update { it.copy(probeFailed = true) }
          _messages.tryEmit(UiText.Res(R.string.msg_detect_failed))
        }
      }
    }
  }

  fun retryDetection() {
    if (!_state.value.isReady) {
      _messages.tryEmit(UiText.Res(R.string.conn_not_connected))
      return
    }
    probeProtocol()
  }

  private fun beginSession() {
    if (sessionStarted) return
    sessionStarted = true
    queryAll()
    startBatteryPolling()
    if (prefs.autoApplyGameMode && _state.value.has(Feature.GAME_MODE)) {
      viewModelScope.launch {
        delay(800)
        if (_state.value.isReady && _state.value.controlsEnabled) {
          val family = _state.value.family ?: return@launch
          connection.send(Commands.setGameMode(family, true), coalesce = true)
          delay(400)
          connection.send(Commands.queryGameMode(family), coalesce = true)
        }
      }
    }
  }

  private fun queryAll() {
    val st = _state.value
    val family = st.family ?: return
    val queries = mutableListOf<ByteArray>()
    if (st.has(Feature.BATTERY)) queries += Commands.queryBattery(family)
    if (st.has(Feature.VOLUME)) queries += Commands.queryVolume(family)
    if (st.has(Feature.GAME_MODE)) queries += Commands.queryGameMode(family)
    if (st.has(Feature.ANC)) queries += Commands.queryNoise(family)
    if (st.has(Feature.EQ)) queries += Commands.queryEq(family)
    if (st.has(Feature.SPATIAL)) queries += Commands.querySpatial(family)
    if (st.has(Feature.LANGUAGE)) queries += Commands.queryLanguage(family)
    if (st.has(Feature.MIC_MODE)) Commands.queryMicMode(family)?.let(queries::add)
    if (st.has(Feature.VOLUME_LIMIT)) Commands.queryVolumeLimit(family)?.let(queries::add)
    if (st.has(Feature.LEAK_MODE)) Commands.queryLeakMode(family)?.let(queries::add)
    if (st.has(Feature.LIGHT)) Commands.queryLight(family)?.let(queries::add)
    if (st.has(Feature.HEATING)) Commands.queryHeating(family)?.let(queries::add)
    if (st.has(Feature.SOMATOSENSORY)) Commands.querySomatosensory(family)?.let(queries::add)
    if (st.has(Feature.HEAD_TRACKING)) Commands.queryHeadTracking(family)?.let(queries::add)
    if (st.has(Feature.TOUCH)) Commands.queryTouchControls(family)?.let(queries::add)
    if (st.has(Feature.WEAR)) Commands.queryWearDetection(family)?.let(queries::add)
    if (st.has(Feature.WINDPROOF)) Commands.queryWindproof(family)?.let(queries::add)
    if (st.has(Feature.LDAC)) Commands.queryLdac(family)?.let(queries::add)
    if (st.has(Feature.BASS_BOOST)) Commands.queryBassBoost(family)?.let(queries::add)
    if (st.has(Feature.SLEEP)) Commands.querySleep(family)?.let(queries::add)
    if (st.has(Feature.WALLPAPER)) Commands.queryWallpaper(family)?.let(queries::add)
    if (st.has(Feature.PLAY_CONTROLS)) queries += Commands.queryPlayState(family)
    queries += Commands.queryName(family)
    // Coalesced: pressing refresh repeatedly must not pile up duplicate queries.
    queries.forEach { connection.send(it, coalesce = true) }
  }

  /**
   * Keeps the battery current, like vendor apps do: the earbuds' own reply,
   * the standard Battery Service and Android's value are refreshed every minute.
   */
  private fun startBatteryPolling() {
    batteryJob?.cancel()
    batteryJob = viewModelScope.launch {
      while (true) {
        delay(BATTERY_POLL_MS)
        val st = _state.value
        val family = st.family ?: continue
        if (!st.isReady || st.demo) continue
        if (st.has(Feature.BATTERY)) connection.send(Commands.queryBattery(family), coalesce = true)
        connection.requestStandardBattery()
        systemBattery.refresh()
      }
    }
  }

  fun refresh() {
    if (_state.value.demo) {
      _messages.tryEmit(UiText.Res(R.string.msg_demo))
      return
    }
    if (!_state.value.isReady) {
      _messages.tryEmit(UiText.Res(R.string.conn_not_connected))
      return
    }
    queryAll()
    connection.requestStandardBattery()
    systemBattery.refresh()
  }

  // ------------------------------------------------------------- replies

  private fun handleReply(reply: Reply) {
    val before = _state.value
    if (!receivedReply) {
      receivedReply = true
      probeJob?.cancel()
      if (before.family != reply.family) {
        adoptFamily(reply.family)
      }
      _state.update { it.copy(protocolDetected = true, probeFailed = false) }
      if (!sessionStarted) beginSession()
      else if (before.family != reply.family) queryAll()
    }

    when (reply.family) {
      Family.A -> handleFamilyA(reply)
      Family.B -> handleFamilyB(reply)
    }
  }

  private fun adoptFamily(family: Family) {
    val st = _state.value
    val features = st.model?.let {
      Features.filterForFamily(Features.forModel(it), family)
    } ?: Features.unknown(family)
    _state.update {
      it.copy(family = family, features = features, protocolDetected = true)
    }
    _messages.tryEmit(UiText.Res(R.string.msg_protocol_family, family.name))
  }

  private fun handleFamilyA(reply: Reply) {
    when (reply.command) {
      "74" -> applyBattery(Replies.battery(reply))
      "78" -> Replies.onOff(reply)?.let { on -> update { it.copy(gameMode = on) } }
      "76" -> applyNoise(Replies.noise(reply))
      "77" -> applyEq(reply)
      "75" -> Replies.volume(reply)?.let { v -> update { it.copy(volume = v) } }
      "79" -> Replies.onOff(reply)?.let { on -> update { it.copy(spatial = on) } }
      "7C" -> Replies.english(reply)?.let { en -> update { it.copy(english = en) } }
      "7A" -> Replies.micMode(reply)?.let { v -> update { it.copy(micMode = v) } }
      "81" -> Replies.volumeLimit(reply)?.let { v -> update { it.copy(volumeLimit = v) } }
      "90" -> Replies.leakMode(reply)?.let { v -> update { it.copy(leakMode = v) } }
      "92" -> Replies.lightMode(reply)?.let { v -> update { it.copy(lightMode = v) } }
      "93" -> Replies.heating(reply)?.let { v -> update { it.copy(heating = v) } }
      "83" -> Replies.onOff(reply)?.let { on -> update { it.copy(somatosensory = on) } }
      // A 0x6F reply acknowledges the find-my-headphones command.
      "6F" -> _messages.tryEmit(UiText.Res(R.string.msg_find_ack))
      // Some firmware acknowledges recentering with its own 0x7E reply.
      "7E" -> _messages.tryEmit(UiText.Res(R.string.msg_recenter_ack))
      "7D" -> Replies.onOff(reply)?.let { on ->
        _state.update { st ->
          val requested = st.requestedHeadTracking
          st.copy(
            values = st.values.copy(headTracking = on),
            requestedHeadTracking = null,
            // Only flag a mismatch for a reply to our own change, not for plain queries.
            headTrackingNotApplied = if (requested != null) requested != on else st.headTrackingNotApplied && !on,
          )
        }
      }
      "98" -> Replies.touchControls(reply)?.let { v -> update { it.copy(touchControls = v) } }
      "99" -> Replies.onOff(reply)?.let { on -> update { it.copy(wearDetection = on) } }
      "9A" -> Replies.onOff(reply)?.let { on -> update { it.copy(windproof = on) } }
      "9B" -> Replies.onOff(reply)?.let { on -> update { it.copy(ldac = on) } }
      "97" -> Replies.onOff(reply)?.let { on -> update { it.copy(bassBoost = on) } }
      "91" -> Replies.onOff(reply)?.let { on -> update { it.copy(sleep = on) } }
      "95" -> if (reply.size >= 2 && reply.u8(0) != 0) update { it.copy(wallpaper = reply.u8(1)) }
      "80" -> Replies.adaptiveLevel(reply)?.let { level ->
        update { it.copy(adaptiveLevel = level) }
        if (level == 2) {
          // The official app shows "detecting" for 10 s, then re-queries the mode.
          startAdaptiveWatch()
        }
      }
      "72" -> Replies.playState(reply)?.let { playing -> update { it.copy(playState = playing) } }
      "71" -> Replies.name(reply)?.let { name ->
        val address = _state.value.activeAddress
        if (address != null) {
          prefs.setLastDevice(address, name)
          systemBattery.track(address, name)
        }
        _state.update {
          it.copy(
            values = it.values.copy(deviceName = name),
            lastDevice = address?.let { addr -> addr to name } ?: it.lastDevice,
          )
        }
      }
    }
  }

  private fun handleFamilyB(reply: Reply) {
    when (reply.command) {
      "010501" -> applyBattery(Replies.battery(reply))
      "010B01" -> Replies.onOff(reply)?.let { on -> update { it.copy(gameMode = on) } }
      "040101" -> applyNoise(Replies.noise(reply))
      "030102" -> applyEq(reply)
      "030208" -> Replies.volume(reply)?.let { v -> update { it.copy(volume = v) } }
      "030101" -> Replies.onOff(reply)?.let { on -> update { it.copy(spatial = on) } }
      "010C01" -> Replies.english(reply)?.let { en -> update { it.copy(english = en) } }
      "030209" -> Replies.playState(reply)?.let { playing -> update { it.copy(playState = playing) } }
      "010101" -> Replies.name(reply)?.let { name ->
        val address = _state.value.activeAddress
        if (address != null) prefs.setLastDevice(address, name)
        _state.update {
          it.copy(
            values = it.values.copy(deviceName = name),
            lastDevice = address?.let { addr -> addr to name } ?: it.lastDevice,
          )
        }
      }
    }
  }

  private inline fun update(transform: (DeviceValues) -> DeviceValues) {
    _state.update { it.copy(values = transform(it.values)) }
  }

  private fun applyBattery(battery: Replies.Battery?) {
    if (battery != null) update { it.copy(battery = battery) }
  }

  private fun applyNoise(noise: Replies.Noise?) {
    if (noise == null) return
    _state.update { st ->
      val fixed = st.transparencyLevelFixed || (
        noise.mode == NoiseMode.TRANSPARENCY && noise.level == 0 && (st.sentTransparencyLevel ?: 0) > 0
      )
      st.copy(values = st.values.copy(noise = noise), transparencyLevelFixed = fixed)
    }
  }

  private fun applyEq(reply: Reply) {
    val eq = Replies.eq(reply, _state.value.model?.isDevicePresetModel == true) ?: return
    _state.update { st ->
      val disabledZeros = !eq.enabled && eq.gains.all { it == 0 }
      val keepLocal = st.eqDirty || disabledZeros || eq.gains == st.eqDraft
      st.copy(
        values = st.values.copy(
          eqEnabled = eq.enabled,
          eqGains = eq.gains,
          eqPresetId = eq.presetId,
        ),
        // A reply that differs from what we would send is an external change (or the
        // first read): adopt it as the new curve and reset the offsets.
        // Disabling EQ is sent as all-zero gains; keep the user's curve for re-enabling.
        eqDraft = if (st.eqDirty || disabledZeros) st.eqDraft else eq.gains,
        eqBase = if (keepLocal) st.eqBase else eq.gains,
        eqMaster = if (keepLocal) st.eqMaster else 0,
        eqBass = if (keepLocal) st.eqBass else 0,
      )
    }
  }

  private fun startAdaptiveWatch() {
    adaptiveJob?.cancel()
    _state.update { it.copy(adaptiveDetecting = true) }
    adaptiveJob = viewModelScope.launch {
      delay(10_000)
      _state.update { it.copy(adaptiveDetecting = false) }
      val family = _state.value.family ?: return@launch
      if (_state.value.isReady) connection.send(Commands.queryNoise(family), coalesce = true)
    }
  }

  // ------------------------------------------------------------- commands

  private fun familyForWrite(): Family? {
    val st = _state.value
    if (st.demo) {
      _messages.tryEmit(UiText.Res(R.string.msg_demo))
      return null
    }
    if (!st.isReady) {
      _messages.tryEmit(UiText.Res(R.string.conn_not_connected))
      return null
    }
    if (!st.controlsEnabled) {
      _messages.tryEmit(UiText.Res(R.string.msg_controls_locked))
      return null
    }
    val family = st.family
    if (family == null) {
      _messages.tryEmit(UiText.Res(R.string.msg_protocol_pending))
      return null
    }
    return family
  }

  private fun sendCommand(cmd: ByteArray?, refresh: ByteArray? = null, refreshDelay: Long = 400) {
    if (cmd == null) {
      _messages.tryEmit(UiText.Res(R.string.msg_unsupported))
      return
    }
    // Settings and queries are idempotent, so identical packets still waiting are merged.
    connection.send(cmd, coalesce = true)
    if (refresh != null) {
      viewModelScope.launch {
        delay(refreshDelay)
        if (_state.value.isReady) connection.send(refresh, coalesce = true)
      }
    }
  }

  fun setGameMode(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setGameMode(family, on), Commands.queryGameMode(family))
  }

  /**
   * Ambient boost runs through Bluetooth audio, whose buffering is the main source of delay.
   * Switching the headphones to their low-latency (game) mode shortens it where supported.
   */
  fun preferLowLatencyForAmbient() {
    val st = _state.value
    if (st.demo || !st.has(Feature.GAME_MODE) || st.values.gameMode == true) return
    if (st.family == null) return
    setGameMode(true)
  }

  fun setNoiseMode(mode: NoiseMode) {
    val family = familyForWrite() ?: return
    val current = _state.value.values.noise
    val level = when (mode) {
      NoiseMode.OFF -> 0
      NoiseMode.ANC ->
        (if (current?.mode == NoiseMode.ANC) current.level.takeIf { it in 1..16 } else null)
          ?: _state.value.sentAncLevel ?: STRONGEST_ANC_LEVEL
      NoiseMode.TRANSPARENCY ->
        if (current?.mode == NoiseMode.TRANSPARENCY) {
          current.level.takeIf { it in listOf(2, 8, 14) } ?: STRONGEST_TRANSPARENCY_LEVEL
        } else {
          STRONGEST_TRANSPARENCY_LEVEL
        }
    }
    val scene = if (family == Family.A && mode == NoiseMode.ANC) (current?.scene ?: 0) else 0
    if (mode == NoiseMode.TRANSPARENCY) {
      // Keep the user's previous choice when the device does not report one.
      val reported = current?.level?.takeIf { current.mode == NoiseMode.TRANSPARENCY && it in listOf(2, 8, 14) }
      val chosen = reported ?: _state.value.sentTransparencyLevel ?: level
      _state.update { it.copy(sentTransparencyLevel = chosen) }
      sendCommand(Commands.setNoise(family, mode, chosen, scene), Commands.queryNoise(family))
      return
    }
    if (mode == NoiseMode.ANC) _state.update { it.copy(sentAncLevel = level) }
    sendCommand(Commands.setNoise(family, mode, level, scene), Commands.queryNoise(family))
  }

  fun setAncLevel(level: Int) {
    val family = familyForWrite() ?: return
    val safe = level.coerceIn(1, 16)
    _state.update { it.copy(sentAncLevel = safe) }
    val scene = if (family == Family.A) (_state.value.values.noise?.scene ?: 0) else 0
    sendCommand(Commands.setNoise(family, NoiseMode.ANC, safe, scene), Commands.queryNoise(family))
  }

  fun setTransparencyLevel(level: Int) {
    val family = familyForWrite() ?: return
    val safe = level.coerceIn(1, 16)
    _state.update { it.copy(sentTransparencyLevel = safe) }
    sendCommand(Commands.setNoise(family, NoiseMode.TRANSPARENCY, safe, 0), Commands.queryNoise(family))
  }

  fun startAdaptiveNoise() {
    val family = familyForWrite() ?: return
    connection.send(Commands.queryAdaptiveNoise(family))
    startAdaptiveWatch()
  }

  fun setEqEnabled(on: Boolean) {
    val family = familyForWrite() ?: return
    val st = _state.value
    _state.update { it.copy(eqDirty = false) }
    // The official app disables EQ by sending flag 0 with all-zero gains.
    val gains = if (on) st.eqDraft.toIntArray() else IntArray(10)
    sendCommand(
      Commands.setEq(family, on, gains),
      Commands.queryEq(family),
    )
  }

  fun updateEqBand(index: Int, gain: Int) {
    if (index !in 0..9) return
    _state.update {
      val base = it.eqBase.toMutableList()
      base[index] = EqLevels.baseFor(index, gain, it.eqMaster, it.eqBass, it.eqBassLinked)
      it.withEq(base = base).copy(eqDirty = true)
    }
  }

  fun applyEq() {
    val family = familyForWrite() ?: return
    val st = _state.value
    _state.update { it.copy(eqDirty = false) }
    sendCommand(
      Commands.setEq(family, st.values.eqEnabled ?: true, st.eqDraft.toIntArray()),
      Commands.queryEq(family),
    )
  }

  fun applyEqPreset(preset: EqPreset) {
    val family = familyForWrite() ?: return
    val gains = preset.normalized().gains
    _state.update { it.withEq(base = gains, master = 0, bass = 0).copy(eqDirty = false) }
    sendCommand(
      Commands.setEq(family, true, gains.toIntArray()),
      Commands.queryEq(family),
    )
  }

  /** Overall level slider: shifts every band (and the bass too while linked). */
  fun setEqMaster(db: Int) {
    _state.update { it.withEq(master = db.coerceIn(EqLevels.MIN, EqLevels.MAX)).copy(eqDirty = true) }
  }

  /** Bass slider; ignored while the bass is linked to the overall level. */
  fun setEqBass(db: Int) {
    if (_state.value.eqBassLinked) return
    _state.update { it.withEq(bass = db.coerceIn(EqLevels.MIN, EqLevels.MAX)).copy(eqDirty = true) }
  }

  fun setEqBassLinked(linked: Boolean) {
    prefs.eqBassLinked = linked
    _state.update { st ->
      // Unlinking starts the bass where the linked bass was, so nothing jumps.
      val bass = if (!linked && st.eqBassLinked) st.eqMaster else st.eqBass
      val next = st.withEq(bass = bass, linked = linked)
      next.copy(eqDirty = st.eqDirty || next.eqDraft != st.eqDraft)
    }
  }

  private fun AppUiState.withEq(
    base: List<Int> = eqBase,
    master: Int = eqMaster,
    bass: Int = eqBass,
    linked: Boolean = eqBassLinked,
  ): AppUiState = copy(
    eqBase = base,
    eqMaster = master,
    eqBass = bass,
    eqBassLinked = linked,
    eqDraft = EqLevels.effective(base, master, bass, linked),
  )

  fun saveCustomPreset(name: String) {
    val address = _state.value.activeAddress ?: return
    val clean = name.trim()
    if (clean.isEmpty()) {
      _messages.tryEmit(UiText.Res(R.string.msg_preset_empty))
      return
    }
    val preset = EqPreset(clean.take(24), _state.value.eqDraft).normalized()
    prefs.saveCustomPreset(address, preset)
    _state.update { it.copy(customPresets = prefs.customPresets(address)) }
    _messages.tryEmit(UiText.Res(R.string.msg_preset_saved, preset.name))
  }

  fun deleteCustomPreset(name: String) {
    val address = _state.value.activeAddress ?: return
    prefs.deleteCustomPreset(address, name)
    _state.update { it.copy(customPresets = prefs.customPresets(address)) }
    _messages.tryEmit(UiText.Res(R.string.msg_preset_deleted, name))
  }

  fun setVolume(value: Int) {
    val family = familyForWrite() ?: return
    sendCommand(
      Commands.setVolume(family, value),
      Commands.queryVolume(family),
      refreshDelay = 300,
    )
  }

  fun setSpatial(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setSpatial(family, on), Commands.querySpatial(family))
  }

  fun setEnglish(english: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setEnglish(family, english), Commands.queryLanguage(family))
  }

  fun setMicMode(mode: Int) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setMicMode(family, mode), Commands.queryMicMode(family))
  }

  fun setVolumeLimit(value: Int) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setVolumeLimit(family, value), Commands.queryVolumeLimit(family))
  }

  fun setLeakMode(mode: Int) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setLeakMode(family, mode), Commands.queryLeakMode(family))
  }

  fun setLightMode(mode: Int) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setLight(family, mode), Commands.queryLight(family))
  }

  fun setHeating(on: Boolean, level: Int = _state.value.values.heating?.level ?: 1) {
    val family = familyForWrite() ?: return
    sendCommand(
      Commands.setHeating(family, on, level.coerceIn(1, 3)),
      Commands.queryHeating(family),
    )
  }

  fun setSomatosensory(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setSomatosensory(family, on), Commands.querySomatosensory(family))
  }

  fun setHeadTracking(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setHeadTracking(family, on), Commands.queryHeadTracking(family))
  }

  /**
   * Spatial audio the way vendor apps present it: off, fixed, or head-tracked.
   * Head tracking only makes sense with spatial audio on, so spatial audio is switched
   * first and head tracking a moment later; both are then read back from the device.
   */
  fun setSpatialMode(mode: Int) {
    val family = familyForWrite() ?: return
    val spatialOn = mode != 0
    val headOn = mode == 2
    val head = Commands.setHeadTracking(family, headOn)
    _state.update { it.copy(requestedHeadTracking = if (head != null) headOn else null, headTrackingNotApplied = false) }
    connection.send(Commands.setSpatial(family, spatialOn), coalesce = true)
    viewModelScope.launch {
      delay(SPATIAL_STEP_MS)
      if (!_state.value.isReady) return@launch
      if (head != null) connection.send(head, coalesce = true)
      delay(SPATIAL_STEP_MS)
      if (!_state.value.isReady) return@launch
      connection.send(Commands.querySpatial(family), coalesce = true)
      Commands.queryHeadTracking(family)?.let { connection.send(it, coalesce = true) }
    }
  }

  fun resetHeadTracking() {
    val family = familyForWrite() ?: return
    val cmd = Commands.resetHeadTracking(family)
    sendCommand(cmd, Commands.queryHeadTracking(family))
    // Recentering has no visible state; confirm that it was sent.
    if (cmd != null) _messages.tryEmit(UiText.Res(R.string.msg_recentered))
  }

  fun setTouchControls(mode: Int) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setTouchControls(family, mode), Commands.queryTouchControls(family))
  }

  fun setWearDetection(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setWearDetection(family, on), Commands.queryWearDetection(family))
  }

  fun setWindproof(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setWindproof(family, on), Commands.queryWindproof(family))
  }

  fun setLdac(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setLdac(family, on), Commands.queryLdac(family))
  }

  fun setBassBoost(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setBassBoost(family, on), Commands.queryBassBoost(family))
  }

  fun setSleep(on: Boolean) {
    val family = familyForWrite() ?: return
    sendCommand(Commands.setSleep(family, on), Commands.querySleep(family))
  }

  /**
   * Find-my-headphones. The protocol has no "is beeping" state, so the UI only shows
   * that the command was sent, for a limited time, and never blocks a retry.
   */
  fun beep(on: Boolean) {
    val family = familyForWrite() ?: return
    connection.send(Commands.beep(family, on))
    beepJob?.cancel()
    update { it.copy(beeping = on) }
    if (on) {
      _messages.tryEmit(UiText.Res(R.string.msg_find_sent))
      beepJob = viewModelScope.launch {
        delay(BEEP_HINT_MS)
        update { it.copy(beeping = false) }
      }
    }
  }

  fun playPause() {
    val family = familyForWrite() ?: return
    val playing = _state.value.values.playState
    connection.send(if (playing == true) Commands.pause(family) else Commands.play(family))
    viewModelScope.launch {
      delay(500)
      if (_state.value.isReady) connection.send(Commands.queryPlayState(family), coalesce = true)
    }
  }

  fun nextTrack() {
    val family = familyForWrite() ?: return
    connection.send(Commands.next(family))
  }

  fun previousTrack() {
    val family = familyForWrite() ?: return
    connection.send(Commands.previous(family))
  }

  fun rename(name: String) {
    val family = familyForWrite() ?: return
    val clean = name.trim()
    if (clean.length !in 1..15) {
      _messages.tryEmit(UiText.Res(R.string.msg_name_length))
      return
    }
    if (clean.any { it.code !in 0x20..0x7E }) {
      _messages.tryEmit(UiText.Res(R.string.msg_name_ascii))
      return
    }
    connection.send(Commands.rename(family, clean))
    _messages.tryEmit(UiText.Res(R.string.msg_rename_sent))
    viewModelScope.launch {
      delay(600)
      if (_state.value.isReady) connection.send(Commands.queryName(family), coalesce = true)
    }
  }

  fun factoryReset() {
    val family = familyForWrite() ?: return
    connection.send(Commands.factoryReset(family))
    _messages.tryEmit(UiText.Res(R.string.msg_reset_sent))
  }

  fun clearPairing() {
    val family = familyForWrite() ?: return
    connection.send(Commands.clearPairing(family))
    _messages.tryEmit(UiText.Res(R.string.msg_pairing_sent))
  }

  fun setAutoApplyGameMode(enabled: Boolean) {
    prefs.autoApplyGameMode = enabled
    _state.update { it.copy(autoApplyGameMode = enabled) }
    if (enabled) {
      _messages.tryEmit(UiText.Res(R.string.msg_auto_game))
    }
  }

  /** Read-only device analysis (services + Device Information). Writes nothing. */
  fun analyzeDevice() {
    if (_state.value.demo) {
      _messages.tryEmit(UiText.Res(R.string.msg_demo))
      return
    }
    if (!_state.value.isReady) {
      _messages.tryEmit(UiText.Res(R.string.conn_not_connected))
      return
    }
    connection.analyzeDevice()
  }

  /** Read-only diagnostics: sends a query even for features the catalogue hides. */
  fun experimentalQuery(cmd: ByteArray?) {
    if (!_state.value.isReady) {
      _messages.tryEmit(UiText.Res(R.string.conn_not_connected))
      return
    }
    if (cmd == null) {
      _messages.tryEmit(UiText.Res(R.string.msg_no_family_b))
      return
    }
    connection.send(cmd)
  }

  /** Ambient boost settings; persisted and applied live by the audio thread. */
  fun setAmbientGain(db: Int) {
    val safe = db.coerceIn(0, AmbientSettings.MAX_GAIN_DB)
    prefs.ambientGainDb = safe
    Ambient.update(Ambient.settings.value.copy(gainDb = safe))
  }

  fun setAmbientSpeech(on: Boolean) {
    prefs.ambientSpeech = on
    Ambient.update(Ambient.settings.value.copy(speech = on))
  }

  /** Lets the UI surface a transient confirmation (e.g. "Log copied"). */
  fun showMessage(text: UiText) {
    _messages.tryEmit(text)
  }

  fun clearLog() {
    _state.update { it.copy(log = emptyList()) }
  }

  fun enableExperimentalControls() {
    val address = _state.value.activeAddress ?: return
    prefs.setExperimentalControls(address, true)
    val family = _state.value.family
    _state.update {
      it.copy(
        controlsEnabled = true,
        features = Features.unknown(family),
      )
    }
    _messages.tryEmit(UiText.Res(R.string.msg_experimental_on))
  }

  /**
   * Debug-only UI preview (`adb shell am start … --ez demo true`).
   * It is compiled into debug builds only; release callers are guarded by
   * BuildConfig.DEBUG. No BLE traffic is sent.
   */
  fun showDemo() {
    viewModelScope.launch {
      var tries = 0
      while (!_state.value.repositoryLoaded && tries < 30) {
        delay(100)
        tries++
      }
      val model = repository.findById(132) ?: repository.models.firstOrNull()
      val gains = listOf(4, 3, 1, 0, -1, 0, 1, 2, 3, 4)
      val values = DeviceValues(
        battery = Replies.Battery(82, 76),
        gameMode = true,
        noise = Replies.Noise(NoiseMode.ANC, scene = 0, level = 14),
        eqEnabled = true,
        eqGains = gains,
        volume = 65,
        spatial = true,
        english = true,
        micMode = 0,
        volumeLimit = 16,
        leakMode = 1,
        lightMode = 2,
        heating = Replies.Heating(on = true, level = 2),
        somatosensory = false,
        headTracking = false,
        touchControls = 2,
        wearDetection = true,
        windproof = false,
        ldac = true,
        bassBoost = true,
        sleep = false,
        wallpaper = 2,
        adaptiveLevel = 2,
        playState = true,
        deviceName = "picun F8 Ultra",
      )
      _state.update {
        it.copy(
          connection = PicunConnection.State.Ready,
          activeAddress = "DEMO",
          advertisedName = "picun F8 Ultra",
          advert = AdvertInfo(Family.A, "0001", "0083"),
          model = model,
          family = Family.A,
          features = Feature.entries.toSet(),
          modelKnown = model != null,
          controlsEnabled = true,
          protocolDetected = true,
          probeFailed = false,
          values = values,
          eqDraft = gains,
          eqBase = gains,
          eqDirty = false,
          customPresets = listOf(EqPreset("My bass", listOf(6, 5, 3, 1, 0, -1, 0, 1, 2, 2))),
          autoApplyGameMode = false,
          adaptiveDetecting = false,
          log = listOf(
            PicunConnection.LogEntry(PicunConnection.LogDirection.RX, "FCFA04740150014B2F"),
            PicunConnection.LogEntry(PicunConnection.LogDirection.TX, "FCFA00741D"),
            PicunConnection.LogEntry(PicunConnection.LogDirection.INFO, "", UiText.Res(R.string.ble_ready)),
          ),
          showAdvanced = false,
        showSettings = false,
        sentTransparencyLevel = null,
        transparencyLevelFixed = false,
        sentAncLevel = null,
        requestedHeadTracking = null,
        headTrackingNotApplied = false,
          demo = true,
        )
      }
    }
  }

  private fun applyModel(model: PicunModel) {
    val st = _state.value
    val family = st.family ?: model.family
    _state.update {
      it.copy(
        model = model,
        modelKnown = true,
        family = family,
        features = Features.filterForFamily(Features.forModel(model), family),
        controlsEnabled = true,
      )
    }
  }

  override fun onCleared() {
    systemBattery.stop()
    connection.close()
    super.onCleared()
  }

  private companion object {
    const val MAX_LOG_LINES = 300
    const val BATTERY_POLL_MS = 60_000L
    const val SPATIAL_STEP_MS = 350L

    /**
     * Defaults when a mode is switched on without a previous choice: the strongest
     * levels the official app itself sends (ANC slider maximum 16, transparency "high" 14).
     */
    const val STRONGEST_ANC_LEVEL = 16
    const val STRONGEST_TRANSPARENCY_LEVEL = 14
    const val BEEP_HINT_MS = 15_000L
  }
}

/** UI helper: 10 band labels from the official app. */
val EqFrequencies = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
