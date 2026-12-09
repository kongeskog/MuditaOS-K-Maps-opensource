package net.osmand.plus.resources

import com.mudita.download.repository.DownloadRepository
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.justRun
import io.mockk.every
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class LocalMapsScannerTest {

    @MockK private lateinit var appFilesObserver: AppFilesObserver
    @MockK private lateinit var downloadRepository: DownloadRepository

    @TempDir lateinit var tempDir: Path

    private val testScheduler = TestCoroutineScheduler()
    private val testDispatcher = UnconfinedTestDispatcher(testScheduler)
    private lateinit var scope: CoroutineScope
    private lateinit var events: MutableSharedFlow<AppFilesEvent>
    private lateinit var scanner: LocalMapsScanner

    @BeforeEach
    fun setUp() {
        scope = CoroutineScope(testDispatcher)
        events = MutableSharedFlow(extraBufferCapacity = 10)
        every { appFilesObserver(any()) } returns events
        justRun { downloadRepository.setDownloadedFiles(any()) }
        scanner = LocalMapsScanner(appFilesObserver, testDispatcher, downloadRepository, scope)
    }

    @AfterEach
    fun tearDown() {
        scope.cancel()
    }

    private fun obfFile(name: String, dir: File = tempDir.toFile(), lastModified: Long = 1000L): File =
        File(dir, "$name.obf").also {
            it.createNewFile()
            it.setLastModified(lastModified)
        }

    @Test
    fun `Given DirsAdded with obf file, when attach, then file is reported to repository`() = runTest(testScheduler) {
        val file = obfFile("Poland_europe")
        scanner.attach()

        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        verify { downloadRepository.setDownloadedFiles(mapOf("Poland_europe" to file)) }
    }

    @Test
    fun `Given DirsAdded with non-obf files only, when attach, then empty map is reported`() = runTest(testScheduler) {
        File(tempDir.toFile(), "Poland_europe.zip").createNewFile()
        File(tempDir.toFile(), "notes.txt").createNewFile()
        scanner.attach()

        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        verify { downloadRepository.setDownloadedFiles(emptyMap()) }
    }

    @Test
    fun `Given DirsAdded then FileAdded, when attach, then added file is included in map`() = runTest(testScheduler) {
        val existing = obfFile("Germany_europe")
        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        val added = obfFile("France_europe")
        events.emit(AppFilesEvent.FileAdded(added))

        verify {
            downloadRepository.setDownloadedFiles(
                mapOf("Germany_europe" to existing, "France_europe" to added)
            )
        }
    }

    @Test
    fun `Given DirsAdded then FileRemoved, when attach, then removed file is excluded`() = runTest(testScheduler) {
        val file = obfFile("Poland_europe")
        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        events.emit(AppFilesEvent.FileRemoved(file))

        verify { downloadRepository.setDownloadedFiles(emptyMap()) }
    }

    @Test
    fun `Given DirsAdded then DirsRemoved, when attach, then files from removed dir are excluded`() = runTest(testScheduler) {
        val dir = tempDir.toFile()
        obfFile("Poland_europe")
        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(dir)))

        events.emit(AppFilesEvent.DirsRemoved(listOf(dir)))

        verify { downloadRepository.setDownloadedFiles(emptyMap()) }
    }

    @Test
    fun `Given FileAdded non-obf file, when attach, then repository state is unchanged`() = runTest(testScheduler) {
        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        val nonObf = File(tempDir.toFile(), "Poland_europe.zip").also { it.createNewFile() }
        events.emit(AppFilesEvent.FileAdded(nonObf))

        // Only the initial empty DirsAdded result is emitted; non-obf FileAdded is ignored
        verify(exactly = 1) { downloadRepository.setDownloadedFiles(emptyMap()) }
    }

    @Test
    fun `Given same map on two dirs with different timestamps, when DirsAdded, then newest is reported`() = runTest(testScheduler) {
        val dir1 = tempDir.resolve("dir1").toFile().also { it.mkdir() }
        val dir2 = tempDir.resolve("dir2").toFile().also { it.mkdir() }
        obfFile("Poland_europe", dir1, lastModified = 1000L)
        val newerFile = obfFile("Poland_europe", dir2, lastModified = 2000L)

        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(dir1, dir2)))

        verify { downloadRepository.setDownloadedFiles(mapOf("Poland_europe" to newerFile)) }
    }

    @Test
    fun `Given same map on two volumes, when newer volume ejected, then older copy becomes active`() = runTest(testScheduler) {
        val internalDir = tempDir.resolve("internal").toFile().also { it.mkdir() }
        val sdCardDir = tempDir.resolve("sdcard").toFile().also { it.mkdir() }
        val olderFile = obfFile("Poland_europe", internalDir, lastModified = 1000L)
        obfFile("Poland_europe", sdCardDir, lastModified = 2000L)

        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(internalDir, sdCardDir)))
        events.emit(AppFilesEvent.DirsRemoved(listOf(sdCardDir)))

        verify { downloadRepository.setDownloadedFiles(mapOf("Poland_europe" to olderFile)) }
    }

    @Test
    fun `Given world basemap file, when DirsAdded, then it is filtered out`() = runTest(testScheduler) {
        obfFile("World_basemap_mini")
        val regular = obfFile("Poland_europe")
        scanner.attach()

        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        verify { downloadRepository.setDownloadedFiles(mapOf("Poland_europe" to regular)) }
    }

    @Test
    fun `Given world basemap file via FileAdded, when attach, then it is not added to map`() = runTest(testScheduler) {
        obfFile("Poland_europe")
        scanner.attach()
        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        val worldMap = File(tempDir.toFile(), "World_basemap_mini.obf").also { it.createNewFile() }
        events.emit(AppFilesEvent.FileAdded(worldMap))

        // World basemap is ignored — never appears in any setDownloadedFiles call
        verify(exactly = 0) {
            downloadRepository.setDownloadedFiles(match { it.containsKey("World_basemap_mini") })
        }
    }

    @Test
    fun `Given same state produced twice, when DirsAdded emitted again, then repository called only once`() = runTest(testScheduler) {
        val file = obfFile("Poland_europe")
        scanner.attach()

        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))
        events.emit(AppFilesEvent.DirsAdded(listOf(tempDir.toFile())))

        verify(exactly = 1) { downloadRepository.setDownloadedFiles(mapOf("Poland_europe" to file)) }
    }
}
