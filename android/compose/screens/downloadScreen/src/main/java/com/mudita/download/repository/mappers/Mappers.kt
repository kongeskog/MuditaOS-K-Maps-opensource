package com.mudita.download.repository.mappers

import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadQueueModel
import com.mudita.maps.data.db.entity.DownloadEntity

fun DownloadQueueModel.toEntity() = DownloadEntity(
    id = id,
    filename = filename,
    name = name,
    description = description,
    size = size,
    targetSize = targetSize,
    parentId = parentId,
    parentName = parentName,
)

fun DownloadEntity.toQueueModel() = DownloadQueueModel(
    id = id,
    filename = filename,
    name = name,
    description = description,
    size = size,
    targetSize = targetSize,
    parentId = parentId,
    parentName = parentName,
)

fun DownloadItem.toQueueModel() = DownloadQueueModel(
    id = id,
    name = name,
    description = description,
    filename = fileName,
    size = size,
    targetSize = targetSize,
    parentId = parentId,
    parentName = parentName,
)

fun List<DownloadEntity>.toQueueModels() = map { it.toQueueModel() }

fun List<DownloadQueueModel>.toDownloadItems() = map {
    DownloadItem(
        id = it.id,
        name = it.name,
        description = it.description,
        fileName = it.filename,
        size = it.size,
        targetSize = it.targetSize,
        parentId = it.parentId,
        parentName = it.parentName,
    )
}
