package com.aex.gekka

import android.app.Application
import com.aex.gekka.di.GekkaAppInitializer
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class GekkaApplication : Application() {

    @Inject
    lateinit var appInitializer: GekkaAppInitializer

    override fun onCreate() {
        super.onCreate()
        appInitializer.initialize()
    }
}
