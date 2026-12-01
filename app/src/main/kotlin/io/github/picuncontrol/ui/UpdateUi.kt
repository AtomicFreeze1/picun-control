package io.github.picuncontrol.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.picuncontrol.BuildConfig
import io.github.picuncontrol.R
import io.github.picuncontrol.text.asString
import io.github.picuncontrol.update.UpdateState
import io.github.picuncontrol.update.Updater
import io.github.picuncontrol.ui.theme.Glass

/** One line describing the updater's state, for settings rows and the start screen. */
@Composable
fun updateStatusText(state: UpdateState): String = when (state) {
  UpdateState.Idle -> stringResource(R.string.update_installed_version, BuildConfig.VERSION_NAME)
  UpdateState.Checking -> stringResource(R.string.update_checking)
  UpdateState.UpToDate -> stringResource(R.string.update_up_to_date, BuildConfig.VERSION_NAME)
  is UpdateState.Available -> stringResource(R.string.update_available, state.version)
  is UpdateState.Downloading -> stringResource(R.string.update_downloading, state.percent)
  UpdateState.Installing -> stringResource(R.string.update_installing)
  is UpdateState.NeedsPermission -> stringResource(R.string.update_permission)
  is UpdateState.Failed -> state.reason.asString()
}

/**
 * App-wide update dialog (like phone makers' system updaters): opens when a check finds a new
 * version and follows the download and install until it finishes or the user closes it.
 */
@Composable
fun UpdateDialogHost() {
  if (!Updater.supported) return
  val context = LocalContext.current
  val state by Updater.state.collectAsStateWithLifecycle()
  var open by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { Updater.onAppStart(context) }
  LaunchedEffect(state) {
    if (state is UpdateState.Available && (state as UpdateState.Available).prompt) open = true
  }
  if (!open) return

  fun close() {
    Updater.dismissPrompt()
    open = false
  }

  val current = state
  when (current) {
    is UpdateState.Available -> GlassAlert(
      title = stringResource(R.string.update_dialog_title),
      onDismiss = ::close,
      confirmLabel = stringResource(R.string.update_install),
      onConfirm = { Updater.install(context) },
      dismissLabel = stringResource(R.string.action_later),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          stringResource(R.string.update_dialog_body, current.version, BuildConfig.VERSION_NAME),
          style = MaterialTheme.typography.bodyMedium,
          color = Glass.colors.textPrimary,
        )
        if (current.notes.isNotBlank()) {
          Text(
            current.notes,
            style = MaterialTheme.typography.bodySmall,
            color = Glass.colors.textSecondary,
            modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
          )
        }
      }
    }
    is UpdateState.NeedsPermission -> GlassAlert(
      title = stringResource(R.string.update_dialog_title),
      onDismiss = ::close,
      confirmLabel = stringResource(R.string.update_install),
      onConfirm = { Updater.install(context) },
      dismissLabel = stringResource(R.string.action_later),
    ) { InfoText(stringResource(R.string.update_permission)) }
    is UpdateState.Downloading, UpdateState.Installing -> GlassAlert(
      title = stringResource(R.string.update_dialog_title),
      onDismiss = { open = false },
      confirmLabel = stringResource(R.string.action_close),
      onConfirm = { open = false },
      dismissLabel = null,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(updateStatusText(current), style = MaterialTheme.typography.bodyMedium, color = Glass.colors.textPrimary)
        if (current is UpdateState.Downloading) {
          LinearProgressIndicator(progress = { current.percent / 100f }, color = Glass.colors.accent)
        } else {
          LinearProgressIndicator(color = Glass.colors.accent)
        }
      }
    }
    is UpdateState.Failed -> GlassAlert(
      title = stringResource(R.string.update_dialog_title),
      onDismiss = { open = false },
      confirmLabel = stringResource(R.string.action_close),
      onConfirm = { open = false },
      dismissLabel = null,
    ) { InfoText(current.reason.asString()) }
    else -> LaunchedEffect(Unit) { open = false }
  }
}
