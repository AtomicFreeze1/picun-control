package io.github.picuncontrol.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import io.github.picuncontrol.R
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.picuncontrol.ui.theme.Glass
import io.github.picuncontrol.ui.theme.GlassColors
import io.github.picuncontrol.ui.theme.LocalAnimationsEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =====================================================================================
// Shapes
// =====================================================================================

object GlassShapes {
  val card = RoundedCornerShape(28.dp)
  val tile = RoundedCornerShape(24.dp)
  val capsule = RoundedCornerShape(percent = 50)
  val badge = RoundedCornerShape(9.dp)
}

// =====================================================================================
// Backdrop: animated colour field behind everything
// =====================================================================================

/**
 * Soft drifting colour fields. Values are read only in the draw phase, so the
 * animation never recomposes anything. Static when system animations are off.
 */
@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
  val g = Glass.colors
  val phase: State<Float> = if (LocalAnimationsEnabled.current) {
    rememberInfiniteTransition(label = "liquid").animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(36_000, easing = LinearEasing), RepeatMode.Restart),
      label = "phase",
    )
  } else {
    remember { mutableFloatStateOf(0.12f) }
  }
  Box(
    modifier
      .fillMaxSize()
      .drawBehind {
        drawRect(Brush.verticalGradient(listOf(g.backgroundTop, g.backgroundBottom)))
        val t = phase.value * 2f * PI.toFloat()
        val anchors = BLOB_ANCHORS
        g.blobs.forEachIndexed { i, color ->
          val a = anchors[i % anchors.size]
          val cx = size.width * (a.x + 0.16f * cos(t + i * 1.9f))
          val cy = size.height * (a.y + 0.08f * sin(t * (if (i % 2 == 0) 1f else -1f) + i * 1.3f))
          val r = size.maxDimension * (0.42f + 0.05f * sin(t + i))
          val center = Offset(cx, cy)
          drawCircle(
            brush = Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, r),
            radius = r,
            center = center,
          )
        }
      },
  )
}

private val BLOB_ANCHORS = listOf(
  Offset(0.15f, 0.12f),
  Offset(0.92f, 0.28f),
  Offset(0.10f, 0.70f),
  Offset(0.85f, 0.92f),
)

// =====================================================================================
// Real backdrop blur (Android 12+) for bars floating over scrolling content
// =====================================================================================

/** Holds the recorded content that glass bars blur. */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer)

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
  val layer = rememberGraphicsLayer()
  return remember(layer) { GlassBackdrop(layer) }
}

val BackdropBlurSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Records this node's drawing so a [glassBar] placed at the same origin can blur it. */
fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier =
  if (!BackdropBlurSupported) this else drawWithContent {
    backdrop.layer.record { this@drawWithContent.drawContent() }
    drawLayer(backdrop.layer)
  }

/**
 * Frosted bar: draws a blurred copy of the [GlassBackdrop] under itself, then a
 * tint. Must share its top-left origin with the source. [visibility] is read in
 * the draw phase only (no recomposition while scrolling).
 */
fun Modifier.glassBar(
  backdrop: GlassBackdrop,
  colors: GlassColors,
  visibility: () -> Float,
): Modifier = if (BackdropBlurSupported) {
  drawWithCache {
    val blur = obtainGraphicsLayer()
    val radius = 34.dp.toPx()
    // Decal: pixels outside the recorded area are transparent instead of a stretched copy
    // of the edge row. With Clamp, every line of text crossing the bar's bottom edge was
    // smeared through the whole bar, which looked like flickering.
    blur.renderEffect = BlurEffect(radius, radius, TileMode.Decal)
    // Record more than the bar itself so the blur sees what is just below and beside it.
    val margin = (radius * 2.5f).roundToInt()
    val recordSize = IntSize(size.width.roundToInt() + margin * 2, size.height.roundToInt() + margin)
    val hairline = 0.5.dp.toPx()
    onDrawBehind {
      val p = visibility()
      if (p > 0.001f) {
        blur.alpha = p
        blur.record(recordSize) {
          translate(left = margin.toFloat()) { drawLayer(backdrop.layer) }
        }
        clipRect {
          translate(left = -margin.toFloat()) { drawLayer(blur) }
        }
        drawRect(colors.glassBar.copy(alpha = colors.glassBar.alpha * p))
        drawRect(
          colors.separator.copy(alpha = colors.separator.alpha * p),
          topLeft = Offset(0f, size.height - hairline),
          size = size.copy(height = hairline),
        )
      }
    }
  }
} else {
  drawBehind {
    val p = visibility()
    if (p > 0.001f) {
      drawRect(colors.glassBarFallback.copy(alpha = colors.glassBarFallback.alpha * p))
      val hairline = 0.5.dp.toPx()
      drawRect(
        colors.separator.copy(alpha = colors.separator.alpha * p),
        topLeft = Offset(0f, size.height - hairline),
        size = size.copy(height = hairline),
      )
    }
  }
}

/**
 * Screen frame: a lazy list that scrolls under a frosted top bar.
 * With [barAlwaysVisible] = false the bar turns to glass once content scrolls
 * beneath it (large-title behaviour).
 */
@Composable
fun GlassScreen(
  listState: LazyListState,
  barAlwaysVisible: Boolean = true,
  bar: @Composable (visibility: () -> Float) -> Unit,
  content: LazyListScope.() -> Unit,
) {
  val g = Glass.colors
  val backdrop = rememberGlassBackdrop()
  val density = LocalDensity.current
  var barHeight by remember { mutableIntStateOf(0) }
  val scrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 4 }
  }
  val visibility by animateFloatAsState(
    targetValue = if (barAlwaysVisible || scrolled) 1f else 0f,
    animationSpec = tween(220),
    label = "bar",
  )
  val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  Box(Modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize().glassSource(backdrop),
      contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = with(density) { barHeight.toDp() } + 8.dp,
        bottom = bottomInset + 28.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      content = content,
    )
    Box(
      Modifier
        .fillMaxWidth()
        .onSizeChanged { barHeight = it.height }
        .glassBar(backdrop, g) { visibility }
        .windowInsetsPadding(WindowInsets.statusBars),
    ) {
      bar { visibility }
    }
  }
}

/** Standard bar layout: leading, centred title, trailing actions. */
@Composable
fun GlassTopBar(
  title: String,
  subtitle: String? = null,
  titleAlpha: () -> Float = { 1f },
  leading: (@Composable () -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val g = Glass.colors
  Box(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
      leading?.invoke()
    }
    Column(
      Modifier
        .align(Alignment.Center)
        .padding(horizontal = 104.dp)
        .graphicsAlpha(titleAlpha),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = g.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle != null) {
        Text(
          subtitle,
          style = MaterialTheme.typography.labelMedium,
          color = g.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Row(
      Modifier.align(Alignment.CenterEnd),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      content = actions,
    )
  }
}

/** Alpha that is read lazily in the layer phase (no recomposition while it animates). */
fun Modifier.graphicsAlpha(alpha: () -> Float): Modifier =
  graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }

// =====================================================================================
// Glass surfaces
// =====================================================================================

/** Translucent frosted surface with a bevelled rim and a soft specular sheen. */
fun Modifier.glass(
  colors: GlassColors,
  shape: Shape = GlassShapes.card,
  tint: Color? = null,
): Modifier = this
  .clip(shape)
  .drawBehind {
    drawRect(Brush.verticalGradient(listOf(colors.glassTop, colors.glassBottom)))
    if (tint != null) {
      drawRect(Brush.verticalGradient(listOf(tint.copy(alpha = tint.alpha * 0.9f), tint.copy(alpha = tint.alpha * 0.55f))))
    }
    // Specular sheen from the top-left, like light hitting curved glass.
    drawRect(
      Brush.radialGradient(
        listOf(colors.sheen, Color.Transparent),
        center = Offset(size.width * 0.12f, 0f),
        radius = size.maxDimension * 0.75f,
      ),
    )
  }
  .border(
    BorderStroke(
      1.dp,
      Brush.linearGradient(
        listOf(colors.strokeHighlight, colors.strokeShade, colors.strokeHighlight.copy(alpha = colors.strokeHighlight.alpha * 0.35f)),
        start = Offset.Zero,
        end = Offset.Infinite,
      ),
    ),
    shape,
  )

@Composable
fun GlassPanel(
  modifier: Modifier = Modifier,
  tint: Color? = null,
  shape: Shape = GlassShapes.card,
  contentPadding: PaddingValues = PaddingValues(18.dp),
  verticalSpacing: Dp = 14.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .glass(Glass.colors, shape, tint)
      .padding(contentPadding),
    verticalArrangement = Arrangement.spacedBy(verticalSpacing),
    content = content,
  )
}

/** Rounded-square symbol badge, as used in system settings lists. */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 30.dp) {
  Box(
    Modifier
      .size(size)
      .clip(GlassShapes.badge)
      .background(Brush.verticalGradient(listOf(color.lighten(0.18f), color))),
    contentAlignment = Alignment.Center,
  ) {
    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
  }
}

fun Color.lighten(amount: Float): Color = Color(
  red = red + (1f - red) * amount,
  green = green + (1f - green) * amount,
  blue = blue + (1f - blue) * amount,
  alpha = alpha,
)

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
  Text(
    text.uppercase(),
    style = MaterialTheme.typography.labelMedium,
    color = Glass.colors.textSecondary,
    modifier = modifier.padding(start = 6.dp, top = 6.dp),
  )
}

// =====================================================================================
// Controls
// =====================================================================================

/** Pill switch with a spring-animated thumb. Pass `onCheckedChange = null` inside a toggleable row. */
@Composable
fun GlassSwitch(
  checked: Boolean,
  enabled: Boolean = true,
  onCheckedChange: ((Boolean) -> Unit)? = null,
) {
  val g = Glass.colors
  val track by animateColorAsState(if (checked) g.green else g.fillStrong, label = "track")
  val offset by animateDpAsState(
    targetValue = if (checked) 20.dp else 0.dp,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
    label = "thumb",
  )
  val base = Modifier
    .size(width = 51.dp, height = 31.dp)
    .alpha(if (enabled) 1f else 0.45f)
  val clickable = if (onCheckedChange != null) {
    base.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
  } else {
    base
  }
  Box(clickable.clip(GlassShapes.capsule).background(track)) {
    Box(
      Modifier
        .padding(2.dp)
        .offset { IntOffset(offset.roundToPx(), 0) }
        .size(27.dp)
        .shadow(3.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
        .background(g.thumb, CircleShape),
    )
  }
}

/**
 * Segmented control with a sliding thumb. `selected == null` means the state
 * is unknown (nothing highlighted) – the UI never guesses device state.
 */
@Composable
fun GlassSegmented(
  labels: List<String>,
  selected: Int?,
  enabled: Boolean = true,
  onSelect: (Int) -> Unit,
) {
  val g = Glass.colors
  BoxWithConstraints(
    Modifier
      .fillMaxWidth()
      .height(38.dp)
      .alpha(if (enabled) 1f else 0.5f)
      .clip(RoundedCornerShape(12.dp))
      .background(g.fill)
      .padding(3.dp),
  ) {
    val count = labels.size.coerceAtLeast(1)
    val segment = maxWidth / count
    val thumbX by animateDpAsState(
      targetValue = segment * (selected ?: 0),
      animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
      label = "segment",
    )
    if (selected != null) {
      Box(
        Modifier
          .offset { IntOffset(thumbX.roundToPx(), 0) }
          .width(segment)
          .fillMaxHeight()
          .shadow(2.dp, RoundedCornerShape(9.dp), ambientColor = Color.Black.copy(0.12f), spotColor = Color.Black.copy(0.12f))
          .background(g.segmentThumb, RoundedCornerShape(9.dp)),
      )
    }
    Row(Modifier.fillMaxSize()) {
      labels.forEachIndexed { index, label ->
        val isSelected = selected == index
        Box(
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .selectable(
              selected = isSelected,
              enabled = enabled,
              role = Role.RadioButton,
              onClick = { onSelect(index) },
            ),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(
              fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = g.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
          )
        }
      }
    }
  }
}

/** Material slider with a thick rounded track and a floating white knob. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  steps: Int = 0,
  enabled: Boolean = true,
  accent: Color = Glass.colors.accent,
  onValueChangeFinished: (() -> Unit)? = null,
) {
  val g = Glass.colors
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Slider(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier.alpha(if (enabled) 1f else 0.5f),
    enabled = enabled,
    onValueChangeFinished = onValueChangeFinished,
    interactionSource = interaction,
    steps = steps,
    valueRange = valueRange,
    thumb = {
      val scale by animateFloatAsState(if (pressed) 1.12f else 1f, label = "knob")
      Box(
        Modifier
          .size(26.dp)
          .scale(scale)
          .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(0.3f), spotColor = Color.Black.copy(0.3f))
          .background(g.thumb, CircleShape),
      )
    },
    track = { state -> GlassTrack(state, accent) },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GlassTrack(state: SliderState, accent: Color) {
  val g = Glass.colors
  val range = state.valueRange.endInclusive - state.valueRange.start
  val fraction = if (range <= 0f) 0f else ((state.value - state.valueRange.start) / range).coerceIn(0f, 1f)
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Canvas(
    Modifier
      .fillMaxWidth()
      .height(6.dp),
  ) {
    val h = size.height
    val r = CornerRadius(h / 2, h / 2)
    drawRoundRect(g.fillStrong, cornerRadius = r)
    val w = (size.width * fraction).coerceAtLeast(h)
    // In RTL the slider fills from the right edge.
    val x = if (rtl) size.width - w else 0f
    drawRoundRect(
      Brush.horizontalGradient(
        if (rtl) listOf(accent, accent.lighten(0.25f)) else listOf(accent.lighten(0.25f), accent),
        startX = x,
        endX = x + w,
      ),
      topLeft = Offset(x, 0f),
      size = size.copy(width = w),
      cornerRadius = r,
    )
  }
}

enum class GlassButtonStyle { Filled, Tinted, Glass, Destructive }

@Composable
fun GlassButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  style: GlassButtonStyle = GlassButtonStyle.Filled,
  icon: ImageVector? = null,
  accent: Color = Glass.colors.accent,
  compact: Boolean = false,
) {
  val g = Glass.colors
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
  val color = if (style == GlassButtonStyle.Destructive) g.red else accent
  val content = when (style) {
    GlassButtonStyle.Filled -> Color.White
    // On dark glass the saturated accent alone is too dim to read; lighten it there.
    GlassButtonStyle.Tinted, GlassButtonStyle.Destructive -> if (g.isDark) color.lighten(0.45f) else color
    GlassButtonStyle.Glass -> g.textPrimary
  }
  val shaped = modifier
    .scale(scale)
    .alpha(if (enabled) 1f else 0.42f)
    .heightIn(min = if (compact) 38.dp else 48.dp)
    .let {
      when (style) {
        GlassButtonStyle.Filled -> it
          .clip(GlassShapes.capsule)
          .background(Brush.verticalGradient(listOf(color.lighten(0.15f), color)))
        GlassButtonStyle.Tinted, GlassButtonStyle.Destructive -> it
          .clip(GlassShapes.capsule)
          .background(color.copy(alpha = if (g.isDark) 0.30f else 0.13f))
        GlassButtonStyle.Glass -> it.glass(g, GlassShapes.capsule)
      }
    }
    .clickable(
      interactionSource = interaction,
      indication = null,
      enabled = enabled,
      role = Role.Button,
      onClick = onClick,
    )
    .padding(horizontal = if (compact) 16.dp else 20.dp, vertical = if (compact) 8.dp else 12.dp)
  Row(
    shaped,
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(if (compact) 16.dp else 19.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text,
      style = MaterialTheme.typography.labelLarge,
      color = content,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** Round glass button for bar actions and media keys. */
@Composable
fun GlassIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  size: Dp = 40.dp,
  filled: Color? = null,
  iconOffsetX: Dp = 0.dp,
) {
  val g = Glass.colors
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "press")
  val base = modifier
    .size(size)
    .scale(scale)
    .alpha(if (enabled) 1f else 0.4f)
  val surface = if (filled != null) {
    base
      .shadow(10.dp, CircleShape, ambientColor = filled.copy(0.5f), spotColor = filled.copy(0.5f))
      .clip(CircleShape)
      .background(Brush.verticalGradient(listOf(filled.lighten(0.2f), filled)))
  } else {
    base.glass(g, CircleShape)
  }
  Box(
    surface.clickable(
      interactionSource = interaction,
      indication = null,
      enabled = enabled,
      role = Role.Button,
      onClick = onClick,
    ).semantics { this.contentDescription = contentDescription },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      icon,
      contentDescription = null,
      tint = if (filled != null) Color.White else g.textPrimary,
      modifier = Modifier.size(size * 0.5f).offset(x = iconOffsetX),
    )
  }
}

/** Capsule chip, e.g. EQ presets. */
@Composable
fun GlassChip(
  text: String,
  selected: Boolean,
  onClick: () -> Unit,
  enabled: Boolean = true,
  trailing: (@Composable () -> Unit)? = null,
) {
  val g = Glass.colors
  val bg by animateColorAsState(if (selected) g.accent else Color.Transparent, label = "chip")
  Row(
    Modifier
      .alpha(if (enabled) 1f else 0.45f)
      .then(if (selected) Modifier.clip(GlassShapes.capsule) else Modifier.glass(g, GlassShapes.capsule))
      .background(bg, GlassShapes.capsule)
      .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
      .padding(start = 16.dp, end = if (trailing != null) 6.dp else 16.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text,
      style = MaterialTheme.typography.labelLarge,
      color = if (selected) Color.White else g.textPrimary,
      maxLines = 1,
    )
    if (trailing != null) {
      Spacer(Modifier.width(4.dp))
      trailing()
    }
  }
}

/**
 * Control-centre style toggle tile. `checked == null` = not reported yet;
 * the tile then reads "—" and is drawn as off.
 */
@Composable
fun QuickTile(
  title: String,
  icon: ImageVector,
  checked: Boolean?,
  accent: Color,
  enabled: Boolean,
  onToggle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val g = Glass.colors
  val on = checked == true
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.95f else 1f, label = "tile")
  val fill by animateColorAsState(if (on) accent else Color.Transparent, label = "tileFill")
  val state = when (checked) {
    true -> stringResource(R.string.toggle_on)
    false -> stringResource(R.string.toggle_off)
    null -> "—"
  }
  Column(
    modifier
      .scale(scale)
      .alpha(if (enabled) 1f else 0.5f)
      .glass(g, GlassShapes.tile)
      .background(
        Brush.verticalGradient(listOf(fill.lighten(0.12f), fill)),
        GlassShapes.tile,
      )
      .toggleable(
        value = on,
        enabled = enabled,
        role = Role.Switch,
        interactionSource = interaction,
        indication = null,
        onValueChange = onToggle,
      )
      .semantics { stateDescription = state }
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      Modifier
        .size(38.dp)
        .clip(CircleShape)
        .background(if (on) Color.White.copy(alpha = 0.25f) else accent.copy(alpha = if (g.isDark) 0.25f else 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = null, tint = if (on) Color.White else accent, modifier = Modifier.size(21.dp))
    }
    Column {
      Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = if (on) Color.White else g.textPrimary,
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        state,
        style = MaterialTheme.typography.labelMedium,
        color = if (on) Color.White.copy(alpha = 0.8f) else g.textSecondary,
      )
    }
  }
}

/** Big round option (noise control modes). */
@Composable
fun ModeOrb(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  accent: Color,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val g = Glass.colors
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.92f else if (selected) 1.04f else 1f, label = "orb")
  Column(
    modifier
      .alpha(if (enabled) 1f else 0.5f)
      .selectable(
        selected = selected,
        enabled = enabled,
        role = Role.RadioButton,
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
      ),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val orb = Modifier
      .size(64.dp)
      .scale(scale)
    Box(
      if (selected) {
        orb
          .shadow(14.dp, CircleShape, ambientColor = accent.copy(0.6f), spotColor = accent.copy(0.6f))
          .clip(CircleShape)
          .background(Brush.verticalGradient(listOf(accent.lighten(0.22f), accent)))
      } else {
        orb.glass(g, CircleShape)
      },
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = null, tint = if (selected) Color.White else g.textPrimary, modifier = Modifier.size(28.dp))
    }
    Text(
      label,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
      color = if (selected) g.textPrimary else g.textSecondary,
      textAlign = TextAlign.Center,
      maxLines = 2,
      minLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** Ring gauge for one earbud's battery. */
@Composable
fun BatteryRing(
  label: String,
  percent: Int?,
  modifier: Modifier = Modifier,
  singleBattery: Boolean = false,
) {
  val g = Glass.colors
  val target = (percent ?: 0).coerceIn(0, 100) / 100f
  val progress by animateFloatAsState(target, animationSpec = tween(900), label = "battery")
  val color = when {
    percent == null -> g.textTertiary
    percent <= 10 -> g.red
    percent <= 20 -> g.orange
    else -> g.green
  }
  val percentText = percent?.let { stringResource(R.string.percent_value, it) }
  val valueText = percentText ?: stringResource(R.string.unknown_value)
  val description = if (singleBattery) {
    stringResource(R.string.battery_single_cd, valueText)
  } else {
    stringResource(R.string.battery_cd, label, valueText)
  }
  Column(
    modifier.semantics(mergeDescendants = true) { contentDescription = description },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
      Canvas(Modifier.fillMaxSize()) {
        val stroke = 7.dp.toPx()
        val inset = stroke / 2
        val arcSize = size.copy(width = size.width - stroke, height = size.height - stroke)
        drawArc(g.fillStrong, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        if (percent != null) {
          drawArc(
            Brush.sweepGradient(listOf(color.lighten(0.3f), color, color.lighten(0.3f))),
            -90f,
            360f * progress,
            false,
            Offset(inset, inset),
            arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
          )
        }
      }
      Text(
        percentText ?: "—",
        style = MaterialTheme.typography.titleSmall,
        color = g.textPrimary,
      )
    }
    Text(label, style = MaterialTheme.typography.labelMedium, color = g.textSecondary)
  }
}

/** Small capsule with a coloured status dot; the dot pulses while [busy]. */
@Composable
fun StatusPill(text: String, color: Color, busy: Boolean = false) {
  val g = Glass.colors
  val pulse: State<Float> = if (busy && LocalAnimationsEnabled.current) {
    rememberInfiniteTransition(label = "pulse").animateFloat(
      0.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dot",
    )
  } else {
    remember { mutableFloatStateOf(1f) }
  }
  Row(
    Modifier
      .glass(g, GlassShapes.capsule)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier
        .size(8.dp)
        .drawBehind { drawCircle(color.copy(alpha = pulse.value)) },
    )
    Spacer(Modifier.width(7.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, color = g.textPrimary, maxLines = 1)
  }
}

/** Signal bars from RSSI. */
@Composable
fun SignalBars(rssi: Int, modifier: Modifier = Modifier) {
  val g = Glass.colors
  val bars = when {
    rssi == 0 -> 0
    rssi >= -60 -> 4
    rssi >= -70 -> 3
    rssi >= -80 -> 2
    else -> 1
  }
  val description = stringResource(R.string.signal_cd, rssi)
  Canvas(
    modifier
      .size(width = 18.dp, height = 14.dp)
      .semantics { contentDescription = description },
  ) {
    val gap = 2.dp.toPx()
    val w = (size.width - gap * 3) / 4
    for (i in 0 until 4) {
      val h = size.height * (0.35f + 0.65f * (i + 1) / 4f)
      drawRoundRect(
        if (i < bars) g.textPrimary else g.fillStrong,
        topLeft = Offset(i * (w + gap), size.height - h),
        size = androidx.compose.ui.geometry.Size(w, h),
        cornerRadius = CornerRadius(w / 3, w / 3),
      )
    }
  }
}

/** Expanding rings behind an icon while scanning. */
@Composable
fun RadarPulse(active: Boolean, color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  val progress: State<Float> = if (active && LocalAnimationsEnabled.current) {
    rememberInfiniteTransition(label = "radar").animateFloat(
      0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "ring",
    )
  } else {
    remember { mutableFloatStateOf(0f) }
  }
  Box(
    modifier.drawBehind {
      if (active) {
        val maxR = size.minDimension / 2
        for (k in 0 until 3) {
          val p = (progress.value + k / 3f) % 1f
          drawCircle(color.copy(alpha = (1f - p) * 0.35f), radius = maxR * (0.35f + 0.65f * p))
        }
      }
    },
    contentAlignment = Alignment.Center,
  ) { content() }
}
