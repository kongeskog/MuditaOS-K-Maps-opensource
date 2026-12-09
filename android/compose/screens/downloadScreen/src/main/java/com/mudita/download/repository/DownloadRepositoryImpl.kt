package com.mudita.download.repository

import com.mudita.download.domain.DownloadingStatePublisher
import com.mudita.download.exception.InsufficientMemoryException
import com.mudita.download.repository.mappers.createResource
import com.mudita.download.repository.mappers.toEntity
import com.mudita.download.repository.mappers.toQueueModels
import com.mudita.download.repository.models.DownloadEntry
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadQueueModel
import com.mudita.download.repository.models.DownloadRegions
import com.mudita.download.repository.models.Downloadable
import com.mudita.download.repository.models.LocalIndex
import com.mudita.download.repository.models.MapFile
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.download.repository.models.containsById
import com.mudita.download.repository.models.getDownloadQueue
import com.mudita.download.repository.models.getDownloadedSize
import com.mudita.download.repository.models.getFullDownloadSize
import com.mudita.download.repository.utils.DownloadManager
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.region.GetRegionsIndexedEvents
import com.mudita.map.common.utils.memory.MemoryManager
import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.maps.data.api.DownloadApiService
import com.mudita.maps.data.api.Resource
import com.mudita.maps.data.api.dtos.MapResponseType
import com.mudita.maps.data.api.map
import com.mudita.maps.data.db.dao.DownloadsDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import net.osmand.IndexConstants
import net.osmand.map.OsmandRegions
import okhttp3.internal.http2.StreamResetException
import retrofit2.HttpException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    private val downloadApiService: DownloadApiService,
    private val downloadsDao: DownloadsDao,
    private val networkManager: NetworkManager,
    private val memoryManager: MemoryManager,
    private val downloadingStatePublisher: DownloadingStatePublisher,
    private val getRegionsIndexedEvents: GetRegionsIndexedEvents,
    private val osmandRegions: OsmandRegions
) : DownloadRepository {

    private val rawIndexes = MutableStateFlow<Resource<List<MapResponseType>>>(Resource.Loading())

    private val downloadedFiles = MutableStateFlow<Map<String, File>>(emptyMap())

    private val downloadsPaused = MutableStateFlow(false)

    private val downloadsNetworkStatus = networkManager.downloadsNetworkStatus

    private val failedDownloadRegions = mutableListOf<DownloadRegions>()

    // Initial value is based on observed data
    // Corrected with EWMA (Exponentially Weighted Moving Average) after each file extracted
    private var fileExtractionFactor: Double = 1.6

    override suspend fun getDownloadsQueue() = runCatching {
        withContext(Dispatchers.IO) {
            downloadsDao.getDownloadsQueue().toQueueModels()
        }
    }

    override suspend fun deleteFromDownloadsDb(filename: String) = runCatching {
        downloadsDao.deleteFromDownloads(filename)
    }

    override suspend fun addToDownloadsDb(item: DownloadQueueModel) = runCatching {
        downloadsDao.addDownload(item.toEntity())
    }

    override suspend fun clearDownloadsDb() = runCatching {
        downloadsDao.clearDownloadsQueue()
    }

    override fun cancelDownload() {
        DownloadManager.downloadCanceled = true
    }

    override fun skipDownload() {
        DownloadManager.downloadSkipped = true
    }

    override fun setDownloadPaused(paused: Boolean) {
        downloadsPaused.value = paused
    }

    override fun getFailedDownloadRegions(downloadItem: DownloadItem): DownloadRegions? =
        failedDownloadRegions.find { it.regions.containsById(downloadItem) }

    override fun clearFailedDownloadRegions(downloadRegions: DownloadRegions) {
        failedDownloadRegions.removeIf { it.id == downloadRegions.id }
    }

    override suspend fun deleteMap(map: MapFile) {
        when (map) {
            is DownloadItem -> {
                createDownloadEntry(map).delete()
                deleteFromDownloadsDb(map.fileName)
            }

            is LocalIndex -> map.file.delete()
        }
    }

    override fun downloadMap(map: Downloadable): Flow<Resource<Unit>> {
        DownloadManager.downloadCanceled = false
        (map as? DownloadRegions)?.also(::clearFailedDownloadRegions)
        return flow {
            var connectionError = false
            emit(Resource.Loading())
            val downloadItemsQueue = map.getDownloadQueue()
            val fullSize = map.getFullDownloadSize()
            var skipped = (map as? DownloadRegions)?.let { DownloadManager.skippedProvinces[it.id]?.size } ?: 0
            var filesDownloadProgress = map.getDownloadedSize()
            downloadItemsQueue.forEach {
                downloadingStatePublisher.publishDownloadingState(it, DownloadingState.Queued)
            }

            for (file in downloadItemsQueue) {
                val downloadEntry = createDownloadEntry(file)
                if (map is DownloadRegions && connectionError) {
                    break
                }
                if (DownloadManager.isProvinceSkipped(file)) continue
                if (map is DownloadRegions) map.currentDownloadingProvince = file
                try {
                    if (!isMemoryAvailable()) {
                        onInsufficientMemory(map)
                        throw InsufficientMemoryException(file)
                    }
                    downloadingStatePublisher.publishDownloadingState(file, DownloadingState.Downloading)
                    val destinationFile = downloadEntry.fileToDownload
                    val skippedBytes = if (destinationFile.exists()) destinationFile.length() else 0
                    val response = downloadApiService.downloadMap(downloadEntry.urlToDownload, "bytes=$skippedBytes-")
                    val totalBytes = response.contentLength() + skippedBytes
                    filesDownloadProgress += skippedBytes / totalBytes.toDouble() * file.getSizeAsMB()
                    val fileDownloadStartTime = System.currentTimeMillis()
                    response.byteStream().use { inputStream ->
                        FileOutputStream(destinationFile, true).use { outputStream ->
                            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                            var progressBytes = 0L
                            var bytes = inputStream.read(buffer)
                            var currentProgress = 0.0
                            while (bytes >= 0 && !DownloadManager.downloadCanceled && !DownloadManager.downloadSkipped) {
                                if (downloadsNetworkStatus.value != DownloadsNetworkStatus.Available) break
                                awaitDownloadResumed()
                                outputStream.write(buffer, 0, bytes)
                                progressBytes += bytes
                                bytes = inputStream.read(buffer)
                                val progress = progressBytes * 100.0 / totalBytes
                                if (progress > currentProgress) {
                                    filesDownloadProgress -= currentProgress * file.getSizeAsMB() / 100
                                    currentProgress = progress
                                    filesDownloadProgress += currentProgress * file.getSizeAsMB() / 100
                                }
                                if (skipped < (DownloadManager.skippedProvinces[map.id]?.size ?: 0)) {
                                    filesDownloadProgress += DownloadManager.skippedProvinces[map.id]?.getOrNull(skipped)?.getSizeAsMB() ?: 0.0
                                    skipped++
                                }
                                emit(Resource.Loading(filesDownloadProgress / fullSize, extractionFactor = fileExtractionFactor))
                            }
                            if (DownloadManager.downloadSkipped) {
                                if (DownloadManager.skippedProvinces[map.id] == null) DownloadManager.skippedProvinces[map.id] = mutableListOf()
                                DownloadManager.skippedProvinces[map.id]?.add(file)
                                skipped++
                                filesDownloadProgress -= currentProgress * file.getSizeAsMB() / 100
                                filesDownloadProgress += file.getSizeAsMB()
                            }
                        }
                    }
                    if (downloadsNetworkStatus.value != DownloadsNetworkStatus.Available) {
                        throw UnknownHostException()
                    } else if (DownloadManager.downloadCanceled) {
                        deleteFromDownloadsDb(downloadEntry.urlToDownload)
                        destinationFile.delete()
                        emit(Resource.Success(Unit))
                    } else if (DownloadManager.downloadSkipped) {
                        deleteFromDownloadsDb(downloadEntry.urlToDownload)
                        destinationFile.delete()
                    } else {
                        if (downloadEntry.tempTargetFile.exists()) downloadEntry.tempTargetFile.delete()
                        emit(Resource.Loading(filesDownloadProgress / fullSize, true))
                        val extractionStartTime = System.currentTimeMillis()
                        ZipInputStream(destinationFile.inputStream().buffered(EXTRACTION_BUFFER_SIZE)).use { inputStream ->
                            downloadEntry.tempTargetFile.outputStream().buffered(EXTRACTION_BUFFER_SIZE).use { outputStream ->
                                var entry: ZipEntry?
                                while (inputStream.nextEntry.also { entry = it } != null) {
                                    if (entry?.isDirectory == true || entry?.name?.endsWith(IndexConstants.GEN_LOG_EXT) == true) {
                                        continue
                                    }
                                    val buffer = ByteArray(EXTRACTION_BUFFER_SIZE)

                                    var bytesRead: Int
                                    while (inputStream.read(buffer, 0, EXTRACTION_BUFFER_SIZE)
                                            .also { bytesRead = it } != -1
                                    ) {
                                        awaitDownloadResumed()
                                        if (skipped < (DownloadManager.skippedProvinces[map.id]?.size ?: 0)) {
                                            filesDownloadProgress += DownloadManager.skippedProvinces[map.id]?.getOrNull(skipped)?.getSizeAsMB() ?: 0.0
                                            skipped++
                                        }
                                        if (DownloadManager.downloadCanceled) break
                                        outputStream.write(buffer, 0, bytesRead)
                                    }
                                    if (DownloadManager.downloadCanceled) break
                                }
                            }
                        }
                        if (DownloadManager.downloadCanceled) {
                            downloadEntry.tempTargetFile.delete()
                        } else {
                            file.downloaded = true
                        }
                        deleteFromDownloadsDb(downloadEntry.urlToDownload)
                        downloadEntry.targetFile.delete()
                        downloadEntry.tempTargetFile.renameTo(downloadEntry.targetFile)
                        destinationFile.delete()
                        val extractionMs = System.currentTimeMillis() - extractionStartTime
                        val downloadMs = extractionStartTime - fileDownloadStartTime
                        if (downloadMs > 0 && extractionMs > 0) {
                            val fileFactor = (downloadMs + extractionMs).toDouble() / downloadMs
                            fileExtractionFactor = fileExtractionFactor *
                                    (1 - EXTRACTION_FACTOR_SMOOTHING) + fileFactor * EXTRACTION_FACTOR_SMOOTHING
                        }
                        emit(Resource.Success(Unit))
                    }
                } catch (throwable: Throwable) {
                    // Needed for handling an unavailable network connection.
                    DownloadManager.isDownloading.value = false
                    when (throwable) {
                        is UnknownHostException, is SocketException, is SocketTimeoutException, is HttpException, is StreamResetException -> {
                            connectionError = true
                            emit(Resource.Error(throwable))
                        }

                        is IOException -> {
                            downloadEntry.delete()
                            val exception =
                                if (throwable.message?.contains(NOT_ENOUGH_SPACE_CODE) == true) {
                                    onInsufficientMemory(map)
                                    InsufficientMemoryException(file)
                                } else {
                                    throwable
                                }
                            emit(Resource.Error(exception))
                        }

                        else -> {
                            emit(Resource.Error(throwable))
                        }
                    }
                } finally {
                    if (DownloadManager.downloadCanceled) break
                    val downloadSkipped = DownloadManager.downloadSkipped
                    if (downloadSkipped) {
                        DownloadManager.downloadSkipped = false
                    }
                    if (map is DownloadRegions && connectionError.not()) {
                        val maps = map.regions.filter { !it.downloaded && !DownloadManager.isProvinceSkipped(it) }
                        map.currentDownloadingProvince = if (maps.isNotEmpty()) maps.first() else null
                        if (downloadSkipped) emit(Resource.Success(Unit))
                    }

                    DownloadManager.downloadCanceled = false
                    DownloadManager.reindexDownloadedMaps(downloadEntry.targetFile)
                }
            }
            // Handles download completion and cancellation.
            DownloadManager.isDownloading.value = false
            if (!connectionError && failedDownloadRegions.none { it.id == map.id }) {
                DownloadManager.skippedProvinces[map.id]?.clear()
            }
        }
    }

    override fun setDownloadedFiles(files: Map<String, File>) {
        downloadedFiles.value = files
    }

    override fun observeLocalFiles(): Flow<Map<String, File>> = downloadedFiles

    private suspend fun awaitDownloadResumed() {
        if (downloadsPaused.value) {
            downloadsPaused.filter { !it }.first()
        }
    }

    private fun onInsufficientMemory(downloadable: Downloadable) {
        DownloadManager.downloadCanceled = true
        DownloadManager.downloadingMap = null
        DownloadManager.isDownloading.value = false
        if (downloadable is DownloadRegions) {
            failedDownloadRegions.add(downloadable)
        }
    }

    override fun getIndexesList(): Flow<Resource<ResourceGroup>> = flow {
        val isCurrentResourceSuccess = rawIndexes.value is Resource.Success
        if (isCurrentResourceSuccess) {
            // ensure indexes loaded
            getRegionsIndexedEvents().first()
            val cached = rawIndexes.value
                .mapToGroups(osmandRegions)
                .withDownloadedState(downloadedFiles.value)
            emit(cached)
        }

        val indexes = fetchIndexes()
        if (!isCurrentResourceSuccess || indexes is Resource.Success) {
            rawIndexes.value = indexes
        }

        val changes = rawIndexes
            .combine(getRegionsIndexedEvents()) { raw, _ ->
                raw.mapToGroups(osmandRegions)
            }
            .combine(downloadedFiles) { group, files ->
                group.withDownloadedState(files)
            }
        emitAll(changes)
    }

    private suspend fun fetchIndexes(): Resource<List<MapResponseType>> = runCatching {
        val response = downloadApiService.getIndexesList()
        if (response.isSuccessful) {
            response.body() ?: throw IOException("Invalid body")
        } else {
            throw Exception(response.errorBody()?.charStream()?.readText())
        }
    }.fold(
        onSuccess = { Resource.Success(it) },
        onFailure = { Resource.Error(it) }
    )


    private fun Resource<List<MapResponseType>>.mapToGroups(regions: OsmandRegions): Resource<ResourceGroup> =
        map { it.createResource(regions) }

    private fun Resource<ResourceGroup>.withDownloadedState(downloadedFiles: Map<String, File>): Resource<ResourceGroup> =
        map { it.copyWithDownloadedState(downloadedFiles) }

    private fun ResourceGroup.copyWithDownloadedState(
        downloadedFiles: Map<String, File>
    ): ResourceGroup = copy(
        individualDownloadItems = individualDownloadItems.map { item ->
            item.copy(downloaded = downloadedFiles.containsKey(item.getBasename()))
        },
        groupDownloadItem = groupDownloadItem?.copy(
            downloaded = downloadedFiles.containsKey(groupDownloadItem.getBasename())
        ),
        groups = groups.map { it.copyWithDownloadedState(downloadedFiles) },
    )

    override suspend fun removeDownloadEntry(downloadItem: DownloadItem) {
        val downloadEntry = createDownloadEntry(item = downloadItem)
        downloadEntry.targetFile.delete()
        downloadEntry.fileToDownload.delete()
    }

    private fun createDownloadEntry(item: DownloadItem): DownloadEntry {
        val parent = getDownloadFolder(item)
        parent?.mkdirs()
        return DownloadEntry(
            urlToDownload = item.fileName,
            targetFile = getTargetFile(item),
            fileToDownload = DownloadManager.getFileWithDownloadExtension(getTargetFile(item))
        )
    }

    private fun getTargetFile(item: DownloadItem): File {
        return File(getDownloadFolder(item), item.getBasename().plus(".obf"))
    }

    private fun getDownloadFolder(item: DownloadItem): File? {
        return if (item.fileName.endsWith(IndexConstants.SQLITE_EXT)) {
            DownloadManager.getAppPath?.invoke(IndexConstants.TILES_INDEX_DIR)
        } else DownloadManager.getAppPath?.invoke(IndexConstants.MAPS_PATH)
    }

    private fun isMemoryAvailable() = memoryManager
        .hasEnoughSpace(DownloadManager.getDownloadingMapSize())

    companion object {
        private const val NOT_ENOUGH_SPACE_CODE = "ENOSPC"
        private const val DOWNLOAD_BUFFER_SIZE = 256 * 1024
        private const val EXTRACTION_BUFFER_SIZE = 32 * 1024
        private const val EXTRACTION_FACTOR_SMOOTHING = 0.3
    }
}
