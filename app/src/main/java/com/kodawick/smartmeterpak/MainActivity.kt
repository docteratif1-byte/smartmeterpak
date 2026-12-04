package com.kodawick.smartmeterpak

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.kodawick.smartmeterpak.ui.AppNav
import com.kodawick.smartmeterpak.ui.StartRoute
import com.kodawick.smartmeterpak.ui.SmartMeterTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = (application as SmartMeterApp).prefs
        // MainActivity is the launcher, so any app can start it: extras are only trusted with the install's token.
        val start = StartRoute.accept(intent?.getStringExtra(EXTRA_START), intent?.getStringExtra(EXTRA_TOKEN), prefs.launchToken)
        setContent {
            SmartMeterTheme {
                AppNav(startRoute = start)
            }
        }
    }

    companion object {
        /** Optional start screen route (used by notifications and the screenshot tour). */
        const val EXTRA_START = "start"
        const val EXTRA_TOKEN = "token"
    }
}
