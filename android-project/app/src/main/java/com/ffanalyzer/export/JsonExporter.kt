package com.ffanalyzer.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.ffanalyzer.database.BookmarkEntity
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.DnsEntity
import com.ffanalyzer.database.SessionEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object JsonExporter {

    private fun isoFormat(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(Date(epochMs))
    }

    fun buildSessionJson(
        session: SessionEntity,
        connections: List<ConnectionEntity>,
        dnsRecords: List<DnsEntity>,
        bookmarks: List<BookmarkEntity>
    ): String {
        val root = JSONObject().apply {
            put("session_id", session.sessionId)
            put("session_name", session.sessionName)
            put("application", session.appName)
            put("package_name", session.packageName)
            put("start_time", isoFormat(session.startTime))
            put("end_time", session.endTime?.let { isoFormat(it) } ?: JSONObject.NULL)
            put("total_upload_bytes", session.totalUploadBytes)
            put("total_download_bytes", session.totalDownloadBytes)
            put("total_connections", connections.size)
        }

        val connArray = JSONArray()
        for (c in connections) {
            connArray.put(
                JSONObject().apply {
                    put("timestamp", isoFormat(c.timestamp))
                    put("destination_ip", c.destinationIp)
                    put("destination_port", c.destinationPort)
                    put("protocol", c.protocol)
                    put("domain", c.domain ?: JSONObject.NULL)
                    put("connection_state", c.connectionState)
                    put("upload_bytes", c.uploadBytes)
                    put("download_bytes", c.downloadBytes)
                    put("attribution", c.attribution)
                    put("attribution_source", c.attributionSource)
                    put("dns_confidence", c.dnsConfidence)
                    put("is_repeated", c.isRepeated)
                }
            )
        }
        root.put("connections", connArray)

        val dnsArray = JSONArray()
        for (d in dnsRecords) {
            dnsArray.put(
                JSONObject().apply {
                    put("timestamp", isoFormat(d.timestamp))
                    put("query_domain", d.queryDomain)
                    put("resolved_ip", d.resolvedIp)
                    put("record_type", d.recordType)
                    put("ttl_seconds", d.ttlSeconds)
                }
            )
        }
        root.put("dns_records", dnsArray)

        val bookmarkArray = JSONArray()
        for (b in bookmarks) {
            bookmarkArray.put(
                JSONObject().apply {
                    put("timestamp", isoFormat(b.timestamp))
                    put("label", b.label)
                    put("note", b.note)
                }
            )
        }
        root.put("bookmarks", bookmarkArray)

        return root.toString(2)
    }

    fun writeAndShareJson(
        context: Context,
        session: SessionEntity,
        connections: List<ConnectionEntity>,
        dnsRecords: List<DnsEntity>,
        bookmarks: List<BookmarkEntity>
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "${session.sessionId}.json")
        file.writeText(buildSessionJson(session, connections, dnsRecords, bookmarks))

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export Session JSON").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return file
    }
}
