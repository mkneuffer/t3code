package com.mkneuffer.neuffxrcode.platform

import android.content.Intent
import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

class LaunchActivity : SpatialLaunchActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        offerLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        offerLink(intent)
    }

    // `adb shell am start -n <package>/.platform.LaunchActivity --es pair "<link>"` saves typing
    // a long link in the headset. The link is only placed in the Server tab's field.
    private fun offerLink(intent: Intent?) {
        val link = intent?.getStringExtra(PAIR_EXTRA)?.takeIf { it.isNotBlank() } ?: return
        (application as SpatialApplication).connection.offeredLink.value = link
    }

    private companion object {
        const val PAIR_EXTRA = "pair"
    }
}
