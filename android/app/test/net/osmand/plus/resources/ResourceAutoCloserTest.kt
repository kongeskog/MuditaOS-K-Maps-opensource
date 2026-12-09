package net.osmand.plus.resources

import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.justRun
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.osmand.plus.OsmandApplication
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class ResourceAutoCloserTest {

    @MockK private lateinit var app: OsmandApplication
    @MockK private lateinit var resourceManager: ResourceManager
    @MockK private lateinit var appFilesObserver: AppFilesObserver

    private val testScheduler = TestCoroutineScheduler()
    private val testDispatcher = UnconfinedTestDispatcher(testScheduler)
    private lateinit var scope: CoroutineScope
    private lateinit var events: MutableSharedFlow<AppFilesEvent>
    private lateinit var resourceAutoCloser: ResourceAutoCloser

    @BeforeEach
    fun setUp() {
        scope = CoroutineScope(testDispatcher)
        events = MutableSharedFlow(extraBufferCapacity = 10)
        every { app.resourceManager } returns resourceManager
        every { appFilesObserver(any()) } returns events
        justRun { resourceManager.closeFile(any()) }
        resourceAutoCloser = ResourceAutoCloser(app, appFilesObserver, scope)
    }

    @AfterEach
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `Given FileRemoved event, when attach, then closeFile is called with file name`() = runTest(testScheduler) {
        resourceAutoCloser.attach()

        events.emit(AppFilesEvent.FileRemoved(File("/storage/emulated/0/osmand/Poland_europe.obf")))

        verify { resourceManager.closeFile("Poland_europe.obf") }
    }

    @Test
    fun `Given DirsRemoved with matching file in index, when attach, then closeFile is called`() = runTest(testScheduler) {
        val dir = File("/storage/emulated/0/osmand")
        val indexedFile = File(dir, "Poland_europe.obf")
        every { resourceManager.getIndexFiles() } returns mapOf("Poland_europe.obf" to indexedFile)

        resourceAutoCloser.attach()
        events.emit(AppFilesEvent.DirsRemoved(listOf(dir)))

        verify { resourceManager.closeFile("Poland_europe.obf") }
    }

    @Test
    fun `Given DirsRemoved with multiple matching files, when attach, then closeFile called for each`() = runTest(testScheduler) {
        val dir = File("/storage/emulated/0/osmand")
        every { resourceManager.getIndexFiles() } returns mapOf(
            "Poland_europe.obf" to File(dir, "Poland_europe.obf"),
            "Germany_europe.obf" to File(dir, "Germany_europe.obf"),
        )

        resourceAutoCloser.attach()
        events.emit(AppFilesEvent.DirsRemoved(listOf(dir)))

        verify { resourceManager.closeFile("Poland_europe.obf") }
        verify { resourceManager.closeFile("Germany_europe.obf") }
    }

    @Test
    fun `Given DirsRemoved with file not in removed dir, when attach, then closeFile not called`() = runTest(testScheduler) {
        val dir = File("/storage/emulated/0/osmand")
        val otherDir = File("/storage/emulated/0/other")
        every { resourceManager.getIndexFiles() } returns mapOf(
            "Poland_europe.obf" to File(otherDir, "Poland_europe.obf"),
        )

        resourceAutoCloser.attach()
        events.emit(AppFilesEvent.DirsRemoved(listOf(dir)))

        verify(exactly = 0) { resourceManager.closeFile(any()) }
    }

    @Test
    fun `Given FileAdded event, when attach, then closeFile is not called`() = runTest(testScheduler) {
        resourceAutoCloser.attach()

        events.emit(AppFilesEvent.FileAdded(File("/storage/emulated/0/osmand/Poland_europe.obf")))

        verify(exactly = 0) { resourceManager.closeFile(any()) }
    }

    @Test
    fun `Given DirsAdded event, when attach, then closeFile is not called`() = runTest(testScheduler) {
        resourceAutoCloser.attach()

        events.emit(AppFilesEvent.DirsAdded(listOf(File("/storage/emulated/0/osmand"))))

        verify(exactly = 0) { resourceManager.closeFile(any()) }
    }

    @Test
    fun `Given null resourceManager, when FileRemoved, then no crash`() = runTest(testScheduler) {
        every { app.resourceManager } returns null
        resourceAutoCloser.attach()

        events.emit(AppFilesEvent.FileRemoved(File("Poland_europe.obf")))

        // No crash, closeFile never called
        verify(exactly = 0) { resourceManager.closeFile(any()) }
    }
}
