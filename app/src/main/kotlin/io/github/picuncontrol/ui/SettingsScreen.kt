package io.github.picuncontrol.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.BugReport
import io.github.picuncontrol.update.Updater
import io.github.picuncontrol.update.UpdateState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.picuncontrol.BuildConfig
import io.github.picuncontrol.R
import io.github.picuncontrol.model.DisplayName
import io.github.picuncontrol.model.Feature
import io.github.picuncontrol.ui.theme.Glass

/**
 * Device and app settings, grouped like vendor apps do: the device itself,
 * its controls, app behaviour, data stored on the phone, reset, and info.
 * Everything here exists exactly once in the app.
 */
@Composable
fun SettingsScreen(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val context = LocalContext.current
  var renameOpen by rememberSaveable { mutableStateOf(false) }
  var aboutOpen by rememberSaveable { mutableStateOf(false) }
  var resetOpen by rememberSaveable { mutableStateOf(false) }
  var pairingOpen by rememberSaveable { mutableStateOf(false) }
  var clearDataOpen by rememberSaveable { mutableStateOf(false) }
  val canWrite = state.controlsEnabled && state.isReady
  val unknown = stringResource(R.string.unknown_value)

  GlassScreen(
    listState = rememberLazyListState(),
    bar = {
      GlassTopBar(
        title = stringResource(R.string.menu_settings),
        subtitle = state.displayTitle(),
        leading = {
          GlassIconButton(
            Icons.AutoMirrored.Rounded.ArrowBackIos,
            contentDescription = stringResource(R.string.cd_back),
            onClick = { vm.setSettings(false) },
            iconOffsetX = 3.dp,
          )
        },
      )
    },
  ) {
    // ------------------------------------------------------------ device
    item(key = "device") {
      SettingsGroup(stringResource(R.string.group_device)) {
        SettingsRow(
          icon = Icons.Rounded.Edit,
          iconColor = g.blue,
          title = stringResource(R.string.row_name),
          value = state.displayTitle(),
          enabled = canWrite,
          onClick = { renameOpen = true },
        )
        // The model only gets its own row when it differs from the device name.
        val title = state.displayTitle()
        val modelName = state.model?.name?.let(DisplayName::pretty) ?: stringResource(R.string.unknown_model)
        if (!modelName.equals(title, ignoreCase = true)) {
          RowDivider()
          SettingsRow(title = stringResource(R.string.row_model), value = modelName)
        }
        RowDivider()
        SettingsRow(
          title = stringResource(R.string.model_product),
          value = state.model?.let { "${it.deviceModel}/${it.deviceNo}" }
            ?: "${state.advert?.productType ?: "?"}/${state.advert?.productNumber ?: "?"}",
          ltrValue = true,
        )
        RowDivider()
        SettingsRow(
          title = stringResource(R.string.row_protocol),
          value = state.family?.let { stringResource(R.string.protocol_family, it.name) } ?: unknown,
        )
        RowDivider()
        SettingsRow(
          title = stringResource(R.string.row_address),
          value = state.activeAddress ?: unknown,
          ltrValue = true,
        )
        val model = state.model
        if (model != null) {
          RowDivider()
          SettingsRow(title = stringResource(R.string.model_catalogue_id), value = "${model.id}", ltrValue = true)
          RowDivider()
          SettingsRow(
            title = stringResource(R.string.model_status),
            value = stringResource(if (model.isDelisted) R.string.model_delisted else R.string.model_listed),
          )
        }
      }
      val model = state.model
      if (model != null) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          val title = state.displayTitle()
          if (model.bluetoothName.isNotBlank() && !DisplayName.pretty(model.bluetoothName).equals(title, ignoreCase = true)) {
            InfoText(stringResource(R.string.model_advertised_as, model.bluetoothName))
          }
          if (model.isDelisted) InfoText(stringResource(R.string.model_delisted_info))
          InfoText(stringResource(R.string.model_data_info))
        }
      }
    }

    // ------------------------------------------------------------ device controls
    val hasControls = state.has(Feature.LANGUAGE) || state.has(Feature.MIC_MODE) ||
      state.has(Feature.VOLUME_LIMIT) || state.has(Feature.TOUCH)
    if (hasControls) {
      item(key = "controlsHeader") { SectionHeader(stringResource(R.string.group_controls)) }
      if (state.has(Feature.LANGUAGE)) item(key = "language") { LanguageCard(state, vm) }
      if (state.has(Feature.MIC_MODE)) item(key = "mic") { MicModeCard(state, vm) }
      if (state.has(Feature.VOLUME_LIMIT)) item(key = "limit") { VolumeLimitCard(state, vm) }
      if (state.has(Feature.TOUCH)) item(key = "touch") { TouchCard(state, vm) }
    }

    // ------------------------------------------------------------ app
    item(key = "app") {
      SettingsGroup(stringResource(R.string.group_app)) {
        if (state.has(Feature.GAME_MODE)) {
          Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SwitchRow(
              title = stringResource(R.string.settings_reapply_title),
              description = stringResource(R.string.settings_reapply_desc),
              checked = state.autoApplyGameMode,
              onCheckedChange = vm::setAutoApplyGameMode,
            )
          }
          RowDivider()
        }
        // Voice messages / calls switch Bluetooth to the call profile (HFP); only Android can
        // prevent that, by disabling "Phone calls" for the headset. Explain and link there.
        SettingsRow(
          icon = Icons.Rounded.Call,
          iconColor = g.green,
          title = stringResource(R.string.row_calls),
          description = stringResource(R.string.row_calls_desc),
          onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
        )
        RowDivider()
        SettingsRow(
          icon = Icons.Rounded.Language,
          iconColor = g.teal,
          title = stringResource(R.string.row_app_language),
          description = stringResource(R.string.row_app_language_desc),
          onClick = {
            val intent = if (Build.VERSION.SDK_INT >= 33) {
              Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
            } else {
              Intent(Settings.ACTION_LOCALE_SETTINGS)
            }
            runCatching { context.startActivity(intent) }
          },
        )
      }
      InfoText(stringResource(R.string.settings_info), modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
    }

    // ------------------------------------------------------------ saved data
    item(key = "storage") {
      SettingsGroup(stringResource(R.string.group_storage)) {
        Text(
          stringResource(R.string.presets_custom),
          style = MaterialTheme.typography.titleSmall,
          color = g.textPrimary,
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        )
        if (state.customPresets.isEmpty()) {
          InfoText(
            stringResource(R.string.presets_none),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
          )
        } else {
          state.customPresets.forEach { preset ->
            val description = stringResource(R.string.cd_delete_preset, preset.name)
            SettingsRow(
              title = preset.name,
              trailing = {
                GlassIconButton(
                  Icons.Rounded.Delete,
                  contentDescription = description,
                  onClick = { vm.deleteCustomPreset(preset.name) },
                  size = 36.dp,
                )
              },
            )
          }
        }
        RowDivider()
        SettingsRow(
          icon = Icons.Rounded.History,
          iconColor = g.purple,
          title = stringResource(R.string.action_forget_last),
          value = state.lastDevice?.let { it.second.ifBlank { it.first } },
          enabled = state.lastDevice != null,
          onClick = vm::forgetLastDevice,
        )
        RowDivider()
        SettingsRow(
          icon = Icons.Rounded.DeleteForever,
          iconColor = g.red,
          title = stringResource(R.string.action_clear_data),
          titleColor = g.red,
          onClick = { clearDataOpen = true },
        )
      }
      InfoText(stringResource(R.string.storage_info), modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
    }

    // ------------------------------------------------------------ reset
    item(key = "danger") {
      SectionCard(
        title = stringResource(R.string.danger_title),
        subtitle = stringResource(R.string.danger_subtitle),
        icon = Icons.Rounded.WarningAmber,
        iconColor = g.red,
        tint = g.red.copy(alpha = 0.07f),
      ) {
        GlassButton(
          stringResource(R.string.action_clear_pairing),
          onClick = { pairingOpen = true },
          enabled = canWrite,
          style = GlassButtonStyle.Destructive,
          modifier = Modifier.fillMaxWidth(),
        )
        GlassButton(
          stringResource(R.string.action_factory_reset),
          onClick = { resetOpen = true },
          enabled = canWrite,
          style = GlassButtonStyle.Destructive,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // ------------------------------------------------------------ updates (GitHub build only)
    if (Updater.supported) {
      item(key = "updates") { UpdatesGroup() }
    }

    // ------------------------------------------------------------ about
    item(key = "about") {
      SettingsGroup(stringResource(R.string.group_about)) {
        SettingsRow(
          icon = Icons.Rounded.BugReport,
          iconColor = g.teal,
          title = stringResource(R.string.menu_diagnostics),
          onClick = { vm.setAdvanced(true) },
        )
        RowDivider()
        SettingsRow(
          icon = Icons.Rounded.Info,
          iconColor = g.blue,
          title = stringResource(R.string.menu_about),
          onClick = { aboutOpen = true },
        )
        RowDivider()
        SettingsRow(
          icon = Icons.Rounded.Tag,
          iconColor = Color(0xFF8E8E93),
          title = stringResource(R.string.row_version),
          value = BuildConfig.VERSION_NAME,
          ltrValue = true,
        )
      }
    }
  }

  if (renameOpen) {
    RenameDialog(
      currentName = state.titleOrNull.orEmpty(),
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
      title = stringResource(R.string.reset_title),
      onDismiss = { resetOpen = false },
      confirmLabel = stringResource(R.string.action_reset),
      destructive = true,
      onConfirm = {
        vm.factoryReset()
        resetOpen = false
      },
    ) { Text(stringResource(R.string.reset_body)) }
  }
  if (pairingOpen) {
    GlassAlert(
      title = stringResource(R.string.pairing_title),
      onDismiss = { pairingOpen = false },
      confirmLabel = stringResource(R.string.action_clear_pairings),
      destructive = true,
      onConfirm = {
        vm.clearPairing()
        pairingOpen = false
      },
    ) { Text(stringResource(R.string.pairing_body)) }
  }
  if (clearDataOpen) {
    GlassAlert(
      title = stringResource(R.string.clear_data_title),
      onDismiss = { clearDataOpen = false },
      confirmLabel = stringResource(R.string.action_delete),
      destructive = true,
      onConfirm = {
        vm.clearAllData()
        clearDataOpen = false
      },
    ) { Text(stringResource(R.string.clear_data_body)) }
  }
}

/** Header + one glass panel of rows, like a grouped settings list. */
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionHeader(title)
    GlassPanel(contentPadding = PaddingValues(vertical = 4.dp), verticalSpacing = 0.dp, content = content)
  }
}

@Composable
private fun RowDivider() {
  Box(
    Modifier
      .padding(start = 16.dp)
      .fillMaxWidth()
      .height(0.5.dp)
      .background(Glass.colors.separator),
  )
}

@Composable
private fun SettingsRow(
  title: String,
  value: String? = null,
  description: String? = null,
  icon: ImageVector? = null,
  iconColor: Color = Glass.colors.accent,
  titleColor: Color = Glass.colors.textPrimary,
  enabled: Boolean = true,
  ltrValue: Boolean = false,
  onClick: (() -> Unit)? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val g = Glass.colors
  val base = Modifier.fillMaxWidth()
  val clickable = if (onClick != null) base.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else base
  Row(
    clickable.padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      IconBadge(icon, if (enabled) iconColor else g.textTertiary)
      Spacer(Modifier.width(12.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        color = if (enabled) titleColor else g.textTertiary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (description != null) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = g.textSecondary)
      }
    }
    if (value != null) {
      Spacer(Modifier.width(12.dp))
      Text(
        value,
        style = MaterialTheme.typography.bodyMedium.let {
          if (ltrValue) it.copy(textDirection = TextDirection.Ltr) else it
        },
        color = g.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 200.dp),
      )
    }
    trailing?.invoke()
    if (onClick != null && trailing == null) {
      Spacer(Modifier.width(4.dp))
      Icon(
        Icons.AutoMirrored.Rounded.NavigateNext,
        contentDescription = null,
        tint = g.textTertiary,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun UpdatesGroup() {
  val g = Glass.colors
  val context = LocalContext.current
  val update by Updater.state.collectAsStateWithLifecycle()
  var auto by rememberSaveable { mutableStateOf(Updater.autoEnabled(context)) }
  val available = update is UpdateState.Available || update is UpdateState.NeedsPermission
  val busy = update is UpdateState.Checking || update is UpdateState.Downloading || update is UpdateState.Installing
  SettingsGroup(stringResource(R.string.group_updates)) {
    SettingsRow(
      icon = Icons.Rounded.SystemUpdate,
      iconColor = if (available) g.green else g.blue,
      title = stringResource(if (available) R.string.update_install else R.string.update_check),
      description = updateStatusText(update),
      enabled = !busy,
      onClick = { if (available) Updater.install(context) else Updater.check(context, manual = true) },
    )
    RowDivider()
    Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
      SwitchRow(
        title = stringResource(R.string.update_auto),
        description = stringResource(R.string.update_auto_desc),
        checked = auto,
        onCheckedChange = { on ->
          auto = on
          Updater.setAuto(context, on)
        },
      )
    }
  }
}
