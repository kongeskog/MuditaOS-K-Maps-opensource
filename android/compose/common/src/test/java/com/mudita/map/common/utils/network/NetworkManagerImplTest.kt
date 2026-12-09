package com.mudita.map.common.utils.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import app.cash.turbine.test
import com.mudita.map.common.sharedPrefs.SettingsPreference
import io.mockk.Runs
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class NetworkManagerImplTest {

    @MockK
    private lateinit var context: Context

    @MockK
    private lateinit var connectivityManager: ConnectivityManager

    @MockK
    private lateinit var settingsPreference: SettingsPreference

    private val networkCallbackSlot = slot<ConnectivityManager.NetworkCallback>()
    private val wifiOnlyFlow = MutableStateFlow(false)

    @BeforeEach
    fun setup() {
        every { context.getSystemService(Context.CONNECTIVITY_SERVICE) } returns connectivityManager
        every { connectivityManager.registerDefaultNetworkCallback(capture(networkCallbackSlot)) } just Runs
        every { connectivityManager.unregisterNetworkCallback(any<ConnectivityManager.NetworkCallback>()) } just Runs
        every { settingsPreference.isWifiOnlyEnabled } returns wifiOnlyFlow
        every { connectivityManager.activeNetwork } returns null
        every { connectivityManager.getNetworkCapabilities(null) } returns null
        every { settingsPreference.getWifiOnlyEnabled() } returns false
    }

    private fun TestScope.createNetworkManager(
        activeNetwork: Network? = null,
        activeCapabilities: NetworkCapabilities? = null,
        wifiOnly: Boolean = false,
    ): NetworkManagerImpl {
        every { connectivityManager.activeNetwork } returns activeNetwork
        every { connectivityManager.getNetworkCapabilities(activeNetwork) } returns activeCapabilities
        every { settingsPreference.getWifiOnlyEnabled() } returns wifiOnly
        wifiOnlyFlow.value = wifiOnly
        val manager = NetworkManagerImpl(context, backgroundScope, settingsPreference)
        runCurrent()
        return manager
    }

    private fun mockWifiCapabilities(): NetworkCapabilities = mockk {
        every { hasCapability(NET_CAPABILITY_VALIDATED) } returns true
        every { hasTransport(TRANSPORT_WIFI) } returns true
    }

    private fun mockCellularCapabilities(): NetworkCapabilities = mockk {
        every { hasCapability(NET_CAPABILITY_VALIDATED) } returns true
        every { hasTransport(TRANSPORT_WIFI) } returns false
    }

    private fun mockUnvalidatedCapabilities(): NetworkCapabilities = mockk {
        every { hasCapability(NET_CAPABILITY_VALIDATED) } returns false
    }

    // --- networkStatus ---

    @Test
    fun `Given no active network at startup, networkStatus emits Unavailable`() = runTest {
        val manager = createNetworkManager()

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given active validated network at startup, networkStatus emits Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Available, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onCapabilitiesChanged fires with validated capabilities, networkStatus emits Available`() = runTest {
        val manager = createNetworkManager()

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockWifiCapabilities())
            assertEquals(NetworkStatus.Available, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onCapabilitiesChanged fires with unvalidated capabilities, networkStatus does not re-emit`() = runTest {
        val manager = createNetworkManager()

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockUnvalidatedCapabilities())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onLost fires and activeNetwork is null, networkStatus emits Unavailable`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Available, awaitItem())
            every { connectivityManager.activeNetwork } returns null
            networkCallbackSlot.captured.onLost(mockk())
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onLost fires with stale activeNetwork pointing to lost network, networkStatus emits Unavailable`() = runTest {
        val wifiNetwork = mockk<Network>()
        val manager = createNetworkManager(
            activeNetwork = wifiNetwork,
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Available, awaitItem())
            // activeNetwork still stale — ConnectivityManager hasn't updated yet
            networkCallbackSlot.captured.onLost(wifiNetwork)
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When seamless handover occurs (new network capabilities before onLost), networkStatus stays Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )
        val cellularNetwork = mockk<Network>()
        every { connectivityManager.activeNetwork } returns cellularNetwork

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Available, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockCellularCapabilities())
            runCurrent()
            expectNoEvents() // still Available — no gap
            networkCallbackSlot.captured.onLost(mockk()) // old wifi lost; activeNetwork is now cellular
            runCurrent()
            expectNoEvents() // still Available — new network already in place
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `networkStatus does not emit duplicate consecutive values`() = runTest {
        val manager = createNetworkManager()
        val caps = mockWifiCapabilities()

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), caps)
            assertEquals(NetworkStatus.Available, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), caps)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- downloadsNetworkStatus ---

    @Test
    fun `Given no active network at startup, downloadsNetworkStatus initial value is Unavailable`() = runTest {
        val manager = createNetworkManager()

        assertEquals(DownloadsNetworkStatus.Unavailable, manager.downloadsNetworkStatus.value)
    }

    @Test
    fun `Given validated wifi network and wifiOnly enabled, downloadsNetworkStatus initial value is Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
            wifiOnly = true,
        )

        assertEquals(DownloadsNetworkStatus.Available, manager.downloadsNetworkStatus.value)
    }

    @Test
    fun `Given validated cellular network and wifiOnly enabled, downloadsNetworkStatus initial value is WifiRequired`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockCellularCapabilities(),
            wifiOnly = true,
        )

        assertEquals(DownloadsNetworkStatus.WifiRequired, manager.downloadsNetworkStatus.value)
    }

    @Test
    fun `Given validated cellular network and wifiOnly disabled, downloadsNetworkStatus initial value is Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockCellularCapabilities(),
            wifiOnly = false,
        )

        assertEquals(DownloadsNetworkStatus.Available, manager.downloadsNetworkStatus.value)
    }

    @Test
    fun `When network becomes available and wifiOnly disabled, downloadsNetworkStatus emits Available`() = runTest {
        val manager = createNetworkManager(wifiOnly = false)

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockWifiCapabilities())
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When cellular network becomes available and wifiOnly enabled, downloadsNetworkStatus emits WifiRequired`() = runTest {
        val manager = createNetworkManager(wifiOnly = true)

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockCellularCapabilities())
            assertEquals(DownloadsNetworkStatus.WifiRequired, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When wifiOnly is disabled while on cellular, downloadsNetworkStatus emits Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockCellularCapabilities(),
            wifiOnly = true,
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.WifiRequired, awaitItem())
            wifiOnlyFlow.value = false
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When wifiOnly is enabled while on cellular, downloadsNetworkStatus emits WifiRequired`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockCellularCapabilities(),
            wifiOnly = false,
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            wifiOnlyFlow.value = true
            assertEquals(DownloadsNetworkStatus.WifiRequired, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When network is lost and activeNetwork is null, downloadsNetworkStatus emits Unavailable`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            every { connectivityManager.activeNetwork } returns null
            networkCallbackSlot.captured.onLost(mockk())
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onLost fires with stale activeNetwork pointing to lost network, downloadsNetworkStatus emits Unavailable`() = runTest {
        val wifiNetwork = mockk<Network>()
        val manager = createNetworkManager(
            activeNetwork = wifiNetwork,
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            // activeNetwork still stale — ConnectivityManager hasn't updated yet
            networkCallbackSlot.captured.onLost(wifiNetwork)
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- awaitDownloadsNetworkAvailable ---

    @Test
    fun `Given already available, awaitDownloadsNetworkAvailable returns immediately`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.awaitDownloadsNetworkAvailable()
    }

    @Test
    fun `Given unavailable, awaitDownloadsNetworkAvailable suspends until network becomes available`() = runTest {
        val manager = createNetworkManager()
        var completed = false

        val job = launch {
            manager.awaitDownloadsNetworkAvailable()
            completed = true
        }
        runCurrent()
        assertFalse(completed)

        networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockWifiCapabilities())
        runCurrent()
        assertTrue(completed)
        job.join()
    }

    @Test
    fun `Given invalidateConnection true, awaitDownloadsNetworkAvailable reports false connectivity to trigger re-probe`() = runTest {
        val network = mockk<Network>()
        val manager = createNetworkManager(
            activeNetwork = network,
            activeCapabilities = mockWifiCapabilities(),
        )
        every { connectivityManager.reportNetworkConnectivity(network, false) } just Runs

        manager.awaitDownloadsNetworkAvailable(invalidateConnection = true)

        verify { connectivityManager.reportNetworkConnectivity(network, false) }
    }

    // --- network switching ---

    @Test
    fun `When switching from wifi to cellular with wifiOnly disabled, downloadsNetworkStatus transitions through Unavailable to Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
            wifiOnly = false,
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            every { connectivityManager.activeNetwork } returns null
            networkCallbackSlot.captured.onLost(mockk())
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockCellularCapabilities())
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When switching from wifi to cellular with wifiOnly enabled, downloadsNetworkStatus transitions through Unavailable to WifiRequired`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
            wifiOnly = true,
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            every { connectivityManager.activeNetwork } returns null
            networkCallbackSlot.captured.onLost(mockk())
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockCellularCapabilities())
            assertEquals(DownloadsNetworkStatus.WifiRequired, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When seamless handover occurs (new network capabilities before onLost), downloadsNetworkStatus stays Available`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
            wifiOnly = false,
        )
        // Simulate cellular becoming the new default before WiFi is lost
        val cellularNetwork = mockk<Network>()
        val cellularCaps = mockCellularCapabilities()
        every { connectivityManager.activeNetwork } returns cellularNetwork
        every { connectivityManager.getNetworkCapabilities(cellularNetwork) } returns cellularCaps

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            // New default network capabilities arrive before old network is lost
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), cellularCaps)
            runCurrent()
            expectNoEvents() // still Available — no gap
            networkCallbackSlot.captured.onLost(mockk()) // old network finally lost; onLost queries activeNetwork which is now cellular
            runCurrent()
            expectNoEvents() // still Available — new network already in place
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When network loses validation (captive portal), networkStatus emits Unavailable`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.networkStatus.test {
            assertEquals(NetworkStatus.Available, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockUnvalidatedCapabilities())
            assertEquals(NetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When network loses validation (captive portal), downloadsNetworkStatus emits Unavailable`() = runTest {
        val manager = createNetworkManager(
            activeNetwork = mockk(),
            activeCapabilities = mockWifiCapabilities(),
        )

        manager.downloadsNetworkStatus.test {
            assertEquals(DownloadsNetworkStatus.Available, awaitItem())
            networkCallbackSlot.captured.onCapabilitiesChanged(mockk(), mockUnvalidatedCapabilities())
            assertEquals(DownloadsNetworkStatus.Unavailable, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
