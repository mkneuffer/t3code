package com.mkneuffer.neuffxrcode.platform

import android.app.Application
import com.mkneuffer.neuffxrcode.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class SpatialApplication : Application() {
    /** One connection for the whole app, shared by every window. */
    val connection: ServerConnection by lazy { ServerConnection.demo() }

    /** One recognizer for the whole app; its model loads on the first Speak. */
    val dictation: OfflineDictation? by lazy {
        // A build made without the speech model has no voice replies.
        if (assets.list(OfflineDictation.MODEL_ASSETS).isNullOrEmpty()) null else OfflineDictation(this)
    }

    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
