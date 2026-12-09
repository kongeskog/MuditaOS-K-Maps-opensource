package com.mudita.download.usecase

import app.cash.turbine.test
import com.mudita.download.domain.GetIndexesUseCase
import com.mudita.download.repository.DownloadRepository
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.maps.data.api.Resource
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class GetIndexesUseCaseImplTest {

    @MockK
    private lateinit var downloadRepository: DownloadRepository

    private val testCoroutineScheduler = TestCoroutineScheduler()

    private lateinit var getIndexesUseCase: GetIndexesUseCase

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
        getIndexesUseCase = GetIndexesUseCaseImpl(
            downloadRepository = downloadRepository,
        )
    }

    @AfterEach
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Given indexes list successfully fetched from repository, when getIndexesUseCase is invoked, then should return this list`() = runTest {
        // Given
        val successResult = Resource.Success(poland)
        every { downloadRepository.getIndexesList() } returns flowOf(successResult)

        // When
        getIndexesUseCase().test {
            // Then
            assertEquals(successResult, awaitItem())
            awaitComplete()
        }
        verify(exactly = 1) { downloadRepository.getIndexesList() }
    }

    @Test
    fun `Given indexes list fetch from repository failed, when getIndexesUseCase is invoked, then should return failed result`() = runTest {
        // Given
        val errorResult = Resource.Error<ResourceGroup>(UnknownHostException())
        every { downloadRepository.getIndexesList() } returns flowOf(errorResult)

        // When
        getIndexesUseCase().test {
            // Then
            assertEquals(errorResult, awaitItem())
            awaitComplete()
        }
        verify(exactly = 1) { downloadRepository.getIndexesList() }
    }

    companion object {
        private val masovian = DownloadItem(
            id = "masovia_poland",
            name = "Mazowieckie",
            description = "297 MB",
            fileName = "Poland_mazowieckie_europe.zip",
            size = "297 MB",
            targetSize = "479 MB",
            downloaded = false
        )

        private val greaterPoland = DownloadItem(
            id = "great-poland_poland",
            name = "Wielkopolskie",
            description = "163 MB",
            fileName = "Poland_wielkopolskie_europe.zip",
            size = "163 MB",
            targetSize = "273 MB",
            downloaded = true
        )

        private val poland = ResourceGroup(
            id = "europe_poland",
            name = "Poland",
            parents = listOf("europe"),
            individualDownloadItems = mutableListOf(
                masovian,
                greaterPoland
            )
        )
    }
}
