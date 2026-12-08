package com.skar.indexed.ui.common

import androidx.compose.ui.res.pluralStringResource
import com.skar.indexed.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.skar.indexed.AppContainer
import com.skar.indexed.IndexedApp

@Composable
fun indexedApp(): IndexedApp = LocalContext.current.applicationContext as IndexedApp

@Composable
fun container(): AppContainer = indexedApp().container

@Composable
fun cardsLabel(n: Int) = pluralStringResource(R.plurals.cards, n, n)

@Composable
fun chaptersLabel(n: Int) = pluralStringResource(R.plurals.chapters, n, n)
