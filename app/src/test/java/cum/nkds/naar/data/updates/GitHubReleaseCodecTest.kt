package cum.nkds.naar.data.updates

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseCodecTest {
    private val repository = "HosikoOuma/NAAR"

    @Test
    fun readsReleaseNotesAndUniversalApkWithGitHubDigest() {
        val root = release("v1.10.0", listOf(asset("NAAR-universal.apk"), asset("NAAR-arm64-v8a.apk")))
        val update = available(root)
        assertEquals("1.10.0", update.version)
        assertEquals("Release notes", update.notes)
        assertEquals("NAAR-universal.apk", update.apk?.name)
        assertEquals("a".repeat(64), update.apk?.sha256)
    }

    @Test
    fun ignoresDraftsPrereleasesAndEqualOrOlderVersions() {
        assertEquals(UpdateCheckResult.UpToDate, read(release("v1.0.0")))
        assertEquals(UpdateCheckResult.UpToDate, read(release("0.9")))
        assertEquals(UpdateCheckResult.NoPublicRelease, read(release("2.0").apply { addProperty("draft", true) }))
        assertEquals(UpdateCheckResult.NoPublicRelease, read(release("2.0").apply { addProperty("prerelease", true) }))
        assertEquals(UpdateCheckResult.NoPublicRelease, read(release("2.0-rc.1")))
    }

    @Test
    fun selectsSupportedArchitectureInDevicePreferenceOrder() {
        val root = release(assets = listOf(asset("NAAR-x86_64.apk"), asset("NAAR-x86.apk"), asset("NAAR-armeabi-v7a.apk"), asset("NAAR-arm64-v8a.apk")))
        assertEquals("NAAR-arm64-v8a.apk", available(root).apk?.name)
        assertEquals("NAAR-x86.apk", available(root, listOf("x86")).apk?.name)
        assertEquals("NAAR-x86_64.apk", available(root, listOf("x86_64", "x86")).apk?.name)
        assertNull(available(release(assets = listOf(asset("NAAR-x86_64.apk")))).apk)
    }

    @Test
    fun keepsReleasePageAvailableWhenThereIsNoSuitableApk() {
        val root = release(assets = listOf(asset("NAAR-debug.apk"), asset("NAAR.aab"), asset("NAAR.apk").apply { addProperty("state", "new") }))
        val update = available(root)
        assertNull(update.apk)
        assertTrue(update.pageUrl.endsWith("/releases/tag/v1.1"))
        assertNull(available(release()).apk)
    }

    @Test
    fun rejectsAssetUrlsOutsideTheConfiguredGitHubRepository() {
        listOf(
            "http://github.com/$repository/releases/download/v1.1/NAAR.apk",
            "https://github.com.attacker.test/$repository/releases/download/v1.1/NAAR.apk",
            "https://github.com/other/repo/releases/download/v1.1/NAAR.apk",
            "https://github.com/$repository/releases/tag/v1.1/NAAR.apk",
            "https://user@github.com/$repository/releases/download/v1.1/NAAR.apk",
        ).forEach { url ->
            assertNull(available(release(assets = listOf(asset("NAAR.apk").apply { addProperty("browser_download_url", url) }))).apk)
        }
    }

    @Test
    fun malformedReleaseVersionPageOrDigestReportsAnError() {
        listOf(
            "{}", "[]", "null", "not json",
            release("nightly").toString(),
            release().apply { addProperty("html_url", "https://example.com/release") }.toString(),
            release(assets = listOf(asset("NAAR.apk").apply { addProperty("digest", "sha256:bad") })).toString(),
        ).forEach { json ->
            val error = assertThrows(AppUpdateException::class.java) { GitHubReleaseCodec.read(json, repository, "1.0", listOf("arm64-v8a")) }
            assertEquals(UpdateFailure.INVALID_RELEASE, error.failure)
        }
    }

    private fun read(root: JsonObject, abis: List<String> = listOf("arm64-v8a", "armeabi-v7a")) =
        GitHubReleaseCodec.read(root.toString(), repository, "1.0", abis)

    private fun available(root: JsonObject, abis: List<String> = listOf("arm64-v8a", "armeabi-v7a")) =
        (read(root, abis) as UpdateCheckResult.Available).release

    private fun release(tag: String = "v1.1", assets: List<JsonObject> = emptyList()) = JsonObject().apply {
        addProperty("tag_name", tag)
        addProperty("name", "NAAR $tag")
        addProperty("body", " Release notes \n")
        addProperty("html_url", "https://github.com/$repository/releases/tag/$tag")
        addProperty("draft", false)
        addProperty("prerelease", false)
        add("assets", JsonArray().apply { assets.forEach(::add) })
    }

    private fun asset(name: String) = JsonObject().apply {
        addProperty("name", name)
        addProperty("state", "uploaded")
        addProperty("size", 1024)
        addProperty("browser_download_url", "https://github.com/$repository/releases/download/v1.1/$name")
        addProperty("digest", "sha256:${"a".repeat(64)}")
    }
}
