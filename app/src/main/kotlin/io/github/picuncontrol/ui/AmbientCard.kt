package io.github.picuncontrol.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.picuncontrol.R
import io.github.picuncontrol.audio.Ambient
import io.github.picuncontrol.audio.AmbientSettings
import io.github.picuncontrol.ui.theme.Glass
import kotlin.math.roundToInt

/**
 * "Ambient boost": the phone/tablet microphone, filtered and amplified, played live to
 * the headphones (Live-Listen style). Complements the headphones' own transparency.
 */
@Composable
fun AmbientCard(vm: AppViewModel) {
  val g = Glass.colors
  val context = LocalContext.current
  val running by Ambient.running.collectAsStateWithLifecycle()
  val settings by Ambient.settings.collectAsStateWithLifecycle()
  val problem by Ambient.problem.collectAsStateWithLifecycle()
  var permissionDenied by rememberSaveable { mutableStateOf(false) }

  fun startAmbient() {
    Ambient.start(context)
    vm.preferLowLatencyForAmbient()
  }

  val permissions = ambientPermissions()
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
    // Notifications are optional; the microphone is required.
    if (result[Manifest.permission.RECORD_AUDIO] == true) {
      permissionDenied = false
      startAmbient()
    } else {
      permissionDenied = true
    }
  }

  fun turnOn() {
    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
    if (micGranted) {
      permissionDenied = false
      startAmbient()
    } else {
      launcher.launch(permissions)
    }
  }

  SectionCard(
    title = stringResource(R.string.ambient_title),
    subtitle = stringResource(R.string.ambient_subtitle),
    icon = Icons.Rounded.RecordVoiceOver,
    iconColor = g.teal,
    trailing = {
      GlassSwitch(
        checked = running,
        onCheckedChange = { on ->
          Ambient.consumeProblem()
          if (on) turnOn() else Ambient.stop(context)
        },
      )
    },
  ) {
    Column {
      val gainLabel = stringResource(R.string.ambient_gain)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(gainLabel, style = MaterialTheme.typography.titleSmall, color = g.textPrimary, modifier = Modifier.weight(1f))
        Text(
          stringResource(R.string.eq_db_value, "+${settings.gainDb}"),
          style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr),
          color = g.textPrimary,
        )
      }
      GlassSlider(
        value = settings.gainDb.toFloat(),
        onValueChange = { vm.setAmbientGain(it.roundToInt()) },
        valueRange = 0f..AmbientSettings.MAX_GAIN_DB.toFloat(),
        steps = AmbientSettings.MAX_GAIN_DB - 1,
        accent = g.teal,
        modifier = Modifier.semantics { contentDescription = gainLabel },
      )
    }
    SwitchRow(
      title = stringResource(R.string.ambient_speech),
      description = stringResource(R.string.ambient_speech_desc),
      checked = settings.speech,
      onCheckedChange = vm::setAmbientSpeech,
    )
    when {
      permissionDenied -> InfoText(stringResource(R.string.ambient_permission))
      problem == Ambient.Problem.NO_HEADPHONES -> InfoText(stringResource(R.string.ambient_no_headphones))
      problem == Ambient.Problem.AUDIO_UNAVAILABLE -> InfoText(stringResource(R.string.ambient_unavailable))
    }
    InfoText(stringResource(R.string.ambient_info))
  }
}

private fun ambientPermissions(): Array<String> =
  if (Build.VERSION.SDK_INT >= 33) {
    arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
  } else {
    arrayOf(Manifest.permission.RECORD_AUDIO)
  }
