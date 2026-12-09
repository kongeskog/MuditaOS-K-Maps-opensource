package com.mudita.download.ui

import com.mudita.download.repository.models.Downloadable

sealed class Action {
    data class Download(val items: List<Downloadable>) : Action() {
        constructor(item: Downloadable) : this(listOf(item))
    }

    data class CancelDownload(val item: Downloadable) : Action()
}
