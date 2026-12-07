package com.ffanalyzer.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "connections",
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
        Index(value = ["destination_ip"]),
        Index(value = ["domain"]),
        Index(value = ["capture_event_id"]),
        Index(value = ["session_id", "destination_ip", "destination_port", "protocol"])
    ]
)
data class ConnectionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "capture_event_id")
    val captureEventId: String = "",
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,
    @ColumnInfo(name = "last_seen_timestamp")
    val lastSeenTimestamp: Long,
    @ColumnInfo(name = "attribution")
    val attribution: String, // "selected_app", "unknown", "excluded_system"
    @ColumnInfo(name = "attribution_source")
    val attributionSource: String, // "vpn_per_app_route", "connectivity_uid_lookup", "unattributed"
    @ColumnInfo(name = "destination_ip")
    val destinationIp: String,
    @ColumnInfo(name = "destination_port")
    val destinationPort: Int,
    @ColumnInfo(name = "source_port")
    val sourcePort: Int,
    @ColumnInfo(name = "domain")
    val domain: String?,
    @ColumnInfo(name = "dns_timestamp")
    val dnsTimestamp: Long? = null,
    @ColumnInfo(name = "protocol")
    val protocol: String, // "TCP", "UDP", "DNS", "OTHER"
    @ColumnInfo(name = "connection_state")
    val connectionState: String, // "SYN_SENT", "ESTABLISHED", "ACTIVE", "CLOSED"
    @ColumnInfo(name = "upload_bytes")
    val uploadBytes: Long,
    @ColumnInfo(name = "download_bytes")
    val downloadBytes: Long,
    @ColumnInfo(name = "packet_count")
    val packetCount: Int,
    @ColumnInfo(name = "dns_confidence")
    val dnsConfidence: String, // "DIRECT_QUERY", "CACHED_TTL", "NONE"
    @ColumnInfo(name = "is_repeated")
    val isRepeated: Boolean = false,
    @ColumnInfo(name = "traffic_category")
    val trafficCategory: String = "UNKNOWN",
    @ColumnInfo(name = "application_protocol")
    val applicationProtocol: String = "",
    @ColumnInfo(name = "tls_sni")
    val tlsSni: String? = null,
    @ColumnInfo(name = "alpn")
    val alpn: String? = null,
    @ColumnInfo(name = "tls_version")
    val tlsVersion: String? = null,
    @ColumnInfo(name = "quic_version")
    val quicVersion: String? = null,
    @ColumnInfo(name = "observation_confidence")
    val observationConfidence: String = "UNKNOWN",
    @ColumnInfo(name = "content_visible")
    val contentVisible: Boolean = false,
    @ColumnInfo(name = "observability_note")
    val observabilityNote: String? = null
)
