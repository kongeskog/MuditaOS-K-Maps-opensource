package com.mudita.download.utils

import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import kotlinx.coroutines.flow.MutableStateFlow
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class DownloadNetworkMonitorTest {

    @MockK
    private lateinit var networkManager: NetworkManager

    private lateinit var downloadNetworkMonitor: DownloadNetworkMonitor

    @BeforeEach
    fun setup() {
        downloadNetworkMonitor = DownloadNetworkMonitor(networkManager = networkManager)
    }

    @Test
    fun `Given wifi only unreachable but network available, then returns true and triggers redownload after network is awaited`() =
        runTest {
            // Given
            val await = CompletableDeferred<Unit>()
            var callbackCalls = 0
            every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.WifiRequired)
            coEvery { networkManager.awaitDownloadsNetworkAvailable() } coAnswers { await.await() }

            // When
            val result = downloadNetworkMonitor.checkOnlyWiFiNotAvailable(this) { callbackCalls++ }
            runCurrent()

            // Then
            assertTrue(result)
            assertEquals(0, callbackCalls)
            coVerify(exactly = 1) { networkManager.awaitDownloadsNetworkAvailable() }

            await.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, callbackCalls)
        }

    @Test
    fun `Given wifi reachable, then returns false and does not await network and not triggers redownload`() = runTest {
        // Given
        var callbackCalls = 0
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.Available)

        // When
        val result = downloadNetworkMonitor.checkOnlyWiFiNotAvailable(this) { callbackCalls++ }

        // Then
        assertFalse(result)
        assertEquals(0, callbackCalls)
        coVerify(exactly = 0) { networkManager.awaitDownloadsNetworkAvailable() }
    }

    @Test
    fun `Given no network reachable, then returns false and does not await network and not triggers redownload`() = runTest {
        // Given
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.Unavailable)
        var callbackCalls = 0

        // When
        val result = downloadNetworkMonitor.checkOnlyWiFiNotAvailable(this) { callbackCalls++ }

        // Then
        assertFalse(result)
        assertEquals(0, callbackCalls)
        coVerify(exactly = 0) { networkManager.awaitDownloadsNetworkAvailable() }
    }

    @Test
    fun `Given await job active, when cancel called, then callback is not triggered`() = runTest {
        // Given
        val await = CompletableDeferred<Unit>()
        var callbackCalls = 0
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.WifiRequired)
        coEvery { networkManager.awaitDownloadsNetworkAvailable() } coAnswers { await.await() }

        // When
        downloadNetworkMonitor.checkOnlyWiFiNotAvailable(this) { callbackCalls++ }
        runCurrent()
        downloadNetworkMonitor.cancel()
        await.complete(Unit)

        // Then
        assertEquals(0, callbackCalls)
        coVerify(exactly = 1) { networkManager.awaitDownloadsNetworkAvailable() }
    }
}
