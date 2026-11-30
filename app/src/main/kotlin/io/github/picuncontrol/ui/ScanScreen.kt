package io.github.picuncontrol.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.ChevronRight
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
import io.github.picuncontrol.ble.PicunConnection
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
    bar = { visibility -> GlassTopBar(title = "Picun Control", titleAlpha = visibility) },
  ) {
    item {
      Column(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)) {
        Text("Picun Control", style = MaterialTheme.typography.headlineLarge, color = g.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
          "Direct Bluetooth control for your Picun earbuds.",
          style = MaterialTheme.typography.bodyLarge,
          color = g.textSecondary,
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrivacyPill(Icons.Rounded.PersonOff, "No account", g.indigo)
        PrivacyPill(Icons.Rounded.CloudOff, "Offline", g.teal)
        PrivacyPill(Icons.Rounded.VisibilityOff, "No tracking", g.pink)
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
          title = "Bluetooth permission needed",
          subtitle = if (Build.VERSION.SDK_INT >= 31) {
            "Allow “Nearby devices” so the app can find and connect to your earbuds."
          } else {
            "Android 11 and older require location access for Bluetooth scans. The app never reads or stores your location."
          },
          icon = Icons.Rounded.Shield,
          iconColor = g.orange,
          tint = g.orange.copy(alpha = 0.10f),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("Allow", onClick = { permissionLauncher.launch(permissions) }, modifier = Modifier.weight(1f))
            GlassButton(
              "App settings",
              onClick = {
                context.startActivity(
                  Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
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
          title = "Bluetooth is off",
          subtitle = "Turn it on to look for your earbuds.",
          icon = Icons.Rounded.BluetoothDisabled,
          iconColor = g.blue,
          tint = g.blue.copy(alpha = 0.08f),
        ) {
          GlassButton(
            "Turn on Bluetooth",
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
              Text("Last device", style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
              Text(
                last.second.ifBlank { last.first },
                style = MaterialTheme.typography.titleMedium,
                color = g.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(last.first, style = MaterialTheme.typography.labelMedium, color = g.textTertiary)
            }
            GlassButton("Connect", onClick = vm::connectLast, compact = true)
          }
        }
      }
    }

    if (state.scanDevices.isNotEmpty()) {
      item { SectionHeader("Nearby devices") }
      item {
        GlassPanel(contentPadding = PaddingValues(vertical = 6.dp), verticalSpacing = 0.dp) {
          state.scanDevices.forEachIndexed { index, device ->
            DeviceRow(
              device = device,
              modelLabel = state.scanLabels[device.address],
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
          Text("Nothing found yet", style = MaterialTheme.typography.titleMedium, color = g.textPrimary)
          InfoText(
            "Make sure the earbuds are switched on, nearby and not connected to another phone." +
              if (Build.VERSION.SDK_INT < 31) " On Android 11 and older, Location must also be switched on for scans." else "",
          )
        }
      }
    }

    item {
      InfoText(
        "This app only talks to devices that expose the Picun control service or advertise as Picun. " +
          "It bundles the public model catalogue, so it never needs the network.",
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
      )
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
          if (scanning) "Searching…" else "Find your earbuds",
          style = MaterialTheme.typography.titleLarge,
          color = g.textPrimary,
        )
        Text(
          when {
            scanning && found > 0 -> "$found found so far"
            scanning -> "Keep the earbuds close and switched on."
            else -> "Scans for Picun devices nearby."
          },
          style = MaterialTheme.typography.bodySmall,
          color = g.textSecondary,
        )
      }
    }
    run {
      if (scanning) {
        GlassButton(
          "Stop scanning",
          onClick = onStop,
          style = GlassButtonStyle.Tinted,
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        GlassButton(
          "Scan for earbuds",
          onClick = onScan,
          icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun DeviceRow(device: PicunConnection.ScanDevice, modelLabel: String?, onClick: () -> Unit) {
  val g = Glass.colors
  val advert = device.advert
  val subtitle = when {
    modelLabel != null -> modelLabel
    advert != null -> "Family ${advert.family.name} · ${advert.productType}/${advert.productNumber}"
    else -> "Picun-compatible device"
  }
  Row(
    Modifier
      .fillMaxWidth()
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconBadge(Icons.Rounded.Earbuds, if (modelLabel != null) g.accent else g.teal, size = 40.dp)
    Spacer(Modifier.width(16.dp))
    Column(Modifier.weight(1f)) {
      Text(
        device.name.trim().ifBlank { device.address },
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
    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = g.textTertiary)
  }
}
