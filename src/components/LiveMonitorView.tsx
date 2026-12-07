import { useMemo, useState } from 'react';
import { Activity, BookmarkPlus, Search } from 'lucide-react';
import { SessionRecord } from '../types/analyzer';
import { formatBytes, formatShortTime } from '../utils/formatters';
import { ActionButton } from './Buttons';

interface LiveMonitorViewProps {
  session: SessionRecord | null;
  onAddBookmark: (sessionId: string, label: string, note: string) => void;
  onLoadTestFixture: () => void;
  onOpenExplorer: () => void;
}

export function LiveMonitorView({
  session,
  onAddBookmark,
  onLoadTestFixture,
  onOpenExplorer,
}: LiveMonitorViewProps) {
  const [protocolFilter, setProtocolFilter] = useState<'ALL' | 'TCP' | 'UDP' | 'DNS'>('ALL');
  const [search, setSearch] = useState('');
  const [bookmarkText, setBookmarkText] = useState('');

  const stats = useMemo(() => {
    if (!session) return null;
    const conns = session.connections;
    const active = conns.filter((c) => c.connectionState !== 'CLOSED').length;
    const tcp = conns.filter((c) => c.protocol === 'TCP').length;
    const udp = conns.filter((c) => c.protocol === 'UDP').length;
    const dns = session.dnsRecords.length;
    return { active, tcp, udp, dns };
  }, [session]);

  const filtered = useMemo(() => {
    if (!session) return [];
    const q = search.trim().toLowerCase();
    return session.connections.filter((c) => {
      const matchesProto = protocolFilter === 'ALL' || c.protocol === protocolFilter;
      const matchesQuery =
        !q ||
        c.destinationIp.toLowerCase().includes(q) ||
        (c.domain?.toLowerCase().includes(q) ?? false) ||
        String(c.destinationPort).includes(q);
      return matchesProto && matchesQuery;
    });
  }, [session, protocolFilter, search]);

  if (!session || !stats) {
    return (
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-10 text-center space-y-4">
        <Activity className="w-8 h-8 text-[#2563EB] mx-auto" />
        <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
          Live Capture Inspector
        </h2>
        <p className="text-sm text-[#777E89] dark:text-[#94A3B8] max-w-lg mx-auto">
          Live packet capture runs natively on Android via <span className="font-mono">NetworkMonitorService</span>.
          Import an exported session JSON/CSV or load the RFC 5737 test fixture to inspect connection
          streams, protocol counters, and action bookmarks here.
        </p>
        <ActionButton variant="primary" onClick={onLoadTestFixture}>
          Load Illustrative Test Fixture
        </ActionButton>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Frosted Glass Live Header */}
      <div className="bg-white/75 dark:bg-[#1A202C]/75 backdrop-blur-md border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-4 shadow-sm">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div>
            <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
              {session.sessionName}
            </h2>
            <div className="text-xs text-[#777E89] dark:text-[#94A3B8] flex flex-wrap items-center gap-2 mt-1">
              <span>{session.application}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono">{session.packageName}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono tabular-nums text-[#2563EB]">
                {stats.active} active flows
              </span>
            </div>
          </div>

          <ActionButton variant="secondary" onClick={onOpenExplorer}>
            Open Endpoint Explorer
          </ActionButton>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 pt-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10 text-xs font-mono tabular-nums">
          <div>
            <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">Upload</div>
            <div className="mt-0.5 text-sm font-semibold text-[#D99A32]">
              {formatBytes(session.totalUploadBytes)}
            </div>
          </div>
          <div>
            <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">Download</div>
            <div className="mt-0.5 text-sm font-semibold text-[#16A36A]">
              {formatBytes(session.totalDownloadBytes)}
            </div>
          </div>
          <div>
            <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">TCP Flows</div>
            <div className="mt-0.5 text-sm font-semibold text-[#2563EB]">{stats.tcp}</div>
          </div>
          <div>
            <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">UDP Flows</div>
            <div className="mt-0.5 text-sm font-semibold text-[#16A36A]">{stats.udp}</div>
          </div>
          <div>
            <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">DNS Events</div>
            <div className="mt-0.5 text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
              {stats.dns}
            </div>
          </div>
        </div>
      </div>

      {/* Quick Action Bookmark Bar */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (!bookmarkText.trim()) return;
          onAddBookmark(session.sessionId, bookmarkText.trim(), '');
          setBookmarkText('');
        }}
        className="flex gap-2"
      >
        <input
          type="text"
          value={bookmarkText}
          onChange={(e) => setBookmarkText(e.target.value)}
          placeholder="Bookmark an action timestamp (e.g., Match started)..."
          className="flex-1 px-3.5 py-2 rounded-xl bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-sm text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
        />
        <ActionButton type="submit" variant="primary">
          <BookmarkPlus className="w-4 h-4" />
          Mark Action
        </ActionButton>
      </form>

      {/* Protocol Filter + Stream List */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl overflow-hidden shadow-2xs">
        <div className="p-4 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-center gap-1 p-1 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10">
            {(['ALL', 'TCP', 'UDP', 'DNS'] as const).map((proto) => (
              <button
                key={proto}
                type="button"
                onClick={() => setProtocolFilter(proto)}
                className={`px-3 py-1 rounded-lg text-xs font-medium cursor-pointer ${
                  protocolFilter === proto
                    ? 'bg-white dark:bg-[#151922] text-[#2563EB] shadow-2xs'
                    : 'text-[#777E89] hover:text-[#17191D] dark:hover:text-white'
                }`}
              >
                {proto}
              </button>
            ))}
          </div>

          <div className="relative w-full sm:w-72">
            <Search className="w-4 h-4 text-[#A0A6AF] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Filter IP, domain, port..."
              className="w-full pl-9 pr-3 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
            />
          </div>
        </div>

        <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
          {filtered.map((conn) => (
            <div
              key={conn.id}
              className="px-5 py-3 flex flex-wrap items-center justify-between gap-4 text-xs hover:bg-[#F7F8FA] dark:hover:bg-white/5 transition-colors"
            >
              <div className="space-y-0.5">
                <div className="font-mono font-medium text-[#17191D] dark:text-[#F1F5F9]">
                  {conn.destinationIp}:{conn.destinationPort}
                </div>
                <div className="text-[#777E89] dark:text-[#94A3B8]">
                  {conn.domain ?? 'TLS encrypted (IP-only)'}
                </div>
              </div>
              <div className="flex items-center gap-4 font-mono tabular-nums">
                <span className="text-[#2563EB]">{conn.protocol}</span>
                <span className="text-[#777E89] dark:text-[#94A3B8]">
                  ↑{formatBytes(conn.uploadBytes)} ↓{formatBytes(conn.downloadBytes)}
                </span>
                <span className="text-[#A0A6AF]">{formatShortTime(conn.timestamp)}</span>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
