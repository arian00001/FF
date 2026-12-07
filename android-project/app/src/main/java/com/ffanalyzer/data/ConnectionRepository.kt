package com.ffanalyzer.data

import com.ffanalyzer.database.ConnectionDao
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.DnsDao
import com.ffanalyzer.database.DnsEntity
import com.ffanalyzer.database.HttpMetadataDao
import com.ffanalyzer.database.HttpMetadataEntity
import com.ffanalyzer.database.WatchlistDao
import com.ffanalyzer.database.WatchlistEntity
import kotlinx.coroutines.flow.Flow

class ConnectionRepository(
    private val connectionDao: ConnectionDao,
    private val dnsDao: DnsDao,
    private val watchlistDao: WatchlistDao,
    private val httpMetadataDao: HttpMetadataDao
) {
    fun observeConnections(sessionId: String): Flow<List<ConnectionEntity>> =
        connectionDao.observeConnectionsForSession(sessionId)

    fun observeDnsRecords(sessionId: String): Flow<List<DnsEntity>> =
        dnsDao.observeDnsForSession(sessionId)

    fun observeHttpMetadata(sessionId: String): Flow<List<HttpMetadataEntity>> =
        httpMetadataDao.observeForSession(sessionId)

    fun observeWatchlist(): Flow<List<WatchlistEntity>> =
        watchlistDao.observeAll()

    fun observeTotalConnectionCount(): Flow<Int> =
        connectionDao.observeTotalConnectionCount()

    fun observeTotalTransferredBytes(): Flow<Long> =
        connectionDao.observeTotalTransferredBytes()

    suspend fun getConnectionsSync(sessionId: String): List<ConnectionEntity> =
        connectionDao.getConnectionsForSessionSync(sessionId)

    suspend fun getDnsSync(sessionId: String): List<DnsEntity> =
        dnsDao.getDnsForSessionSync(sessionId)

    suspend fun getHttpMetadataSync(sessionId: String): List<HttpMetadataEntity> =
        httpMetadataDao.getForSessionSync(sessionId)

    suspend fun getConnectionsInWindow(
        sessionId: String,
        fromMs: Long,
        toMs: Long
    ): List<ConnectionEntity> = connectionDao.getConnectionsInWindow(sessionId, fromMs, toMs)

    suspend fun toggleWatchlist(itemType: String, value: String, currentlyWatched: Boolean) {
        if (currentlyWatched) {
            watchlistDao.removeByTypeAndValue(itemType, value)
        } else {
            watchlistDao.insert(WatchlistEntity(itemType = itemType, value = value))
        }
    }
}
