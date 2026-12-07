export type ProtocolType = 'TCP' | 'UDP' | 'DNS' | 'OTHER';

export type AttributionType = 'selected_app' | 'unknown' | 'excluded_system';

export type DnsConfidenceType = 'DIRECT_QUERY' | 'CACHED_TTL' | 'NONE';

export interface ConnectionRecord {
  id: string;
  captureEventId?: string;
  timestamp: string;
  timestampMs: number;
  lastSeenTimestampMs?: number;
  destinationIp: string;
  destinationPort: number;
  sourcePort?: number;
  protocol: ProtocolType;
  domain: string | null;
  dnsTimestampMs?: number | null;
  connectionState: string;
  uploadBytes: number;
  downloadBytes: number;
  packetCount: number;
  attribution: AttributionType;
  attributionSource: string;
  dnsConfidence: DnsConfidenceType;
  isRepeated: boolean;
}

export interface DnsRecord {
  id: string;
  timestamp: string;
  timestampMs: number;
  queryDomain: string;
  resolvedIp: string;
  recordType: 'A' | 'AAAA' | 'CNAME' | 'QUERY';
  ttlSeconds: number;
  responseStatus?: string;
}

export interface HttpMetadataRecord {
  id: string;
  destinationIp: string;
  destinationPort: number;
  method: string;
  url: string;
  path: string;
  statusCode: number | null;
  contentType: string | null;
  requestTimestamp: string;
  responseTimestamp: string | null;
}

export interface WatchlistItem {
  id: string;
  itemType: 'DOMAIN' | 'IP';
  value: string;
  createdAtMs: number;
}

export interface ActionBookmark {
  id: string;
  timestamp: string;
  timestampMs: number;
  label: string;
  note: string;
}

export interface CaptureDiagnostics {
  vpnStatus: string;
  packetCount: number;
  parsedPacketCount: number;
  unsupportedPacketCount: number;
  fragmentedPacketCount: number;
  dnsEvents: number;
  droppedPackets: number;
  duplicateEventsPrevented: number;
  lastCaptureTimestamp: string | null;
  parsingErrors: string[];
}

export interface SessionRecord {
  sessionId: string;
  sessionName: string;
  application: string;
  packageName: string;
  startTime: string;
  startTimeMs: number;
  endTime: string | null;
  endTimeMs: number | null;
  totalUploadBytes: number;
  totalDownloadBytes: number;
  connections: ConnectionRecord[];
  dnsRecords: DnsRecord[];
  httpMetadata?: HttpMetadataRecord[];
  bookmarks: ActionBookmark[];
  diagnostics?: CaptureDiagnostics;
  isTestFixture?: boolean;
}

export interface AndroidProjectFile {
  path: string;
  name: string;
  sizeBytes: number;
  language: string;
}

export interface AndroidProjectTree {
  projectName: string;
  fileCount: number;
  totalBytes: number;
  files: AndroidProjectFile[];
}

export interface WorkbenchSettings {
  darkTheme: boolean;
  overlayEnabled: boolean;
  overlayOpacity: number;
  overlayScale: number;
  autoSaveSessions: boolean;
  defaultExportFormat: 'JSON' | 'CSV';
}
