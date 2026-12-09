package com.mudita.onboarding.ui.downloadsuggestedmap

import com.mudita.download.repository.models.Downloadable
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState

data class OnboardingDownloadSuggestedMapState(
    val item: ItemToDownload?,
    val step: Step = Step.IDLE,
    val contentType: ContentType = ContentType.None,
    val downloadingState: DownloadingState = DownloadingState.Default,
    val downloadProgress: DownloadProgress = DownloadProgress.Empty,
    val dialog: DialogType? = null,
    val offlineModeEnabled: Boolean = false,
)

sealed interface ContentType {
    data object None : ContentType
    data object Default : ContentType
    data object NoNetwork : ContentType
}

enum class Step {
    IDLE, IN_PROGRESS, FINISHED
}

data class ItemToDownload(
    val name: String,
    val totalSize: Double,
    val downloadable: Downloadable,
)

sealed interface DialogType {
    data object SkipSetup : DialogType
    data object MemoryError : DialogType
    data object NoNetworkConnection : DialogType
    data object NoWifiConnection : DialogType
    data object DownloadInterrupted : DialogType
}
