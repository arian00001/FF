package com.ffanalyzer.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.ffanalyzer.database.AppDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes the six Termux files for the newest captured session and offers them as one zip.
 *
 * Everything here comes straight out of Room. A value the capture engine never observed is
 * left out rather than filled in, and no payload is presented as readable unless it was
 * genuinely captured in cleartext.
 */
object TermuxExporter {

    private val ID_SEGMENT = Regex("^(\\d+|[0-9a-fA-F]{8}-[0-9a-fA-F-]{20,}|[0-9a-fA-F]{16,})$")

    private fun iso(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(epochMs))
    }

    private fun template(path: String?): String {
        val segments = (path ?: "/").split("/")
        val mapped = segments.joinToString("/") { if (ID_SEGMENT.matches(it)) "{id}" else it }
        return mapped.ifEmpty { "/" }
    }

    private fun hostOf(url: String): String {
        return try {
            Uri.parse(url).host ?: ""
        } catch (error: Exception) {
            ""
        }
    }

    private class Group(val method: String, val pathTemplate: String) {
        val hosts = linkedSetOf<String>()
        val statuses = linkedMapOf<String, Int>()
        val contentTypes = linkedSetOf<String>()
        var requests = 0
        var withResponse = 0
        var sampleUrl = ""

        fun toJson(): JSONObject = JSONObject().apply {
            put("endpoint", "$method $pathTemplate")
            put("method", method)
            put("path_template", pathTemplate)
            put("hosts", JSONArray(hosts.toList()))
            put("requests", requests)
            put("with_response", withResponse)
            put("status_counts", JSONObject().apply { statuses.forEach { (code, count) -> put(code, count) } })
            put("error_rate", if (withResponse == 0) JSONObject.NULL else {
                val errors = statuses.entries.filter { it.key.startsWith("4") || it.key.startsWith("5") }.sumOf { it.value }
                (errors.toDouble() / withResponse.toDouble())
            })
            put("content_types", JSONArray(contentTypes.toList()))
            put("sample_url", sampleUrl)
            put("latency_ms", JSONObject().put("p50", JSONObject.NULL).put("p95", JSONObject.NULL))
        }
    }

    suspend fun buildFiles(database: AppDatabase, sessionId: String? = null): Map<String, String>? {
        val session = if (sessionId != null) {
            database.sessionDao().getSessionById(sessionId)
        } else {
            database.sessionDao().latestSession()
        } ?: return null

        val connections = database.connectionDao().getConnectionsForSessionSync(session.sessionId)
        val dnsRecords = database.dnsDao().getDnsForSessionSync(session.sessionId)
        val httpMetadata = database.httpMetadataDao().getForSessionSync(session.sessionId)

        val groups = linkedMapOf<String, Group>()
        val harEntries = JSONArray()
        for (row in httpMetadata) {
            val method = row.method.uppercase(Locale.US)
            val pathTemplate = template(row.path)
            val key = "$method $pathTemplate"
            val group = groups.getOrPut(key) { Group(method, pathTemplate) }
            group.requests += 1
            group.sampleUrl = row.url
            hostOf(row.url).takeIf { it.isNotEmpty() }?.let { group.hosts.add(it) }
            row.contentType?.takeIf { it.isNotBlank() }?.let { group.contentTypes.add(it) }
            val status = row.statusCode
            if (status != null && status > 0) {
                group.withResponse += 1
                group.statuses[status.toString()] = (group.statuses[status.toString()] ?: 0) + 1
                harEntries.put(
                    JSONObject().apply {
                        put("startedDateTime", iso(row.requestTimestamp))
                        put("time", 0)
                        put(
                            "request",
                            JSONObject().apply {
                                put("method", method)
                                put("url", row.url)
                                put("httpVersion", "HTTP/1.1")
                                put("headers", JSONArray())
                                put("queryString", JSONArray())
                                put("cookies", JSONArray())
                                put("headersSize", -1)
                                put("bodySize", 0)
                            }
                        )
                        put(
                            "response",
                            JSONObject().apply {
                                put("status", status)
                                put("statusText", "")
                                put("httpVersion", "HTTP/1.1")
                                put("headers", JSONArray())
                                put("cookies", JSONArray())
                                put(
                                    "content",
                                    JSONObject().apply {
                                        put("size", 0)
                                        put("mimeType", row.contentType ?: "")
                                    }
                                )
                                put("redirectURL", "")
                                put("headersSize", -1)
                                put("bodySize", 0)
                            }
                        )
                        put("cache", JSONObject())
                        put("timings", JSONObject().put("send", 0).put("wait", 0).put("receive", 0))
                    }
                )
            }
        }

        val inventory = JSONArray()
        groups.values.sortedByDescending { it.requests }.forEach { inventory.put(it.toJson()) }

        val dnsJson = JSONArray()
        for (record in dnsRecords) {
            dnsJson.put(
                JSONObject().apply {
                    put("timestamp", iso(record.timestamp))
                    put("domain", record.queryDomain)
                    put("resolved_ip", record.resolvedIp)
                    put("record_type", record.recordType)
                    put("ttl_seconds", record.ttlSeconds)
                    put("response_status", record.responseStatus)
                }
            )
        }

        val connectionsJson = JSONArray()
        var bytesUp = 0L
        var bytesDown = 0L
        for (row in connections) {
            bytesUp += row.uploadBytes
            bytesDown += row.downloadBytes
            connectionsJson.put(
                JSONObject().apply {
                    put("timestamp", iso(row.timestamp))
                    put("protocol", row.protocol)
                    put("destination_ip", row.destinationIp)
                    put("destination_port", row.destinationPort)
                    put("domain", row.domain ?: JSONObject.NULL)
                    put("connection_state", row.connectionState)
                    put("bytes_up", row.uploadBytes)
                    put("bytes_down", row.downloadBytes)
                    put("attribution", row.attribution)
                }
            )
        }

        val summary = JSONObject().apply {
            put("generated_at", iso(System.currentTimeMillis()))
            put(
                "session",
                JSONObject().apply {
                    put("session_id", session.sessionId)
                    put("session_name", session.sessionName)
                    put("application", session.appName)
                    put("package_name", session.packageName)
                    put("start_time", iso(session.startTime))
                    put("end_time", if (session.endTime != null) iso(session.endTime) else JSONObject.NULL)
                }
            )
            put(
                "counts",
                JSONObject().apply {
                    put("requests", httpMetadata.size)
                    put("responses", groups.values.sumOf { it.withResponse })
                    put("dns_records", dnsRecords.size)
                    put("connections", connections.size)
                    put("events", 0)
                }
            )
            put("bytes", JSONObject().put("up", bytesUp).put("down", bytesDown))
            put(
                "limitations",
                JSONArray().apply {
                    put("TLS/QUIC payloads are never decrypted; only connection metadata is recorded")
                    put("HTTP request and response bodies are not stored on the device")
                    put("event classification is not exported yet, so events.json is empty")
                    put("latency percentiles need per-request timing, which this build does not record")
                }
            )
        }

        return linkedMapOf(
            "api_inventory.json" to inventory.toString(2),
            "dns_records.json" to dnsJson.toString(2),
            "connections.json" to connectionsJson.toString(2),
            "events.json" to "[]",
            "authorized_requests.har" to JSONObject().apply {
                put(
                    "log",
                    JSONObject().apply {
                        put("version", "1.2")
                        put("creator", JSONObject().put("name", "FF Network Analyzer").put("version", "1.3.0"))
                        put("entries", harEntries)
                    }
                )
            }.toString(2),
            "capture_summary.json" to summary.toString(2)
        )
    }

    /** Writes the bundle to the shared cache folder and opens the save sheet. */
    suspend fun export(context: Context, database: AppDatabase): Boolean {
        val files = buildFiles(database) ?: return false
        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val zipFile = File(directory, "ffcap-termux.zip")

        ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }

        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", zipFile)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "FF capture bundle")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(share, "Save capture bundle").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        return true
    }
}
