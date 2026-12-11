package com.example

import android.app.Application
import com.example.data.db.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.service.NetworkMonitor
import com.example.state.MonitorRuntimeState
import com.example.telegram.TelegramSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MonitorApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(this) }
    val telegramSessionManager: TelegramSessionManager by lazy {
        TelegramSessionManager(
            context = this,
            dao = database.monitorDao(),
            settingsRepository = settingsRepository
        )
    }

    override fun onCreate() {
        super.onCreate()
        networkMonitor.start()
        appScope.launch {
            networkMonitor.isOnline.collect { online ->
                MonitorRuntimeState.setNetworkStatus(online)
            }
        }
        appScope.launch {
            telegramSessionManager.restoreSavedSessions()
        }
    }
}
