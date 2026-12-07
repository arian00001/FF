package com.ffanalyzer.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY start_time DESC")
    fun observeAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE session_id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): SessionEntity?

    @Query("SELECT * FROM sessions WHERE session_id = :sessionId LIMIT 1")
    fun observeSessionById(sessionId: String): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions ORDER BY start_time DESC LIMIT 1")
    suspend fun latestSession(): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity)

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("UPDATE sessions SET session_name = :newName WHERE session_id = :sessionId")
    suspend fun renameSession(sessionId: String, newName: String)

    @Query(
        """
        UPDATE sessions 
        SET end_time = :endTime,
            total_connections = :totalConnections,
            total_upload_bytes = :totalUploadBytes,
            total_download_bytes = :totalDownloadBytes,
            status = :status
        WHERE session_id = :sessionId
        """
    )
    suspend fun finalizeSession(
        sessionId: String,
        endTime: Long,
        totalConnections: Int,
        totalUploadBytes: Long,
        totalDownloadBytes: Long,
        status: String
    )

    @Query("DELETE FROM sessions WHERE session_id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM sessions")
    suspend fun deleteAllSessions()

    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE'")
    suspend fun getDanglingActiveSessions(): List<SessionEntity>

    @Query("DELETE FROM sessions WHERE start_time < :cutoff")
    suspend fun deleteSessionsStartedBefore(cutoff: Long)
}

@Dao
interface ConnectionDao {
    @Query("SELECT * FROM connections WHERE session_id = :sessionId ORDER BY timestamp DESC")
    fun observeConnectionsForSession(sessionId: String): Flow<List<ConnectionEntity>>

    @Query("SELECT * FROM connections WHERE session_id = :sessionId ORDER BY timestamp ASC")
    suspend fun getConnectionsForSessionSync(sessionId: String): List<ConnectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConnection(connection: ConnectionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConnections(connections: List<ConnectionEntity>): List<Long>

    @Query(
        """
        UPDATE connections 
        SET upload_bytes = upload_bytes + :deltaUp,
            download_bytes = download_bytes + :deltaDown,
            packet_count = packet_count + :deltaPackets,
            last_seen_timestamp = :timestamp,
            connection_state = :state,
            domain = COALESCE(domain, :domain),
            dns_timestamp = COALESCE(dns_timestamp, :dnsTimestamp),
            dns_confidence = CASE WHEN domain IS NULL AND :domain IS NOT NULL THEN :dnsConfidence ELSE dns_confidence END
        WHERE id = :connectionId
        """
    )
    suspend fun incrementStats(
        connectionId: Long,
        deltaUp: Long,
        deltaDown: Long,
        deltaPackets: Int,
        timestamp: Long,
        state: String,
        domain: String?,
        dnsTimestamp: Long?,
        dnsConfidence: String
    )

    @Query(
        """
        SELECT * FROM connections 
        WHERE session_id = :sessionId 
        AND timestamp BETWEEN :fromMs AND :toMs 
        ORDER BY timestamp ASC
        """
    )
    suspend fun getConnectionsInWindow(
        sessionId: String,
        fromMs: Long,
        toMs: Long
    ): List<ConnectionEntity>

    @Query("SELECT COUNT(*) FROM connections")
    fun observeTotalConnectionCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(upload_bytes + download_bytes), 0) FROM connections")
    fun observeTotalTransferredBytes(): Flow<Long>
}

@Dao
interface DnsDao {
    @Query("SELECT * FROM dns_records WHERE session_id = :sessionId ORDER BY timestamp DESC")
    fun observeDnsForSession(sessionId: String): Flow<List<DnsEntity>>

    @Query("SELECT * FROM dns_records WHERE session_id = :sessionId ORDER BY timestamp ASC")
    suspend fun getDnsForSessionSync(sessionId: String): List<DnsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDnsRecord(record: DnsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDnsRecords(records: List<DnsEntity>)

    @Query(
        """
        SELECT query_domain FROM dns_records 
        WHERE session_id = :sessionId AND resolved_ip = :ip 
        ORDER BY timestamp DESC LIMIT 1
        """
    )
    suspend fun findLatestDomainForIp(sessionId: String, ip: String): String?
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE session_id = :sessionId ORDER BY timestamp ASC")
    fun observeBookmarksForSession(sessionId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE session_id = :sessionId ORDER BY timestamp ASC")
    suspend fun getBookmarksForSessionSync(sessionId: String): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmark(bookmarkId: Long)
}

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist_items ORDER BY created_at DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: WatchlistEntity): Long

    @Query("DELETE FROM watchlist_items WHERE item_type = :type AND value = :value")
    suspend fun removeByTypeAndValue(type: String, value: String)
}

@Dao
interface RuntimeLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: RuntimeLogEntity): Long

    @Query("SELECT * FROM runtime_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<RuntimeLogEntity>>

    @Query("DELETE FROM runtime_logs WHERE timestamp < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM runtime_logs WHERE id NOT IN (SELECT id FROM runtime_logs ORDER BY timestamp DESC LIMIT :maxLogs)")
    suspend fun trimTo(maxLogs: Int)
}

@Dao
interface HttpMetadataDao {
    @Query("SELECT * FROM http_metadata WHERE session_id = :sessionId ORDER BY request_timestamp DESC")
    fun observeForSession(sessionId: String): Flow<List<HttpMetadataEntity>>

    @Query("SELECT * FROM http_metadata WHERE session_id = :sessionId ORDER BY request_timestamp ASC")
    suspend fun getForSessionSync(sessionId: String): List<HttpMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HttpMetadataEntity): Long
}
