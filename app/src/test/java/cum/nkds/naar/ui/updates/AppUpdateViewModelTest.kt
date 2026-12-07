package cum.nkds.naar.ui.updates

import androidx.lifecycle.ViewModelStore
import cum.nkds.naar.R
import cum.nkds.naar.data.updates.AppRelease
import cum.nkds.naar.data.updates.AppUpdateException
import cum.nkds.naar.data.updates.AppUpdateRepository
import cum.nkds.naar.data.updates.ReleaseApk
import cum.nkds.naar.data.updates.UpdateCheckResult
import cum.nkds.naar.data.updates.UpdateFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateViewModelTest {
    private val stores = mutableListOf<ViewModelStore>()
    private val release = AppRelease("1.1", "NAAR 1.1", "Changes", "https://github.com/HosikoOuma/NAAR/releases/tag/v1.1",
        ReleaseApk("NAAR.apk", "https://github.com/HosikoOuma/NAAR/releases/download/v1.1/NAAR.apk", 1024))

    @Before fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun tearDown() {
        stores.forEach(ViewModelStore::clear)
        Dispatchers.resetMain()
    }

    @Test
    fun disabledUpdatesSkipStartupAndManualChecks() = runTest {
        val repository = FakeRepository().apply { result = UpdateCheckResult.Available(release) }
        val model = model(repository, updatesEnabled = false)
        advanceUntilIdle()
        model.checkForUpdates()
        model.downloadUpdate()
        advanceUntilIdle()
        assertEquals(0, repository.checks)
        assertEquals(0, repository.downloads)
        assertFalse(model.uiState.value.updatesEnabled)
        assertFalse(model.uiState.value.busy)
        assertFalse(model.uiState.value.showDialog)
        assertNull(model.uiState.value.result)
    }

    @Test
    fun startupChecksOnceAndOnlyShowsDialogForANewerRelease() = runTest {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        assertEquals(1, repository.checks)
        assertFalse(model.uiState.value.showDialog)
        assertNull(model.uiState.value.message)
        repository.result = UpdateCheckResult.Available(release)
        model.checkForUpdates()
        advanceUntilIdle()
        assertTrue(model.uiState.value.showDialog)
        model.dismissUpdate()
        assertFalse(model.uiState.value.showDialog)
        model.showUpdate()
        assertTrue(model.uiState.value.showDialog)
    }

    @Test
    fun manualCheckReportsNoReleaseAndCurrentVersion() = runTest {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        model.checkForUpdates()
        advanceUntilIdle()
        assertEquals(R.string.update_up_to_date, model.uiState.value.message)
        repository.result = UpdateCheckResult.NoPublicRelease
        model.checkForUpdates()
        advanceUntilIdle()
        assertEquals(R.string.update_no_public_release, model.uiState.value.message)
        assertFalse(model.uiState.value.showDialog)
    }

    @Test
    fun concurrentManualCheckUsesTheStartupRequestAndReportsItsResult() = runTest {
        val repository = FakeRepository().apply { checkGate = CompletableDeferred() }
        val model = model(repository)
        runCurrent()
        model.checkForUpdates()
        model.checkForUpdates()
        repository.checkGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, repository.checks)
        assertEquals(R.string.update_up_to_date, model.uiState.value.message)
    }

    @Test
    fun startupNetworkErrorsAreSilentButManualErrorsAreReportedAndCanBeRetried() = runTest {
        val repository = FakeRepository().apply { checkError = AppUpdateException(UpdateFailure.RATE_LIMIT) }
        val model = model(repository)
        advanceUntilIdle()
        assertEquals(UpdateFailure.RATE_LIMIT, model.uiState.value.checkFailure)
        assertNull(model.uiState.value.message)
        model.checkForUpdates()
        advanceUntilIdle()
        assertEquals(R.string.update_rate_limit, model.uiState.value.message)
        repository.checkError = null
        model.checkForUpdates()
        advanceUntilIdle()
        assertNull(model.uiState.value.checkFailure)
        assertEquals(UpdateCheckResult.UpToDate, model.uiState.value.result)
    }

    @Test
    fun dismissingAnActiveDownloadCancelsItAndNeverOffersAPartialApk() = runTest {
        val repository = FakeRepository().apply { result = UpdateCheckResult.Available(release); downloadGate = CompletableDeferred() }
        val model = model(repository)
        advanceUntilIdle()
        model.downloadUpdate()
        model.downloadUpdate()
        runCurrent()
        assertEquals(1, repository.downloads)
        assertEquals(0.5f, model.uiState.value.downloadProgress, 0.001f)
        model.dismissUpdate()
        advanceUntilIdle()
        assertTrue(repository.downloadFinished)
        assertFalse(model.uiState.value.isDownloading)
        assertFalse(model.uiState.value.showDialog)
        assertNull(model.uiState.value.downloadedApk)
        assertNull(model.uiState.value.downloadFailure)
    }

    @Test
    fun cancellingBeforeTheDownloadStartsDoesNotLeaveTheUpdaterBusy() = runTest {
        val repository = FakeRepository().apply { result = UpdateCheckResult.Available(release) }
        val model = model(repository)
        advanceUntilIdle()
        model.downloadUpdate()
        model.dismissUpdate()
        advanceUntilIdle()
        assertFalse(model.uiState.value.busy)
        assertNull(model.uiState.value.downloadedApk)
        model.showUpdate()
        model.downloadUpdate()
        advanceUntilIdle()
        assertNotNull(model.uiState.value.downloadedApk)
    }

    @Test
    fun failedDownloadCanBeRetriedAndChangedAssetsInvalidateTheCachedApk() = runTest {
        val repository = FakeRepository().apply {
            result = UpdateCheckResult.Available(release)
            downloadError = AppUpdateException(UpdateFailure.INVALID_APK)
        }
        val model = model(repository)
        advanceUntilIdle()
        model.downloadUpdate()
        advanceUntilIdle()
        assertEquals(UpdateFailure.INVALID_APK, model.uiState.value.downloadFailure)
        assertNull(model.uiState.value.downloadedApk)
        repository.downloadError = null
        model.downloadUpdate()
        advanceUntilIdle()
        assertNotNull(model.uiState.value.downloadedApk)
        assertNull(model.uiState.value.downloadFailure)
        model.checkForUpdates()
        advanceUntilIdle()
        assertNotNull(model.uiState.value.downloadedApk)
        repository.result = UpdateCheckResult.Available(release.copy(apk = release.apk!!.copy(size = 2048)))
        model.checkForUpdates()
        advanceUntilIdle()
        assertNull(model.uiState.value.downloadedApk)
    }

    private fun model(repository: FakeRepository, updatesEnabled: Boolean = true): AppUpdateViewModel =
        AppUpdateViewModel(repository, "1.0", updatesEnabled).also {
            stores += ViewModelStore().apply { put("updates", it) }
        }

    private class FakeRepository : AppUpdateRepository {
        var checks = 0
        var downloads = 0
        var result: UpdateCheckResult = UpdateCheckResult.UpToDate
        var checkError: Exception? = null
        var downloadError: Exception? = null
        var checkGate: CompletableDeferred<Unit>? = null
        var downloadGate: CompletableDeferred<Unit>? = null
        var downloadFinished = false

        override suspend fun checkForUpdate(): UpdateCheckResult {
            checks++
            checkGate?.await()
            checkError?.let { throw it }
            return result
        }

        override suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): File {
            downloads++
            try {
                onProgress(0.5f)
                downloadGate?.await()
                downloadError?.let { throw it }
                return File("update.apk")
            } finally {
                downloadFinished = true
            }
        }
    }
}
