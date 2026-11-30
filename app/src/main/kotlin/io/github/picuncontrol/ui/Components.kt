package io.github.picuncontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.picuncontrol.R
import io.github.picuncontrol.ble.PicunConnection
import io.github.picuncontrol.text.asString
import io.github.picuncontrol.protocol.Replies
import io.github.picuncontrol.ui.theme.Glass

/** Glass card with an optional symbol badge, title, subtitle and trailing slot. */
@Composable
fun SectionCard(
  title: String,
  subtitle: String? = null,
  icon: ImageVector? = null,
  iconColor: Color = Glass.colors.accent,
  tint: Color? = null,
  trailing: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val g = Glass.colors
  GlassPanel(tint = tint) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (icon != null) {
        IconBadge(icon, iconColor)
        Spacer(Modifier.width(12.dp))
      }
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = g.textPrimary)
        if (subtitle != null) {
          Text(subtitle, style = MaterialTheme.typography.bodySmall, color = g.textSecondary)
        }
      }
      trailing?.invoke()
    }
    content()
  }
}

@Composable
fun SwitchRow(
  title: String,
  description: String? = null,
  checked: Boolean,
  enabled: Boolean = true,
  onCheckedChange: (Boolean) -> Unit,
) {
  val g = Glass.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .toggleable(
        value = checked,
        enabled = enabled,
        role = Role.Switch,
        onValueChange = onCheckedChange,
      )
      .padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) g.textPrimary else g.textSecondary)
      if (description != null) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = g.textSecondary)
      }
    }
    GlassSwitch(checked = checked, enabled = enabled, onCheckedChange = null)
  }
}

@Composable
fun ChoiceRow(
  labels: List<String>,
  selected: Int?,
  enabled: Boolean = true,
  onSelect: (Int) -> Unit,
) = GlassSegmented(labels, selected, enabled, onSelect)

/**
 * Battery like vendor apps show it: one ring for over-ear headphones, left/right
 * rings for earbuds. The earbuds' own reply comes first; the standard Battery
 * Service and Android's own value fill in when the reply has nothing, and
 * Android's value is shown underneath as a cross-check.
 */
@Composable
fun BatterySummary(state: AppUiState) {
  val g = Glass.colors
  val battery = state.values.battery
  val fallback = state.standardBattery ?: state.systemBattery
  val singleLabel = stringResource(R.string.battery_single)
  val single = state.model?.isOverEar == true || (battery?.hasAny != true && fallback != null)
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    when {
      single -> {
        val level = battery?.left ?: battery?.right ?: fallback
        if (level == null) {
          Text(stringResource(R.string.battery_not_reported), style = MaterialTheme.typography.bodyMedium, color = g.textSecondary)
        } else {
          BatteryRing(singleLabel, level, singleBattery = true)
        }
      }
      battery != null && battery.hasAny -> Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        BatteryRing(stringResource(R.string.battery_left), battery.left)
        BatteryRing(stringResource(R.string.battery_right), battery.right)
      }
      else -> Text(stringResource(R.string.battery_not_reported), style = MaterialTheme.typography.bodyMedium, color = g.textSecondary)
    }
    val system = state.systemBattery
    if (system != null) {
      Spacer(Modifier.size(8.dp))
      InfoText(stringResource(R.string.battery_android, stringResource(R.string.percent_value, system)))
    }
  }
}

@Composable
fun ConnectionBanner(
  connection: PicunConnection.State,
  onRetry: () -> Unit,
) {
  if (connection is PicunConnection.State.Ready) return
  val g = Glass.colors
  val text = when (connection) {
    is PicunConnection.State.Idle -> stringResource(R.string.conn_not_connected)
    is PicunConnection.State.Connecting -> stringResource(R.string.conn_connecting)
    is PicunConnection.State.Discovering -> stringResource(R.string.conn_setting_up)
    is PicunConnection.State.Reconnecting -> stringResource(R.string.conn_reconnecting, connection.attempt)
    is PicunConnection.State.Disconnected -> connection.reason?.asString() ?: stringResource(R.string.conn_disconnected)
    is PicunConnection.State.Failed -> connection.message.asString()
    is PicunConnection.State.Ready -> ""
  }
  val busy = connection is PicunConnection.State.Connecting ||
    connection is PicunConnection.State.Discovering ||
    connection is PicunConnection.State.Reconnecting
  val tint = if (busy) g.accent.copy(alpha = 0.16f) else g.red.copy(alpha = 0.16f)

  GlassPanel(tint = tint) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        if (busy) {
          CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = g.accent)
        } else {
          IconBadge(Icons.Rounded.LinkOff, g.red)
        }
      }
      Spacer(Modifier.width(12.dp))
      Text(
        text,
        modifier = Modifier.weight(1f),
        style = MaterialTheme.typography.bodyMedium,
        color = g.textPrimary,
      )
      if (!busy) {
        Spacer(Modifier.width(8.dp))
        GlassButton(
          stringResource(R.string.action_reconnect),
          onClick = onRetry,
          style = GlassButtonStyle.Filled,
          compact = true,
          icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
        )
      }
    }
  }
}

@Composable
fun InfoText(text: String, modifier: Modifier = Modifier) {
  Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = Glass.colors.textSecondary,
    modifier = modifier,
  )
}

/** Floating glass toast used as snackbar. */
@Composable
fun GlassToast(message: String) {
  val g = Glass.colors
  Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
    Text(
      message,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      color = g.textPrimary,
      modifier = Modifier
        .widthIn(max = 520.dp)
        .glass(g, RoundedCornerShape(22.dp), tint = g.dialog.copy(alpha = if (g.isDark) 0.75f else 0.6f))
        .padding(horizontal = 18.dp, vertical = 14.dp),
    )
  }
}

/** Alert dialog in the app's rounded, softly tinted style. */
@Composable
fun GlassAlert(
  title: String,
  onDismiss: () -> Unit,
  confirmLabel: String,
  onConfirm: () -> Unit,
  destructive: Boolean = false,
  confirmEnabled: Boolean = true,
  dismissLabel: String? = stringResource(R.string.action_cancel),
  body: @Composable () -> Unit,
) {
  val g = Glass.colors
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = g.dialog,
    shape = RoundedCornerShape(30.dp),
    titleContentColor = g.textPrimary,
    textContentColor = g.textSecondary,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = body,
    confirmButton = {
      TextButton(onClick = onConfirm, enabled = confirmEnabled) {
        Text(
          confirmLabel,
          style = MaterialTheme.typography.labelLarge,
          color = when {
            !confirmEnabled -> g.textTertiary
            destructive -> g.red
            else -> g.accent
          },
        )
      }
    },
    dismissButton = dismissLabel?.let {
      {
        TextButton(onClick = onDismiss) {
          Text(it, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Normal), color = g.accent)
        }
      }
    },
  )
}

/** A label + value pair for detail grids. */
@Composable
fun DetailValue(label: String, value: String, modifier: Modifier = Modifier) {
  val g = Glass.colors
  Column(modifier) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
    Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = g.textPrimary)
  }
}

/** Icon + text helper for inline status rows. */
@Composable
fun IconLine(icon: ImageVector, text: String, color: Color = Glass.colors.textSecondary) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
  }
}

/** Device name for headings, with a localized placeholder when nothing is known yet. */
@Composable
fun AppUiState.displayTitle(): String = titleOrNull ?: stringResource(R.string.default_device_name)
