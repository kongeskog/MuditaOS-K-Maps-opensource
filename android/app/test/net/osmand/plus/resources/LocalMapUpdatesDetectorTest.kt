package net.osmand.plus.resources

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.mudita.download.repository.DownloadRepository
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.map.common.maps.MapUpdateInfo
import com.mudita.map.common.sharedPrefs.SettingsPreference
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.map.common.utils.network.NetworkStatus
import com.mudita.maps.data.api.Resource
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class LocalMapUpdatesDetectorTest {

    @MockK private lateinit var networkManager: NetworkManager
    @MockK private lateinit var downloadRepository: DownloadRepository
    @MockK private lateinit var settingsPreference: SettingsPreference

    private val testScheduler = TestCoroutineScheduler()
    private val testDispatcher = UnconfinedTestDispatcher(testScheduler)
    private lateinit var scope: CoroutineScope

    private lateinit var badgeEnabled: MutableStateFlow<Boolean>
    private lateinit var networkStatus: MutableSharedFlow<NetworkStatus>
    private lateinit var localFiles: MutableStateFlow<Map<String, File>>
    private lateinit var indexesList: MutableSharedFlow<Resource<ResourceGroup>>

    private lateinit var fakeLifecycle: FakeLifecycle
    private lateinit var detector: LocalMapUpdatesDetector

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        scope = CoroutineScope(testDispatcher)
        badgeEnabled = MutableStateFlow(true)
        networkStatus = MutableSharedFlow(replay = 1)
        localFiles = MutableStateFlow(emptyMap())
        indexesList = MutableSharedFlow(replay = 1)

        every { settingsPreference.isMapUpdatesBadgeEnabled } returns badgeEnabled
        every { networkManager.networkStatus } returns networkStatus
        every { downloadRepository.observeLocalFiles() } returns localFiles
        every { downloadRepository.getIndexesList() } returns indexesList

        fakeLifecycle = FakeLifecycle(initialState = Lifecycle.State.STARTED)
        detector = LocalMapUpdatesDetector(
            networkManager = networkManager,
            downloadRepository = downloadRepository,
            settingsPreference = settingsPreference,
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher,
            scope = scope,
            lifecycle = fakeLifecycle,
        )
    }

    @AfterEach
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    // ---- helpers ----

    private fun remoteGroup(vararg entries: Pair<String, Long>): ResourceGroup {
        val items = entries.map { (basename, ts) ->
            DownloadItem(
                id = basename,
                name = basename,
                description = "",
                fileName = "$basename.obf",
                size = "10 MB",
                targetSize = "10 MB",
                timestamp = ts,
            )
        }
        return ResourceGroup(id = "root", name = "root", individualDownloadItems = items)
    }

    private fun file(lastModified: Long): File = File.createTempFile("map", ".obf").also {
        it.setLastModified(lastModified)
        it.deleteOnExit()
    }

    // ---- badge disabled ----

    @Test
    fun `Given badge disabled, when attach, then updates remains empty`() = runTest(testScheduler) {
        badgeEnabled.value = false
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        localFiles.value = mapOf("Poland_europe" to file(1000L))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given badge enabled then disabled, when disabled, then updates cleared`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        badgeEnabled.value = false

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given badge re-enabled after disable, when re-enabled, then updates resume`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        badgeEnabled.value = false
        assertTrue(detector.updates.value.isEmpty())

        badgeEnabled.value = true
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }

    // ---- foreground / background ----

    @Test
    fun `Given app starts in background, when attach, then no check runs until foregrounded`() = runTest(testScheduler) {
        fakeLifecycle.setState(Lifecycle.State.CREATED) // below STARTED
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        localFiles.value = mapOf("Poland_europe" to file(1000L))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given app foregrounded, when foreground event fires, then check runs`() = runTest(testScheduler) {
        fakeLifecycle.setState(Lifecycle.State.CREATED)
        detector.attach()
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        networkStatus.emit(NetworkStatus.Available)
        assertTrue(detector.updates.value.isEmpty())

        fakeLifecycle.dispatch(Lifecycle.Event.ON_START)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }

    @Test
    fun `Given app backgrounded, when ON_STOP fires, then updates stay stale (not cleared)`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        // background — transformLatest emits nothing for foreground=false, stale value stays
        fakeLifecycle.dispatch(Lifecycle.Event.ON_STOP)

        assertEquals(1, detector.updates.value.size)
    }

    @Test
    fun `Given app returns to foreground, when ON_START fires after ON_STOP, then check re-runs`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        fakeLifecycle.dispatch(Lifecycle.Event.ON_STOP)

        // Local files updated while backgrounded (inner subscription was cancelled, no re-compute)
        localFiles.value = emptyMap()
        assertEquals(1, detector.updates.value.size) // still stale

        fakeLifecycle.dispatch(Lifecycle.Event.ON_START)
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        // Now localFiles is empty so no update
        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given network changes while backgrounded, when foregrounded later, then revalidated with latest network state`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        // background — inner flow cancelled, stale value persists
        fakeLifecycle.dispatch(Lifecycle.Event.ON_STOP)
        assertEquals(1, detector.updates.value.size)

        // network change while backgrounded — silently dropped (inner flow not running)
        networkStatus.emit(NetworkStatus.Unavailable)

        // return to foreground — re-subscribes to networkStatus (replays Unavailable)
        fakeLifecycle.dispatch(Lifecycle.Event.ON_START)
        // With Unavailable network, checkForUpdates runs but remote may not fetch fresh data
        // Emit fresh Available + remote data to confirm revalidation works
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }

    // ---- network changes ----

    @Test
    fun `Given network becomes available, when it was unavailable, then check runs`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Unavailable)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }

    @Test
    fun `Given network changes, when each change restarts check, then latest result wins`() = runTest(testScheduler) {
        detector.attach()
        localFiles.value = mapOf("Poland_europe" to file(1000L))

        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        networkStatus.emit(NetworkStatus.Unavailable)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 500L)))
        assertEquals(0, detector.updates.value.size)
    }

    // ---- local file changes ----

    @Test
    fun `Given no local files, when attach, then updates is empty`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given local file added, when local files change, then update is detected`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        localFiles.value = mapOf("Poland_europe" to file(1000L))

        assertEquals(1, detector.updates.value.size)
        assertEquals("Poland_europe", detector.updates.value.first().basename)
    }

    @Test
    fun `Given local file is up to date, when remote version equals local, then no update`() = runTest(testScheduler) {
        val ts = 1000L
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(ts))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to ts)))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given local file is newer than remote, when remote is older, then no update`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(3000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 1000L)))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given local file removed, when local files update, then update entry is gone`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        localFiles.value = emptyMap()

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given multiple maps, when only some outdated, then only outdated in updates`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf(
            "Poland_europe" to file(1000L),
            "Germany_europe" to file(5000L),
        )
        indexesList.emit(Resource.Success(remoteGroup(
            "Poland_europe" to 2000L,  // needs update
            "Germany_europe" to 3000L, // up to date
        )))

        assertEquals(1, detector.updates.value.size)
        assertEquals("Poland_europe", detector.updates.value.first().basename)
    }

    // ---- remote version changes ----

    @Test
    fun `Given remote fetch fails with Error, when error emitted, then updates stays empty`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Error(Exception("network error")))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given map not in remote index, when basename missing from remote, then no update for it`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Germany_europe" to 2000L)))

        assertTrue(detector.updates.value.isEmpty())
    }

    @Test
    fun `Given same remote index emitted twice, when distinctUntilChanged absorbs duplicate, then result unchanged`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        // identical remote data — absorbed by distinctUntilChanged on remoteVersions
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }

    @Test
    fun `Given remote version increases, when newer remote arrives, then update is detected`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 500L)))
        assertTrue(detector.updates.value.isEmpty())

        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }

    // ---- MapUpdateInfo fields ----

    @Test
    fun `Given update detected, then MapUpdateInfo has correct basename, localVersion and remoteVersion`() = runTest(testScheduler) {
        val localTs = 1000L
        val remoteTs = 2000L
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(localTs))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to remoteTs)))

        val info: MapUpdateInfo = detector.updates.value.first()
        assertEquals("Poland_europe", info.basename)
        assertEquals(localTs, info.localVersion)
        assertEquals(remoteTs, info.remoteVersion)
    }

    // ---- flow cancellation via badge or background ----

    @Test
    fun `Given foreground flow active, when badge toggled off then on, then inner subscriptions restart`() = runTest(testScheduler) {
        detector.attach()
        networkStatus.emit(NetworkStatus.Available)
        localFiles.value = mapOf("Poland_europe" to file(1000L))
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))
        assertEquals(1, detector.updates.value.size)

        // disabling badge cancels inner flow
        badgeEnabled.value = false
        assertTrue(detector.updates.value.isEmpty())

        // re-enabling restarts — requires new emissions since replay flows are fresh
        badgeEnabled.value = true
        networkStatus.emit(NetworkStatus.Available)
        indexesList.emit(Resource.Success(remoteGroup("Poland_europe" to 2000L)))

        assertEquals(1, detector.updates.value.size)
    }
}

// ---- FakeLifecycle ----

private class FakeLifecycle(initialState: State) : Lifecycle() {

    private val observers = mutableListOf<LifecycleEventObserver>()
    private var _state: State = initialState

    override val currentState: State get() = _state

    override fun addObserver(observer: LifecycleObserver) {
        observers.add(observer as LifecycleEventObserver)
    }

    override fun removeObserver(observer: LifecycleObserver) {
        observers.remove(observer as LifecycleEventObserver)
    }

    fun setState(state: State) {
        _state = state
    }

    fun dispatch(event: Event) {
        _state = event.targetState
        val owner = object : LifecycleOwner { override val lifecycle: Lifecycle get() = this@FakeLifecycle }
        observers.toList().forEach { it.onStateChanged(owner, event) }
    }
}
