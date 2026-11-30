package io.github.picuncontrol.data

import kotlin.math.roundToInt

/**
 * Overall level and bass offsets on top of a 10-band EQ curve.
 *
 * The user's curve ("base") is kept separately from the offsets, so moving a
 * slider back and forth never destroys the curve, even when bands hit the
 * ±6 dB limit of the earbuds in between. Pure Kotlin, unit-tested.
 */
object EqLevels {
  const val MIN = -6
  const val MAX = 6

  /** Share of the bass offset per band: 31/62/125 Hz fully, 250 Hz half, the rest none. */
  private val BASS_WEIGHTS = floatArrayOf(1f, 1f, 1f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f)

  /**
   * Offset in dB applied to [index]. With [bassLinked] the bass follows the
   * overall level, so every band moves by [master].
   */
  fun bandOffset(index: Int, master: Int, bass: Int, bassLinked: Boolean): Int {
    if (bassLinked) return master
    val w = BASS_WEIGHTS.getOrElse(index) { 0f }
    return (w * bass + (1f - w) * master).roundToInt()
  }

  /** Gains sent to the earbuds: base + offset, clamped to what the firmware accepts. */
  fun effective(base: List<Int>, master: Int, bass: Int, bassLinked: Boolean): List<Int> =
    List(10) { i -> ((base.getOrNull(i) ?: 0) + bandOffset(i, master, bass, bassLinked)).coerceIn(MIN, MAX) }

  /** True when at least one band had to be clamped. */
  fun isClipped(base: List<Int>, master: Int, bass: Int, bassLinked: Boolean): Boolean =
    (0 until 10).any { i ->
      val raw = (base.getOrNull(i) ?: 0) + bandOffset(i, master, bass, bassLinked)
      raw < MIN || raw > MAX
    }

  /** Base value that makes band [index] come out at [effectiveGain] with the current offsets. */
  fun baseFor(index: Int, effectiveGain: Int, master: Int, bass: Int, bassLinked: Boolean): Int =
    effectiveGain.coerceIn(MIN, MAX) - bandOffset(index, master, bass, bassLinked)
}
