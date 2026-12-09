package com.mudita.onboarding.domain

import com.mudita.download.repository.models.LocalIndex
import com.mudita.download.repository.models.MapFile
import com.mudita.download.repository.utils.DownloadManager
import com.mudita.download.utils.loadObfData
import net.osmand.IndexConstants
import net.osmand.map.OsmandRegions
import java.io.File
import javax.inject.Inject

class GetDownloadedMapFilesUseCaseImpl @Inject constructor(
    private val osmandRegions: OsmandRegions
) : GetDownloadedMapFilesUseCase {

    override suspend fun invoke(): Set<MapFile> {
        val getAppPath = DownloadManager.getAppPath ?: return emptySet()

        val result: MutableList<LocalIndex> = mutableListOf()
        val internalMapsPath: File = getAppPath(IndexConstants.MAPS_PATH)

        loadObfData(
            dataPath = internalMapsPath,
            result = result,
            readFiles = true,
            indexFileNames = emptyMap(),
            indexFiles = emptyMap(),
            osmandRegions = osmandRegions,
        )

        DownloadManager.downloadDirectories.forEach {
            val externalMapsPath = File(it, IndexConstants.MAPS_PATH)
            loadObfData(
                dataPath = externalMapsPath,
                result = result,
                readFiles = true,
                indexFileNames = emptyMap(),
                indexFiles = emptyMap(),
                osmandRegions = osmandRegions,
            )
        }

        val uniqueFiles = getUniqueFiles(result)

        return LinkedHashSet(uniqueFiles)
    }

    private fun getUniqueFiles(files: List<LocalIndex>): List<LocalIndex> {
        val uniqueFilesMap = mutableMapOf<String, LocalIndex>()

        files.forEach { file ->
            val fileName = file.file.name
            val existing = uniqueFilesMap[fileName]
            if (existing == null || file.file.lastModified() > existing.file.lastModified()) {
                uniqueFilesMap[fileName] = file
            }
        }

        return uniqueFilesMap.values.toList()
    }
}

