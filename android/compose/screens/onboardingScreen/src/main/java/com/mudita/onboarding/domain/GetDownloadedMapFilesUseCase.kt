package com.mudita.onboarding.domain

import com.mudita.download.repository.models.MapFile

interface GetDownloadedMapFilesUseCase {
    suspend operator fun invoke(): Set<MapFile>
}

