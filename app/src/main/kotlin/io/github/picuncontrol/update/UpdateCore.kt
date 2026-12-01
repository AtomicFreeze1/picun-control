package io.github.picuncontrol.update

import io.github.picuncontrol.text.UiText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the updater is doing; shared by both distributions (F-Droid never leaves [Idle]). */
sealed interface UpdateState {
  data object Idle : UpdateState
  data object Checking : UpdateState
  data object UpToDate : UpdateState
  /** [prompt] is true while the app should offer the update in a dialog. */
  data class Available(val version: String, val notes: String, val prompt: Boolean) : UpdateState
  data class Downloading(val version: String, val percent: Int) : UpdateState
  data object Installing : UpdateState
  /** Android's "install unknown apps" permission is missing for this app. */
  data class NeedsPermission(val version: String) : UpdateState
  data class Failed(val reason: UiText) : UpdateState
}

/** Version tags like "v1.3" or "1.3.1"; anything after the numeric part is ignored. */
object Versions {
  fun parse(version: String): List<Int> =
    version.trim().removePrefix("v").removePrefix("V")
      .takeWhile { it.isDigit() || it == '.' }
      .split('.')
      .filter { it.isNotEmpty() }
      .map { it.toIntOrNull() ?: 0 }

  fun isNewer(candidate: String, current: String): Boolean {
    val a = parse(candidate)
    val b = parse(current)
    if (a.isEmpty()) return false
    for (i in 0 until maxOf(a.size, b.size)) {
      val x = a.getOrElse(i) { 0 }
      val y = b.getOrElse(i) { 0 }
      if (x != y) return x > y
    }
    return false
  }

  /** "v1.3" -> "1.3" for display. */
  fun display(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")
}

@Serializable
data class GithubRelease(
  @SerialName("tag_name") val tag: String,
  val name: String? = null,
  val body: String? = null,
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  val assets: List<GithubAsset> = emptyList(),
)

@Serializable
data class GithubAsset(
  val name: String,
  @SerialName("browser_download_url") val url: String,
  val size: Long = 0,
)

object Releases {
  private val json = Json { ignoreUnknownKeys = true }

  fun parse(text: String): GithubRelease? = runCatching { json.decodeFromString<GithubRelease>(text) }.getOrNull()

  /**
   * The APK to install: published, a normal release, an `.apk` that is not the F-Droid build,
   * and served from this repository's own release downloads (nothing else is ever fetched).
   */
  fun apkAsset(release: GithubRelease, repo: String): GithubAsset? {
    if (release.draft || release.prerelease) return null
    val prefix = "https://github.com/$repo/releases/download/"
    return release.assets.firstOrNull { asset ->
      asset.name.endsWith(".apk", ignoreCase = true) &&
        !asset.name.contains("fdroid", ignoreCase = true) &&
        asset.url.startsWith(prefix)
    }
  }

  /** Release notes trimmed for a dialog. */
  fun shortNotes(body: String?, max: Int = 600): String {
    val text = body.orEmpty().replace("\r\n", "\n").trim()
    return if (text.length <= max) text else text.take(max).trimEnd() + " …"
  }
}
