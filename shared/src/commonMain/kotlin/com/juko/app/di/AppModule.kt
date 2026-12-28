package com.juko.app.di

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import com.juko.app.core.data.createPersistentTokenManager
import com.juko.app.core.data.repository.BookingRepositoryImpl
import com.juko.app.core.data.repository.RideRepositoryImpl
import com.juko.app.core.data.repository.SearchRepositoryImpl
import com.juko.app.core.domain.repository.BookingRepository
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.domain.repository.SearchRepository
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.network.FcmTokenSyncService
import com.juko.app.core.network.createJson
import com.juko.app.core.network.createPlatformHttpClient
import com.juko.app.feature.auth.di.authModule
import com.juko.app.feature.postride.di.postRideModule
import com.juko.app.feature.profile.data.repository.ProfileRepositoryImpl
import com.juko.app.feature.profile.domain.repository.ProfileRepository
import com.juko.app.feature.profile.domain.usecase.CreateDriverDetailsUseCase
import com.juko.app.feature.profile.domain.usecase.CreateDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.GetDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.UpdateDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.DeleteDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.UpdateDriverDetailsUseCase
import com.juko.app.feature.inbox.data.repository.ChatRepositoryImpl
import com.juko.app.feature.inbox.domain.repository.ChatRepository
import com.juko.app.feature.inbox.domain.usecase.GetChatHistoryUseCase
import com.juko.app.feature.inbox.domain.usecase.GetInboxUseCase
import com.juko.app.feature.inbox.domain.usecase.MarkChatThreadReadUseCase
import com.juko.app.feature.inbox.domain.usecase.SendMessageUseCase
import com.juko.app.feature.profile.domain.usecase.DeleteAccountUseCase
import com.juko.app.feature.profile.domain.usecase.GetProfileUseCase
import com.juko.app.feature.profile.domain.usecase.UpdateProfileUseCase
import org.koin.dsl.module

val coreModule = module {
    single { AppConfig }
    single { createJson() }
    single<TokenManager> { createPersistentTokenManager() }
    single { createPlatformHttpClient(json = get(), tokenManager = get()) }
    single { FcmTokenSyncService(httpClient = get(), tokenManager = get(), appConfig = get()) }
    single<PlacesAutocompleteService> { DefaultPlacesAutocompleteService() }
}

val repositoryModule = module {
    single<SearchRepository> { SearchRepositoryImpl(httpClient = get(), appConfig = get(), placesService = get()) }
    single<RideRepository> { RideRepositoryImpl(httpClient = get(), appConfig = get(), tokenManager = get(), placesService = get()) }
    single<BookingRepository> { BookingRepositoryImpl(httpClient = get(), appConfig = get(), tokenManager = get(), placesService = get()) }
    single<ProfileRepository> { ProfileRepositoryImpl(httpClient = get(), tokenManager = get(), appConfig = get()) }
    single<ChatRepository> { ChatRepositoryImpl(httpClient = get(), appConfig = get(), tokenManager = get()) }
    factory { GetInboxUseCase(get()) }
    factory { SendMessageUseCase(get()) }
    factory { GetChatHistoryUseCase(get()) }
    factory { MarkChatThreadReadUseCase(get()) }
    factory { GetProfileUseCase(get()) }
    factory { UpdateProfileUseCase(get()) }
    factory { CreateDriverDetailsUseCase(get()) }
    factory { UpdateDriverDetailsUseCase(get()) }
    factory { CreateDriverVehicleUseCase(get()) }
    factory { GetDriverVehicleUseCase(get()) }
    factory { UpdateDriverVehicleUseCase(get()) }
    factory { DeleteDriverVehicleUseCase(get()) }
    factory { DeleteAccountUseCase(get()) }
}

val appModule = module {
    includes(coreModule, repositoryModule, authModule, postRideModule)
}
