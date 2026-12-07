package com.ffanalyzer.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stores cleartext HTTP/1.x metadata ONLY when legitimately observed from an authorized
 * or user-controlled cleartext test environment. Never populated from HTTPS/TLS connections.
 */
@Entity(
    tableName = "http_metadata",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["session_id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["session_id"]),
        Index(value = ["request_timestamp"])
    ]
)
data class HttpMetadataEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "destination_ip")
    val destinationIp: String,
    @ColumnInfo(name = "destination_port")
    val destinationPort: Int,
    @ColumnInfo(name = "method")
    val method: String,
    @ColumnInfo(name = "url")
    val url: String,
    @ColumnInfo(name = "path")
    val path: String,
    @ColumnInfo(name = "status_code")
    val statusCode: Int?,
    @ColumnInfo(name = "content_type")
    val contentType: String?,
    @ColumnInfo(name = "request_timestamp")
    val requestTimestamp: Long,
    @ColumnInfo(name = "response_timestamp")
    val responseTimestamp: Long?
)
