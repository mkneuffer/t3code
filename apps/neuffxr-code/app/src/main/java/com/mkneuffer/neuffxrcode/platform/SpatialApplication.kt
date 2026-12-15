package com.mkneuffer.neuffxrcode.platform

import android.app.Application
import com.mkneuffer.neuffxrcode.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class SpatialApplication : Application() {
    /** One connection for the whole app, shared by every window. */
    val connection: ServerConnection by lazy { ServerConnection.demo() }

    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
