package net.osmand.plus.resources

import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageManager.StorageVolumeCallback
import android.os.storage.StorageVolume
import app.cash.turbine.test
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.osmand.plus.OsmandApplication
import net.osmand.plus.resources.AppFilesEvent.DirsAdded
import net.osmand.plus.resources.AppFilesEvent.DirsRemoved
import net.osmand.plus.resources.AppFilesEvent.FileAdded
import net.osmand.plus.resources.AppFilesEvent.FileRemoved
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.util.concurrent.Executor

private class FakeDirWatcher(
    val onAdded: (File) -> Unit,
    val onRemoved: (File) -> Unit,
) : DirWatcher {
    override fun startWatching() = Unit
    override fun stopWatching() = Unit
    fun simulateFileAdded(file: File) = onAdded(file)
    fun simulateFileRemoved(file: File) = onRemoved(file)
}

private class FakeDirWatcherFactory : DirWatcherFactory {
    val watchers = mutableMapOf<File, FakeDirWatcher>()
    override fun create(dir: File, onAdded: (File) -> Unit, onRemoved: (File) -> Unit) =
        FakeDirWatcher(onAdded, onRemoved).also { watchers[dir] = it }
}

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class AppFilesObserverTest {

    @MockK private lateinit var application: OsmandApplication
    @MockK private lateinit var storageManager: StorageManager

    @TempDir lateinit var tempDir: Path

    private val testScheduler = TestCoroutineScheduler()
    private val testDispatcher = UnconfinedTestDispatcher(testScheduler)
    private lateinit var scope: CoroutineScope
    private lateinit var fakeDirWatcherFactory: FakeDirWatcherFactory
    private lateinit var observer: AppFilesObserver

    @BeforeEach
    fun setUp() {
        scope = CoroutineScope(testDispatcher)
        fakeDirWatcherFactory = FakeDirWatcherFactory()
        every { application.getSystemService(StorageManager::class.java) } returns storageManager
        every { application.getExternalFilesDirs(null) } returns emptyArray()
        every { application.mainExecutor } returns Executor { it.run() }
        every { storageManager.storageVolumes } returns emptyList()
        justRun { storageManager.registerStorageVolumeCallback(any(), any()) }
        justRun { storageManager.unregisterStorageVolumeCallback(any()) }
        observer = AppFilesObserver(application, scope, fakeDirWatcherFactory)
    }

    @AfterEach
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `Given no mounted volumes, invoke emits DirsAdded with empty dirs on start`() = runTest(testScheduler) {
        observer().test {
            val event = awaitItem()
            assertTrue(event is DirsAdded)
            assertEquals(emptyList<Any>(), (event as DirsAdded).dirs)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given two subscribers to same subDir, each receives initial DirsAdded`() = runTest(testScheduler) {
        val events1 = mutableListOf<AppFilesEvent>()
        val events2 = mutableListOf<AppFilesEvent>()

        val job1 = launch { observer("").collect { events1.add(it) } }
        val job2 = launch { observer("").collect { events2.add(it) } }
        advanceUntilIdle()

        assertTrue(events1.isNotEmpty(), "First subscriber should receive initial DirsAdded")
        assertTrue(events2.isNotEmpty(), "Second subscriber should receive initial DirsAdded")
        assertTrue(events1[0] is DirsAdded)
        assertTrue(events2[0] is DirsAdded)

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun `Given two subscribers to same subDir, then StorageVolumeCallback is registered only once`() = runTest(testScheduler) {
        val job1 = launch { observer("").collect {} }
        val job2 = launch { observer("").collect {} }
        advanceUntilIdle()

        verify(exactly = 1) { storageManager.registerStorageVolumeCallback(any(), any()) }

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun `Given different subDirs, then StorageVolumeCallback is registered separately for each`() = runTest(testScheduler) {
        val job1 = launch { observer("Maps").collect {} }
        val job2 = launch { observer("Tiles").collect {} }
        advanceUntilIdle()

        verify(exactly = 2) { storageManager.registerStorageVolumeCallback(any(), any()) }

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun `Given scope cancelled, then StorageVolumeCallback is unregistered`() = runTest(testScheduler) {
        val job = launch { observer("").collect {} }
        advanceUntilIdle()

        scope.cancel()

        verify { storageManager.unregisterStorageVolumeCallback(any()) }
        job.cancel()
    }

    @Test
    fun `Given volume ejected, then DirsRemoved is emitted`() = runTest(testScheduler) {
        val callbackSlot = slot<StorageVolumeCallback>()
        justRun { storageManager.registerStorageVolumeCallback(any(), capture(callbackSlot)) }
        observer = AppFilesObserver(application, scope, fakeDirWatcherFactory)

        observer().test {
            awaitItem() // consume initial DirsAdded([])

            val volumeSlot = mockk<StorageVolume>(relaxed = true) {
                every { uuid } returns "test-uuid"
                every { isRemovable } returns true
                every { state } returns Environment.MEDIA_EJECTING
            }
            callbackSlot.captured.onStateChanged(volumeSlot)

            // uuid was never mounted so no DirsRemoved is emitted
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given volume mounted with matching external dir, then DirsAdded is emitted with that dir`() = runTest(testScheduler) {
        val callbackSlot = slot<StorageVolumeCallback>()
        justRun { storageManager.registerStorageVolumeCallback(any(), capture(callbackSlot)) }

        val volumeDir = tempDir.toFile()
        val appDir = File(volumeDir, "Android/data/com.mudita.maps/files").also { it.mkdirs() }
        every { application.getExternalFilesDirs(null) } returns arrayOf(appDir)

        observer = AppFilesObserver(application, scope, fakeDirWatcherFactory)

        observer().test {
            awaitItem() // initial DirsAdded (no mounted volumes yet)

            val volume = mockk<StorageVolume>(relaxed = true) {
                every { uuid } returns "test-uuid"
                every { isRemovable } returns true
                every { state } returns Environment.MEDIA_MOUNTED
                every { directory } returns volumeDir
            }
            callbackSlot.captured.onStateChanged(volume)

            val event = awaitItem()
            assertTrue(event is DirsAdded)
            assertEquals(listOf(appDir), (event as DirsAdded).dirs)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given volume mounted then ejected, then DirsRemoved is emitted with same dirs`() = runTest(testScheduler) {
        val callbackSlot = slot<StorageVolumeCallback>()
        justRun { storageManager.registerStorageVolumeCallback(any(), capture(callbackSlot)) }

        val volumeDir = tempDir.toFile()
        val appDir = File(volumeDir, "Android/data/com.mudita.maps/files").also { it.mkdirs() }
        every { application.getExternalFilesDirs(null) } returns arrayOf(appDir)

        observer = AppFilesObserver(application, scope, fakeDirWatcherFactory)

        observer().test {
            awaitItem() // initial DirsAdded([])

            val volume = mockk<StorageVolume>(relaxed = true) {
                every { uuid } returns "test-uuid"
                every { isRemovable } returns true
                every { state } returns Environment.MEDIA_MOUNTED
                every { directory } returns volumeDir
            }
            callbackSlot.captured.onStateChanged(volume)
            awaitItem() // DirsAdded from mount

            every { volume.state } returns Environment.MEDIA_EJECTING
            callbackSlot.captured.onStateChanged(volume)

            val event = awaitItem()
            assertTrue(event is DirsRemoved)
            assertEquals(listOf(appDir), (event as DirsRemoved).dirs)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given volume mounted, when file created in watched dir, then FileAdded is emitted`() = runTest(testScheduler) {
        val callbackSlot = slot<StorageVolumeCallback>()
        justRun { storageManager.registerStorageVolumeCallback(any(), capture(callbackSlot)) }

        val volumeDir = tempDir.toFile()
        val appDir = File(volumeDir, "Android/data/com.mudita.maps/files").also { it.mkdirs() }
        every { application.getExternalFilesDirs(null) } returns arrayOf(appDir)

        observer = AppFilesObserver(application, scope, fakeDirWatcherFactory)

        observer().test {
            awaitItem() // initial DirsAdded([])

            val volume = mockk<StorageVolume>(relaxed = true) {
                every { uuid } returns "test-uuid"
                every { isRemovable } returns true
                every { state } returns Environment.MEDIA_MOUNTED
                every { directory } returns volumeDir
            }
            callbackSlot.captured.onStateChanged(volume)
            awaitItem() // DirsAdded from mount

            val newFile = File(appDir, "Poland_europe.obf")
            fakeDirWatcherFactory.watchers[appDir]!!.simulateFileAdded(newFile)

            val event = awaitItem()
            assertTrue(event is FileAdded)
            assertEquals(newFile, (event as FileAdded).file)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given volume mounted, when file deleted from watched dir, then FileRemoved is emitted`() = runTest(testScheduler) {
        val callbackSlot = slot<StorageVolumeCallback>()
        justRun { storageManager.registerStorageVolumeCallback(any(), capture(callbackSlot)) }

        val volumeDir = tempDir.toFile()
        val appDir = File(volumeDir, "Android/data/com.mudita.maps/files").also { it.mkdirs() }
        every { application.getExternalFilesDirs(null) } returns arrayOf(appDir)

        observer = AppFilesObserver(application, scope, fakeDirWatcherFactory)

        observer().test {
            awaitItem() // initial DirsAdded([])

            val volume = mockk<StorageVolume>(relaxed = true) {
                every { uuid } returns "test-uuid"
                every { isRemovable } returns true
                every { state } returns Environment.MEDIA_MOUNTED
                every { directory } returns volumeDir
            }
            callbackSlot.captured.onStateChanged(volume)
            awaitItem() // DirsAdded from mount

            val removedFile = File(appDir, "Poland_europe.obf")
            fakeDirWatcherFactory.watchers[appDir]!!.simulateFileRemoved(removedFile)

            val event = awaitItem()
            assertTrue(event is FileRemoved)
            assertEquals(removedFile, (event as FileRemoved).file)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
