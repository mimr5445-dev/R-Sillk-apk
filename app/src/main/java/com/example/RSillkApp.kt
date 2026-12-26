package com.example

import android.app.Application
import com.example.core.database.RSillkDatabase
import com.example.core.files.LibraryBackupManager
import com.example.core.files.SkillFileStore
import com.example.core.preferences.AppPreferences
import com.example.core.security.KeystoreTokenStore
import com.example.data.remote.AppUpdateManager
import com.example.data.remote.GitHubSyncService
import com.example.data.repository.RSillkRepository
import com.example.workers.AppUpdateWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: RSillkDatabase by lazy { RSillkDatabase.getInstance(application) }
    val fileStore: SkillFileStore by lazy { SkillFileStore(application) }
    val tokenStore: KeystoreTokenStore by lazy { KeystoreTokenStore(application) }
    val backupManager: LibraryBackupManager by lazy { LibraryBackupManager(application) }
    val preferences: AppPreferences by lazy { AppPreferences(application) }
    val gitHubService: GitHubSyncService by lazy { GitHubSyncService() }
    val updateManager: AppUpdateManager by lazy { AppUpdateManager(application) }
    val repository: RSillkRepository by lazy {
        RSillkRepository(
            context = application,
            dao = database.dao(),
            fileStore = fileStore,
            tokenStore = tokenStore,
            backupManager = backupManager,
            preferences = preferences,
            gitHubService = gitHubService,
            updateManager = updateManager
        )
    }
}

class RSillkApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.repository.ensureSeeded()
            runCatching {
                AppUpdateWorker.schedulePeriodic(this@RSillkApp)
            }
        }
    }
}
