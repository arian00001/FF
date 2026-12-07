package com.ffanalyzer.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dns_records",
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
        Index(value = ["timestamp"]),
        Index(value = ["query_domain"]),
        Index(value = ["resolved_ip"])
    ]
)
data class DnsEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    @ColumnInfo(name = "query_domain")
    val queryDomain: String,
    @ColumnInfo(name = "resolved_ip")
    val resolvedIp: String,
    @ColumnInfo(name = "record_type")
    val recordType: String, // "A", "AAAA", "CNAME"
    @ColumnInfo(name = "ttl_seconds")
    val ttlSeconds: Int,
    @ColumnInfo(name = "response_status")
    val responseStatus: String = "NOERROR"
)
