package com.sonicsphere

import android.app.Application
import com.sonicsphere.service.EngineHub

/** Application entry point: initialises the engine hub once per process. */
class SonicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        EngineHub.init(this)
    }
}
