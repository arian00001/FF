import { useMemo, useState } from 'react';
import { BookmarkPlus, Search, Star, X } from 'lucide-react';
import { ConnectionRecord, SessionRecord, WatchlistItem } from '../types/analyzer';
import { formatBytes, formatDuration, formatShortTime } from '../utils/formatters';
import { ActionButton } from './Buttons';

type ExplorerCategory = 'connections' | 'dns' | 'http';
type ExplorerFilter =
  | 'all'
  | 'tcp'
  | 'udp'
  | 'dns'
  | 'new'
  | 'repeated'
  | 'watchlist'
  | 'unknown';

interface ExplorerViewProps {
  session: SessionRecord | null;
  watchlist: WatchlistItem[];
  onToggleWatchlist: (itemType: 'DOMAIN' | 'IP', value: string) => void;
  onAddBookmark: (sessionId: string, label: string, note: string) => void;
  onLoadTestFixture: () => void;
}

const BOOKMARK_PRESETS = [
  'App opened',
  'Profile opened',
  'Bio edited',
  'Match started',
  'Settings opened',
];

const FILTER_TABS: { id: ExplorerFilter; label: string }[] = [
  { id: 'all', label: 'All' },
  { id: 'tcp', label: 'TCP' },
  { id: 'udp', label: 'UDP' },
  { id: 'dns', label: 'DNS' },
  { id: 'new', label: 'New' },
  { id: 'repeated', label: 'Repeated' },
  { id: 'watchlist', label: 'Watchlist' },
  { id: 'unknown', label: 'Unknown Attribution' },
];

export function ExplorerView({
  session,
  watchlist,
  onToggleWatchlist,
  onAddBookmark,
  onLoadTestFixture,
}: ExplorerViewProps) {
  const [category, setCategory] = useState<ExplorerCategory>('connections');
  const [filter, setFilter] = useState<ExplorerFilter>('all');
  const [groupByDomain, setGroupByDomain] = useState(false);
  const [query, setQuery] = useState('');
  const [selectedConnection, setSelectedConnection] = useState<ConnectionRecord | null>(null);
  const [selectedBookmarkId, setSelectedBookmarkId] = useState<string | null>(null);
  const [bookmarkLabel, setBookmarkLabel] = useState('');
  const [bookmarkNote, setBookmarkNote] = useState('');

  const watchedDomains = useMemo(
    () => new Set(watchlist.filter((w) => w.itemType === 'DOMAIN').map((w) => w.value)),
    [watchlist]
  );
  const favoriteIps = useMemo(
    () => new Set(watchlist.filter((w) => w.itemType === 'IP').map((w) => w.value)),
    [watchlist]
  );

  const filteredConnections = useMemo(() => {
    if (!session) return [];
    const q = query.trim().toLowerCase();
    return session.connections.filter((conn) => {
      const matchesFilter =
        filter === 'all' ||
        (filter === 'tcp' && conn.protocol === 'TCP') ||
        (filter === 'udp' && conn.protocol === 'UDP') ||
        (filter === 'dns' && conn.protocol === 'DNS') ||
        (filter === 'new' && !conn.isRepeated) ||
        (filter === 'repeated' && conn.isRepeated) ||
        (filter === 'watchlist' &&
          (favoriteIps.has(conn.destinationIp) ||
            (conn.domain ? watchedDomains.has(conn.domain) : false))) ||
        (filter === 'unknown' && conn.attribution !== 'selected_app');

      const matchesQuery =
        !q ||
        conn.destinationIp.toLowerCase().includes(q) ||
        (conn.domain?.toLowerCase().includes(q) ?? false) ||
        String(conn.destinationPort).includes(q) ||
        conn.protocol.toLowerCase().includes(q);

      return matchesFilter && matchesQuery;
    });
  }, [session, filter, query, favoriteIps, watchedDomains]);

  const groupedByDomain = useMemo(() => {
    const map = new Map<string, ConnectionRecord[]>();
    for (const c of filteredConnections) {
      const key = c.domain ?? 'Unresolved IP-Only Flows';
      const list = map.get(key) ?? [];
      list.push(c);
      map.set(key, list);
    }
    return Array.from(map.entries());
  }, [filteredConnections]);

  const activeBookmark = useMemo(() => {
    if (!session || !selectedBookmarkId) return null;
    return session.bookmarks.find((b) => b.id === selectedBookmarkId) ?? null;
  }, [session, selectedBookmarkId]);

  const bookmarkComparison = useMemo(() => {
    if (!session || !activeBookmark) return null;
    const windowMs = 15_000;
    const before = session.connections.filter(
      (c) =>
        c.timestampMs >= activeBookmark.timestampMs - windowMs &&
        c.timestampMs < activeBookmark.timestampMs
    );
    const after = session.connections.filter(
      (c) =>
        c.timestampMs >= activeBookmark.timestampMs &&
        c.timestampMs <= activeBookmark.timestampMs + windowMs
    );
    const beforeDomains = new Set(before.map((c) => c.domain).filter(Boolean));
    const afterDomains = new Set(after.map((c) => c.domain).filter(Boolean));
    const newDomains = Array.from(afterDomains).filter((d) => !beforeDomains.has(d)) as string[];

    const beforeIps = new Set(before.map((c) => c.destinationIp));
    const afterIps = new Set(after.map((c) => c.destinationIp));
    const newIps = Array.from(afterIps).filter((ip) => !beforeIps.has(ip));

    return { before, after, newDomains, newIps, windowSec: 15 };
  }, [session, activeBookmark]);

  if (!session) {
    return (
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-10 text-center space-y-4">
        <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
          No Active Session Selected
        </h2>
        <p className="text-sm text-[#777E89] dark:text-[#94A3B8] max-w-lg mx-auto">
          Import a captured session JSON/CSV file from your Android device or load the RFC 5737
          illustrative test fixture to inspect endpoint metadata and timeline correlations.
        </p>
        <ActionButton variant="primary" onClick={onLoadTestFixture}>
          Load Illustrative Test Fixture
        </ActionButton>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Session Header + Category Switcher */}
      <div className="bg-white/75 dark:bg-[#1A202C]/75 backdrop-blur-md border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div>
          <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            {session.sessionName}
          </h2>
          <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-[#777E89] dark:text-[#94A3B8]">
            <span>{session.application}</span>
            <span aria-hidden="true">·</span>
            <span className="font-mono">{session.packageName}</span>
            <span aria-hidden="true">·</span>
            <span className="font-mono tabular-nums">{session.connections.length} connections</span>
            {session.isTestFixture && (
              <>
                <span aria-hidden="true">·</span>
                <span className="text-[#D99A32] font-medium">Illustrative RFC 5737 Test Fixture</span>
              </>
            )}
          </div>
        </div>

        {/* Distinct Endpoint Categories */}
        <div className="flex items-center gap-1 p-1 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10 shrink-0">
          {(
            [
              { id: 'connections', label: 'A. Network Connections' },
              { id: 'dns', label: 'B. DNS Records' },
              { id: 'http', label: 'C. HTTP Metadata' },
            ] as const
          ).map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setCategory(item.id)}
              className={`px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                category === item.id
                  ? 'bg-white dark:bg-[#151922] text-[#2563EB] shadow-2xs'
                  : 'text-[#777E89] dark:text-[#94A3B8] hover:text-[#17191D] dark:hover:text-white'
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </div>

      {/* Smart Event Correlation & Connection Detail */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        <div className="xl:col-span-5 bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-4">
          <div>
            <h3 className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">
              Action Timeline
            </h3>
            <p className="text-xs text-[#777E89] dark:text-[#94A3B8]">
              Bookmark in-game actions to inspect time-correlated network changes.
            </p>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {BOOKMARK_PRESETS.map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => onAddBookmark(session.sessionId, preset, 'Quick preset')}
                className="px-2.5 py-1 rounded-lg bg-[#F7F8FA] dark:bg-[#0E1116] hover:bg-[#2563EB]/10 border border-[rgba(20,30,50,0.07)] dark:border-white/10 text-[11px] font-medium text-[#17191D] dark:text-[#F1F5F9] cursor-pointer"
              >
                + {preset}
              </button>
            ))}
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!bookmarkLabel.trim()) return;
              onAddBookmark(session.sessionId, bookmarkLabel.trim(), bookmarkNote.trim());
              setBookmarkLabel('');
              setBookmarkNote('');
            }}
            className="space-y-2"
          >
            <div className="flex gap-2">
              <input
                type="text"
                value={bookmarkLabel}
                onChange={(e) => setBookmarkLabel(e.target.value)}
                placeholder="Custom action label..."
                className="flex-1 min-w-0 px-3 py-2 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-sm text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
              />
              <ActionButton type="submit" variant="primary" className="px-3">
                <BookmarkPlus className="w-3.5 h-3.5" />
                Mark
              </ActionButton>
            </div>
            <input
              type="text"
              value={bookmarkNote}
              onChange={(e) => setBookmarkNote(e.target.value)}
              placeholder="Optional context note..."
              className="w-full px-3 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
            />
          </form>

          <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
            {session.bookmarks.length === 0 ? (
              <div className="py-4 text-xs text-[#777E89] dark:text-[#94A3B8]">
                No bookmarks in this session yet.
              </div>
            ) : (
              session.bookmarks.map((bm) => {
                const isSelected = bm.id === selectedBookmarkId;
                return (
                  <button
                    key={bm.id}
                    type="button"
                    onClick={() => {
                      setSelectedConnection(null);
                      setSelectedBookmarkId(isSelected ? null : bm.id);
                    }}
                    className={`w-full text-left py-2.5 px-2 flex items-start justify-between gap-3 transition-colors cursor-pointer rounded-lg ${
                      isSelected
                        ? 'bg-[#2563EB]/8 dark:bg-[#2563EB]/15'
                        : 'hover:bg-[#F7F8FA] dark:hover:bg-white/5'
                    }`}
                  >
                    <div>
                      <div className="text-sm font-medium text-[#17191D] dark:text-[#F1F5F9]">
                        {bm.label}
                      </div>
                      {bm.note && (
                        <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">{bm.note}</div>
                      )}
                    </div>
                    <span className="text-xs font-mono tabular-nums text-[#2563EB] shrink-0">
                      {formatShortTime(bm.timestamp)}
                    </span>
                  </button>
                );
              })
            )}
          </div>
        </div>

        {/* Right Detail Panel */}
        <div className="xl:col-span-7 bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-4">
          {bookmarkComparison && activeBookmark ? (
            <div className="space-y-4">
              <div className="flex items-center justify-between gap-4">
                <div>
                  <h3 className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">
                    Time-Correlated Window: {activeBookmark.label}
                  </h3>
                  <p className="text-xs text-[#777E89] dark:text-[#94A3B8]">
                    ±{bookmarkComparison.windowSec}s around {formatShortTime(activeBookmark.timestamp)} · Correlational observation only, not a confirmed API trigger
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setSelectedBookmarkId(null)}
                  className="text-xs text-[#777E89] hover:text-[#17191D] dark:hover:text-white cursor-pointer"
                >
                  Clear
                </button>
              </div>

              <div className="grid grid-cols-3 gap-3 text-xs font-mono tabular-nums">
                <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10">
                  <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">Frequency Delta</div>
                  <div className="mt-1 text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
                    {bookmarkComparison.before.length} → {bookmarkComparison.after.length} flows
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10">
                  <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">New Domains</div>
                  <div className="mt-1 text-sm font-semibold text-[#16A36A]">
                    {bookmarkComparison.newDomains.length}
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10">
                  <div className="font-sans text-[#777E89] dark:text-[#94A3B8]">New Destination IPs</div>
                  <div className="mt-1 text-sm font-semibold text-[#2563EB]">
                    {bookmarkComparison.newIps.length}
                  </div>
                </div>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                <div className="border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-xl p-3 space-y-2 bg-[#F7F8FA] dark:bg-[#0E1116]">
                  <div className="text-xs font-medium text-[#777E89] dark:text-[#94A3B8]">
                    Before Action ({bookmarkComparison.before.length})
                  </div>
                  {bookmarkComparison.before.length === 0 ? (
                    <div className="text-xs text-[#A0A6AF]">No events in prior 15s window</div>
                  ) : (
                    bookmarkComparison.before.map((c) => (
                      <div key={c.id} className="text-xs font-mono text-[#17191D] dark:text-[#F1F5F9] flex justify-between">
                        <span>{c.protocol} {c.destinationIp}:{c.destinationPort}</span>
                        <span className="text-[#777E89]">{formatShortTime(c.timestamp)}</span>
                      </div>
                    ))
                  )}
                </div>

                <div className="border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-xl p-3 space-y-2 bg-[#F7F8FA] dark:bg-[#0E1116]">
                  <div className="text-xs font-medium text-[#16A36A]">
                    After Action ({bookmarkComparison.after.length})
                  </div>
                  {bookmarkComparison.after.length === 0 ? (
                    <div className="text-xs text-[#A0A6AF]">No events in following 15s window</div>
                  ) : (
                    bookmarkComparison.after.map((c) => (
                      <div key={c.id} className="text-xs font-mono text-[#17191D] dark:text-[#F1F5F9] flex justify-between">
                        <span>{c.domain ?? `${c.destinationIp}:${c.destinationPort}`}</span>
                        <span className="text-[#16A36A]">{formatShortTime(c.timestamp)}</span>
                      </div>
                    ))
                  )}
                </div>
              </div>
            </div>
          ) : selectedConnection ? (
            <div className="space-y-4">
              <div className="flex items-center justify-between gap-4">
                <div>
                  <h3 className="text-base font-semibold font-mono text-[#17191D] dark:text-[#F1F5F9]">
                    {selectedConnection.destinationIp}:{selectedConnection.destinationPort}
                  </h3>
                  <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">
                    Connection Detail · {selectedConnection.captureEventId ?? selectedConnection.id}
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => onToggleWatchlist('IP', selectedConnection.destinationIp)}
                    className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border text-xs cursor-pointer ${
                      favoriteIps.has(selectedConnection.destinationIp)
                        ? 'bg-[#D99A32]/12 border-[#D99A32]/40 text-[#D99A32]'
                        : 'bg-[#F7F8FA] dark:bg-[#0E1116] border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89]'
                    }`}
                  >
                    <Star className="w-3.5 h-3.5" />
                    {favoriteIps.has(selectedConnection.destinationIp) ? 'Starred IP' : 'Star IP'}
                  </button>
                  <button
                    type="button"
                    onClick={() => setSelectedConnection(null)}
                    className="p-1.5 text-[#777E89] hover:text-[#17191D] dark:hover:text-white cursor-pointer"
                    aria-label="Close detail"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-6 text-xs">
                <div className="space-y-2">
                  <div className="font-semibold text-[#16A36A]">Confirmed L3/L4 Metadata</div>
                  <div className="flex justify-between py-1 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
                    <span className="text-[#777E89] dark:text-[#94A3B8]">Protocol / State</span>
                    <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">
                      {selectedConnection.protocol} · {selectedConnection.connectionState}
                    </span>
                  </div>
                  <div className="flex justify-between py-1 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
                    <span className="text-[#777E89] dark:text-[#94A3B8]">First / Last Observed</span>
                    <span className="font-mono tabular-nums text-[#17191D] dark:text-[#F1F5F9]">
                      {formatShortTime(selectedConnection.timestamp)} (
                      {formatDuration(
                        selectedConnection.timestampMs,
                        selectedConnection.lastSeenTimestampMs ?? selectedConnection.timestampMs
                      )}
                      )
                    </span>
                  </div>
                  <div className="flex justify-between py-1 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
                    <span className="text-[#777E89] dark:text-[#94A3B8]">Upload / Download</span>
                    <span className="font-mono tabular-nums text-[#17191D] dark:text-[#F1F5F9]">
                      {formatBytes(selectedConnection.uploadBytes)} / {formatBytes(selectedConnection.downloadBytes)}
                    </span>
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="font-semibold text-[#D99A32]">Inferred / Correlated Context</div>
                  <div className="flex justify-between py-1 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
                    <span className="text-[#777E89] dark:text-[#94A3B8]">Associated Domain</span>
                    <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">
                      {selectedConnection.domain ?? 'Unknown (TLS encrypted)'}
                    </span>
                  </div>
                  <div className="flex justify-between py-1 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
                    <span className="text-[#777E89] dark:text-[#94A3B8]">DNS Confidence</span>
                    <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">
                      {selectedConnection.dnsConfidence}
                    </span>
                  </div>
                  <div className="flex justify-between py-1 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
                    <span className="text-[#777E89] dark:text-[#94A3B8]">Attribution</span>
                    <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">
                      {selectedConnection.attribution} ({selectedConnection.attributionSource})
                    </span>
                  </div>
                </div>
              </div>
            </div>
          ) : (
            <div className="h-full flex flex-col justify-center items-center text-center py-8 space-y-2">
              <div className="text-sm font-medium text-[#17191D] dark:text-[#F1F5F9]">
                Select a Bookmark or Connection Row
              </div>
              <p className="text-xs text-[#777E89] dark:text-[#94A3B8] max-w-md">
                Inspect time-correlated before/after network shifts around any Action Timeline bookmark,
                or click any connection row below to separate confirmed L3/L4 metadata from inferred DNS context.
              </p>
            </div>
          )}
        </div>
      </div>

      {/* Category Content */}
      {category === 'connections' && (
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl overflow-hidden shadow-2xs">
          <div className="p-4 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
            <div className="flex flex-wrap items-center gap-1 bg-[#F7F8FA] dark:bg-[#0E1116] p-1 rounded-xl border border-[rgba(20,30,50,0.07)] dark:border-white/10">
              {FILTER_TABS.map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setFilter(tab.id)}
                  className={`px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    filter === tab.id
                      ? 'bg-white dark:bg-[#151922] text-[#2563EB] shadow-2xs'
                      : 'text-[#777E89] dark:text-[#94A3B8] hover:text-[#17191D] dark:hover:text-white'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            <div className="flex items-center gap-3 w-full lg:w-auto">
              <button
                type="button"
                onClick={() => setGroupByDomain((g) => !g)}
                className={`px-3 py-2 rounded-xl border text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer ${
                  groupByDomain
                    ? 'bg-[#2563EB]/10 border-[#2563EB]/30 text-[#2563EB]'
                    : 'bg-[#F7F8FA] dark:bg-[#0E1116] border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89]'
                }`}
              >
                {groupByDomain ? 'Grouped by Domain' : 'Group by Domain'}
              </button>
              <div className="relative flex-1 lg:w-72">
                <Search className="w-4 h-4 text-[#A0A6AF] absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Smart search IP, domain, port..."
                  className="w-full pl-9 pr-3 py-2 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-sm text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
                />
              </div>
            </div>
          </div>

          {groupByDomain ? (
            <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
              {groupedByDomain.map(([domainKey, items]) => (
                <div key={domainKey} className="p-4 space-y-2">
                  <div className="flex items-center justify-between">
                    <span className="font-mono text-xs font-semibold text-[#17191D] dark:text-[#F1F5F9]">
                      {domainKey}
                    </span>
                    <span className="text-xs font-mono tabular-nums text-[#2563EB]">
                      {items.length} flows
                    </span>
                  </div>
                  <div className="space-y-1">
                    {items.map((conn) => (
                      <button
                        key={conn.id}
                        type="button"
                        onClick={() => {
                          setSelectedBookmarkId(null);
                          setSelectedConnection(conn);
                        }}
                        className="w-full text-left px-3 py-2 rounded-lg bg-[#F7F8FA] dark:bg-[#0E1116] hover:bg-[#ECEFF4] dark:hover:bg-white/5 flex items-center justify-between text-xs font-mono cursor-pointer"
                      >
                        <span>
                          {conn.protocol} {conn.destinationIp}:{conn.destinationPort}
                        </span>
                        <span className="text-[#777E89]">
                          ↑{formatBytes(conn.uploadBytes)} ↓{formatBytes(conn.downloadBytes)}
                        </span>
                      </button>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse text-sm">
                <thead>
                  <tr className="border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 text-xs text-[#777E89] dark:text-[#94A3B8]">
                    <th className="py-3 px-4 font-medium">Time</th>
                    <th className="py-3 px-4 font-medium">Destination</th>
                    <th className="py-3 px-4 font-medium">Observed Domain</th>
                    <th className="py-3 px-4 font-medium">Protocol / State</th>
                    <th className="py-3 px-4 font-medium">Attribution</th>
                    <th className="py-3 px-4 font-medium text-right">Upload</th>
                    <th className="py-3 px-4 font-medium text-right">Download</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
                  {filteredConnections.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="py-8 text-center text-xs text-[#777E89]">
                        No connections match the selected filter and search query.
                      </td>
                    </tr>
                  ) : (
                    filteredConnections.map((conn) => (
                      <tr
                        key={conn.id}
                        onClick={() => {
                          setSelectedBookmarkId(null);
                          setSelectedConnection(conn);
                        }}
                        className={`cursor-pointer transition-colors ${
                          selectedConnection?.id === conn.id
                            ? 'bg-[#2563EB]/8 dark:bg-[#2563EB]/15'
                            : 'hover:bg-[#F7F8FA] dark:hover:bg-white/5'
                        }`}
                      >
                        <td className="py-2.5 px-4 font-mono tabular-nums text-xs text-[#777E89] dark:text-[#94A3B8] whitespace-nowrap">
                          {formatShortTime(conn.timestamp)}
                        </td>
                        <td className="py-2.5 px-4 font-mono tabular-nums text-xs text-[#17191D] dark:text-[#F1F5F9] whitespace-nowrap">
                          {conn.destinationIp}:{conn.destinationPort}
                          {favoriteIps.has(conn.destinationIp) ? ' ★' : ''}
                        </td>
                        <td className="py-2.5 px-4 text-xs">
                          {conn.domain ? (
                            <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">
                              {conn.domain}
                            </span>
                          ) : (
                            <span className="text-[#A0A6AF]">IP-only (TLS encrypted)</span>
                          )}
                        </td>
                        <td className="py-2.5 px-4 font-mono text-xs whitespace-nowrap">
                          <span className="text-[#2563EB] font-medium">{conn.protocol}</span>
                          <span className="text-[#777E89]"> · {conn.connectionState}</span>
                        </td>
                        <td className="py-2.5 px-4 text-xs">
                          <span
                            className={
                              conn.attribution === 'selected_app'
                                ? 'text-[#16A36A]'
                                : 'text-[#D99A32]'
                            }
                          >
                            {conn.attribution}
                          </span>
                        </td>
                        <td className="py-2.5 px-4 text-right font-mono tabular-nums text-xs text-[#17191D] dark:text-[#F1F5F9]">
                          {formatBytes(conn.uploadBytes)}
                        </td>
                        <td className="py-2.5 px-4 text-right font-mono tabular-nums text-xs text-[#17191D] dark:text-[#F1F5F9]">
                          {formatBytes(conn.downloadBytes)}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {category === 'dns' && (
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl overflow-hidden shadow-2xs">
          <div className="px-6 py-4 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
              Observed DNS Queries & Answers ({session.dnsRecords.length})
            </h3>
            <span className="text-xs text-[#777E89]">Unencrypted UDP/53 metadata</span>
          </div>
          <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
            {session.dnsRecords.length === 0 ? (
              <div className="p-8 text-center text-xs text-[#777E89]">
                No unencrypted DNS records stored in this session.
              </div>
            ) : (
              session.dnsRecords.map((dns) => {
                const watched = watchedDomains.has(dns.queryDomain);
                return (
                  <div
                    key={dns.id}
                    className="px-6 py-3 flex flex-wrap items-center justify-between gap-4 text-xs"
                  >
                    <div>
                      <div className="font-mono font-medium text-[#17191D] dark:text-[#F1F5F9]">
                        {dns.queryDomain}
                      </div>
                      <div className="font-mono text-[#777E89] dark:text-[#94A3B8]">
                        {dns.recordType} → {dns.resolvedIp || 'No IP'} · {dns.responseStatus ?? 'NOERROR'} · TTL {dns.ttlSeconds}s
                      </div>
                    </div>
                    <div className="flex items-center gap-4">
                      <span className="font-mono tabular-nums text-[#777E89]">
                        {formatShortTime(dns.timestamp)}
                      </span>
                      <button
                        type="button"
                        onClick={() => onToggleWatchlist('DOMAIN', dns.queryDomain)}
                        className={`px-3 py-1 rounded-lg border cursor-pointer ${
                          watched
                            ? 'bg-[#2563EB]/10 border-[#2563EB]/30 text-[#2563EB]'
                            : 'bg-[#F7F8FA] dark:bg-[#0E1116] border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89]'
                        }`}
                      >
                        {watched ? 'Watching Domain' : 'Watch Domain'}
                      </button>
                    </div>
                  </div>
                );
              })
            )}
          </div>
        </div>
      )}

      {category === 'http' && (
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-3 shadow-2xs">
          <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Cleartext HTTP Metadata (Test Environments Only)
          </h3>
          {(session.httpMetadata?.length ?? 0) === 0 ? (
            <p className="text-xs text-[#777E89] dark:text-[#94A3B8] leading-relaxed">
              No cleartext HTTP metadata was recorded in this session. HTTPS/TLS encrypted
              connections remain encrypted and are never fabricated into fake HTTP API paths or
              JSON payloads.
            </p>
          ) : (
            <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
              {session.httpMetadata!.map((http) => (
                <div key={http.id} className="py-3 text-xs space-y-1">
                  <div className="font-mono font-semibold text-[#2563EB]">
                    {http.method} {http.path}
                  </div>
                  <div className="font-mono text-[#17191D] dark:text-[#F1F5F9]">{http.url}</div>
                  <div className="text-[#777E89]">
                    Status: {http.statusCode ?? 'Pending'} · {http.contentType ?? 'Unknown type'}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
