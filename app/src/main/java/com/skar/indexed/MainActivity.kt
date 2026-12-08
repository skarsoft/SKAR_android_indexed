package com.skar.indexed

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.skar.indexed.settings.ThemeMode
import com.skar.indexed.ui.IndexedNavHost
import com.skar.indexed.ui.theme.IndexedTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as IndexedApp).container.settings
        setContent {
            val theme by settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val dynamic by settings.dynamicColor.collectAsState(initial = false)
            val dark = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            IndexedTheme(darkTheme = dark, dynamicColor = dynamic) {
                IndexedNavHost()
            }
        }
    }
}
