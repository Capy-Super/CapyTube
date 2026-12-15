/*
 * Capycro-G: started by CapyTube when Capycro-G is not running.
 */
package org.microg.gms.ui

import android.app.Activity
import android.os.Bundle

/**
 * Shows nothing and closes at once: opening it only starts Capycro-G's process.
 *
 * Some phones (HyperOS and MIUI among them) do not let an app bind to another app that is not
 * running, which leaves CapyTube without sign-in and secure connections until Capycro-G is opened.
 * An app on screen may still open another app's screen, so CapyTube opens this one, and Capycro-G
 * needs neither to run in the background nor any permission for it.
 */
class CapyWakeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
