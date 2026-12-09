package com.mudita.menu.ui

import com.mudita.map.common.download.HasDownloadErrorsUseCase
import com.mudita.map.common.maps.IsMapUpdateAvailableUseCase
import com.mudita.menu.repository.MenuRepository
import com.mudita.menu.repository.model.MenuItem
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.impl.annotations.RelaxedMockK
import io.mockk.junit5.MockKExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class MenuViewModelTest {

    @RelaxedMockK private lateinit var menuRepository: MenuRepository

    @MockK private lateinit var hasDownloadErrorsUseCase: HasDownloadErrorsUseCase
    @MockK private lateinit var isMapUpdateAvailableUseCase: IsMapUpdateAvailableUseCase

    private lateinit var viewModel: MenuViewModel

    private val testCoroutineScheduler = TestCoroutineScheduler()

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
        every { hasDownloadErrorsUseCase() } returns flowOf(false)
        every { isMapUpdateAvailableUseCase() } returns flowOf(false)
    }

    @AfterEach
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun `MenuViewModel is initialized with menu items preloaded`() = runTest {
        // Given
        val menuItems = listOf(
            MenuItem.ManageMaps,
            MenuItem.Navigation,
            MenuItem.Settings,
        )
        every { menuRepository.getMenuItems() } returns menuItems

        // When
        viewModel = MenuViewModel(menuRepository, hasDownloadErrorsUseCase, isMapUpdateAvailableUseCase)

        // Then
        assertEquals(menuItems, viewModel.state.value.menuItems)
    }

    @Test
    fun `Given isMapUpdateAvailableUseCase returns true, when initialized, then showManageMapsBadge is true`() = runTest {
        every { menuRepository.getMenuItems() } returns emptyList()
        every { isMapUpdateAvailableUseCase() } returns flowOf(true)

        viewModel = MenuViewModel(menuRepository, hasDownloadErrorsUseCase, isMapUpdateAvailableUseCase)

        assertTrue(viewModel.state.value.showManageMapsBadge)
    }

    @Test
    fun `Given isMapUpdateAvailableUseCase returns false, when initialized, then showManageMapsBadge is false`() = runTest {
        every { menuRepository.getMenuItems() } returns emptyList()

        viewModel = MenuViewModel(menuRepository, hasDownloadErrorsUseCase, isMapUpdateAvailableUseCase)

        assertFalse(viewModel.state.value.showManageMapsBadge)
    }
}
