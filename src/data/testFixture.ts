import {
  ActionBookmark,
  ConnectionRecord,
  DnsRecord,
  ProtocolType,
  SessionRecord,
} from '../types/analyzer';

/**
 * Illustrative test fixture using RFC 5737 documentation IP ranges
 * (192.0.2.0/24, 198.51.100.0/24, 203.0.113.0/24) and reserved .test domains.
 * Intended strictly for verifying the inspector, timeline correlation, and exports.
 */
export function createIllustrativeTestFixture(): SessionRecord {
  const baseMs = Date.now() - 280_000;

  const connections: ConnectionRecord[] = [
    {
      id: 'fix-1',
      captureEventId: 'evt_fix001',
      timestamp: new Date(baseMs + 5_000).toISOString(),
      timestampMs: baseMs + 5_000,
      lastSeenTimestampMs: baseMs + 5_140,
      destinationIp: '8.8.8.8',
      destinationPort: 53,
      sourcePort: 51420,
      protocol: 'DNS',
      domain: 'bootstrap.game-region.test',
      dnsTimestampMs: baseMs + 5_000,
      connectionState: 'ACTIVE',
      uploadBytes: 74,
      downloadBytes: 148,
      packetCount: 2,
      attribution: 'selected_app',
      attributionSource: 'vpn_per_app_route',
      dnsConfidence: 'DIRECT_QUERY',
      isRepeated: false,
    },
    {
      id: 'fix-2',
      captureEventId: 'evt_fix002',
      timestamp: new Date(baseMs + 15_000).toISOString(),
      timestampMs: baseMs + 15_000,
      lastSeenTimestampMs: baseMs + 42_000,
      destinationIp: '203.0.113.10',
      destinationPort: 443,
      sourcePort: 52104,
      protocol: 'TCP',
      domain: 'bootstrap.game-region.test',
      dnsTimestampMs: baseMs + 5_000,
      connectionState: 'ESTABLISHED',
      uploadBytes: 1024,
      downloadBytes: 4096,
      packetCount: 14,
      attribution: 'selected_app',
      attributionSource: 'connectivity_uid_lookup',
      dnsConfidence: 'DIRECT_QUERY',
      isRepeated: false,
    },
    {
      id: 'fix-3',
      captureEventId: 'evt_fix003',
      timestamp: new Date(baseMs + 82_000).toISOString(),
      timestampMs: baseMs + 82_000,
      lastSeenTimestampMs: baseMs + 95_200,
      destinationIp: '198.51.100.42',
      destinationPort: 443,
      sourcePort: 52119,
      protocol: 'TCP',
      domain: 'profile-sync.example.test',
      dnsTimestampMs: baseMs + 81_000,
      connectionState: 'ESTABLISHED',
      uploadBytes: 2480,
      downloadBytes: 18432,
      packetCount: 29,
      attribution: 'selected_app',
      attributionSource: 'connectivity_uid_lookup',
      dnsConfidence: 'DIRECT_QUERY',
      isRepeated: false,
    },
    {
      id: 'fix-4',
      captureEventId: 'evt_fix004',
      timestamp: new Date(baseMs + 128_000).toISOString(),
      timestampMs: baseMs + 128_000,
      lastSeenTimestampMs: baseMs + 131_500,
      destinationIp: '198.51.100.42',
      destinationPort: 443,
      sourcePort: 52130,
      protocol: 'TCP',
      domain: 'profile-sync.example.test',
      dnsTimestampMs: baseMs + 81_000,
      connectionState: 'CLOSED',
      uploadBytes: 1640,
      downloadBytes: 3120,
      packetCount: 12,
      attribution: 'selected_app',
      attributionSource: 'connectivity_uid_lookup',
      dnsConfidence: 'CACHED_TTL',
      isRepeated: true,
    },
    {
      id: 'fix-5',
      captureEventId: 'evt_fix005',
      timestamp: new Date(baseMs + 195_000).toISOString(),
      timestampMs: baseMs + 195_000,
      lastSeenTimestampMs: baseMs + 238_000,
      destinationIp: '192.0.2.88',
      destinationPort: 10008,
      sourcePort: 58002,
      protocol: 'UDP',
      domain: null,
      dnsTimestampMs: null,
      connectionState: 'ACTIVE',
      uploadBytes: 48200,
      downloadBytes: 112400,
      packetCount: 640,
      attribution: 'selected_app',
      attributionSource: 'vpn_per_app_route',
      dnsConfidence: 'NONE',
      isRepeated: false,
    },
    {
      id: 'fix-6',
      captureEventId: 'evt_fix006',
      timestamp: new Date(baseMs + 210_000).toISOString(),
      timestampMs: baseMs + 210_000,
      lastSeenTimestampMs: baseMs + 210_400,
      destinationIp: '203.0.113.99',
      destinationPort: 443,
      sourcePort: 52211,
      protocol: 'TCP',
      domain: null,
      dnsTimestampMs: null,
      connectionState: 'SYN_SENT',
      uploadBytes: 180,
      downloadBytes: 0,
      packetCount: 3,
      attribution: 'unknown',
      attributionSource: 'unattributed',
      dnsConfidence: 'NONE',
      isRepeated: false,
    },
  ];

  const dnsRecords: DnsRecord[] = [
    {
      id: 'dns-1',
      timestamp: new Date(baseMs + 5_000).toISOString(),
      timestampMs: baseMs + 5_000,
      queryDomain: 'bootstrap.game-region.test',
      resolvedIp: '203.0.113.10',
      recordType: 'A',
      ttlSeconds: 120,
      responseStatus: 'NOERROR',
    },
    {
      id: 'dns-2',
      timestamp: new Date(baseMs + 81_000).toISOString(),
      timestampMs: baseMs + 81_000,
      queryDomain: 'profile-sync.example.test',
      resolvedIp: '198.51.100.42',
      recordType: 'A',
      ttlSeconds: 60,
      responseStatus: 'NOERROR',
    },
  ];

  const bookmarks: ActionBookmark[] = [
    {
      id: 'bm-1',
      timestamp: new Date(baseMs + 12_000).toISOString(),
      timestampMs: baseMs + 12_000,
      label: 'App opened',
      note: 'Launched from Android selector',
    },
    {
      id: 'bm-2',
      timestamp: new Date(baseMs + 80_000).toISOString(),
      timestampMs: baseMs + 80_000,
      label: 'Profile opened',
      note: 'Player profile screen loaded',
    },
    {
      id: 'bm-3',
      timestamp: new Date(baseMs + 125_000).toISOString(),
      timestampMs: baseMs + 125_000,
      label: 'Bio edited',
      note: 'Updated profile signature text',
    },
    {
      id: 'bm-4',
      timestamp: new Date(baseMs + 190_000).toISOString(),
      timestampMs: baseMs + 190_000,
      label: 'Match started',
      note: 'Entered matchmaking queue',
    },
  ];

  const totalUp = connections.reduce((acc, c) => acc + c.uploadBytes, 0);
  const totalDown = connections.reduce((acc, c) => acc + c.downloadBytes, 0);

  return {
    sessionId: 'fixture_rfc5737_001',
    sessionName: 'Illustrative Test Fixture (RFC 5737)',
    application: 'Free Fire (Test Fixture)',
    packageName: 'com.dts.freefireth',
    startTime: new Date(baseMs).toISOString(),
    startTimeMs: baseMs,
    endTime: new Date(baseMs + 240_000).toISOString(),
    endTimeMs: baseMs + 240_000,
    totalUploadBytes: totalUp,
    totalDownloadBytes: totalDown,
    connections,
    dnsRecords,
    httpMetadata: [],
    bookmarks,
    diagnostics: {
      vpnStatus: 'Completed',
      packetCount: 700,
      parsedPacketCount: 700,
      unsupportedPacketCount: 0,
      fragmentedPacketCount: 0,
      dnsEvents: 2,
      droppedPackets: 0,
      duplicateEventsPrevented: 0,
      lastCaptureTimestamp: new Date(baseMs + 238_000).toISOString(),
      parsingErrors: [],
    },
    isTestFixture: true,
  };
}

export function parseImportedSessionFile(fileName: string, rawText: string): SessionRecord {
  const trimmed = rawText.trim();
  if (fileName.toLowerCase().endsWith('.json') || trimmed.startsWith('{')) {
    const parsed = JSON.parse(trimmed);
    const startTime = parsed.start_time || new Date().toISOString();
    const startTimeMs = Date.parse(startTime) || Date.now();
    const endTime = parsed.end_time || null;
    const endTimeMs = endTime ? Date.parse(endTime) || null : null;

    const connections: ConnectionRecord[] = Array.isArray(parsed.connections)
      ? parsed.connections.map((c: Record<string, unknown>, idx: number) => {
          const ts = typeof c.timestamp === 'string' ? c.timestamp : startTime;
          const tsMs = Date.parse(ts) || startTimeMs + idx * 1000;
          const protoRaw = String(c.protocol || 'TCP').toUpperCase();
          const protocol: ProtocolType =
            protoRaw === 'TCP' || protoRaw === 'UDP' || protoRaw === 'DNS' ? protoRaw : 'OTHER';
          return {
            id: `imp-${idx}-${tsMs}`,
            captureEventId: String(c.capture_event_id || `imp_evt_${idx + 1}`),
            timestamp: ts,
            timestampMs: tsMs,
            lastSeenTimestampMs: tsMs,
            destinationIp: String(c.destination_ip || c.destinationIp || '0.0.0.0'),
            destinationPort: Number(c.destination_port ?? c.destinationPort ?? 0),
            sourcePort: c.source_port ? Number(c.source_port) : undefined,
            protocol,
            domain: c.domain ? String(c.domain) : null,
            dnsTimestampMs: null,
            connectionState: String(c.connection_state || 'ACTIVE'),
            uploadBytes: Number(c.upload_bytes ?? c.uploadBytes ?? 0),
            downloadBytes: Number(c.download_bytes ?? c.downloadBytes ?? 0),
            packetCount: Number(c.packet_count ?? 1),
            attribution:
              c.attribution === 'selected_app' || c.attribution === 'excluded_system'
                ? c.attribution
                : 'unknown',
            attributionSource: String(c.attribution_source || 'imported_json'),
            dnsConfidence:
              c.dns_confidence === 'DIRECT_QUERY' || c.dns_confidence === 'CACHED_TTL'
                ? c.dns_confidence
                : 'NONE',
            isRepeated: Boolean(c.is_repeated ?? false),
          };
        })
      : [];

    const dnsRecords: DnsRecord[] = Array.isArray(parsed.dns_records)
      ? parsed.dns_records.map((d: Record<string, unknown>, idx: number) => ({
          id: `dns-${idx}`,
          timestamp: String(d.timestamp || startTime),
          timestampMs: Date.parse(String(d.timestamp || startTime)) || startTimeMs,
          queryDomain: String(d.query_domain || ''),
          resolvedIp: String(d.resolved_ip || ''),
          recordType:
            d.record_type === 'AAAA' || d.record_type === 'CNAME' || d.record_type === 'QUERY'
              ? d.record_type
              : 'A',
          ttlSeconds: Number(d.ttl_seconds ?? 60),
          responseStatus: String(d.response_status || 'NOERROR'),
        }))
      : [];

    const bookmarks: ActionBookmark[] = Array.isArray(parsed.bookmarks)
      ? parsed.bookmarks.map((b: Record<string, unknown>, idx: number) => ({
          id: `bm-${idx}`,
          timestamp: String(b.timestamp || startTime),
          timestampMs: Date.parse(String(b.timestamp || startTime)) || startTimeMs,
          label: String(b.label || 'Action'),
          note: String(b.note || ''),
        }))
      : [];

    const totalUp =
      typeof parsed.total_upload_bytes === 'number'
        ? parsed.total_upload_bytes
        : connections.reduce((s, c) => s + c.uploadBytes, 0);
    const totalDown =
      typeof parsed.total_download_bytes === 'number'
        ? parsed.total_download_bytes
        : connections.reduce((s, c) => s + c.downloadBytes, 0);

    return {
      sessionId: String(parsed.session_id || `imported_${Date.now()}`),
      sessionName: String(parsed.session_name || fileName.replace(/\.(json|csv)$/i, '')),
      application: String(parsed.application || 'Free Fire'),
      packageName: String(parsed.package_name || 'com.dts.freefireth'),
      startTime,
      startTimeMs,
      endTime,
      endTimeMs,
      totalUploadBytes: totalUp,
      totalDownloadBytes: totalDown,
      connections,
      dnsRecords,
      httpMetadata: [],
      bookmarks,
      isTestFixture: false,
    };
  }

  // CSV parsing fallback
  const lines = trimmed.split(/\r?\n/).filter((l) => l.trim().length > 0);
  if (lines.length < 2) {
    throw new Error('CSV file must include a header row and at least one connection row.');
  }
  const headers = lines[0].split(',').map((h) => h.trim().replace(/^"|"$/g, ''));
  const connections: ConnectionRecord[] = [];
  let sessionId = `csv_${Date.now()}`;
  let application = 'Free Fire';
  let packageName = 'com.dts.freefireth';

  for (let i = 1; i < lines.length; i++) {
    const cols = parseCsvLine(lines[i]);
    const row: Record<string, string> = {};
    headers.forEach((h, idx) => {
      row[h] = cols[idx] ?? '';
    });
    if (i === 1) {
      if (row.session_id) sessionId = row.session_id;
      if (row.application) application = row.application;
      if (row.package_name) packageName = row.package_name;
    }
    const ts = row.timestamp || new Date().toISOString();
    const tsMs = Date.parse(ts) || Date.now();
    const proto = (row.protocol || 'TCP').toUpperCase();
    connections.push({
      id: `csv-conn-${i}`,
      captureEventId: `csv_evt_${i}`,
      timestamp: ts,
      timestampMs: tsMs,
      lastSeenTimestampMs: tsMs,
      destinationIp: row.destination_ip || '0.0.0.0',
      destinationPort: Number(row.destination_port || 0),
      protocol: proto === 'TCP' || proto === 'UDP' || proto === 'DNS' ? proto : 'OTHER',
      domain: row.domain ? row.domain : null,
      dnsTimestampMs: null,
      connectionState: row.connection_state || 'ACTIVE',
      uploadBytes: Number(row.upload_bytes || 0),
      downloadBytes: Number(row.download_bytes || 0),
      packetCount: 1,
      attribution:
        row.attribution === 'selected_app' || row.attribution === 'excluded_system'
          ? row.attribution
          : 'unknown',
      attributionSource: 'imported_csv',
      dnsConfidence:
        row.dns_confidence === 'DIRECT_QUERY' || row.dns_confidence === 'CACHED_TTL'
          ? row.dns_confidence
          : 'NONE',
      isRepeated: row.is_repeated === 'true',
    });
  }

  const startMs = connections[0]?.timestampMs ?? Date.now();
  const endMs = connections[connections.length - 1]?.timestampMs ?? startMs;
  return {
    sessionId,
    sessionName: fileName.replace(/\.csv$/i, ''),
    application,
    packageName,
    startTime: new Date(startMs).toISOString(),
    startTimeMs: startMs,
    endTime: new Date(endMs).toISOString(),
    endTimeMs: endMs,
    totalUploadBytes: connections.reduce((s, c) => s + c.uploadBytes, 0),
    totalDownloadBytes: connections.reduce((s, c) => s + c.downloadBytes, 0),
    connections,
    dnsRecords: [],
    httpMetadata: [],
    bookmarks: [],
    isTestFixture: false,
  };
}

function parseCsvLine(line: string): string[] {
  const result: string[] = [];
  let current = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (ch === '"') {
      if (inQuotes && line[i + 1] === '"') {
        current += '"';
        i++;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (ch === ',' && !inQuotes) {
      result.push(current);
      current = '';
    } else {
      current += ch;
    }
  }
  result.push(current);
  return result;
}

export function exportSessionAsJson(session: SessionRecord): string {
  const payload = {
    session_id: session.sessionId,
    session_name: session.sessionName,
    application: session.application,
    package_name: session.packageName,
    start_time: session.startTime,
    end_time: session.endTime,
    total_upload_bytes: session.totalUploadBytes,
    total_download_bytes: session.totalDownloadBytes,
    connections: session.connections.map((c) => ({
      capture_event_id: c.captureEventId,
      timestamp: c.timestamp,
      destination_ip: c.destinationIp,
      destination_port: c.destinationPort,
      protocol: c.protocol,
      domain: c.domain,
      connection_state: c.connectionState,
      upload_bytes: c.uploadBytes,
      download_bytes: c.downloadBytes,
      attribution: c.attribution,
      dns_confidence: c.dnsConfidence,
      is_repeated: c.isRepeated,
    })),
    dns_records: session.dnsRecords.map((d) => ({
      timestamp: d.timestamp,
      query_domain: d.queryDomain,
      resolved_ip: d.resolvedIp,
      record_type: d.recordType,
      ttl_seconds: d.ttlSeconds,
      response_status: d.responseStatus ?? 'NOERROR',
    })),
    bookmarks: session.bookmarks.map((b) => ({
      timestamp: b.timestamp,
      label: b.label,
      note: b.note,
    })),
  };
  return JSON.stringify(payload, null, 2);
}

export function exportSessionAsCsv(session: SessionRecord): string {
  const escape = (val: string | null) => {
    if (val === null) return '';
    const s = val.replace(/"/g, '""');
    return /[,"\n]/.test(s) ? `"${s}"` : s;
  };
  const header =
    'session_id,timestamp,application,package_name,destination_ip,destination_port,protocol,domain,connection_state,upload_bytes,download_bytes,attribution,dns_confidence,is_repeated';
  const rows = session.connections.map((c) =>
    [
      escape(session.sessionId),
      escape(c.timestamp),
      escape(session.application),
      escape(session.packageName),
      escape(c.destinationIp),
      c.destinationPort,
      escape(c.protocol),
      escape(c.domain),
      escape(c.connectionState),
      c.uploadBytes,
      c.downloadBytes,
      escape(c.attribution),
      escape(c.dnsConfidence),
      c.isRepeated,
    ].join(',')
  );
  return [header, ...rows].join('\n');
}

export function exportSessionSummaryReport(session: SessionRecord): string {
  const domains = Array.from(
    new Set(session.connections.map((c) => c.domain).filter(Boolean))
  ) as string[];
  const ips = Array.from(new Set(session.connections.map((c) => c.destinationIp)));
  return [
    'FF Network Analyzer — Session Summary Report',
    `Session ID: ${session.sessionId}`,
    `Session Name: ${session.sessionName}`,
    `Application: ${session.application} (${session.packageName})`,
    `Start Time: ${session.startTime}`,
    `End Time: ${session.endTime ?? 'Active'}`,
    `Total Connections: ${session.connections.length}`,
    `Unique Destination IPs: ${ips.length}`,
    `Observed Domains: ${domains.length}`,
    `Total Upload Bytes: ${session.totalUploadBytes}`,
    `Total Download Bytes: ${session.totalDownloadBytes}`,
    '',
    'Observed Domains:',
    ...(domains.length ? domains.map((d) => `  - ${d}`) : ['  (None observed)']),
    '',
    `User Action Bookmarks (${session.bookmarks.length}):`,
    ...session.bookmarks.map(
      (b) => `  [${b.timestamp}] ${b.label}${b.note ? ` — ${b.note}` : ''}`
    ),
  ].join('\n');
}

export function triggerFileDownload(filename: string, content: string, mimeType: string) {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
