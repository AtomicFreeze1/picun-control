package io.github.picuncontrol.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.picuncontrol.R
import io.github.picuncontrol.text.UiText
import io.github.picuncontrol.ble.PicunConnection
import io.github.picuncontrol.ble.PicunConnection.LogDirection
import io.github.picuncontrol.protocol.Commands
import io.github.picuncontrol.protocol.Protocol
import androidx.compose.ui.text.style.TextDirection
import io.github.picuncontrol.protocol.Protocol.Family
import io.github.picuncontrol.ui.theme.Glass
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private class QueryItem(@StringRes val label: Int, val bytes: ByteArray?)

private fun probesFor(family: Family): List<QueryItem> = listOf(
  QueryItem(R.string.probe_battery, Commands.queryBattery(family)),
  QueryItem(R.string.volume_title, Commands.queryVolume(family)),
  QueryItem(R.string.feature_low_latency, Commands.queryGameMode(family)),
  QueryItem(R.string.probe_noise_mode, Commands.queryNoise(family)),
  QueryItem(R.string.probe_adaptive, Commands.queryAdaptiveNoise(family)),
  QueryItem(R.string.eq_title, Commands.queryEq(family)),
  QueryItem(R.string.feature_spatial, Commands.querySpatial(family)),
  QueryItem(R.string.language_title, Commands.queryLanguage(family)),
  QueryItem(R.string.probe_play_state, Commands.queryPlayState(family)),
  QueryItem(R.string.rename_label, Commands.queryName(family)),
  QueryItem(R.string.mic_title, Commands.queryMicMode(family)),
  QueryItem(R.string.limit_title, Commands.queryVolumeLimit(family)),
  QueryItem(R.string.leak_title, Commands.queryLeakMode(family)),
  QueryItem(R.string.light_title, Commands.queryLight(family)),
  QueryItem(R.string.heating_title, Commands.queryHeating(family)),
  QueryItem(R.string.feature_motion, Commands.querySomatosensory(family)),
  QueryItem(R.string.head_title, Commands.queryHeadTracking(family)),
  QueryItem(R.string.touch_title, Commands.queryTouchControls(family)),
  QueryItem(R.string.feature_wear, Commands.queryWearDetection(family)),
  QueryItem(R.string.feature_wind, Commands.queryWindproof(family)),
  QueryItem(R.string.feature_ldac, Commands.queryLdac(family)),
  QueryItem(R.string.feature_bass_boost, Commands.queryBassBoost(family)),
  QueryItem(R.string.feature_sleep, Commands.querySleep(family)),
  QueryItem(R.string.probe_wallpaper, Commands.queryWallpaper(family)),
)

@Composable
fun AdvancedScreen(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val context = LocalContext.current
  val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
  val family = state.family
  val isF8Max = state.model?.id == 111 || state.model?.id == 131
  var probesOpen by rememberSaveable { mutableStateOf(false) }
  val queries = remember(family) { family?.let(::probesFor).orEmpty() }

  val listState = rememberLazyListState()
  GlassScreen(
    listState = listState,
    bar = {
      GlassTopBar(
        title = stringResource(R.string.diag_title),
        subtitle = state.displayTitle(),
        leading = {
          GlassIconButton(
            Icons.AutoMirrored.Rounded.ArrowBackIos,
            contentDescription = stringResource(R.string.cd_back),
            onClick = { vm.setAdvanced(false) },
            iconOffsetX = 3.dp,
          )
        },
        actions = {
          GlassIconButton(
            Icons.Rounded.ContentCopy,
            contentDescription = stringResource(R.string.cd_copy_log),
            enabled = state.log.isNotEmpty() || state.analysis.services.isNotEmpty(),
            onClick = {
              clipboard?.setPrimaryClip(
                ClipData.newPlainText("Picun Control log", buildClipText(state, context)),
              )
              // Android 13+ shows its own clipboard confirmation.
              if (Build.VERSION.SDK_INT < 33) vm.showMessage(UiText.Res(R.string.log_copied))
            },
          )
        },
      )
    },
  ) {
    item(key = "probes") {
      SectionCard(
        title = stringResource(R.string.probes_title),
        subtitle = stringResource(R.string.probes_subtitle),
        icon = Icons.Rounded.Radar,
        iconColor = g.teal,
      ) {
        Text(
          stringResource(R.string.probes_protocol, family?.let { stringResource(R.string.protocol_family, it.name) } ?: stringResource(R.string.protocol_not_detected), state.displayTitle()),
          style = MaterialTheme.typography.bodySmall,
          color = g.textPrimary,
        )
        when {
          family == null -> InfoText(stringResource(R.string.probes_connect_first))
          !probesOpen -> {
            InfoText(pluralStringResource(R.plurals.probes_available, queries.size, queries.size))
            GlassButton(
              stringResource(R.string.action_show_probes),
              onClick = { probesOpen = true },
              style = GlassButtonStyle.Tinted,
              accent = g.teal,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          else -> {
            InfoText(stringResource(R.string.probes_grey_info))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              queries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  row.forEach { query ->
                    GlassButton(
                      stringResource(query.label),
                      onClick = { vm.experimentalQuery(query.bytes) },
                      enabled = state.isReady && query.bytes != null,
                      style = GlassButtonStyle.Glass,
                      compact = true,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  if (row.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
              }
            }
            GlassButton(
              stringResource(R.string.action_hide_probes),
              onClick = { probesOpen = false },
              style = GlassButtonStyle.Tinted,
              accent = g.teal,
              compact = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }

    item(key = "analysis") { AnalysisCard(state, vm) }

    if (isF8Max) {
      item(key = "f8light") {
        SectionCard(
          title = stringResource(R.string.f8_title),
          subtitle = stringResource(R.string.f8_subtitle),
          icon = Icons.Rounded.Lightbulb,
          iconColor = g.yellow,
          tint = g.yellow.copy(alpha = 0.06f),
        ) {
          InfoText(stringResource(R.string.f8_info))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 1, 2).forEach { value ->
              GlassButton(
                stringResource(R.string.f8_send, value),
                onClick = { vm.setLightMode(value) },
                enabled = state.isReady && family == Family.A,
                style = GlassButtonStyle.Glass,
                compact = true,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }

    item(key = "logHeader") {
      Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        SectionHeader(stringResource(R.string.log_header, state.log.size), modifier = Modifier.weight(1f))
        GlassButton(
          stringResource(R.string.action_clear),
          onClick = vm::clearLog,
          enabled = state.log.isNotEmpty(),
          style = GlassButtonStyle.Glass,
          icon = Icons.Rounded.DeleteSweep,
          compact = true,
        )
      }
    }

    if (state.log.isEmpty()) {
      item(key = "logEmpty") {
        GlassPanel {
          InfoText(stringResource(R.string.log_empty))
        }
      }
    } else {
      item(key = "logPanel") {
        // Newest first, capped so a burst of traffic stays cheap to recompose.
        Column(
          Modifier
            .fillMaxWidth()
            .glass(g, RoundedCornerShape(22.dp))
            .padding(PaddingValues(horizontal = 14.dp, vertical = 12.dp)),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          state.log.take(VISIBLE_LOG_LINES).forEach { entry -> LogLine(entry) }
          if (state.log.size > VISIBLE_LOG_LINES) {
            val older = state.log.size - VISIBLE_LOG_LINES
            InfoText(pluralStringResource(R.plurals.log_older, older, older))
          }
        }
      }
    }

    item(key = "safety") {
      Row(Modifier.padding(horizontal = 6.dp)) {
        IconLine(
          Icons.Rounded.Shield,
          stringResource(R.string.safety_info),
        )
      }
    }
  }
}

@Composable
private fun LogLine(entry: PicunConnection.LogEntry) {
  val g = Glass.colors
  val color = when (entry.direction) {
    LogDirection.RX -> g.green
    LogDirection.TX -> if (g.isDark) g.accent.lighten(0.45f) else g.accent
    LogDirection.INFO -> g.textSecondary
  }
  Text(
    formatLog(entry, LocalContext.current),
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    color = color,
  )
}

private const val VISIBLE_LOG_LINES = 120

private val TIME_FORMAT: DateTimeFormatter =
  DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

private fun formatLog(entry: PicunConnection.LogEntry, context: Context): String {
  val prefix = when (entry.direction) {
    LogDirection.TX -> "→"
    LogDirection.RX -> "←"
    LogDirection.INFO -> "•"
  }
  val body = if (entry.direction == LogDirection.INFO) entry.note?.resolve(context).orEmpty() else entry.hex
  return "${TIME_FORMAT.format(Instant.ofEpochMilli(entry.at))}  $prefix $body"
}

@Composable
private fun AnalysisCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val analysis = state.analysis
  SectionCard(
    title = stringResource(R.string.analysis_title),
    subtitle = stringResource(R.string.analysis_subtitle),
    icon = Icons.Rounded.Memory,
    iconColor = g.indigo,
  ) {
    val fields = listOf(
      Protocol.MANUFACTURER_NAME to R.string.analysis_manufacturer,
      Protocol.MODEL_NUMBER to R.string.analysis_model,
      Protocol.FIRMWARE_REVISION to R.string.analysis_firmware,
      Protocol.HARDWARE_REVISION to R.string.analysis_hardware,
      Protocol.SOFTWARE_REVISION to R.string.analysis_software,
    )
    val known = fields.filter { analysis.info[it.first] != null }
    if (known.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        known.forEach { (uuid, label) ->
          Row(Modifier.fillMaxWidth()) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = g.textSecondary, modifier = Modifier.weight(1f))
            Text(
              analysis.info[uuid].orEmpty(),
              style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
              color = g.textPrimary,
            )
          }
        }
      }
    } else if (analysis.services.isNotEmpty() && !analysis.running) {
      InfoText(stringResource(R.string.analysis_no_info))
    }
    if (analysis.services.isNotEmpty()) {
      Text(
        stringResource(R.string.analysis_services, analysis.services.size),
        style = MaterialTheme.typography.titleSmall,
        color = g.textPrimary,
      )
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        analysis.services.forEach { line ->
          Text(
            line,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = g.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
          )
        }
      }
    }
    GlassButton(
      if (analysis.running) stringResource(R.string.analysis_running) else stringResource(R.string.action_analyze),
      onClick = vm::analyzeDevice,
      enabled = state.isReady && !analysis.running,
      style = GlassButtonStyle.Tinted,
      accent = g.indigo,
      modifier = Modifier.fillMaxWidth(),
    )
    InfoText(stringResource(R.string.analysis_safe))
  }
}

/** Copied text: device analysis (if any) first, then the raw log. */
private fun buildClipText(state: AppUiState, context: Context): String = buildString {
  val analysis = state.analysis
  if (analysis.info.isNotEmpty() || analysis.services.isNotEmpty()) {
    appendLine("# Device analysis")
    analysis.info.forEach { (uuid, text) -> appendLine("${Protocol.shortUuid(uuid)}: $text") }
    analysis.services.forEach { appendLine(it) }
    appendLine()
  }
  append(state.log.joinToString("\n") { formatLog(it, context) })
}
