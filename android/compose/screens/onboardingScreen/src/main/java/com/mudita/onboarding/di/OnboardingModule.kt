package com.mudita.onboarding.di

import com.mudita.onboarding.domain.GetDownloadedMapFilesUseCase
import com.mudita.onboarding.domain.GetDownloadedMapFilesUseCaseImpl
import com.mudita.onboarding.domain.GetSuggestedMapResourceUseCase
import com.mudita.onboarding.domain.GetSuggestedMapResourceUseCaseImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface OnboardingModule {

    @Binds
    @Singleton
    fun bindFindCountryDownloadUseCase(impl: GetSuggestedMapResourceUseCaseImpl): GetSuggestedMapResourceUseCase

    @Binds
    @Singleton
    fun bindGetDownloadedMapFilesUseCase(impl: GetDownloadedMapFilesUseCaseImpl): GetDownloadedMapFilesUseCase
}
