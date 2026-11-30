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
import io.github.picuncontrol.ble.PicunConnection
import io.github.picuncontrol.ble.PicunConnection.LogDirection
import io.github.picuncontrol.protocol.Commands
import io.github.picuncontrol.protocol.Protocol.Family
import io.github.picuncontrol.ui.theme.Glass
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private class QueryItem(val label: String, val bytes: ByteArray?)

private fun probesFor(family: Family): List<QueryItem> = listOf(
  QueryItem("Battery", Commands.queryBattery(family)),
  QueryItem("Volume", Commands.queryVolume(family)),
  QueryItem("Low latency", Commands.queryGameMode(family)),
  QueryItem("Noise mode", Commands.queryNoise(family)),
  QueryItem("Adaptive ANC", Commands.queryAdaptiveNoise(family)),
  QueryItem("Equalizer", Commands.queryEq(family)),
  QueryItem("Spatial audio", Commands.querySpatial(family)),
  QueryItem("Prompt language", Commands.queryLanguage(family)),
  QueryItem("Play state", Commands.queryPlayState(family)),
  QueryItem("Bluetooth name", Commands.queryName(family)),
  QueryItem("Mic mode", Commands.queryMicMode(family)),
  QueryItem("Volume limit", Commands.queryVolumeLimit(family)),
  QueryItem("Sound mode", Commands.queryLeakMode(family)),
  QueryItem("RGB light", Commands.queryLight(family)),
  QueryItem("Heating", Commands.queryHeating(family)),
  QueryItem("Somatosensory", Commands.querySomatosensory(family)),
  QueryItem("Head tracking", Commands.queryHeadTracking(family)),
  QueryItem("Touch controls", Commands.queryTouchControls(family)),
  QueryItem("Wear detection", Commands.queryWearDetection(family)),
  QueryItem("Windproof", Commands.queryWindproof(family)),
  QueryItem("LDAC", Commands.queryLdac(family)),
  QueryItem("Bass boost", Commands.queryBassBoost(family)),
  QueryItem("Sleep mode", Commands.querySleep(family)),
  QueryItem("Wallpaper", Commands.queryWallpaper(family)),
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
        title = "Diagnostics",
        subtitle = state.title,
        leading = {
          GlassIconButton(
            Icons.AutoMirrored.Rounded.ArrowBackIos,
            contentDescription = "Back",
            onClick = { vm.setAdvanced(false) },
            iconOffsetX = 3.dp,
          )
        },
        actions = {
          GlassIconButton(
            Icons.Rounded.ContentCopy,
            contentDescription = "Copy log",
            enabled = state.log.isNotEmpty(),
            onClick = {
              clipboard?.setPrimaryClip(
                ClipData.newPlainText("Picun Control log", state.log.joinToString("\n") { formatLog(it) }),
              )
              // Android 13+ shows its own clipboard confirmation.
              if (Build.VERSION.SDK_INT < 33) vm.showMessage("Log copied")
            },
          )
        },
      )
    },
  ) {
    item(key = "probes") {
      SectionCard(
        title = "Read-only probes",
        subtitle = "Sends the official query for each feature, including ones the catalogue hides. " +
          "Queries never change settings.",
        icon = Icons.Rounded.Radar,
        iconColor = g.teal,
      ) {
        Text(
          "Protocol: ${family?.let { "Family ${it.name}" } ?: "not detected"} · ${state.title}",
          style = MaterialTheme.typography.bodySmall,
          color = g.textPrimary,
        )
        when {
          family == null -> InfoText("Connect first; the query bytes depend on the protocol family.")
          !probesOpen -> {
            InfoText("${queries.size} probes available.")
            GlassButton(
              "Show probes",
              onClick = { probesOpen = true },
              style = GlassButtonStyle.Tinted,
              accent = g.teal,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          else -> {
            InfoText("Greyed-out probes have no Family B variant in the official app.")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              queries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  row.forEach { query ->
                    GlassButton(
                      query.label,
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
              "Hide probes",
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

    if (isF8Max) {
      item(key = "f8light") {
        SectionCard(
          title = "Experimental F8 Max light test",
          subtitle = "Test values 0, 1 and 2 individually.",
          icon = Icons.Rounded.Lightbulb,
          iconColor = g.yellow,
          tint = g.yellow.copy(alpha = 0.06f),
        ) {
          InfoText("The meaning of these values is unverified. Test one value at a time and observe the LED.")
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 1, 2).forEach { value ->
              GlassButton(
                "Send $value",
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
        SectionHeader("Raw log (${state.log.size})", modifier = Modifier.weight(1f))
        GlassButton(
          "Clear",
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
          InfoText("No traffic yet. Commands and replies will appear here as hex bytes.")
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
            InfoText("… ${state.log.size - VISIBLE_LOG_LINES} older lines (included when copying)")
          }
        }
      }
    }

    item(key = "safety") {
      Row(Modifier.padding(horizontal = 6.dp)) {
        IconLine(
          Icons.Rounded.Shield,
          "CRC-invalid packets are dropped and logged, never acted on. There is no arbitrary-hex sender.",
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
    formatLog(entry),
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    color = color,
  )
}

private const val VISIBLE_LOG_LINES = 120

private val TIME_FORMAT: DateTimeFormatter =
  DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

private fun formatLog(entry: PicunConnection.LogEntry): String {
  val prefix = when (entry.direction) {
    LogDirection.TX -> "→"
    LogDirection.RX -> "←"
    LogDirection.INFO -> "•"
  }
  val body = if (entry.direction == LogDirection.INFO) entry.note else entry.hex
  return "${TIME_FORMAT.format(Instant.ofEpochMilli(entry.at))}  $prefix $body"
}
