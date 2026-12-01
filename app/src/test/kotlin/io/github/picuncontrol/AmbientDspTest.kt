package io.github.picuncontrol

import io.github.picuncontrol.audio.AmbientChain
import io.github.picuncontrol.audio.AmbientSettings
import io.github.picuncontrol.audio.Biquad
import io.github.picuncontrol.audio.Limiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AmbientDspTest {
  private val rate = 48_000

  private fun sine(freq: Double, amp: Float, n: Int = rate) =
    FloatArray(n) { (amp * sin(2 * PI * freq * it / rate)).toFloat() }

  /** RMS after the filter has settled (second half of the signal). */
  private fun filteredRms(filter: Biquad, input: FloatArray): Double {
    val out = FloatArray(input.size) { filter.process(input[it]) }
    return AmbientChain.rms(out, out.size / 2, out.size)
  }

  @Test fun highPassRemovesRumbleAndKeepsVoice() {
    val inRms = AmbientChain.rms(sine(1000.0, 0.5f))
    assertTrue(filteredRms(Biquad.highPass(rate, 100.0), sine(20.0, 0.5f)) < inRms * 0.05)
    assertEquals(inRms, filteredRms(Biquad.highPass(rate, 100.0), sine(1000.0, 0.5f)), inRms * 0.02)
  }

  @Test fun presenceBoostRaisesSpeechBandByAboutSixDb() {
    val inRms = AmbientChain.rms(sine(2500.0, 0.1f))
    val outRms = filteredRms(Biquad.peaking(rate, 2500.0, 6.0, 1.0), sine(2500.0, 0.1f))
    assertEquals(2.0, outRms / inRms, 0.05) // +6 dB = x2
    // Far away from the band it stays close to unity.
    val lowIn = AmbientChain.rms(sine(200.0, 0.1f))
    assertEquals(1.0, filteredRms(Biquad.peaking(rate, 2500.0, 6.0, 1.0), sine(200.0, 0.1f)) / lowIn, 0.1)
  }

  @Test fun limiterNeverExceedsCeiling() {
    val limiter = Limiter(rate, ceiling = 0.7f)
    val loud = sine(1000.0, 5f)
    for (x in loud) assertTrue(abs(limiter.process(x)) <= 0.7f + 1e-6f)
  }

  @Test fun chainAppliesGainAndStaysWithinLimits() {
    val chain = AmbientChain(rate)
    val quiet = sine(1000.0, 0.01f)
    val inRms = AmbientChain.rms(quiet, rate / 2, rate)
    chain.process(quiet, quiet.size, AmbientSettings(gainDb = 20, speech = false))
    val gained = AmbientChain.rms(quiet, rate / 2, rate) / inRms
    assertEquals(10.0, gained, 0.5) // +20 dB = x10
    val loud = sine(1000.0, 1f)
    AmbientChain(rate).process(loud, loud.size, AmbientSettings(gainDb = 20, speech = true))
    assertTrue(loud.all { abs(it) <= 0.7f + 1e-6f })
  }

  @Test fun gainIsClampedToTheSafeMaximum() {
    val a = sine(1000.0, 0.001f)
    val b = a.copyOf()
    AmbientChain(rate).process(a, a.size, AmbientSettings(gainDb = 99, speech = false))
    AmbientChain(rate).process(b, b.size, AmbientSettings(gainDb = AmbientSettings.MAX_GAIN_DB, speech = false))
    assertEquals(AmbientChain.rms(b), AmbientChain.rms(a), 1e-9)
  }
}
