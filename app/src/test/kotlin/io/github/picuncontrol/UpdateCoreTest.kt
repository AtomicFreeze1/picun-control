package io.github.picuncontrol

import io.github.picuncontrol.update.Releases
import io.github.picuncontrol.update.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCoreTest {
  private val repo = "AtomicFreeze1/picun-control"

  @Test fun versionOrder() {
    assertTrue(Versions.isNewer("v1.4", "1.3"))
    assertTrue(Versions.isNewer("1.3.1", "1.3"))
    assertTrue(Versions.isNewer("v1.10", "1.9"))
    assertTrue(Versions.isNewer("v2.0", "1.9.9"))
    assertFalse(Versions.isNewer("v1.3", "1.3"))
    assertFalse(Versions.isNewer("1.3.0", "1.3"))
    assertFalse(Versions.isNewer("v1.2", "1.3"))
    assertFalse(Versions.isNewer("nightly", "1.3"))
    assertEquals(listOf(1, 4), Versions.parse("v1.4-beta"))
    assertEquals("1.4", Versions.display("v1.4"))
  }

  @Test fun picksOwnReleaseApkOnly() {
    val json = """
      {"tag_name":"v1.4","body":"Notes","draft":false,"prerelease":false,"assets":[
        {"name":"PicunControl-1.4-fdroid.apk","browser_download_url":"https://github.com/$repo/releases/download/v1.4/PicunControl-1.4-fdroid.apk","size":1},
        {"name":"evil.apk","browser_download_url":"https://example.com/evil.apk","size":1},
        {"name":"PicunControl-1.4.apk","browser_download_url":"https://github.com/$repo/releases/download/v1.4/PicunControl-1.4.apk","size":2},
        {"name":"checksums.txt","browser_download_url":"https://github.com/$repo/releases/download/v1.4/checksums.txt","size":3}
      ],"extra":"ignored"}
    """.trimIndent()
    val release = Releases.parse(json)!!
    assertEquals("v1.4", release.tag)
    assertEquals("PicunControl-1.4.apk", Releases.apkAsset(release, repo)!!.name)
  }

  @Test fun ignoresDraftsPrereleasesAndForeignHosts() {
    val foreign = Releases.parse(
      """{"tag_name":"v9","assets":[{"name":"a.apk","browser_download_url":"https://github.com/other/repo/releases/download/v9/a.apk"}]}""",
    )!!
    assertNull(Releases.apkAsset(foreign, repo))
    val pre = Releases.parse(
      """{"tag_name":"v9","prerelease":true,"assets":[{"name":"a.apk","browser_download_url":"https://github.com/$repo/releases/download/v9/a.apk"}]}""",
    )!!
    assertNull(Releases.apkAsset(pre, repo))
    assertNull(Releases.parse("not json"))
  }

  @Test fun notesAreShortened() {
    assertEquals("abc", Releases.shortNotes(" abc\r\n"))
    assertEquals("ab …", Releases.shortNotes("abcdef", max = 2))
    assertEquals("", Releases.shortNotes(null))
  }
}
