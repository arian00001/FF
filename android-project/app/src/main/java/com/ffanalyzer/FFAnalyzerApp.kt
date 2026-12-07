package com.ffanalyzer

import android.app.Application
import com.ffanalyzer.data.ConnectionRepository
import com.ffanalyzer.data.InstalledAppProvider
import com.ffanalyzer.data.SessionRepository
import com.ffanalyzer.data.SettingsDataStore
import com.ffanalyzer.database.AppDatabase
import com.ffanalyzer.network.ConnectionTracker
import com.ffanalyzer.network.RetentionManager
import com.ffanalyzer.overlay.OverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FFAnalyzerApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set
    lateinit var sessionRepository: SessionRepository
        private set
    lateinit var connectionRepository: ConnectionRepository
        private set
    lateinit var installedAppProvider: InstalledAppProvider
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var connectionTracker: ConnectionTracker
        private set
    lateinit var overlayController: OverlayController
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        sessionRepository = SessionRepository(
            sessionDao = database.sessionDao(),
            bookmarkDao = database.bookmarkDao()
        )
        connectionRepository = ConnectionRepository(
            connectionDao = database.connectionDao(),
            dnsDao = database.dnsDao(),
            watchlistDao = database.watchlistDao(),
            httpMetadataDao = database.httpMetadataDao()
        )
        installedAppProvider = InstalledAppProvider(this)
        settingsDataStore = SettingsDataStore(this)
        connectionTracker = ConnectionTracker(
            context = this,
            connectionDao = database.connectionDao(),
            dnsDao = database.dnsDao(),
            httpMetadataDao = database.httpMetadataDao(),
            runtimeLogDao = database.runtimeLogDao(),
            scope = applicationScope
        )
        overlayController = OverlayController()

        // Safely recover any sessions that were active when the OS terminated the process
        applicationScope.launch {
            sessionRepository.recoverDanglingSessions()
            RetentionManager(
                sessionDao = database.sessionDao(),
                runtimeLogDao = database.runtimeLogDao()
            ).prune()
        }
    }
}
