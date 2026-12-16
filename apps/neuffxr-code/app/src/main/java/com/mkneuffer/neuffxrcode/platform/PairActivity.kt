package com.mkneuffer.neuffxrcode.platform

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Takes a pairing link while the app is already open. The system only brings an open spatial
 * app to the front, so an intent to [LaunchActivity] never arrives; this plain activity does.
 * It reuses the open window: a second one would have its own view model take the link.
 */
class PairActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.getStringExtra(LaunchActivity.PAIR_EXTRA)?.takeIf { it.isNotBlank() }?.let {
            (application as SpatialApplication).connection.offeredLink.value = it
        }
        startActivity(
            Intent(this, LaunchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}
