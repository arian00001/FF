package com.ffanalyzer.network

import com.ffanalyzer.database.RuntimeLogDao
import com.ffanalyzer.database.SessionDao

/**
 * Local-only retention. Sessions older than the window are deleted together with their
 * connections, DNS rows and HTTP metadata through the foreign key cascade.
 */
class RetentionManager(
    private val sessionDao: SessionDao,
    private val runtimeLogDao: RuntimeLogDao
) {
    suspend fun prune(retentionDays: Int = 7, maxRuntimeLogs: Int = 2000) {
        val days = retentionDays.coerceIn(1, 90)
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        sessionDao.deleteSessionsStartedBefore(cutoff)
        runtimeLogDao.deleteOlderThan(cutoff)
        runtimeLogDao.trimTo(maxLogs = maxRuntimeLogs)
    }
}
