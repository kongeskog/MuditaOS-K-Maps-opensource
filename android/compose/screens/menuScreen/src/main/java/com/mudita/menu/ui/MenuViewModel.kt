package com.mudita.menu.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mudita.map.common.download.HasDownloadErrorsUseCase
import com.mudita.map.common.maps.IsMapUpdateAvailableUseCase
import com.mudita.menu.repository.MenuRepository
import com.mudita.menu.repository.model.MenuItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

@HiltViewModel
class MenuViewModel @Inject constructor(
    menuRepository: MenuRepository,
    hasDownloadErrorsUseCase: HasDownloadErrorsUseCase,
    private val isMapUpdateAvailableUseCase: IsMapUpdateAvailableUseCase,
): ViewModel() {

    val state = MutableStateFlow(MenuState(menuItems = menuRepository.getMenuItems()))

    val hasDownloadErrors: StateFlow<Boolean> = hasDownloadErrorsUseCase()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    init {
        observeMapUpdatesBadge()
    }

    private fun observeMapUpdatesBadge() {
        isMapUpdateAvailableUseCase()
            .onEach { available -> state.update { it.copy(showManageMapsBadge = available) } }
            .launchIn(viewModelScope)
    }

    @Immutable
    data class MenuState(
        val menuItems: List<MenuItem>,
        val showManageMapsBadge: Boolean = false,
    )
}
