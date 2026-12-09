package com.mudita.map.common.di

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class LifecycleModule {

    @Provides
    @Singleton
    @ApplicationLifecycle
    fun provideApplicationLifecycle(): Lifecycle =
        ProcessLifecycleOwner.get().lifecycle

}

@Qualifier
annotation class ApplicationLifecycle
