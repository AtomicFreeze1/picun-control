package io.github.picuncontrol.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.picuncontrol.ble.PicunConnection
import io.github.picuncontrol.model.Feature
import io.github.picuncontrol.ui.theme.Glass

@Composable
fun DeviceScreen(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  var menuOpen by remember { mutableStateOf(false) }
  var renameOpen by rememberSaveable { mutableStateOf(false) }
  var aboutOpen by rememberSaveable { mutableStateOf(false) }
  var resetOpen by rememberSaveable { mutableStateOf(false) }
  var pairingOpen by rememberSaveable { mutableStateOf(false) }
  val canWrite = state.controlsEnabled && state.isReady
  val tiles = quickTiles(state, vm)

  val listState = rememberLazyListState()
  GlassScreen(
    listState = listState,
    bar = {
      GlassTopBar(
        title = state.title,
        subtitle = state.model?.let { "${it.deviceModel}/${it.deviceNo}" }
          ?: "Unknown model",
        leading = {
          GlassIconButton(
            Icons.AutoMirrored.Rounded.ArrowBackIos,
            contentDescription = "Disconnect and go back",
            onClick = vm::disconnect,
            iconOffsetX = 3.dp,
          )
        },
        actions = {
          GlassIconButton(
            Icons.Rounded.Refresh,
            contentDescription = "Refresh all settings",
            onClick = vm::refresh,
            enabled = state.isReady,
          )
          Box {
            GlassIconButton(Icons.Rounded.MoreHoriz, contentDescription = "More", onClick = { menuOpen = true })
            DropdownMenu(
              expanded = menuOpen,
              onDismissRequest = { menuOpen = false },
              shape = RoundedCornerShape(18.dp),
              containerColor = g.dialog,
            ) {
              MenuItem("Diagnostics & raw log", Icons.Rounded.BugReport) {
                menuOpen = false
                vm.setAdvanced(true)
              }
              MenuItem("Rename earbuds", Icons.Rounded.Edit, enabled = canWrite) {
                menuOpen = false
                renameOpen = true
              }
              MenuItem("About & privacy", Icons.Rounded.Info) {
                menuOpen = false
                aboutOpen = true
              }
              HorizontalDivider(color = g.separator)
              MenuItem("Disconnect", Icons.Rounded.LinkOff, color = g.red) {
                menuOpen = false
                vm.disconnect()
              }
            }
          }
        },
      )
    },
  ) {
    if (!state.isReady) {
      item(key = "banner") { ConnectionBanner(state.connection, vm::reconnect) }
    }

    item(key = "hero") { HeroCard(state, vm) }

    if (!state.modelKnown) {
      item(key = "unknown") { UnknownModelCard(state, vm) }
    }

    if (tiles.isNotEmpty()) {
      item(key = "tiles") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SectionHeader("Quick controls")
          tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              row.forEach { tile ->
                QuickTile(
                  title = tile.title,
                  icon = tile.icon,
                  checked = tile.checked,
                  accent = tile.color,
                  enabled = canWrite,
                  onToggle = tile.onToggle,
                  modifier = Modifier.weight(1f),
                )
              }
              if (row.size == 1) Spacer(Modifier.weight(1f))
            }
          }
          InfoText(
            "Tiles show what the earbuds report, not what was tapped. " +
              "Low latency is confirmed on the ANC-05Max.",
            modifier = Modifier.padding(horizontal = 6.dp),
          )
        }
      }
    }

    if (state.has(Feature.ANC)) item(key = "noise") { NoiseCard(state, vm) }
    if (state.has(Feature.EQ)) item(key = "eq") { EqCard(state, vm) }
    if (state.has(Feature.VOLUME)) item(key = "volume") { VolumeCard(state, vm) }
    if (state.has(Feature.PLAY_CONTROLS)) item(key = "playback") { PlaybackCard(state, vm) }
    if (state.has(Feature.FIND_MY_BUDS)) item(key = "find") { FindCard(state, vm) }
    if (state.has(Feature.LANGUAGE)) item(key = "language") { LanguageCard(state, vm) }
    if (state.has(Feature.MIC_MODE)) item(key = "mic") { MicModeCard(state, vm) }
    if (state.has(Feature.VOLUME_LIMIT)) item(key = "limit") { VolumeLimitCard(state, vm) }
    if (state.has(Feature.LEAK_MODE)) item(key = "leak") { LeakModeCard(state, vm) }
    if (state.has(Feature.LIGHT)) item(key = "light") { LightCard(state, vm) }
    if (state.has(Feature.HEATING)) item(key = "heating") { HeatingCard(state, vm) }
    if (state.has(Feature.HEAD_TRACKING)) item(key = "head") { HeadTrackingCard(state, vm) }
    if (state.has(Feature.TOUCH)) item(key = "touch") { TouchCard(state, vm) }

    item(key = "settings") { SettingsCard(state, vm, onRename = { renameOpen = true }) }
    if (state.model != null) item(key = "model") { ModelInfoCard(state) }

    item(key = "danger") {
      SectionCard(
        title = "Danger zone",
        subtitle = "These commands change or erase the earbuds' own settings.",
        icon = Icons.Rounded.WarningAmber,
        iconColor = g.red,
        tint = g.red.copy(alpha = 0.07f),
      ) {
        GlassButton(
          "Clear pairing records",
          onClick = { pairingOpen = true },
          enabled = canWrite,
          style = GlassButtonStyle.Destructive,
          modifier = Modifier.fillMaxWidth(),
        )
        GlassButton(
          "Factory reset",
          onClick = { resetOpen = true },
          enabled = canWrite,
          style = GlassButtonStyle.Destructive,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    item(key = "footer") {
      InfoText(
        "Picun Control is unofficial and not affiliated with Picun. " +
          "No account, no network permission, no analytics.",
        modifier = Modifier.padding(horizontal = 6.dp),
      )
    }
  }

  if (renameOpen) {
    RenameDialog(
      currentName = state.title,
      onDismiss = { renameOpen = false },
      onConfirm = {
        vm.rename(it)
        renameOpen = false
      },
    )
  }

  if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })

  if (resetOpen) {
    GlassAlert(
      title = "Factory reset the earbuds?",
      onDismiss = { resetOpen = false },
      confirmLabel = "Reset",
      destructive = true,
      onConfirm = {
        vm.factoryReset()
        resetOpen = false
      },
    ) {
      Text(
        "This sends the official factory-reset command. Pairings, EQ and all stored settings on " +
          "the earbuds will be erased, and the current Bluetooth connection may drop. " +
          "The app cannot undo this.",
      )
    }
  }

  if (pairingOpen) {
    GlassAlert(
      title = "Clear pairing records?",
      onDismiss = { pairingOpen = false },
      confirmLabel = "Clear pairings",
      destructive = true,
      onConfirm = {
        vm.clearPairing()
        pairingOpen = false
      },
    ) {
      Text(
        "This unpairs known phones from the earbuds and may drop the current connection. " +
          "You will need to pair again in Android's Bluetooth settings. The app cannot undo this.",
      )
    }
  }
}

@Composable
private fun MenuItem(
  text: String,
  icon: ImageVector,
  enabled: Boolean = true,
  color: Color = Glass.colors.textPrimary,
  onClick: () -> Unit,
) {
  val g = Glass.colors
  DropdownMenuItem(
    text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = if (enabled) color else g.textTertiary) },
    leadingIcon = { Icon(icon, contentDescription = null, tint = if (enabled) color else g.textTertiary) },
    enabled = enabled,
    onClick = onClick,
  )
}

private class TileSpec(
  val title: String,
  val icon: ImageVector,
  val color: Color,
  val checked: Boolean?,
  val onToggle: (Boolean) -> Unit,
)

@Composable
private fun quickTiles(state: AppUiState, vm: AppViewModel): List<TileSpec> {
  val g = Glass.colors
  val v = state.values
  return buildList {
    if (state.has(Feature.GAME_MODE)) add(TileSpec("Low latency", Icons.Rounded.SportsEsports, g.green, v.gameMode, vm::setGameMode))
    if (state.has(Feature.SPATIAL)) add(TileSpec("Spatial audio", Icons.Rounded.SurroundSound, g.blue, v.spatial, vm::setSpatial))
    if (state.has(Feature.BASS_BOOST)) add(TileSpec("Bass boost", Icons.Rounded.GraphicEq, g.pink, v.bassBoost, vm::setBassBoost))
    if (state.has(Feature.LDAC)) add(TileSpec("LDAC", Icons.Rounded.HighQuality, g.purple, v.ldac, vm::setLdac))
    if (state.has(Feature.WEAR)) add(TileSpec("Wear detection", Icons.Rounded.Hearing, g.teal, v.wearDetection, vm::setWearDetection))
    if (state.has(Feature.WINDPROOF)) add(TileSpec("Wind reduction", Icons.Rounded.Air, g.mint, v.windproof, vm::setWindproof))
    if (state.has(Feature.SOMATOSENSORY)) add(TileSpec("Motion control", Icons.Rounded.Gesture, g.orange, v.somatosensory, vm::setSomatosensory))
    if (state.has(Feature.SLEEP)) add(TileSpec("Sleep mode", Icons.Rounded.Bedtime, g.indigo, v.sleep, vm::setSleep))
  }
}

@Composable
private fun HeroCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  GlassPanel(contentPadding = PaddingValues(22.dp), verticalSpacing = 18.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(Brush.linearGradient(listOf(g.accent.lighten(0.3f), g.indigo, g.purple))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.Earbuds, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
      }
      Spacer(Modifier.width(16.dp))
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          state.title,
          style = MaterialTheme.typography.headlineSmall,
          color = g.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          state.model?.let { "${it.name} · ${it.deviceModel}/${it.deviceNo}" }
            ?: "Unknown model · ${state.advert?.productType ?: "?"}/${state.advert?.productNumber ?: "?"}",
          style = MaterialTheme.typography.bodySmall,
          color = g.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val (text, color, busy) = statusOf(state)
      StatusPill(text, color, busy)
      if (!state.controlsEnabled) StatusPill("Read-only", g.orange)
      if (state.demo) StatusPill("Demo", g.purple)
    }

    BatterySummary(state.values.battery)

    if (state.isReady && state.family == null) {
      GlassButton(
        if (state.probeFailed) "Retry protocol detection" else "Detecting… tap to retry",
        onClick = vm::retryDetection,
        style = GlassButtonStyle.Tinted,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun statusOf(state: AppUiState): Triple<String, Color, Boolean> {
  val g = Glass.colors
  return when (val c = state.connection) {
    is PicunConnection.State.Ready -> when {
      state.family != null -> Triple("Connected · Family ${state.family.name}", g.green, false)
      state.probeFailed -> Triple("Protocol not detected", g.orange, false)
      else -> Triple("Detecting protocol…", g.accent, true)
    }
    is PicunConnection.State.Connecting -> Triple("Connecting…", g.accent, true)
    is PicunConnection.State.Discovering -> Triple("Setting up…", g.accent, true)
    is PicunConnection.State.Reconnecting -> Triple("Reconnecting (${c.attempt})…", g.orange, true)
    is PicunConnection.State.Disconnected, is PicunConnection.State.Failed -> Triple("Offline", g.red, false)
    is PicunConnection.State.Idle -> Triple("Not connected", g.textTertiary, false)
  }
}

@Composable
private fun UnknownModelCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  SectionCard(
    title = "Unrecognized model",
    subtitle = "Product ${state.advert?.productType ?: "?"}/${state.advert?.productNumber ?: "?"}",
    icon = Icons.Rounded.Science,
    iconColor = g.orange,
    tint = g.orange.copy(alpha = 0.08f),
  ) {
    Text(
      if (state.controlsEnabled) {
        "Experimental controls are enabled for this device. The app is using the common control set; " +
          "some commands may do nothing or behave differently on this model."
      } else {
        "This model is not in the bundled catalogue, so the app stays read-only until you opt in. " +
          "Queries are safe and show what the earbuds report."
      },
      style = MaterialTheme.typography.bodyMedium,
      color = g.textPrimary,
    )
    if (!state.controlsEnabled) {
      GlassButton(
        "Enable experimental controls",
        onClick = vm::enableExperimentalControls,
        enabled = state.family != null,
        style = GlassButtonStyle.Tinted,
        accent = g.orange,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    InfoText("Open Diagnostics to see every reply and help map this model.")
  }
}

@Composable
private fun SettingsCard(state: AppUiState, vm: AppViewModel, onRename: () -> Unit) {
  SectionCard(
    title = "Device settings",
    subtitle = "Local preferences and persistent earbud settings.",
    icon = Icons.Rounded.Tune,
    iconColor = Color(0xFF8E8E93),
  ) {
    if (state.has(Feature.GAME_MODE)) {
      SwitchRow(
        title = "Re-apply low latency on connect",
        description = "Off by default: it is not confirmed whether the earbuds remember game mode " +
          "after a power cycle.",
        checked = state.autoApplyGameMode,
        onCheckedChange = vm::setAutoApplyGameMode,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassButton(
        "Rename",
        onClick = onRename,
        enabled = state.isReady && state.controlsEnabled,
        style = GlassButtonStyle.Glass,
        icon = Icons.Rounded.Edit,
        modifier = Modifier.weight(1f),
      )
      GlassButton(
        "Disconnect",
        onClick = vm::disconnect,
        enabled = state.activeAddress != null,
        style = GlassButtonStyle.Glass,
        icon = Icons.Rounded.LinkOff,
        modifier = Modifier.weight(1f),
      )
    }
    InfoText(
      "Android's own Bluetooth settings still control pairing. This app never unpairs unless you ask it to.",
      modifier = Modifier.padding(top = 2.dp),
    )
  }
}

@Composable
private fun ModelInfoCard(state: AppUiState) {
  val g = Glass.colors
  val model = state.model ?: return
  SectionCard(
    title = "Model details",
    subtitle = model.category.ifBlank { null },
    icon = Icons.Rounded.Inventory2,
    iconColor = g.teal,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
      DetailValue("Catalogue ID", "${model.id}")
      DetailValue("Product", "${model.deviceModel}/${model.deviceNo}")
      DetailValue("Status", if (model.isDelisted) "Delisted" else "Listed")
    }
    if (model.bluetoothName.isNotBlank()) {
      InfoText("Advertised as “${model.bluetoothName}”")
    }
    if (model.isDelisted) {
      InfoText(
        "Picun removed this model from its own app catalogue, which is why the official app " +
          "no longer shows it. The BLE protocol still works.",
      )
    }
    InfoText("Model data is bundled from Picun's public catalogue (2026-11-12). No network is used at runtime.")
  }
}

@Composable
private fun RenameDialog(currentName: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
  val g = Glass.colors
  var name by rememberSaveable { mutableStateOf(currentName.take(15)) }
  val valid = name.trim().length in 1..15 && name.trim().all { it.code in 0x20..0x7E }
  GlassAlert(
    title = "Rename earbuds",
    onDismiss = onDismiss,
    confirmLabel = "Rename",
    confirmEnabled = valid,
    onConfirm = { onConfirm(name) },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        "This is written to the earbuds and survives restarts. Use 1–15 plain ASCII characters. " +
          "The connection may drop while the name is applied.",
        style = MaterialTheme.typography.bodySmall,
      )
      OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(15) },
        label = { Text("Bluetooth name") },
        singleLine = true,
        isError = name.isNotEmpty() && !valid,
        supportingText = { Text("${name.length}/15") },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = g.accent,
          unfocusedBorderColor = g.separator,
          cursorColor = g.accent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
      )
    }
  }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
  val g = Glass.colors
  GlassAlert(
    title = "Picun Control",
    onDismiss = onDismiss,
    confirmLabel = "Close",
    onConfirm = onDismiss,
    dismissLabel = null,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        "Unofficial, offline control app for Picun earbuds.",
        style = MaterialTheme.typography.titleSmall,
        color = g.textPrimary,
      )
      Text("• No internet permission\n• No account or login\n• No location permission on Android 12+\n• No analytics or ads")
      Text(
        "The BLE protocol was reverse-engineered from the official app and this project's " +
          "documentation. Some features are still unverified on hardware.",
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        "Not affiliated with Picun. “Picun” is used only to describe compatibility.",
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}
