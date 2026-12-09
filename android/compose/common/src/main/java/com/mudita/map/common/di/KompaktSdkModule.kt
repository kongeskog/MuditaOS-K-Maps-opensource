package com.mudita.map.common.di

import android.content.Context
import com.mudita.kompakt.sdk.internal.KompaktSdk
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object KompaktSdkModule {

    @Provides
    @Singleton
    fun provideKompaktSdk(@ApplicationContext context: Context): KompaktSdk =
        KompaktSdk(context)
}
