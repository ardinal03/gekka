package com.aex.gekka

import android.app.Application
import com.aex.gekka.di.GekkaAppContainer

class GekkaApplication : Application() {
    lateinit var container: GekkaAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = GekkaAppContainer(applicationContext)
    }
}
