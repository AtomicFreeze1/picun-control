package io.github.picuncontrol.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.picuncontrol.R
import io.github.picuncontrol.data.EqLevels
import io.github.picuncontrol.data.EqPreset
import io.github.picuncontrol.data.EqPresets
import io.github.picuncontrol.protocol.Commands.NoiseMode
import io.github.picuncontrol.protocol.Protocol.Family
import io.github.picuncontrol.ui.theme.Glass
import kotlin.math.abs
import kotlin.math.roundToInt

// ------------------------------------------------------------------ equalizer

@Composable
fun EqCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  var saveOpen by rememberSaveable { mutableStateOf(false) }
  val enabled = state.controlsEnabled && state.isReady
  val eqEnabled = state.values.eqEnabled
  val draft = state.eqDraft

  SectionCard(
    title = stringResource(R.string.eq_title),
    subtitle = when {
      eqEnabled == null -> stringResource(R.string.waiting_for_earbuds)
      eqEnabled -> stringResource(R.string.eq_on)
      else -> stringResource(R.string.toggle_off)
    },
    icon = Icons.Rounded.Equalizer,
    iconColor = g.purple,
    trailing = {
      GlassSwitch(checked = eqEnabled == true, enabled = enabled, onCheckedChange = vm::setEqEnabled)
    },
  ) {
    EqCurve(draft, active = eqEnabled == true)

    EqLevelControls(state, vm, enabled)

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EqPresets.BUILT_IN.forEach { preset ->
        GlassChip(
          text = builtInPresetName(preset),
          selected = preset.gains == draft,
          onClick = { vm.applyEqPreset(preset) },
          enabled = enabled,
        )
      }
      // Custom presets are applied here and managed (deleted) in Settings → Saved data.
      state.customPresets.forEach { preset ->
        GlassChip(
          text = preset.name,
          selected = preset.gains == draft,
          onClick = { vm.applyEqPreset(preset) },
          enabled = enabled,
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
      EqFrequencies.forEachIndexed { index, frequency ->
        val gain = draft.getOrElse(index) { 0 }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            frequency,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(36.dp),
            color = g.textSecondary,
          )
          GlassSlider(
            value = gain.toFloat(),
            onValueChange = { vm.updateEqBand(index, it.roundToInt()) },
            valueRange = -6f..6f,
            steps = 11,
            enabled = enabled,
            accent = g.purple,
            modifier = Modifier.weight(1f),
          )
          Text(
            if (gain > 0) "+$gain" else "$gain",
            // Signed numbers must keep their sign on the left in RTL locales too.
            style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr),
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.End,
            color = g.textPrimary,
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassButton(
        if (state.eqDirty) stringResource(R.string.action_apply) else stringResource(R.string.eq_applied),
        onClick = vm::applyEq,
        enabled = enabled && state.eqDirty,
        accent = g.purple,
        modifier = Modifier.weight(1f),
      )
      GlassButton(
        stringResource(R.string.action_save_preset),
        onClick = { saveOpen = true },
        enabled = enabled,
        style = GlassButtonStyle.Glass,
        icon = Icons.Rounded.Save,
        modifier = Modifier.weight(1f),
      )
    }

    if (state.model?.supportsIndexPresets == true) {
      InfoText(stringResource(R.string.eq_index_info))
    } else {
      InfoText(stringResource(R.string.eq_local_info))
    }
  }

  if (saveOpen) {
    var name by rememberSaveable { mutableStateOf("") }
    GlassAlert(
      title = stringResource(R.string.save_preset_title),
      onDismiss = { saveOpen = false },
      confirmLabel = stringResource(R.string.action_save),
      confirmEnabled = name.isNotBlank(),
      onConfirm = {
        vm.saveCustomPreset(name)
        saveOpen = false
      },
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.save_preset_body))
        OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(24) },
          label = { Text(stringResource(R.string.preset_name_label)) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = g.accent,
            unfocusedBorderColor = g.separator,
            cursorColor = g.accent,
          ),
        )
      }
    }
  }
}

/** Smooth response curve through the ten band gains. */
@Composable
private fun EqCurve(gains: List<Int>, active: Boolean) {
  val g = Glass.colors
  val animated = (0 until 10).map { i ->
    animateFloatAsState(gains.getOrElse(i) { 0 }.toFloat(), tween(260), label = "band$i")
  }
  val color = if (active) g.purple else g.textTertiary
  val description = stringResource(R.string.cd_eq_curve)
  Canvas(
    Modifier
      .fillMaxWidth()
      .height(86.dp)
      .clip(RoundedCornerShape(18.dp))
      .glass(g, RoundedCornerShape(18.dp))
      .semantics { contentDescription = description },
  ) {
    val pad = 10.dp.toPx()
    val w = size.width - pad * 2
    val h = size.height - pad * 2
    fun y(gain: Float) = pad + h / 2f - (gain / 6f) * (h / 2f)
    // Mid line
    drawLine(g.separator, Offset(pad, pad + h / 2f), Offset(pad + w, pad + h / 2f), strokeWidth = 1.dp.toPx())
    val points = animated.mapIndexed { i, s -> Offset(pad + w * i / 9f, y(s.value)) }
    val line = Path().apply {
      moveTo(points[0].x, points[0].y)
      for (i in 1 until points.size) {
        val p0 = points[i - 1]
        val p1 = points[i]
        val cx = (p0.x + p1.x) / 2f
        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
      }
    }
    val fill = Path().apply {
      addPath(line)
      lineTo(points.last().x, size.height)
      lineTo(points.first().x, size.height)
      close()
    }
    drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0f))))
    drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    points.forEach {
      drawCircle(color, radius = 3.5.dp.toPx(), center = it)
      drawCircle(Color.White, radius = 1.6.dp.toPx(), center = it)
    }
  }
}

// ------------------------------------------------------------------ noise control

@Composable
fun NoiseCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  val noise = state.values.noise
  val familyA = state.family == Family.A
  val ancPresets = listOf(1, 3, 6, 9, 12, 16)
  // Prefer the reported ANC level; if the device answers 0, keep the level last sent so the
  // slider does not jump back to "low" after every change.
  val ancReported = noise?.level?.takeIf { noise.mode == NoiseMode.ANC && it in 1..16 }
  val level = ancReported ?: state.sentAncLevel ?: 16
  var levelSlider by remember(level) { mutableFloatStateOf(nearestAncIndex(level).toFloat()) }

  SectionCard(
    title = stringResource(R.string.noise_title),
    subtitle = when (noise?.mode) {
      NoiseMode.OFF -> stringResource(R.string.toggle_off)
      NoiseMode.ANC ->
        if (familyA && noise.level != 0) stringResource(R.string.noise_anc_level, noise.level) else stringResource(R.string.noise_anc)
      NoiseMode.TRANSPARENCY ->
        if (familyA && noise.level != 0) stringResource(R.string.noise_transparency_level, noise.level) else stringResource(R.string.noise_transparency)
      null -> stringResource(R.string.waiting_for_earbuds)
    },
    icon = Icons.Rounded.NoiseAware,
    iconColor = g.indigo,
  ) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ModeOrb(stringResource(R.string.toggle_off), Icons.Rounded.NoiseControlOff, noise?.mode == NoiseMode.OFF, Color(0xFF8E8E93), enabled, {
        vm.setNoiseMode(NoiseMode.OFF)
      }, Modifier.weight(1f))
      ModeOrb(stringResource(R.string.noise_orb_anc), Icons.Rounded.NoiseAware, noise?.mode == NoiseMode.ANC, g.indigo, enabled, {
        vm.setNoiseMode(NoiseMode.ANC)
      }, Modifier.weight(1f))
      ModeOrb(stringResource(R.string.noise_transparency), Icons.Rounded.Hearing, noise?.mode == NoiseMode.TRANSPARENCY, g.teal, enabled, {
        vm.setNoiseMode(NoiseMode.TRANSPARENCY)
      }, Modifier.weight(1f))
    }

    if (familyA && noise?.mode == NoiseMode.ANC) {
      Text(stringResource(R.string.noise_strength), style = MaterialTheme.typography.labelLarge, color = g.textPrimary)
      GlassSlider(
        value = levelSlider,
        onValueChange = { levelSlider = it },
        onValueChangeFinished = { vm.setAncLevel(ancPresets[levelSlider.roundToInt().coerceIn(0, 5)]) },
        valueRange = 0f..5f,
        steps = 4,
        enabled = enabled,
        accent = g.indigo,
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.level_low), style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
        Text(stringResource(R.string.level_high), style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
      }
      if (ancReported == null && state.sentAncLevel != null) {
        InfoText(stringResource(R.string.level_not_reported))
      }
      GlassButton(
        if (state.adaptiveDetecting) stringResource(R.string.adaptive_running) else stringResource(R.string.action_adaptive),
        onClick = vm::startAdaptiveNoise,
        enabled = enabled && !state.adaptiveDetecting,
        style = GlassButtonStyle.Tinted,
        accent = g.indigo,
        icon = Icons.Rounded.AutoAwesome,
        modifier = Modifier.fillMaxWidth(),
      )
      if (state.values.adaptiveLevel != null) {
        InfoText(stringResource(R.string.adaptive_result, state.values.adaptiveLevel))
      }
    }

    if (familyA && noise?.mode == NoiseMode.TRANSPARENCY && state.transparencyLevelFixed) {
      InfoText(stringResource(R.string.transparency_single_level))
    }

    if (familyA && noise?.mode == NoiseMode.TRANSPARENCY && !state.transparencyLevelFixed) {
      // Some models (e.g. F8Max) answer transparency with level 0. Then the level last sent
      // is shown and labelled as such, instead of leaving the control looking dead.
      val reported = TRANSPARENCY_LEVELS.indexOf(noise.level).takeIf { it >= 0 }
      val sent = state.sentTransparencyLevel?.let { TRANSPARENCY_LEVELS.indexOf(it) }?.takeIf { it >= 0 }
      Text(stringResource(R.string.transparency_level), style = MaterialTheme.typography.labelLarge, color = g.textPrimary)
      ChoiceRow(
        labels = listOf(stringResource(R.string.level_low), stringResource(R.string.level_medium), stringResource(R.string.level_high)),
        selected = reported ?: sent,
        enabled = enabled,
        onSelect = { index -> vm.setTransparencyLevel(TRANSPARENCY_LEVELS[index]) },
      )
      if (reported == null) {
        InfoText(stringResource(R.string.level_not_reported))
      }
    }

    if (!familyA) {
      InfoText(stringResource(R.string.noise_family_b_info))
    }
  }
}

/** Transparency presets used by the official app: low, medium, high. */
private val TRANSPARENCY_LEVELS = listOf(2, 8, 14)

private fun nearestAncIndex(level: Int): Int {
  val presets = listOf(1, 3, 6, 9, 12, 16)
  var best = 0
  var bestDiff = Int.MAX_VALUE
  presets.forEachIndexed { index, value ->
    val diff = abs(value - level)
    if (diff < bestDiff) {
      best = index
      bestDiff = diff
    }
  }
  return best
}

// ------------------------------------------------------------------ volume / playback

@Composable
fun VolumeCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  val volume = state.values.volume
  var slider by remember(volume) { mutableFloatStateOf((volume ?: 0).toFloat()) }

  SectionCard(
    title = stringResource(R.string.volume_title),
    subtitle = when {
      volume == null -> stringResource(R.string.waiting_for_earbuds)
      slider.roundToInt() == volume -> stringResource(R.string.percent_value, volume)
      else -> stringResource(R.string.volume_differs, slider.roundToInt(), volume)
    },
    icon = Icons.AutoMirrored.Rounded.VolumeUp,
    iconColor = g.blue,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null, tint = g.textSecondary)
      Spacer(Modifier.width(6.dp))
      GlassSlider(
        value = slider,
        onValueChange = { slider = it },
        onValueChangeFinished = { vm.setVolume(slider.roundToInt()) },
        valueRange = 0f..100f,
        enabled = enabled,
        modifier = Modifier.weight(1f),
      )
      Spacer(Modifier.width(6.dp))
      Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = g.textSecondary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      GlassButton(stringResource(R.string.action_mute), onClick = { vm.setVolume(0) }, enabled = enabled, style = GlassButtonStyle.Glass, compact = true, modifier = Modifier.weight(1f))
      GlassButton(stringResource(R.string.percent_value, 50), onClick = { vm.setVolume(50) }, enabled = enabled, style = GlassButtonStyle.Glass, compact = true, modifier = Modifier.weight(1f))
      GlassButton(stringResource(R.string.action_max), onClick = { vm.setVolume(100) }, enabled = enabled, style = GlassButtonStyle.Glass, compact = true, modifier = Modifier.weight(1f))
    }
  }
}

@Composable
fun PlaybackCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  val playing = state.values.playState
  SectionCard(
    title = stringResource(R.string.playback_title),
    subtitle = when (playing) {
      true -> stringResource(R.string.playback_playing)
      false -> stringResource(R.string.playback_paused)
      null -> stringResource(R.string.playback_idle)
    },
    icon = Icons.Rounded.MusicNote,
    iconColor = g.pink,
  ) {
    Row(
      Modifier.fillMaxWidth().padding(vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GlassIconButton(Icons.Rounded.SkipPrevious, stringResource(R.string.cd_previous), vm::previousTrack, enabled = enabled, size = 54.dp)
      GlassIconButton(
        if (playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        if (playing == true) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
        vm::playPause,
        enabled = enabled,
        size = 72.dp,
        filled = g.pink,
      )
      GlassIconButton(Icons.Rounded.SkipNext, stringResource(R.string.cd_next), vm::nextTrack, enabled = enabled, size = 54.dp)
    }
  }
}

@Composable
fun FindCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  SectionCard(
    title = stringResource(R.string.find_title),
    subtitle = if (state.values.beeping) stringResource(R.string.find_playing) else stringResource(R.string.find_idle),
    icon = Icons.Rounded.NotificationsActive,
    iconColor = g.orange,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassButton(
        stringResource(R.string.action_play_sound),
        onClick = { vm.beep(true) },
        // Never locked: the device does not report whether it is beeping, so a retry must work.
        enabled = enabled,
        accent = g.orange,
        modifier = Modifier.weight(1f),
      )
      GlassButton(
        stringResource(R.string.action_stop),
        onClick = { vm.beep(false) },
        enabled = enabled,
        style = GlassButtonStyle.Glass,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

// ------------------------------------------------------------------ choice cards

@Composable
fun LanguageCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = stringResource(R.string.language_title),
    subtitle = stringResource(R.string.language_subtitle),
    icon = Icons.Rounded.Translate,
    iconColor = Glass.colors.blue,
    labels = listOf("English", "中文"),
    selected = when (state.values.english) {
      true -> 0
      false -> 1
      null -> null
    },
    onSelect = { vm.setEnglish(it == 0) },
  )
}

@Composable
fun MicModeCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = stringResource(R.string.mic_title),
    subtitle = stringResource(R.string.mic_subtitle),
    icon = Icons.Rounded.Mic,
    iconColor = Glass.colors.pink,
    labels = listOf(stringResource(R.string.mic_multimedia), stringResource(R.string.mic_recitation), stringResource(R.string.mic_dictation)),
    selected = state.values.micMode,
    onSelect = vm::setMicMode,
  )
}

@Composable
fun VolumeLimitCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = stringResource(R.string.limit_title),
    subtitle = stringResource(R.string.limit_subtitle),
    icon = Icons.AutoMirrored.Rounded.VolumeDown,
    iconColor = Glass.colors.orange,
    labels = listOf(stringResource(R.string.limit_normal), stringResource(R.string.limit_db, 93), stringResource(R.string.limit_db, 85)),
    selected = when (state.values.volumeLimit) {
      16 -> 0
      8 -> 1
      3 -> 2
      else -> null
    },
    onSelect = { vm.setVolumeLimit(listOf(16, 8, 3)[it]) },
  )
}

@Composable
fun LeakModeCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = stringResource(R.string.leak_title),
    subtitle = stringResource(R.string.leak_subtitle),
    icon = Icons.Rounded.Waves,
    iconColor = Glass.colors.teal,
    labels = listOf(stringResource(R.string.leak_bass), stringResource(R.string.leak_proof), stringResource(R.string.leak_vocal)),
    selected = state.values.leakMode,
    onSelect = vm::setLeakMode,
  )
}

@Composable
fun LightCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = stringResource(R.string.light_title),
    subtitle = stringResource(R.string.light_subtitle),
    icon = Icons.Rounded.Lightbulb,
    iconColor = Glass.colors.yellow,
    labels = listOf(stringResource(R.string.toggle_off), stringResource(R.string.light_steady), stringResource(R.string.light_gradient)),
    selected = state.values.lightMode,
    onSelect = vm::setLightMode,
  )
}

@Composable
fun TouchCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = stringResource(R.string.touch_title),
    subtitle = stringResource(R.string.touch_subtitle),
    icon = Icons.Rounded.TouchApp,
    iconColor = Glass.colors.purple,
    labels = listOf(stringResource(R.string.toggle_off), stringResource(R.string.touch_basic), stringResource(R.string.touch_advanced)),
    selected = state.values.touchControls,
    onSelect = vm::setTouchControls,
  )
}

@Composable
fun HeatingCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  val heating = state.values.heating
  SectionCard(
    title = stringResource(R.string.heating_title),
    subtitle = when {
      heating == null -> stringResource(R.string.heating_idle)
      heating.on -> stringResource(R.string.heating_on_level, heating.level)
      else -> stringResource(R.string.toggle_off)
    },
    icon = Icons.Rounded.LocalFireDepartment,
    iconColor = g.red,
    trailing = {
      GlassSwitch(
        checked = heating?.on == true,
        enabled = enabled,
        onCheckedChange = { vm.setHeating(it, heating?.level ?: 1) },
      )
    },
  ) {
    if (heating?.on == true) {
      ChoiceRow(
        labels = listOf(stringResource(R.string.level_low), stringResource(R.string.level_medium), stringResource(R.string.level_high)),
        selected = (heating.level - 1).coerceIn(0, 2),
        enabled = enabled,
        onSelect = { vm.setHeating(true, it + 1) },
      )
    }
  }
}

/**
 * Spatial audio as one control, like vendor apps: Off / Fixed / Head tracked.
 * Shown instead of a separate spatial tile and head-tracking switch on models with
 * head tracking, so the two can no longer be set into a contradictory state.
 */
@Composable
fun SpatialAudioCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  val spatial = state.values.spatial
  val head = state.values.headTracking
  val selected = when {
    spatial == null -> null
    !spatial -> 0
    head == true -> 2
    else -> 1
  }
  SectionCard(
    title = stringResource(R.string.feature_spatial),
    subtitle = stringResource(R.string.spatial_subtitle),
    icon = Icons.Rounded.SpatialAudio,
    iconColor = g.blue,
  ) {
    ChoiceRow(
      labels = listOf(
        stringResource(R.string.toggle_off),
        stringResource(R.string.spatial_fixed),
        stringResource(R.string.spatial_head),
      ),
      selected = selected,
      enabled = enabled,
      onSelect = vm::setSpatialMode,
    )
    if (selected == 2) {
      GlassButton(
        stringResource(R.string.action_recenter),
        onClick = vm::resetHeadTracking,
        enabled = enabled,
        style = GlassButtonStyle.Glass,
        modifier = Modifier.fillMaxWidth(),
      )
      InfoText(stringResource(R.string.recenter_hint))
    }
    if (state.headTrackingNotApplied) {
      InfoText(stringResource(R.string.head_not_applied))
    }
  }
}

@Composable
private fun ChoiceCard(
  state: AppUiState,
  title: String,
  subtitle: String?,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  iconColor: Color,
  labels: List<String>,
  selected: Int?,
  onSelect: (Int) -> Unit,
) {
  SectionCard(title = title, subtitle = subtitle, icon = icon, iconColor = iconColor) {
    ChoiceRow(
      labels = labels,
      selected = selected,
      enabled = state.controlsEnabled && state.isReady,
      onSelect = onSelect,
    )
  }
}

/** Built-in presets are stored under their English IDs; custom ones keep the user's name. */
@Composable
private fun builtInPresetName(preset: EqPreset): String = when (preset) {
  EqPresets.FLAT -> stringResource(R.string.preset_flat)
  EqPresets.BASS -> stringResource(R.string.preset_bass)
  EqPresets.VOCAL -> stringResource(R.string.preset_vocal)
  EqPresets.TREBLE -> stringResource(R.string.preset_treble)
  EqPresets.LOUDNESS -> stringResource(R.string.preset_loudness)
  else -> preset.name
}

/** Overall level and bass sliders, plus the switch that links the bass to the overall level. */
@Composable
private fun EqLevelControls(state: AppUiState, vm: AppViewModel, enabled: Boolean) {
  val g = Glass.colors
  val linked = state.eqBassLinked
  Column(
    Modifier
      .fillMaxWidth()
      .glass(g, RoundedCornerShape(20.dp))
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    LevelSlider(
      label = stringResource(R.string.eq_master),
      detail = null,
      value = state.eqMaster,
      enabled = enabled,
      accent = g.purple,
      onChange = vm::setEqMaster,
    )
    SwitchRow(
      title = stringResource(R.string.eq_bass_link),
      description = stringResource(R.string.eq_bass_link_desc),
      checked = linked,
      onCheckedChange = vm::setEqBassLinked,
    )
    LevelSlider(
      label = stringResource(R.string.eq_bass),
      detail = stringResource(R.string.eq_bass_range),
      // While linked, the bass slider mirrors the overall level and cannot be moved.
      value = if (linked) state.eqMaster else state.eqBass,
      enabled = enabled && !linked,
      accent = g.pink,
      onChange = vm::setEqBass,
    )
    if (EqLevels.isClipped(state.eqBase, state.eqMaster, state.eqBass, linked)) {
      InfoText(stringResource(R.string.eq_clipped))
    }
    InfoText(stringResource(R.string.eq_level_hint))
  }
}

@Composable
private fun LevelSlider(
  label: String,
  detail: String?,
  value: Int,
  enabled: Boolean,
  accent: Color,
  onChange: (Int) -> Unit,
) {
  val g = Glass.colors
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.titleSmall, color = g.textPrimary)
      if (detail != null) {
        Text(detail, style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
      }
    }
    Text(
      stringResource(R.string.eq_db_value, if (value > 0) "+$value" else "$value"),
      style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr),
      color = if (enabled) g.textPrimary else g.textSecondary,
    )
  }
  GlassSlider(
    value = value.toFloat(),
    onValueChange = { onChange(it.roundToInt()) },
    valueRange = EqLevels.MIN.toFloat()..EqLevels.MAX.toFloat(),
    steps = EqLevels.MAX - EqLevels.MIN - 1,
    enabled = enabled,
    accent = accent,
    modifier = Modifier.semantics { contentDescription = label },
  )
}
