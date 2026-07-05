package com.autofishfeeder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.autofishfeeder.app.ui.navigation.AppNavHost
import com.autofishfeeder.app.ui.theme.AutoFishFeederTheme

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AutoFishFeederTheme {
                AppNavHost(repository = appContainer.repository)
            }
        }
    }
}
