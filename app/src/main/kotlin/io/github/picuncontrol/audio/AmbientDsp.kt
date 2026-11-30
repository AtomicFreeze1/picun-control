package io.github.picuncontrol.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Signal processing for "ambient through the phone/tablet" (Live-Listen style):
 * phone microphone -> filters -> gain -> limiter -> headphones.
 *
 * Pure Kotlin on FloatArrays (samples in -1..1) so it is unit-tested on the JVM.
 */

/** RBJ biquad (Direct Form I). Coefficients normalised by a0. */
class Biquad private constructor(
  private val b0: Float,
  private val b1: Float,
  private val b2: Float,
  private val a1: Float,
  private val a2: Float,
) {
  private var x1 = 0f
  private var x2 = 0f
  private var y1 = 0f
  private var y2 = 0f

  fun process(x: Float): Float {
    val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
    x2 = x1; x1 = x
    y2 = y1; y1 = y
    return y
  }

  fun reset() {
    x1 = 0f; x2 = 0f; y1 = 0f; y2 = 0f
  }

  companion object {
    /** Removes rumble and handling noise below [cutoffHz]. */
    fun highPass(sampleRate: Int, cutoffHz: Double, q: Double = 0.707): Biquad {
      val w = 2 * PI * cutoffHz / sampleRate
      val alpha = sin(w) / (2 * q)
      val c = cos(w)
      val a0 = 1 + alpha
      return Biquad(
        ((1 + c) / 2 / a0).toFloat(),
        (-(1 + c) / a0).toFloat(),
        ((1 + c) / 2 / a0).toFloat(),
        (-2 * c / a0).toFloat(),
        ((1 - alpha) / a0).toFloat(),
      )
    }

    /** Bell boost/cut of [gainDb] around [centerHz], e.g. speech presence at 2–3 kHz. */
    fun peaking(sampleRate: Int, centerHz: Double, gainDb: Double, q: Double): Biquad {
      val a = 10.0.pow(gainDb / 40)
      val w = 2 * PI * centerHz / sampleRate
      val alpha = sin(w) / (2 * q)
      val c = cos(w)
      val a0 = 1 + alpha / a
      return Biquad(
        ((1 + alpha * a) / a0).toFloat(),
        (-2 * c / a0).toFloat(),
        ((1 - alpha * a) / a0).toFloat(),
        (-2 * c / a0).toFloat(),
        ((1 - alpha / a) / a0).toFloat(),
      )
    }
  }
}

/**
 * Fast-attack / slow-release peak limiter. Output never exceeds [ceiling], which
 * protects hearing against sudden loud sounds near the microphone.
 */
class Limiter(
  sampleRate: Int,
  private val ceiling: Float = 0.7f,
  releaseMs: Double = 150.0,
) {
  private val release = (1.0 - 1.0 / (releaseMs / 1000.0 * sampleRate)).toFloat()
  private var envelope = 0f

  fun process(x: Float): Float {
    val level = abs(x)
    envelope = if (level > envelope) level else envelope * release + level * (1 - release)
    val gain = if (envelope > ceiling) ceiling / envelope else 1f
    return (x * gain).coerceIn(-ceiling, ceiling)
  }
}

/** User settings, applied live. */
data class AmbientSettings(
  /** Extra gain in dB, 0..[MAX_GAIN_DB]. */
  val gainDb: Int = 6,
  /** Emphasise speech: presence boost and stronger low cut. */
  val speech: Boolean = true,
) {
  companion object {
    const val MAX_GAIN_DB = 20
  }
}

/** The whole chain for one mono stream. Not thread-safe; owned by the audio thread. */
class AmbientChain(private val sampleRate: Int) {
  private val rumble = Biquad.highPass(sampleRate, 100.0)
  private val speechLowCut = Biquad.highPass(sampleRate, 250.0)
  private val presence = Biquad.peaking(sampleRate, 2500.0, 6.0, 1.0)
  private val limiter = Limiter(sampleRate)

  fun process(buffer: FloatArray, count: Int, settings: AmbientSettings) {
    val gain = dbToLinear(settings.gainDb.coerceIn(0, AmbientSettings.MAX_GAIN_DB).toDouble())
    for (i in 0 until count) {
      var s = rumble.process(buffer[i])
      if (settings.speech) s = presence.process(speechLowCut.process(s))
      buffer[i] = limiter.process(s * gain)
    }
  }

  companion object {
    fun dbToLinear(db: Double): Float = 10.0.pow(db / 20).toFloat()

    /** RMS of a block, for tests and level metering. */
    fun rms(buffer: FloatArray, from: Int = 0, to: Int = buffer.size): Double {
      var sum = 0.0
      for (i in from until to) sum += buffer[i].toDouble() * buffer[i]
      return sqrt(sum / (to - from).coerceAtLeast(1))
    }
  }
}
