package com.nex.assistant

import android.app.Application
import com.nex.assistant.core.AppContainer

class NexApplication : Application() {

    /** Simple manual DI container (no hidden globals; constructed once). */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
