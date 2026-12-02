package com.fireemblem.companion

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.fireemblem.companion.ui.FireEmblemCompanionApp
import com.fireemblem.companion.ui.theme.FireEmblemTheme
import com.fireemblem.companion.update.EXTRA_OPEN_UPDATER

class MainActivity : ComponentActivity() {
    private var openUpdaterNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeUpdaterIntent(intent)
        setContent {
            FireEmblemTheme {
                FireEmblemCompanionApp(openUpdaterNonce = openUpdaterNonce)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeUpdaterIntent(intent)
    }

    private fun consumeUpdaterIntent(incoming: Intent?) {
        if (incoming?.getBooleanExtra(EXTRA_OPEN_UPDATER, false) == true) {
            incoming.removeExtra(EXTRA_OPEN_UPDATER)
            openUpdaterNonce++
        }
    }
}
