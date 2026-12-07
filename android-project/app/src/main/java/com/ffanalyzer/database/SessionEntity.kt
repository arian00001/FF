package com.ffanalyzer.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sessions",
    indices = [
        Index(value = ["start_time"]),
        Index(value = ["package_name"])
    ]
)
data class SessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "session_name")
    val sessionName: String,
    @ColumnInfo(name = "app_name")
    val appName: String,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "start_time")
    val startTime: Long,
    @ColumnInfo(name = "end_time")
    val endTime: Long?,
    @ColumnInfo(name = "total_connections")
    val totalConnections: Int = 0,
    @ColumnInfo(name = "total_upload_bytes")
    val totalUploadBytes: Long = 0L,
    @ColumnInfo(name = "total_download_bytes")
    val totalDownloadBytes: Long = 0L,
    @ColumnInfo(name = "status")
    val status: String = "COMPLETED",
    @ColumnInfo(name = "notes")
    val notes: String = ""
)
