package net.osmand.di

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.coroutineScope
import com.mudita.download.domain.DeleteMapUseCase
import com.mudita.map.common.di.DispatcherQualifier
import com.mudita.map.common.geocode.GeocodingLookupService
import com.mudita.map.common.maps.GetCurrentLocationUseCase
import com.mudita.map.common.maps.GetMissingMapsUseCase
import com.mudita.map.common.maps.IsMapUpdateAvailableUseCase
import com.mudita.map.common.maps.OnMapClosedUseCase
import com.mudita.map.common.maps.OnMapsReIndexedUseCase
import com.mudita.map.common.model.LocalizationHelper
import com.mudita.map.common.location.LocationServicesProvider
import com.mudita.map.common.model.StorageType
import com.mudita.map.common.navigation.IntermediatePointReachedUseCase
import com.mudita.map.common.navigation.StopNavigationUseCase
import com.mudita.map.common.region.GetRegionsIndexedEvents
import com.mudita.map.common.sharedPrefs.SetMapLastKnownLocationUseCase
import com.mudita.map.common.utils.ChangeMapRotationModeUseCase
import com.mudita.map.common.utils.KEY_CURRENT_STORAGE_DIRECTORY
import com.mudita.map.common.utils.KEY_CURRENT_STORAGE_TYPE
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.plus
import net.osmand.map.OsmandRegions
import net.osmand.navigation.OsmAndIntermediatePointReachedUseCase
import net.osmand.navigation.OsmAndStopNavigationUseCase
import net.osmand.plus.LocalGeocodingLookupService
import net.osmand.plus.location.LocationServicesProviderImpl
import net.osmand.plus.OsmAndLocationProvider
import net.osmand.plus.OsmandApplication
import net.osmand.plus.base.MapViewTrackingUtilities
import net.osmand.plus.base.OsmAndChangeMapRotationModeUseCase
import net.osmand.plus.download.OsmAndDeleteMapUseCase
import net.osmand.plus.helpers.AppLocalizationHelper
import net.osmand.plus.loading.MapLoadingState
import net.osmand.plus.region.OsmAndGetRegionsIndexedEvents
import net.osmand.plus.resources.IsMapUpdateAvailableUseCaseImpl
import net.osmand.plus.resources.DirWatcherFactory
import net.osmand.plus.resources.DirWatcherImpl
import net.osmand.plus.resources.OsmAndOnMapClosedUseCase
import net.osmand.plus.resources.OsmAndOnMapsReIndexedUseCase
import net.osmand.plus.routing.OsmAndGetCurrentLocationUseCase
import net.osmand.plus.routing.OsmAndGetMissingMapsUseCase
import net.osmand.plus.routing.RoutingHelper
import net.osmand.plus.settings.backend.OsmAndSetMapLastKnownLocationUseCase
import net.osmand.plus.settings.backend.OsmandSettings
import net.osmand.plus.settings.datastorage.DataStorageHelper
import net.osmand.plus.settings.datastorage.item.getStorageType
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface OsmAndModule {

    @Binds
    fun bindLocalGeocodingLookupService(service: LocalGeocodingLookupService): GeocodingLookupService

    @Binds
    fun bindIntermediatePointReachedUseCase(useCase: OsmAndIntermediatePointReachedUseCase): IntermediatePointReachedUseCase

    @Binds
    fun bindStopNavigationUseCase(useCase: OsmAndStopNavigationUseCase): StopNavigationUseCase

    @Binds
    fun bindOsmAndGetCurrentLocationUseCase(useCase: OsmAndGetCurrentLocationUseCase): GetCurrentLocationUseCase

    @Binds
    fun bindOsmAndGetMissingMapUseCase(useCase: OsmAndGetMissingMapsUseCase): GetMissingMapsUseCase

    @Binds
    fun bindOsmAndOnMapsReIndexedUseCase(useCase: OsmAndOnMapsReIndexedUseCase): OnMapsReIndexedUseCase

    @Binds
    fun bindOsmAndOnMapClosedUseCase(useCase: OsmAndOnMapClosedUseCase): OnMapClosedUseCase

    @Binds
    fun bindOsmAndDeleteMapUseCase(useCase: OsmAndDeleteMapUseCase): DeleteMapUseCase

    @Binds
    fun bindOsmAndSetMapLastKnownLocationUseCase(useCase: OsmAndSetMapLastKnownLocationUseCase): SetMapLastKnownLocationUseCase

    @Binds
    fun bindOsmAndChangeMapRotationModeUseCase(useCase: OsmAndChangeMapRotationModeUseCase): ChangeMapRotationModeUseCase

    @Binds
    fun bindGetRegionsIndexedEvents(useCase: OsmAndGetRegionsIndexedEvents): GetRegionsIndexedEvents

    @Binds
    fun bindIsMapUpdateAvailableUseCase(impl: IsMapUpdateAvailableUseCaseImpl): IsMapUpdateAvailableUseCase

    @Binds
    fun bindLocalizationHelper(helper: AppLocalizationHelper): LocalizationHelper

    @Binds
    fun bindLocationServicesProvider(impl: LocationServicesProviderImpl): LocationServicesProvider

    companion object {
        @Provides
        fun provideDirWatcherFactory(): DirWatcherFactory =
            DirWatcherFactory { dir, onAdded, onRemoved -> DirWatcherImpl(dir, onAdded, onRemoved) }

        @Provides
        fun provideOsmAndApplication(application: Application): OsmandApplication = application as OsmandApplication

        @Provides
        fun provideLocationProvider(application: OsmandApplication): OsmAndLocationProvider = checkNotNull(application.locationProvider)

        @Provides
        fun provideSettings(application: OsmandApplication): OsmandSettings = checkNotNull(application.settings)

        @Provides
        fun provideRoutingHelper(application: OsmandApplication): RoutingHelper = checkNotNull(application.routingHelper)

        @Singleton
        @Provides
        fun provideDataStorageHelper(application: OsmandApplication): DataStorageHelper = DataStorageHelper(application)

        @Provides
        @Named(KEY_CURRENT_STORAGE_DIRECTORY)
        fun provideCurrentStorageDirectory(dataStorageHelper: DataStorageHelper): String = dataStorageHelper.currentStorage.directory

        @Provides
        @Named(KEY_CURRENT_STORAGE_TYPE)
        fun provideCurrentStorageType(dataStorageHelper: DataStorageHelper): StorageType = dataStorageHelper.currentStorage.getStorageType()

        @Provides
        fun provideMapViewTrackingUtilities(application: OsmandApplication): MapViewTrackingUtilities =
            checkNotNull(application.mapViewTrackingUtilities)

        @Provides
        @Singleton
        fun provideOsmandRegions(application: OsmandApplication): OsmandRegions = OsmandRegions()

        @Provides
        @Singleton
        fun provideMapLoadingState(
            application: OsmandApplication,
            @DispatcherQualifier.Default dispatcher: CoroutineDispatcher,
        ): MapLoadingState = MapLoadingState(
            app = application,
            scope = ProcessLifecycleOwner.get().lifecycle.coroutineScope + dispatcher
        )
    }
}
