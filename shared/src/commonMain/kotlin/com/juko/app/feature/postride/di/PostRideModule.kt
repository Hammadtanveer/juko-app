package com.juko.app.feature.postride.di

import com.juko.app.feature.postride.presentation.PostRideViewModel
import org.koin.dsl.module

val postRideModule = module {
    factory { PostRideViewModel(get(), get()) }
}
