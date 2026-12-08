package com.skar.indexed.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.skar.indexed.AppContainer
import com.skar.indexed.IndexedApp

@Composable
fun indexedApp(): IndexedApp = LocalContext.current.applicationContext as IndexedApp

@Composable
fun container(): AppContainer = indexedApp().container

fun cardsLabel(n: Int) = if (n == 1) "1 card" else "$n cards"
fun chaptersLabel(n: Int) = if (n == 1) "1 chapter" else "$n chapters"
