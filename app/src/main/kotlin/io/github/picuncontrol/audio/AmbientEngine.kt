package io.github.picuncontrol.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Process

/**
 * Live "ambient through the phone": built-in microphone -> [AmbientChain] -> headphones.
 *
 * Runs on its own high-priority thread. Nothing is recorded to storage or sent anywhere.
 * Plays through USAGE_MEDIA so Android keeps the high-quality A2DP link (no call mode).
 */
class AmbientEngine(private val context: Context, private val settings: () -> AmbientSettings) {
  @Volatile private var running = false
  private var thread: Thread? = null

  val isRunning: Boolean get() = running

  /** True when audio would go to Bluetooth headphones, never to the phone's own speaker. */
  fun headphonesConnected(): Boolean {
    val am = context.getSystemService(AudioManager::class.java) ?: return false
    return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in BLUETOOTH_OUTPUTS }
  }

  @SuppressLint("MissingPermission") // RECORD_AUDIO is requested by the UI before starting.
  fun start(): Boolean {
    if (running) return true
    if (!headphonesConnected()) return false
    val minIn = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val minOut = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    if (minIn <= 0 || minOut <= 0) return false

    val record = runCatching {
      AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minIn * 2)
    }.getOrNull() ?: return false
    if (record.state != AudioRecord.STATE_INITIALIZED) {
      record.release()
      return false
    }
    // Always the phone's own microphone, never the headset's (that would force call mode).
    context.getSystemService(AudioManager::class.java)
      ?.getDevices(AudioManager.GET_DEVICES_INPUTS)
      ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
      ?.let { record.setPreferredDevice(it) }

    val track = runCatching {
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build(),
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build(),
        )
        .setBufferSizeInBytes(minOut)
        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
    }.getOrNull()
    if (track == null) {
      record.release()
      return false
    }

    val suppressor = if (NoiseSuppressor.isAvailable()) {
      runCatching { NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
    } else {
      null
    }

    running = true
    thread = Thread({
      Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
      val chain = AmbientChain(RATE)
      val shorts = ShortArray(FRAMES)
      val floats = FloatArray(FRAMES)
      try {
        record.startRecording()
        track.play()
        while (running) {
          val n = record.read(shorts, 0, FRAMES)
          if (n <= 0) continue
          val current = settings()
          suppressor?.enabled = current.speech
          for (i in 0 until n) floats[i] = shorts[i] / 32768f
          chain.process(floats, n, current)
          for (i in 0 until n) shorts[i] = (floats[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
          track.write(shorts, 0, n)
        }
      } catch (_: Throwable) {
        // Device lost or audio error: stop quietly; the controller resets the UI state.
      } finally {
        running = false
        runCatching { record.stop() }
        runCatching { track.stop() }
        suppressor?.release()
        record.release()
        track.release()
      }
    }, "picun-ambient").apply { start() }
    return true
  }

  fun stop() {
    running = false
    thread?.join(500)
    thread = null
  }

  private companion object {
    const val RATE = 48_000
    const val FRAMES = 240 // 5 ms blocks keep the added latency small
    // TYPE_BLE_HEADSET (26) is a plain int constant; older systems simply never report it.
    @android.annotation.SuppressLint("InlinedApi")
    val BLUETOOTH_OUTPUTS = setOf(
      AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
      AudioDeviceInfo.TYPE_BLE_HEADSET,
    )
  }
}
