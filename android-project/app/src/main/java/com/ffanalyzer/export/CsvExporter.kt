package com.ffanalyzer.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.ffanalyzer.database.BookmarkEntity
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.SessionEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    private fun isoFormat(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        return sdf.format(Date(epochMs))
    }

    private fun escapeCsv(value: String?): String {
        if (value == null) return ""
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
            "\"$escaped\""
        } else {
            escaped
        }
    }

    fun buildConnectionsCsv(
        session: SessionEntity,
        connections: List<ConnectionEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("session_id,timestamp,application,package_name,destination_ip,destination_port,protocol,domain,connection_state,upload_bytes,download_bytes,attribution,dns_confidence,is_repeated")
        for (c in connections) {
            sb.appendLine(
                listOf(
                    escapeCsv(session.sessionId),
                    escapeCsv(isoFormat(c.timestamp)),
                    escapeCsv(session.appName),
                    escapeCsv(session.packageName),
                    escapeCsv(c.destinationIp),
                    c.destinationPort.toString(),
                    escapeCsv(c.protocol),
                    escapeCsv(c.domain),
                    escapeCsv(c.connectionState),
                    c.uploadBytes.toString(),
                    c.downloadBytes.toString(),
                    escapeCsv(c.attribution),
                    escapeCsv(c.dnsConfidence),
                    c.isRepeated.toString()
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildSummaryReportText(
        session: SessionEntity,
        connections: List<ConnectionEntity>,
        bookmarks: List<BookmarkEntity>
    ): String {
        val uniqueDomains = connections.mapNotNull { it.domain }.distinct()
        val uniqueIps = connections.map { it.destinationIp }.distinct()
        return buildString {
            appendLine("FF Network Analyzer — Session Summary Report")
            appendLine("Session ID: ${session.sessionId}")
            appendLine("Session Name: ${session.sessionName}")
            appendLine("Application: ${session.appName} (${session.packageName})")
            appendLine("Started: ${isoFormat(session.startTime)}")
            appendLine("Ended: ${session.endTime?.let { isoFormat(it) } ?: "Active"}")
            appendLine("Total Connections: ${connections.size}")
            appendLine("Unique Destination IPs: ${uniqueIps.size}")
            appendLine("Observed Domains: ${uniqueDomains.size}")
            appendLine("Total Upload Bytes: ${session.totalUploadBytes}")
            appendLine("Total Download Bytes: ${session.totalDownloadBytes}")
            appendLine()
            appendLine("Observed Domains:")
            if (uniqueDomains.isEmpty()) appendLine("  (None resolved via unencrypted DNS)")
            uniqueDomains.forEach { appendLine("  - $it") }
            appendLine()
            appendLine("User Action Bookmarks (${bookmarks.size}):")
            bookmarks.forEach { b ->
                appendLine("  [${isoFormat(b.timestamp)}] ${b.label}${if (b.note.isNotBlank()) " — ${b.note}" else ""}")
            }
        }
    }

    fun writeAndShareCsv(
        context: Context,
        session: SessionEntity,
        connections: List<ConnectionEntity>
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "${session.sessionId}.csv")
        file.writeText(buildConnectionsCsv(session, connections))

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export Session CSV").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return file
    }
}
