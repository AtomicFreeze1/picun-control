package io.github.picuncontrol.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import io.github.picuncontrol.update.Updater
import io.github.picuncontrol.update.UpdateState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.picuncontrol.R
import io.github.picuncontrol.model.DisplayName
import io.github.picuncontrol.ble.PicunConnection
import io.github.picuncontrol.model.PicunModel
import io.github.picuncontrol.ui.theme.Glass

@Composable
fun ScanScreen(state: AppUiState, vm: AppViewModel) {
  val context = LocalContext.current
  val g = Glass.colors
  val adapter = remember(context) {
    context.getSystemService(BluetoothManager::class.java)?.adapter
  }
  val permissions = remember {
    if (Build.VERSION.SDK_INT >= 31) {
      arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
      arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
  }
  var permissionDenied by rememberSaveable { mutableStateOf(false) }
  var bluetoothDenied by rememberSaveable { mutableStateOf(false) }
  var hasScanned by rememberSaveable { mutableStateOf(false) }

  fun hasPermissions(): Boolean = permissions.all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
  }

  fun bluetoothOn(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

  val enableBluetooth = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult(),
  ) {
    if (bluetoothOn()) {
      bluetoothDenied = false
      hasScanned = true
      vm.startScan()
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions(),
  ) { result ->
    if (result.isNotEmpty() && result.values.all { it }) {
      permissionDenied = false
      if (bluetoothOn()) {
        hasScanned = true
        vm.startScan()
      } else {
        bluetoothDenied = true
      }
    } else {
      permissionDenied = true
    }
  }

  fun scanNow() {
    hasScanned = true
    when {
      // Ask right away instead of first showing a card that asks the user to tap again.
      !hasPermissions() -> permissionLauncher.launch(permissions)
      !bluetoothOn() -> bluetoothDenied = true
      else -> {
        permissionDenied = false
        bluetoothDenied = false
        vm.startScan()
      }
    }
  }

  LaunchedEffect(Unit) {
    if (hasPermissions()) {
      if (bluetoothOn()) {
        if (state.scanDevices.isEmpty() && !state.scanning) {
          hasScanned = true
          vm.startScan()
        }
      } else {
        bluetoothDenied = true
      }
    }
  }

  val listState = rememberLazyListState()
  GlassScreen(
    listState = listState,
    barAlwaysVisible = false,
    bar = { visibility -> GlassTopBar(title = stringResource(R.string.app_name), titleAlpha = visibility) },
  ) {
    item {
      Column(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, color = g.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
          stringResource(R.string.scan_tagline),
          style = MaterialTheme.typography.bodyLarge,
          color = g.textSecondary,
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrivacyPill(Icons.Rounded.PersonOff, stringResource(R.string.privacy_no_account), g.indigo)
        PrivacyPill(Icons.Rounded.CloudOff, stringResource(if (Updater.supported) R.string.privacy_no_cloud else R.string.privacy_offline), g.teal)
        PrivacyPill(Icons.Rounded.VisibilityOff, stringResource(R.string.privacy_no_tracking), g.pink)
      }
    }

    item {
      ScanHero(
        scanning = state.scanning,
        found = state.scanDevices.size,
        onScan = ::scanNow,
        onStop = vm::stopScan,
      )
    }

    if (permissionDenied) {
      item {
        SectionCard(
          title = stringResource(R.string.perm_title),
          subtitle = if (Build.VERSION.SDK_INT >= 31) {
            stringResource(R.string.perm_body_nearby)
          } else {
            stringResource(R.string.perm_body_location)
          },
          icon = Icons.Rounded.Shield,
          iconColor = g.orange,
          tint = g.orange.copy(alpha = 0.10f),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(stringResource(R.string.action_allow), onClick = { permissionLauncher.launch(permissions) }, modifier = Modifier.weight(1f))
            GlassButton(
              stringResource(R.string.action_app_settings),
              onClick = {
                context.startActivity(
                  Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri(),
                  ),
                )
              },
              style = GlassButtonStyle.Glass,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    if (bluetoothDenied) {
      item {
        SectionCard(
          title = stringResource(R.string.bt_off_title),
          subtitle = stringResource(R.string.bt_off_body),
          icon = Icons.Rounded.BluetoothDisabled,
          iconColor = g.blue,
          tint = g.blue.copy(alpha = 0.08f),
        ) {
          GlassButton(
            stringResource(R.string.action_turn_on_bt),
            onClick = {
              runCatching { enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                .onFailure { permissionLauncher.launch(permissions) }
            },
            icon = Icons.Rounded.Bluetooth,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    val last = state.lastDevice
    if (last != null && !state.scanning) {
      item {
        GlassPanel(contentPadding = PaddingValues(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.History, g.purple, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
              Text(stringResource(R.string.last_device), style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
              Text(
                DisplayName.pretty(last.second).ifBlank { last.first },
                style = MaterialTheme.typography.titleMedium,
                color = g.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(last.first, style = MaterialTheme.typography.labelMedium, color = g.textTertiary)
            }
            GlassButton(stringResource(R.string.action_connect), onClick = vm::connectLast, compact = true)
          }
        }
      }
    }

    if (state.scanDevices.isNotEmpty()) {
      item { SectionHeader(stringResource(R.string.nearby_devices)) }
      item {
        GlassPanel(contentPadding = PaddingValues(vertical = 6.dp), verticalSpacing = 0.dp) {
          state.scanDevices.forEachIndexed { index, device ->
            DeviceRow(
              device = device,
              model = state.scanModels[device.address],
              onClick = { vm.selectDevice(device) },
            )
            if (index != state.scanDevices.lastIndex) {
              Box(
                Modifier
                  .padding(start = 72.dp)
                  .fillMaxWidth()
                  .height(0.5.dp)
                  .background(g.separator),
              )
            }
          }
        }
      }
    } else if (!state.scanning && hasScanned) {
      item {
        GlassPanel {
          Text(stringResource(R.string.nothing_found_title), style = MaterialTheme.typography.titleMedium, color = g.textPrimary)
          InfoText(stringResource(R.string.nothing_found_body))
          if (Build.VERSION.SDK_INT < 31) InfoText(stringResource(R.string.nothing_found_location))
        }
      }
    }

    item {
      InfoText(
        stringResource(if (Updater.supported) R.string.scan_footer_updates else R.string.scan_footer),
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
      )
    }

    // GitHub build only: manual update check without connecting headphones first.
    if (Updater.supported) {
      item(key = "update") { ScanUpdateRow() }
    }
  }
}

@Composable
private fun PrivacyPill(icon: ImageVector, text: String, color: Color) {
  val g = Glass.colors
  Row(
    Modifier
      .glass(g, GlassShapes.capsule)
      .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, color = g.textPrimary, maxLines = 1)
  }
}

@Composable
private fun ScanHero(scanning: Boolean, found: Int, onScan: () -> Unit, onStop: () -> Unit) {
  val g = Glass.colors
  GlassPanel(contentPadding = PaddingValues(22.dp), verticalSpacing = 18.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      RadarPulse(active = scanning, color = g.accent, modifier = Modifier.size(84.dp)) {
        Box(
          Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(g.accent.lighten(0.25f), g.indigo))),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.Earbuds, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
      }
      Spacer(Modifier.width(16.dp))
      Column(Modifier.weight(1f)) {
        Text(
          if (scanning) stringResource(R.string.scan_searching) else stringResource(R.string.scan_find_title),
          style = MaterialTheme.typography.titleLarge,
          color = g.textPrimary,
        )
        Text(
          when {
            scanning && found > 0 -> pluralStringResource(R.plurals.scan_found, found, found)
            scanning -> stringResource(R.string.scan_keep_close)
            else -> stringResource(R.string.scan_hint)
          },
          style = MaterialTheme.typography.bodySmall,
          color = g.textSecondary,
        )
      }
    }
    run {
      if (scanning) {
        GlassButton(
          stringResource(R.string.action_stop_scan),
          onClick = onStop,
          style = GlassButtonStyle.Tinted,
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        GlassButton(
          stringResource(R.string.action_scan),
          onClick = onScan,
          icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun DeviceRow(device: PicunConnection.ScanDevice, model: PicunModel?, onClick: () -> Unit) {
  val g = Glass.colors
  val advert = device.advert
  val subtitle = when {
    model != null -> stringResource(R.string.scan_model_family, DisplayName.pretty(model.name), model.family.name)
    advert != null -> stringResource(R.string.device_family_product, advert.family.name, advert.productType, advert.productNumber)
    else -> stringResource(R.string.device_compatible)
  }
  Row(
    Modifier
      .fillMaxWidth()
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconBadge(Icons.Rounded.Earbuds, if (model != null) g.accent else g.teal, size = 40.dp)
    Spacer(Modifier.width(16.dp))
    Column(Modifier.weight(1f)) {
      Text(
        DisplayName.pretty(device.name).ifBlank { stringResource(R.string.default_device_name) },
        style = MaterialTheme.typography.bodyLarge,
        color = g.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = g.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(device.address, style = MaterialTheme.typography.labelSmall, color = g.textTertiary)
    }
    SignalBars(device.rssi)
    Spacer(Modifier.width(8.dp))
    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null, tint = g.textTertiary)
  }
}

@Composable
private fun ScanUpdateRow() {
  val context = LocalContext.current
  val update by Updater.state.collectAsStateWithLifecycle()
  val available = update is UpdateState.Available
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    GlassButton(
      text = stringResource(if (available) R.string.update_install else R.string.update_check),
      onClick = {
        if (available) {
          Updater.install(context)
        } else {
          Updater.check(context, manual = true)
        }
      },
      style = GlassButtonStyle.Glass,
      icon = Icons.Rounded.SystemUpdate,
      modifier = Modifier.fillMaxWidth(),
    )
    InfoText(updateStatusText(update), modifier = Modifier.padding(horizontal = 6.dp))
  }
}
