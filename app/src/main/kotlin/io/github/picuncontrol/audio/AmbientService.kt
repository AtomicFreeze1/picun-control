package io.github.picuncontrol.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.picuncontrol.MainActivity
import io.github.picuncontrol.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App-wide state of the ambient feature, shared by the UI and the service. */
object Ambient {
  private val _running = MutableStateFlow(false)
  val running: StateFlow<Boolean> = _running.asStateFlow()

  private val _settings = MutableStateFlow(AmbientSettings())
  val settings: StateFlow<AmbientSettings> = _settings.asStateFlow()

  /** Why the last start failed (shown once by the UI), or null. */
  enum class Problem { NO_HEADPHONES, AUDIO_UNAVAILABLE }

  private val _problem = MutableStateFlow<Problem?>(null)
  val problem: StateFlow<Problem?> = _problem.asStateFlow()

  fun update(settings: AmbientSettings) {
    _settings.value = settings
  }

  fun start(context: Context) {
    _problem.value = null
    ContextCompat.startForegroundService(context, Intent(context, AmbientService::class.java))
  }

  fun stop(context: Context) {
    context.stopService(Intent(context, AmbientService::class.java))
  }

  fun consumeProblem() {
    _problem.value = null
  }

  internal fun setRunning(value: Boolean) {
    _running.value = value
  }

  internal fun report(problem: Problem) {
    _problem.value = problem
  }
}

/**
 * Foreground service so the ambient feed keeps working with the screen off.
 * Stops itself when the Bluetooth headphones disappear, so the phone speaker
 * can never feed back into the microphone.
 */
class AmbientService : Service() {
  private lateinit var engine: AmbientEngine
  private val main = Handler(Looper.getMainLooper())

  private val deviceCallback = object : AudioDeviceCallback() {
    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
      if (!engine.headphonesConnected()) {
        Ambient.report(Ambient.Problem.NO_HEADPHONES)
        stopSelf()
      }
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    engine = AmbientEngine(this) { Ambient.settings.value }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopSelf()
      return START_NOT_STICKY
    }
    val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
    val started = runCatching {
      ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
    }.isSuccess
    if (!started) {
      Ambient.report(Ambient.Problem.AUDIO_UNAVAILABLE)
      stopSelf()
      return START_NOT_STICKY
    }
    if (!engine.headphonesConnected()) {
      Ambient.report(Ambient.Problem.NO_HEADPHONES)
      stopSelf()
      return START_NOT_STICKY
    }
    if (!engine.start()) {
      Ambient.report(Ambient.Problem.AUDIO_UNAVAILABLE)
      stopSelf()
      return START_NOT_STICKY
    }
    getSystemService(AudioManager::class.java)?.registerAudioDeviceCallback(deviceCallback, main)
    Ambient.setRunning(true)
    watchEngine()
    return START_NOT_STICKY
  }

  /** If the audio thread ends on its own (device error), end the service too. */
  private fun watchEngine() {
    main.postDelayed({
      if (engine.isRunning) watchEngine() else stopSelf()
    }, 1_000)
  }

  override fun onDestroy() {
    main.removeCallbacksAndMessages(null)
    runCatching { getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(deviceCallback) }
    engine.stop()
    Ambient.setRunning(false)
    super.onDestroy()
  }

  private fun notification(): Notification {
    val nm = getSystemService(NotificationManager::class.java)
    nm?.createNotificationChannel(
      NotificationChannel(CHANNEL, getString(R.string.ambient_channel), NotificationManager.IMPORTANCE_LOW),
    )
    val open = PendingIntent.getActivity(
      this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
    val stop = PendingIntent.getService(
      this, 1, Intent(this, AmbientService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
    )
    return Notification.Builder(this, CHANNEL)
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle(getString(R.string.ambient_title))
      .setContentText(getString(R.string.ambient_notification))
      .setContentIntent(open)
      .setOngoing(true)
      .addAction(Notification.Action.Builder(null, getString(R.string.action_stop), stop).build())
      .build()
  }

  private companion object {
    const val CHANNEL = "ambient"
    const val NOTIFICATION_ID = 7
    const val ACTION_STOP = "io.github.picuncontrol.ambient.STOP"
  }
}
