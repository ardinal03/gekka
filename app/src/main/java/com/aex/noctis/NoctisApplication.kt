package com.aex.noctis

import android.app.Application
import com.aex.noctis.di.NoctisAppContainer

class NoctisApplication : Application() {
    lateinit var container: NoctisAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = NoctisAppContainer(applicationContext)
    }
}
