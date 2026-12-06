package cum.nkds.naar.data.updates

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

class GitHubUpdateRepositoryTest {
    private lateinit var directory: File
    private lateinit var context: Context
    private val contents = ByteArray(1024) { it.toByte() }

    @Before fun setUp() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        directory = File(app.cacheDir, "update-test-${System.nanoTime()}").apply { mkdirs() }
        context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getCacheDir(): File = directory
        }
    }

    @After fun tearDown() { directory.deleteRecursively() }

    @Test fun privateOrMissingReleaseDoesNotClaimTheAppIsCurrent() = runBlocking {
        val connection = Response(404)
        val result = GitHubUpdateRepository(context) { _, _ -> connection }.checkForUpdate()
        assertEquals(UpdateCheckResult.NoPublicRelease, result)
        assertTrue(connection.closed)
    }

    @Test fun rateLimitIsReportedAndTheConnectionIsClosed() = runBlocking {
        val connection = Response(403)
        try {
            GitHubUpdateRepository(context) { _, _ -> connection }.checkForUpdate()
            fail("Accepted a rate-limited response")
        } catch (error: AppUpdateException) {
            assertEquals(UpdateFailure.RATE_LIMIT, error.failure)
        }
        assertTrue(connection.closed)
    }

    @Test fun incompleteAndOversizedDownloadsAreRemoved() = runBlocking {
        for (expected in listOf(512L, 2048L)) {
            val connection = Response(200, contents)
            try {
                GitHubUpdateRepository(context) { _, _ -> connection }.download(release(expected)) {}
                fail("Accepted an incomplete or oversized APK")
            } catch (error: AppUpdateException) {
                assertEquals(UpdateFailure.DOWNLOAD, error.failure)
            }
            assertNoApk(connection)
        }
    }

    @Test fun wrongDigestAndInvalidPackageAreRejected() = runBlocking {
        for (sha256 in listOf("0".repeat(64), null)) {
            val connection = Response(200, contents)
            try {
                GitHubUpdateRepository(context) { _, _ -> connection }.download(release(1024, sha256)) {}
                fail("Accepted an unverified APK")
            } catch (error: AppUpdateException) {
                assertEquals(UpdateFailure.INVALID_APK, error.failure)
            }
            assertNoApk(connection)
        }
    }

    @Test fun cancellingDownloadRemovesPartialFile() = runBlocking {
        val connection = Response(200, contents)
        try {
            GitHubUpdateRepository(context) { _, _ -> connection }.download(release(1024)) {
                throw CancellationException("Cancelled by user")
            }
            fail("Download was not cancelled")
        } catch (_: CancellationException) {
            // The cancellation must propagate rather than becoming a download error.
        }
        assertNoApk(connection)
    }

    private fun assertNoApk(connection: Response) {
        assertTrue(connection.closed)
        assertFalse(File(directory, "updates/update.pending.apk").exists())
        assertFalse(File(directory, "updates/update.apk").exists())
    }

    private fun release(size: Long, sha256: String? = null) = AppRelease("1.1", "NAAR 1.1", "", "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases/tag/v1.1",
        ReleaseApk("NAAR.apk", "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases/download/v1.1/NAAR.apk", size, sha256))

    private class Response(private val status: Int, private val contents: ByteArray = byteArrayOf()) :
        HttpsURLConnection(URL("https://api.github.com")) {
        var closed = false
        override fun getResponseCode() = status
        override fun getContentLengthLong() = -1L
        override fun getInputStream() = ByteArrayInputStream(contents)
        override fun getHeaderField(name: String?) = if (name == "X-RateLimit-Remaining") "0" else null
        override fun disconnect() { closed = true }
        override fun connect() {}
        override fun usingProxy() = false
        override fun getCipherSuite() = "TLS_AES_128_GCM_SHA256"
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }
}
