package net.osmand.plus.resources

import com.mudita.download.repository.DownloadRepository
import com.mudita.map.common.di.ApplicationScope
import com.mudita.map.common.di.DispatcherQualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.scan
import net.osmand.IndexConstants
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

// Internal state: all known copies of each map name across all storage locations
private typealias AllCopies = Map<String, List<File>>

@Singleton
class LocalMapsScanner @Inject constructor(
    private val appFilesObserver: AppFilesObserver,
    @DispatcherQualifier.IO
    private val ioDispatcher: CoroutineDispatcher,
    private val downloadRepository: DownloadRepository,
    @ApplicationScope
    private val scope: CoroutineScope,
) {

    fun attach() {
        appFilesObserver(IndexConstants.MAPS_PATH)
            .scan(emptyMap(), ::reduce)
            .drop(1) // skip the empty seed emitted by scan before the first event
            .map(::resolveNewest)
            .distinctUntilChanged()
            .onEach { maps -> downloadRepository.setDownloadedFiles(maps) }
            .flowOn(ioDispatcher)
            .launchIn(scope)
    }

    private fun reduce(acc: AllCopies, event: AppFilesEvent): AllCopies = when (event) {
        is AppFilesEvent.DirsAdded ->
            event.dirs.fold(acc, ::mergeDir)

        is AppFilesEvent.DirsRemoved ->
            acc.mapValues { (_, files) ->
                files.filter { file -> event.dirs.none { dir -> file.startsWith(dir) } }
            }.filterValues { it.isNotEmpty() }

        is AppFilesEvent.FileAdded ->
            if (event.file.isMap()) acc + event.file else acc

        is AppFilesEvent.FileRemoved ->
            if (event.file.isMap()) acc - event.file else acc
    }

    private fun resolveNewest(copies: AllCopies): Map<String, File> =
        copies.entries
            .mapNotNull { (key, files) -> files.maxByOrNull { it.lastModified() }?.let { key to it } }
            .toMap()

    private fun scanMaps(dir: File): AllCopies =
        dir.listFiles()
            ?.filter { it.isMap() }
            ?.groupBy { it.nameWithoutExtension }
            ?: emptyMap()

    private fun mergeDir(copies: AllCopies, dir: File): AllCopies =
        scanMaps(dir).values.flatten().fold(copies) { m, file -> m + file }

    private operator fun AllCopies.plus(file: File): AllCopies {
        val key = file.nameWithoutExtension
        return this + mapOf(key to (getOrElse(key) { emptyList() } + file))
    }

    private operator fun AllCopies.minus(file: File): AllCopies {
        val key = file.nameWithoutExtension
        val remaining = getOrElse(key) { emptyList() } - file
        return if (remaining.isEmpty()) this - key else this + mapOf(key to remaining)
    }

    private fun File.isMap() = name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT)
            && !nameWithoutExtension.contains(DEFAULT_WORLD_MAP_FILENAME)

    companion object {
        private const val DEFAULT_WORLD_MAP_FILENAME = "World_basemap_mini"
    }
}
