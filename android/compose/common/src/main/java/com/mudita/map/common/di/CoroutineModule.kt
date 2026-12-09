package com.mudita.map.common.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
interface CoroutineModule {
    companion object {
        @Provides
        @DispatcherQualifier.IO
        fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @DispatcherQualifier.Default
        fun provideDefaultQualifier(): CoroutineDispatcher = Dispatchers.Default

        @Provides
        @DispatcherQualifier.Main
        fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main.immediate

        @Provides
        @Singleton
        @ApplicationScope
        fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

object DispatcherQualifier {
    @Qualifier
    annotation class IO

    @Qualifier
    annotation class Default

    @Qualifier
    annotation class Main
}

@Qualifier
annotation class ApplicationScope
