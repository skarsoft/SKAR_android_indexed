package com.skar.indexed

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class IndexedApp : Application() {
    /** Scope for work that must outlive a screen, such as a final save when leaving the editor. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val container by lazy { AppContainer(this) }
}

class AppContainer(val app: IndexedApp)
