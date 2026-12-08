package com.skar.indexed

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import com.skar.indexed.ui.theme.IndexedTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IndexedTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = false) {
                Text("Indexed")
            }
        }
    }
}
