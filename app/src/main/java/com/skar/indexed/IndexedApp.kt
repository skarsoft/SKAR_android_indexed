package com.skar.indexed

import android.app.Application
import com.skar.indexed.data.ImageStore
import com.skar.indexed.data.IndexedDatabase
import com.skar.indexed.data.LibraryRepository
import com.skar.indexed.settings.SettingsRepository
import com.skar.indexed.transfer.Exporter
import com.skar.indexed.transfer.Importer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class IndexedApp : Application() {
    /** Scope for work that must outlive a screen, such as a final save when leaving the editor. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        appScope.launch(Dispatchers.IO) {
            runCatching {
                container.repository.referencedImages()?.let { container.imageStore.sweep(it) }
            }
        }
    }
}

class AppContainer(val app: IndexedApp) {
    val db by lazy { IndexedDatabase.create(app) }
    val repository by lazy { LibraryRepository(db) }
    val imageStore by lazy { ImageStore(File(app.filesDir, "images")) }
    val settings by lazy { SettingsRepository(app) }
    val exporter by lazy { Exporter(db, imageStore) }
    val importer by lazy { Importer(db, imageStore, File(app.cacheDir, "import")) }
}
