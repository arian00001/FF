import { useMemo, useState } from 'react';
import { Download, Pencil, Search, Trash2 } from 'lucide-react';
import {
  exportSessionAsCsv,
  exportSessionAsJson,
  exportSessionSummaryReport,
  triggerFileDownload,
} from '../data/testFixture';
import { SessionRecord } from '../types/analyzer';
import { formatBytes, formatDateTime, formatDuration } from '../utils/formatters';

interface SessionsViewProps {
  sessions: SessionRecord[];
  onInspectSession: (sessionId: string) => void;
  onRenameSession: (sessionId: string, newName: string) => void;
  onDeleteSession: (sessionId: string) => void;
}

type DateBucket = 'Today' | 'Yesterday' | 'Previous 7 Days' | 'Older';

function resolveDateBucket(epochMs: number): DateBucket {
  const startOfToday = new Date();
  startOfToday.setHours(0, 0, 0, 0);
  const todayMs = startOfToday.getTime();
  const dayMs = 86_400_000;
  if (epochMs >= todayMs) return 'Today';
  if (epochMs >= todayMs - dayMs) return 'Yesterday';
  if (epochMs >= todayMs - 7 * dayMs) return 'Previous 7 Days';
  return 'Older';
}

export function SessionsView({
  sessions,
  onInspectSession,
  onRenameSession,
  onDeleteSession,
}: SessionsViewProps) {
  const [query, setQuery] = useState('');
  const [dateFilter, setDateFilter] = useState<'All' | DateBucket>('All');
  const [appFilter, setAppFilter] = useState<string>('All');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState('');
  const [compareIds, setCompareIds] = useState<string[]>([]);

  const distinctApps = useMemo(
    () => Array.from(new Set(sessions.map((s) => s.application))),
    [sessions]
  );

  const grouped = useMemo(() => {
    const q = query.trim().toLowerCase();
    const filtered = sessions
      .filter((s) => {
        const matchesQuery =
          !q ||
          s.sessionName.toLowerCase().includes(q) ||
          s.application.toLowerCase().includes(q) ||
          s.packageName.toLowerCase().includes(q) ||
          s.sessionId.toLowerCase().includes(q);
        const bucket = resolveDateBucket(s.startTimeMs);
        const matchesDate = dateFilter === 'All' || bucket === dateFilter;
        const matchesApp = appFilter === 'All' || s.application === appFilter;
        return matchesQuery && matchesDate && matchesApp;
      })
      .sort((a, b) => b.startTimeMs - a.startTimeMs);

    const map: Record<DateBucket, SessionRecord[]> = {
      Today: [],
      Yesterday: [],
      'Previous 7 Days': [],
      Older: [],
    };
    for (const s of filtered) {
      map[resolveDateBucket(s.startTimeMs)].push(s);
    }
    return map;
  }, [sessions, query, dateFilter, appFilter]);

  const comparePair = useMemo(() => {
    if (compareIds.length !== 2) return null;
    const s1 = sessions.find((s) => s.sessionId === compareIds[0]);
    const s2 = sessions.find((s) => s.sessionId === compareIds[1]);
    return s1 && s2 ? [s1, s2] : null;
  }, [compareIds, sessions]);

  const handleBackupAll = () => {
    triggerFileDownload(
      `ff-analyzer-local-backup-${new Date().toISOString().slice(0, 10)}.json`,
      JSON.stringify({ exported_at: new Date().toISOString(), sessions }, null, 2),
      'application/json'
    );
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-[#A0A6AF] absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search sessions by name, package, or ID..."
            className="w-full pl-9 pr-3 py-2 rounded-xl bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-sm text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
          />
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1 p-1 rounded-xl bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.08)] dark:border-white/10">
            {(['All', 'Today', 'Yesterday', 'Previous 7 Days', 'Older'] as const).map((df) => (
              <button
                key={df}
                type="button"
                onClick={() => setDateFilter(df)}
                className={`px-2.5 py-1 rounded-lg text-xs font-medium whitespace-nowrap cursor-pointer ${
                  dateFilter === df
                    ? 'bg-[#2563EB] text-white'
                    : 'text-[#777E89] hover:text-[#17191D] dark:hover:text-white'
                }`}
              >
                {df}
              </button>
            ))}
          </div>

          {distinctApps.length > 1 && (
            <select
              value={appFilter}
              onChange={(e) => setAppFilter(e.target.value)}
              className="px-3 py-2 rounded-xl bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#17191D] dark:text-[#F1F5F9]"
            >
              <option value="All">All Apps</option>
              {distinctApps.map((app) => (
                <option key={app} value={app}>
                  {app}
                </option>
              ))}
            </select>
          )}

          {sessions.length > 0 && (
            <button
              type="button"
              onClick={handleBackupAll}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs font-medium text-[#17191D] dark:text-[#F1F5F9] hover:bg-[#F7F8FA] cursor-pointer"
            >
              <Download className="w-3.5 h-3.5 text-[#2563EB]" />
              Local Backup
            </button>
          )}
        </div>
      </div>

      {comparePair && (
        <div className="bg-white/80 dark:bg-[#1A202C]/80 backdrop-blur-md border border-[#2563EB]/30 rounded-2xl p-5 space-y-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-[#2563EB]">Side-by-Side Session Comparison</h3>
            <button
              type="button"
              onClick={() => setCompareIds([])}
              className="text-xs text-[#777E89] hover:text-[#17191D] dark:hover:text-white cursor-pointer"
            >
              Clear Comparison
            </button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {comparePair.map((s) => {
              const domains = new Set(s.connections.map((c) => c.domain).filter(Boolean)).size;
              const ips = new Set(s.connections.map((c) => c.destinationIp)).size;
              return (
                <div
                  key={s.sessionId}
                  className="bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-xl p-4 space-y-2"
                >
                  <div className="font-medium text-sm text-[#17191D] dark:text-[#F1F5F9]">
                    {s.sessionName}
                  </div>
                  <div className="text-xs font-mono text-[#777E89]">{s.packageName}</div>
                  <div className="grid grid-cols-2 gap-2 pt-2 text-xs font-mono tabular-nums">
                    <div>
                      <span className="text-[#777E89]">Connections: </span>
                      <span className="text-[#2563EB] font-semibold">{s.connections.length}</span>
                    </div>
                    <div>
                      <span className="text-[#777E89]">Unique IPs: </span>
                      <span className="text-[#17191D] dark:text-[#F1F5F9]">{ips}</span>
                    </div>
                    <div>
                      <span className="text-[#777E89]">Domains: </span>
                      <span className="text-[#17191D] dark:text-[#F1F5F9]">{domains}</span>
                    </div>
                    <div>
                      <span className="text-[#777E89]">Traffic: </span>
                      <span className="text-[#17191D] dark:text-[#F1F5F9]">
                        {formatBytes(s.totalUploadBytes + s.totalDownloadBytes)}
                      </span>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {sessions.length === 0 ? (
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-10 text-center text-sm text-[#777E89]">
          No saved sessions found. Import a JSON/CSV capture or load the test fixture from Home.
        </div>
      ) : (
        <div className="space-y-6">
          {(['Today', 'Yesterday', 'Previous 7 Days', 'Older'] as const).map((bucket) => {
            const list = grouped[bucket];
            if (list.length === 0) return null;
            return (
              <div key={bucket} className="space-y-3">
                <h3 className="text-xs font-semibold text-[#777E89] dark:text-[#94A3B8] px-1">
                  {bucket}
                </h3>
                {list.map((session) => {
                  const isCompareSelected = compareIds.includes(session.sessionId);
                  const isEditing = editingId === session.sessionId;
                  return (
                    <div
                      key={session.sessionId}
                      className={`bg-white dark:bg-[#151922] border rounded-2xl p-5 flex flex-col lg:flex-row lg:items-center justify-between gap-4 shadow-2xs ${
                        isCompareSelected
                          ? 'border-[#2563EB]'
                          : 'border-[rgba(20,30,50,0.07)] dark:border-white/10'
                      }`}
                    >
                      <div className="space-y-1 min-w-0 flex-1">
                        {isEditing ? (
                          <form
                            onSubmit={(e) => {
                              e.preventDefault();
                              if (editName.trim()) {
                                onRenameSession(session.sessionId, editName.trim());
                              }
                              setEditingId(null);
                            }}
                            className="flex items-center gap-2 max-w-md"
                          >
                            <input
                              type="text"
                              value={editName}
                              onChange={(e) => setEditName(e.target.value)}
                              autoFocus
                              className="flex-1 px-2.5 py-1 rounded-lg bg-[#F7F8FA] dark:bg-[#0E1116] border border-[#2563EB] text-sm text-[#17191D] dark:text-[#F1F5F9] focus:outline-none"
                            />
                            <button
                              type="submit"
                              className="px-3 py-1 rounded-lg bg-[#2563EB] text-white text-xs font-semibold cursor-pointer"
                            >
                              Save
                            </button>
                            <button
                              type="button"
                              onClick={() => setEditingId(null)}
                              className="px-2 py-1 text-xs text-[#777E89] cursor-pointer"
                            >
                              Cancel
                            </button>
                          </form>
                        ) : (
                          <button
                            type="button"
                            onClick={() => onInspectSession(session.sessionId)}
                            className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9] hover:text-[#2563EB] transition-colors text-left cursor-pointer"
                          >
                            {session.sessionName}
                          </button>
                        )}

                        <div className="flex flex-wrap items-center gap-2 text-xs text-[#777E89] dark:text-[#94A3B8]">
                          <span>{session.application}</span>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono">{session.packageName}</span>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono tabular-nums">
                            {formatDateTime(session.startTimeMs)}
                          </span>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono tabular-nums">
                            {formatDuration(session.startTimeMs, session.endTimeMs)}
                          </span>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono tabular-nums text-[#2563EB] font-medium">
                            {session.connections.length} connections
                          </span>
                          <span aria-hidden="true">·</span>
                          <span className="font-mono tabular-nums">
                            {formatBytes(session.totalUploadBytes + session.totalDownloadBytes)}
                          </span>
                        </div>
                      </div>

                      <div className="flex flex-wrap items-center gap-2 shrink-0">
                        <button
                          type="button"
                          onClick={() => onInspectSession(session.sessionId)}
                          className="px-3 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] hover:bg-[#ECEFF4] dark:hover:bg-white/5 border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs font-medium text-[#17191D] dark:text-[#F1F5F9] whitespace-nowrap cursor-pointer"
                        >
                          Explore
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            triggerFileDownload(
                              `${session.sessionId}.json`,
                              exportSessionAsJson(session),
                              'application/json'
                            )
                          }
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#2563EB] whitespace-nowrap cursor-pointer"
                        >
                          <Download className="w-3 h-3" />
                          JSON
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            triggerFileDownload(
                              `${session.sessionId}.csv`,
                              exportSessionAsCsv(session),
                              'text/csv'
                            )
                          }
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#2563EB] whitespace-nowrap cursor-pointer"
                        >
                          <Download className="w-3 h-3" />
                          CSV
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            triggerFileDownload(
                              `${session.sessionId}-summary.txt`,
                              exportSessionSummaryReport(session),
                              'text/plain'
                            )
                          }
                          className="px-2.5 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#17191D] dark:text-[#F1F5F9] whitespace-nowrap cursor-pointer"
                        >
                          Report
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setCompareIds((prev) =>
                              prev.includes(session.sessionId)
                                ? prev.filter((id) => id !== session.sessionId)
                                : [...prev, session.sessionId].slice(-2)
                            );
                          }}
                          className={`px-2.5 py-1.5 rounded-xl border text-xs whitespace-nowrap cursor-pointer ${
                            isCompareSelected
                              ? 'bg-[#2563EB]/10 border-[#2563EB] text-[#2563EB]'
                              : 'bg-[#F7F8FA] dark:bg-[#0E1116] border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89]'
                          }`}
                        >
                          {isCompareSelected ? 'Comparing' : 'Compare'}
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setEditingId(session.sessionId);
                            setEditName(session.sessionName);
                          }}
                          aria-label="Rename session"
                          className="p-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89] hover:text-[#17191D] dark:hover:text-white cursor-pointer"
                        >
                          <Pencil className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => onDeleteSession(session.sessionId)}
                          aria-label="Delete session"
                          className="p-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89] hover:text-[#DC5252] cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
