package io.github.picuncontrol.update

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.content.pm.PackageInfoCompat
import io.github.picuncontrol.BuildConfig
import io.github.picuncontrol.MainActivity
import io.github.picuncontrol.R
import io.github.picuncontrol.text.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Built-in updater of the GitHub build: asks GitHub for the latest release of this app's own
 * repository, downloads its APK and hands it to Android's package installer.
 *
 * Safety: only `https://github.com/<repo>/releases/download/…` is ever downloaded, and the APK
 * must have this app's package name, a higher version code and the same signing key before it
 * is offered to Android (which checks the key again).
 */
object Updater {
  const val supported = true

  private const val REPO = BuildConfig.UPDATE_REPO
  private const val PREFS = "updates"
  private const val KEY_AUTO = "auto"
  private const val KEY_LAST_CHECK = "last_check"
  private const val KEY_NOTIFIED = "notified_version"
  private const val CHANNEL = "updates"
  private const val NOTIFICATION_ID = 42
  private const val START_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
  private const val TIMEOUT_MS = 15_000

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val state: StateFlow<UpdateState> = _state.asStateFlow()

  /** Release found by the last check, kept for [install]. */
  @Volatile private var pending: Pending? = null

  private data class Pending(val version: String, val asset: GithubAsset)

  private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun autoEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO, true)

  fun setAuto(context: Context, on: Boolean) {
    prefs(context).edit { putBoolean(KEY_AUTO, on) }
    if (on) UpdateJobService.schedule(context) else UpdateJobService.cancel(context)
  }

  /** Called once per app start: keeps the background job scheduled and checks if it is due. */
  fun onAppStart(context: Context) {
    val app = context.applicationContext
    if (!autoEnabled(app)) return
    UpdateJobService.schedule(app)
    val last = prefs(app).getLong(KEY_LAST_CHECK, 0L)
    if (System.currentTimeMillis() - last > START_CHECK_INTERVAL_MS) check(app, manual = false)
  }

  fun check(context: Context, manual: Boolean) {
    if (isBusy()) return
    val app = context.applicationContext
    if (manual) _state.value = UpdateState.Checking
    scope.launch {
      val result = checkNow(app, prompt = true)
      // A failed or empty background check stays silent; a manual one reports its result.
      if (manual || result is UpdateState.Available) _state.value = result
    }
  }

  /** Blocking check, also used by the background job. */
  internal fun checkNow(context: Context, prompt: Boolean): UpdateState {
    val result = try {
      val release = fetchLatest()
      prefs(context).edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }
      val asset = release?.let { Releases.apkAsset(it, REPO) }
      if (release == null || asset == null || !Versions.isNewer(release.tag, BuildConfig.VERSION_NAME)) {
        pending = null
        UpdateState.UpToDate
      } else {
        val version = Versions.display(release.tag)
        pending = Pending(version, asset)
        UpdateState.Available(version, Releases.shortNotes(release.body), prompt)
      }
    } catch (_: IOException) {
      UpdateState.Failed(UiText.Res(R.string.update_failed_network))
    }
    return result
  }

  fun dismissPrompt() {
    val current = _state.value
    if (current is UpdateState.Available) _state.value = current.copy(prompt = false)
  }

  fun install(context: Context) {
    val app = context.applicationContext
    val target = pending ?: return check(app, manual = true)
    if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Installing) return
    if (!app.packageManager.canRequestPackageInstalls()) {
      _state.value = UpdateState.NeedsPermission(target.version)
      val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${app.packageName}".toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { app.startActivity(intent) }
      return
    }
    _state.value = UpdateState.Downloading(target.version, 0)
    scope.launch {
      val file = File(app.cacheDir, "update.apk")
      try {
        download(target.asset.url, file) { percent -> _state.value = UpdateState.Downloading(target.version, percent) }
        val problem = verify(app, file)
        if (problem != null) {
          file.delete()
          _state.value = UpdateState.Failed(problem)
          return@launch
        }
        _state.value = UpdateState.Installing
        commit(app, file)
      } catch (_: IOException) {
        file.delete()
        _state.value = UpdateState.Failed(UiText.Res(R.string.update_failed_network))
      } catch (_: SecurityException) {
        file.delete()
        _state.value = UpdateState.Failed(UiText.Res(R.string.update_failed_install))
      }
    }
  }

  /** Result from [InstallReceiver]. */
  internal fun onInstallResult(success: Boolean, message: String?) {
    _state.value = if (success) {
      UpdateState.Idle
    } else if (message.isNullOrBlank()) {
      UpdateState.Failed(UiText.Res(R.string.update_failed_install))
    } else {
      UpdateState.Failed(UiText.Res(R.string.update_failed_install_detail, message))
    }
  }

  /** Background job found a new version: one notification per version. */
  internal fun notifyAvailable(context: Context, version: String) {
    val p = prefs(context)
    if (p.getString(KEY_NOTIFIED, null) == version) return
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT),
    )
    val open = PendingIntent.getActivity(
      context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = Notification.Builder(context, CHANNEL)
      .setSmallIcon(android.R.drawable.stat_sys_download_done)
      .setContentTitle(context.getString(R.string.update_notification_title))
      .setContentText(context.getString(R.string.update_available, version))
      .setContentIntent(open)
      .setAutoCancel(true)
      .build()
    runCatching { nm.notify(NOTIFICATION_ID, notification) }
    p.edit { putString(KEY_NOTIFIED, version) }
  }

  private fun isBusy(): Boolean = when (_state.value) {
    UpdateState.Checking, UpdateState.Installing, is UpdateState.Downloading -> true
    else -> false
  }

  private fun open(url: String): HttpsURLConnection {
    val connection = URL(url).openConnection() as? HttpsURLConnection
      ?: throw IOException("HTTPS only")
    connection.connectTimeout = TIMEOUT_MS
    connection.readTimeout = TIMEOUT_MS
    connection.instanceFollowRedirects = true
    // Generic client name only; no device or user details.
    connection.setRequestProperty("User-Agent", "PicunControl/${BuildConfig.VERSION_NAME}")
    return connection
  }

  private fun fetchLatest(): GithubRelease? {
    val connection = open("https://api.github.com/repos/$REPO/releases/latest")
    connection.setRequestProperty("Accept", "application/vnd.github+json")
    try {
      return when (connection.responseCode) {
        HttpURLConnection.HTTP_OK -> Releases.parse(connection.inputStream.bufferedReader().use { it.readText() })
        HttpURLConnection.HTTP_NOT_FOUND -> null // no release published yet
        else -> throw IOException("HTTP ${connection.responseCode}")
      }
    } finally {
      connection.disconnect()
    }
  }

  private fun download(url: String, file: File, progress: (Int) -> Unit) {
    val connection = open(url)
    try {
      if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
      val total = connection.contentLengthLong
      var done = 0L
      var lastPercent = -1
      connection.inputStream.use { input ->
        file.outputStream().use { output ->
          val buffer = ByteArray(64 * 1024)
          while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            output.write(buffer, 0, n)
            done += n
            if (total > 0) {
              val percent = (done * 100 / total).toInt()
              if (percent != lastPercent) {
                lastPercent = percent
                progress(percent)
              }
            }
          }
        }
      }
    } finally {
      connection.disconnect()
    }
  }

  /** Returns why the downloaded APK must not be installed, or null when it is fine. */
  private fun verify(context: Context, file: File): UiText? {
    val pm = context.packageManager
    val archive = archiveInfo(pm, file) ?: return UiText.Res(R.string.update_failed_corrupt)
    if (archive.packageName != context.packageName) return UiText.Res(R.string.update_failed_corrupt)
    val installed = installedInfo(pm, context.packageName) ?: return UiText.Res(R.string.update_failed_install)
    if (PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)) {
      return UiText.Res(R.string.update_failed_not_newer)
    }
    if (signers(archive) != signers(installed)) return UiText.Res(R.string.update_failed_signature)
    return null
  }

  @Suppress("DEPRECATION")
  private fun archiveInfo(pm: PackageManager, file: File): PackageInfo? =
    if (Build.VERSION.SDK_INT >= 28) {
      pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
    } else {
      pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)
    }

  @Suppress("DEPRECATION")
  private fun installedInfo(pm: PackageManager, name: String): PackageInfo? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
      pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES)
    } else {
      pm.getPackageInfo(name, PackageManager.GET_SIGNATURES)
    }
  }.getOrNull()

  @SuppressLint("PackageManagerGetSignatures") // compared only, never trusted on its own
  @Suppress("DEPRECATION")
  private fun signers(info: PackageInfo): Set<String> {
    val signatures = if (Build.VERSION.SDK_INT >= 28) {
      info.signingInfo?.apkContentsSigners
    } else {
      info.signatures
    }
    return signatures.orEmpty().map { it.toCharsString() }.toSet()
  }

  private fun commit(context: Context, file: File) {
    val installer = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
      setAppPackageName(context.packageName)
      // Android 12+: no extra confirmation when this app installed itself before.
      if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
    }
    val sessionId = installer.createSession(params)
    installer.openSession(sessionId).use { session ->
      session.openWrite("base.apk", 0, file.length()).use { out ->
        file.inputStream().use { it.copyTo(out) }
        session.fsync(out)
      }
      val intent = Intent(context, InstallReceiver::class.java).setPackage(context.packageName)
      val flags = PendingIntent.FLAG_UPDATE_CURRENT or
        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
      val callback = PendingIntent.getBroadcast(context, sessionId, intent, flags)
      session.commit(callback.intentSender)
    }
    file.delete()
  }
}
