package io.github.picuncontrol.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.unit.dp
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
    title = "Equalizer",
    subtitle = when {
      eqEnabled == null -> "Waiting for the earbuds…"
      eqEnabled -> "On · 10 bands, −6…+6 dB"
      else -> "Off"
    },
    icon = Icons.Rounded.Equalizer,
    iconColor = g.purple,
    trailing = {
      GlassSwitch(checked = eqEnabled == true, enabled = enabled, onCheckedChange = vm::setEqEnabled)
    },
  ) {
    EqCurve(draft, active = eqEnabled == true)

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EqPresets.BUILT_IN.forEach { preset ->
        GlassChip(
          text = preset.name,
          selected = preset.gains == draft,
          onClick = { vm.applyEqPreset(preset) },
          enabled = enabled,
        )
      }
      state.customPresets.forEach { preset ->
        GlassChip(
          text = preset.name,
          selected = preset.gains == draft,
          onClick = { vm.applyEqPreset(preset) },
          enabled = enabled,
          trailing = {
            Box(
              Modifier
                .size(22.dp)
                .clip(CircleShape)
                .clickable(onClick = { vm.deleteCustomPreset(preset.name) })
                .semantics { contentDescription = "Delete preset ${preset.name}" },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (preset.gains == draft) Color.White else g.textSecondary,
              )
            }
          },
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
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.End,
            color = g.textPrimary,
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassButton(
        if (state.eqDirty) "Apply" else "Applied",
        onClick = vm::applyEq,
        enabled = enabled && state.eqDirty,
        accent = g.purple,
        modifier = Modifier.weight(1f),
      )
      GlassButton(
        "Save preset",
        onClick = { saveOpen = true },
        enabled = enabled,
        style = GlassButtonStyle.Glass,
        icon = Icons.Rounded.Save,
        modifier = Modifier.weight(1f),
      )
    }

    if (state.model?.supportsIndexPresets == true) {
      InfoText(
        "This model accepts preset numbers rather than raw gains in the official app. " +
          "Custom bands may be ignored by the firmware.",
      )
    } else {
      InfoText("Custom presets are stored on this phone only.")
    }
  }

  if (saveOpen) {
    var name by rememberSaveable { mutableStateOf("") }
    GlassAlert(
      title = "Save EQ preset",
      onDismiss = { saveOpen = false },
      confirmLabel = "Save",
      confirmEnabled = name.isNotBlank(),
      onConfirm = {
        vm.saveCustomPreset(name)
        saveOpen = false
      },
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Saved locally for this pair of earbuds.")
        OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(24) },
          label = { Text("Preset name") },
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
  Canvas(
    Modifier
      .fillMaxWidth()
      .height(86.dp)
      .clip(RoundedCornerShape(18.dp))
      .glass(g, RoundedCornerShape(18.dp))
      .semantics { contentDescription = "Equalizer curve" },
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
  val level = noise?.level ?: 14
  var levelSlider by remember(level) { mutableFloatStateOf(nearestAncIndex(level).toFloat()) }

  SectionCard(
    title = "Noise control",
    subtitle = when (noise?.mode) {
      NoiseMode.OFF -> "Off"
      NoiseMode.ANC -> "Noise cancelling" + if (familyA && noise.level != 0) " · level ${noise.level}" else ""
      NoiseMode.TRANSPARENCY -> "Transparency" + if (familyA && noise.level != 0) " · level ${noise.level}" else ""
      null -> "Waiting for the earbuds…"
    },
    icon = Icons.Rounded.NoiseAware,
    iconColor = g.indigo,
  ) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
      ModeOrb("Off", Icons.Rounded.NoiseControlOff, noise?.mode == NoiseMode.OFF, Color(0xFF8E8E93), enabled, {
        vm.setNoiseMode(NoiseMode.OFF)
      })
      ModeOrb("Noise cancel", Icons.Rounded.NoiseAware, noise?.mode == NoiseMode.ANC, g.indigo, enabled, {
        vm.setNoiseMode(NoiseMode.ANC)
      })
      ModeOrb("Transparency", Icons.Rounded.Hearing, noise?.mode == NoiseMode.TRANSPARENCY, g.teal, enabled, {
        vm.setNoiseMode(NoiseMode.TRANSPARENCY)
      })
    }

    if (familyA && noise?.mode == NoiseMode.ANC) {
      Text("Strength", style = MaterialTheme.typography.labelLarge, color = g.textPrimary)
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
        Text("Low", style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
        Text("High", style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
      }
      GlassButton(
        if (state.adaptiveDetecting) "Adapting…" else "Run adaptive ANC",
        onClick = vm::startAdaptiveNoise,
        enabled = enabled && !state.adaptiveDetecting,
        style = GlassButtonStyle.Tinted,
        accent = g.indigo,
        icon = Icons.Rounded.AutoAwesome,
        modifier = Modifier.fillMaxWidth(),
      )
      if (state.values.adaptiveLevel != null) {
        InfoText("Last adaptive result: ${state.values.adaptiveLevel}")
      }
    }

    if (familyA && noise?.mode == NoiseMode.TRANSPARENCY) {
      Text("Transparency level", style = MaterialTheme.typography.labelLarge, color = g.textPrimary)
      ChoiceRow(
        labels = listOf("Low", "Medium", "High"),
        selected = when (noise.level) {
          2 -> 0
          8 -> 1
          14 -> 2
          else -> null
        },
        enabled = enabled,
        onSelect = { index -> vm.setTransparencyLevel(listOf(2, 8, 14)[index]) },
      )
    }

    if (!familyA) {
      InfoText("Family B firmware only exposes off, ANC and transparency — no levels.")
    }
  }
}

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
    title = "Volume",
    subtitle = when {
      volume == null -> "Waiting for the earbuds…"
      slider.roundToInt() == volume -> "$volume%"
      else -> "${slider.roundToInt()}% · earbuds report $volume%"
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
      GlassButton("Mute", onClick = { vm.setVolume(0) }, enabled = enabled, style = GlassButtonStyle.Glass, compact = true, modifier = Modifier.weight(1f))
      GlassButton("50%", onClick = { vm.setVolume(50) }, enabled = enabled, style = GlassButtonStyle.Glass, compact = true, modifier = Modifier.weight(1f))
      GlassButton("Max", onClick = { vm.setVolume(100) }, enabled = enabled, style = GlassButtonStyle.Glass, compact = true, modifier = Modifier.weight(1f))
    }
  }
}

@Composable
fun PlaybackCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  val playing = state.values.playState
  SectionCard(
    title = "Playback",
    subtitle = when (playing) {
      true -> "Playing · media keys go to the connected source"
      false -> "Paused · media keys go to the connected source"
      null -> "Sends media keys to the connected source."
    },
    icon = Icons.Rounded.MusicNote,
    iconColor = g.pink,
  ) {
    Row(
      Modifier.fillMaxWidth().padding(vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GlassIconButton(Icons.Rounded.SkipPrevious, "Previous track", vm::previousTrack, enabled = enabled, size = 54.dp)
      GlassIconButton(
        if (playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        if (playing == true) "Pause" else "Play",
        vm::playPause,
        enabled = enabled,
        size = 72.dp,
        filled = g.pink,
      )
      GlassIconButton(Icons.Rounded.SkipNext, "Next track", vm::nextTrack, enabled = enabled, size = 54.dp)
    }
  }
}

@Composable
fun FindCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  SectionCard(
    title = "Find my earbuds",
    subtitle = if (state.values.beeping) "Playing a locating sound…" else "Plays a locating beep through the earbuds.",
    icon = Icons.Rounded.NotificationsActive,
    iconColor = g.orange,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassButton(
        "Play sound",
        onClick = { vm.beep(true) },
        enabled = enabled && !state.values.beeping,
        accent = g.orange,
        modifier = Modifier.weight(1f),
      )
      GlassButton(
        "Stop",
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
    title = "Prompt language",
    subtitle = "Language of the voice prompts stored in the earbuds.",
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
    title = "Mic mode",
    subtitle = "How the earbud microphones are used.",
    icon = Icons.Rounded.Mic,
    iconColor = Glass.colors.pink,
    labels = listOf("Multimedia", "Recitation", "Dictation"),
    selected = state.values.micMode,
    onSelect = vm::setMicMode,
  )
}

@Composable
fun VolumeLimitCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = "Volume limit",
    subtitle = "Caps the maximum output of the earbuds.",
    icon = Icons.AutoMirrored.Rounded.VolumeDown,
    iconColor = Glass.colors.orange,
    labels = listOf("Normal", "93 dB", "85 dB"),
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
    title = "Sound mode",
    subtitle = "Leak-proof tuning for the earbuds' open design.",
    icon = Icons.Rounded.Waves,
    iconColor = Glass.colors.teal,
    labels = listOf("Bass boost", "Leak-proof", "Vocal"),
    selected = state.values.leakMode,
    onSelect = vm::setLeakMode,
  )
}

@Composable
fun LightCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = "RGB light",
    subtitle = "Lighting effect on the earbuds.",
    icon = Icons.Rounded.Lightbulb,
    iconColor = Glass.colors.yellow,
    labels = listOf("Off", "Steady", "Gradient"),
    selected = state.values.lightMode,
    onSelect = vm::setLightMode,
  )
}

@Composable
fun TouchCard(state: AppUiState, vm: AppViewModel) {
  ChoiceCard(
    state = state,
    title = "Touch controls",
    subtitle = "Touch gestures on the earbuds.",
    icon = Icons.Rounded.TouchApp,
    iconColor = Glass.colors.purple,
    labels = listOf("Off", "Basic", "Advanced"),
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
    title = "Heating",
    subtitle = when {
      heating == null -> "Gaming-headset ear-cup heating."
      heating.on -> "On · level ${heating.level}"
      else -> "Off"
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
        labels = listOf("Low", "Medium", "High"),
        selected = (heating.level - 1).coerceIn(0, 2),
        enabled = enabled,
        onSelect = { vm.setHeating(true, it + 1) },
      )
    }
  }
}

@Composable
fun HeadTrackingCard(state: AppUiState, vm: AppViewModel) {
  val g = Glass.colors
  val enabled = state.controlsEnabled && state.isReady
  SectionCard(
    title = "Head tracking",
    subtitle = "Spatial audio follows your head.",
    icon = Icons.Rounded.SpatialAudio,
    iconColor = g.indigo,
    trailing = {
      GlassSwitch(
        checked = state.values.headTracking == true,
        enabled = enabled,
        onCheckedChange = vm::setHeadTracking,
      )
    },
  ) {
    GlassButton(
      "Recenter",
      onClick = vm::resetHeadTracking,
      enabled = enabled && state.values.headTracking == true,
      style = GlassButtonStyle.Glass,
      modifier = Modifier.fillMaxWidth(),
    )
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
