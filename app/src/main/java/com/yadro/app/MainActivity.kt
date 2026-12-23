package com.yadro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yadro.app.data.model.ThemeMode
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.notifications.DailyWorker
import com.yadro.app.ui.navigation.YadroApp
import com.yadro.app.ui.theme.YadroTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Refresh dose horizon / statuses / alarms on every app start
        DailyWorker.enqueueOneTime(applicationContext)

        setContent {
            val container = remember { Graph.get(applicationContext) }
            val prefs by container.prefs.prefs.collectAsStateWithLifecycle(
                initialValue = AppPrefs()
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                YadroTheme(themeMode = prefs.themeMode) {
                    YadroApp()
                }
            }
        }
    }
}
