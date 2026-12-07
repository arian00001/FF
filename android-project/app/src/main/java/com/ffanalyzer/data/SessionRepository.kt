package com.ffanalyzer.data

import com.ffanalyzer.database.BookmarkDao
import com.ffanalyzer.database.BookmarkEntity
import com.ffanalyzer.database.SessionDao
import com.ffanalyzer.database.SessionEntity
import kotlinx.coroutines.flow.Flow

class SessionRepository(
    private val sessionDao: SessionDao,
    private val bookmarkDao: BookmarkDao
) {
    fun observeAllSessions(): Flow<List<SessionEntity>> = sessionDao.observeAllSessions()

    fun observeSession(sessionId: String): Flow<SessionEntity?> =
        sessionDao.observeSessionById(sessionId)

    fun observeBookmarks(sessionId: String): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeBookmarksForSession(sessionId)

    suspend fun getSession(sessionId: String): SessionEntity? =
        sessionDao.getSessionById(sessionId)

    suspend fun createSession(session: SessionEntity) {
        sessionDao.insertSession(session)
    }

    suspend fun renameSession(sessionId: String, newName: String) {
        sessionDao.renameSession(sessionId, newName.trim())
    }

    suspend fun finalizeSession(
        sessionId: String,
        endTime: Long,
        totalConnections: Int,
        totalUploadBytes: Long,
        totalDownloadBytes: Long,
        status: String = "COMPLETED"
    ) {
        sessionDao.finalizeSession(
            sessionId = sessionId,
            endTime = endTime,
            totalConnections = totalConnections,
            totalUploadBytes = totalUploadBytes,
            totalDownloadBytes = totalDownloadBytes,
            status = status
        )
    }

    suspend fun recoverDanglingSessions() {
        val dangling = sessionDao.getDanglingActiveSessions()
        val now = System.currentTimeMillis()
        for (session in dangling) {
            sessionDao.finalizeSession(
                sessionId = session.sessionId,
                endTime = now,
                totalConnections = session.totalConnections,
                totalUploadBytes = session.totalUploadBytes,
                totalDownloadBytes = session.totalDownloadBytes,
                status = "RECOVERED"
            )
        }
    }

    suspend fun addBookmark(sessionId: String, label: String, note: String = "") {
        bookmarkDao.insertBookmark(
            BookmarkEntity(
                sessionId = sessionId,
                timestamp = System.currentTimeMillis(),
                label = label.trim(),
                note = note.trim()
            )
        )
    }

    suspend fun deleteBookmark(bookmarkId: Long) {
        bookmarkDao.deleteBookmark(bookmarkId)
    }

    suspend fun deleteSession(sessionId: String) {
        sessionDao.deleteSession(sessionId)
    }

    suspend fun clearAllHistory() {
        sessionDao.deleteAllSessions()
    }
}
