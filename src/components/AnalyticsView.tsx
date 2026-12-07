import { useMemo, useState } from 'react';
import { SessionRecord } from '../types/analyzer';
import { formatBytes, formatDuration, formatShortTime } from '../utils/formatters';
import { ActionButton } from './Buttons';

interface AnalyticsViewProps {
  session: SessionRecord | null;
  onLoadTestFixture: () => void;
}

export function AnalyticsView({ session, onLoadTestFixture }: AnalyticsViewProps) {
  const [hoveredBinIdx, setHoveredBinIdx] = useState<number | null>(null);
  const [protocolScope, setProtocolScope] = useState<'ALL' | 'TCP' | 'UDP'>('ALL');

  const analytics = useMemo(() => {
    if (!session) return null;
    const conns =
      protocolScope === 'ALL'
        ? session.connections
        : protocolScope === 'TCP'
        ? session.connections.filter((c) => c.protocol === 'TCP')
        : session.connections.filter((c) => c.protocol === 'UDP' || c.protocol === 'DNS');

    const tcp = session.connections.filter((c) => c.protocol === 'TCP');
    const udp = session.connections.filter((c) => c.protocol === 'UDP' || c.protocol === 'DNS');

    const totalUp = conns.reduce((s, c) => s + c.uploadBytes, 0);
    const totalDown = conns.reduce((s, c) => s + c.downloadBytes, 0);

    const domainCounts = new Map<string, number>();
    const ipCounts = new Map<string, { count: number; bytes: number }>();

    for (const c of conns) {
      if (c.domain) {
        domainCounts.set(c.domain, (domainCounts.get(c.domain) ?? 0) + 1);
      }
      const prev = ipCounts.get(c.destinationIp) ?? { count: 0, bytes: 0 };
      ipCounts.set(c.destinationIp, {
        count: prev.count + 1,
        bytes: prev.bytes + c.uploadBytes + c.downloadBytes,
      });
    }

    const topDomains = Array.from(domainCounts.entries())
      .sort((a, b) => b[1] - a[1])
      .slice(0, 8);

    const topIps = Array.from(ipCounts.entries())
      .sort((a, b) => b[1].bytes - a[1].bytes)
      .slice(0, 8);

    const minTs = conns.length ? Math.min(...conns.map((c) => c.timestampMs)) : session.startTimeMs;
    const maxTs = conns.length
      ? Math.max(...conns.map((c) => c.timestampMs), minTs + 60_000)
      : minTs + 60_000;
    const binCount = 6;
    const span = Math.max(1, maxTs - minTs);
    const bins = Array.from({ length: binCount }, (_, idx) => {
      const start = minTs + (span * idx) / binCount;
      const end = minTs + (span * (idx + 1)) / binCount;
      const matching = conns.filter((c) =>
        idx === binCount - 1
          ? c.timestampMs >= start && c.timestampMs <= end
          : c.timestampMs >= start && c.timestampMs < end
      );
      return {
        label: formatShortTime(start),
        count: matching.length,
        upload: matching.reduce((s, c) => s + c.uploadBytes, 0),
        download: matching.reduce((s, c) => s + c.downloadBytes, 0),
      };
    });

    const maxBinCount = Math.max(1, ...bins.map((b) => b.count));

    return {
      tcpCount: tcp.length,
      udpCount: udp.length,
      totalUp,
      totalDown,
      topDomains,
      topIps,
      bins,
      maxBinCount,
    };
  }, [session, protocolScope]);

  if (!session || !analytics) {
    return (
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-10 text-center space-y-4">
        <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
          No Session Selected for Analytics
        </h2>
        <p className="text-sm text-[#777E89] dark:text-[#94A3B8] max-w-md mx-auto">
          Select or import a session to inspect traffic distribution, domain frequency, and activity over time.
        </p>
        <ActionButton variant="primary" onClick={onLoadTestFixture}>
          Load Illustrative Test Fixture
        </ActionButton>
      </div>
    );
  }

  const totalProto = Math.max(1, analytics.tcpCount + analytics.udpCount);
  const tcpPct = Math.round((analytics.tcpCount / totalProto) * 100);
  const udpPct = 100 - tcpPct;

  const totalTraffic = Math.max(1, analytics.totalUp + analytics.totalDown);
  const upPct = Math.round((analytics.totalUp / totalTraffic) * 100);
  const downPct = 100 - upPct;

  return (
    <div className="space-y-6">
      <div className="bg-white/75 dark:bg-[#1A202C]/75 backdrop-blur-md border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            {session.sessionName}
          </h2>
          <div className="text-xs text-[#777E89] dark:text-[#94A3B8] flex flex-wrap items-center gap-2 mt-1">
            <span>{session.application}</span>
            <span aria-hidden="true">·</span>
            <span className="font-mono tabular-nums">
              Duration: {formatDuration(session.startTimeMs, session.endTimeMs)}
            </span>
            <span aria-hidden="true">·</span>
            <span className="font-mono tabular-nums">
              Observed Domains: {analytics.topDomains.length}
            </span>
          </div>
        </div>

        <div className="flex items-center gap-1 p-1 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.07)] dark:border-white/10">
          {(['ALL', 'TCP', 'UDP'] as const).map((scope) => (
            <button
              key={scope}
              type="button"
              onClick={() => setProtocolScope(scope)}
              className={`px-3 py-1 rounded-lg text-xs font-medium cursor-pointer ${
                protocolScope === scope
                  ? 'bg-white dark:bg-[#151922] text-[#2563EB] shadow-2xs'
                  : 'text-[#777E89]'
              }`}
            >
              {scope}
            </button>
          ))}
        </div>
      </div>

      {/* Distribution Bars */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-4 shadow-2xs">
          <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            TCP vs UDP / DNS Distribution
          </h3>
          <div className="h-3.5 w-full rounded-full bg-[#F7F8FA] dark:bg-[#0E1116] overflow-hidden flex">
            <div style={{ width: `${tcpPct}%` }} className="bg-[#2563EB] h-full" />
            <div style={{ width: `${udpPct}%` }} className="bg-[#16A36A] h-full" />
          </div>
          <div className="flex items-center justify-between text-xs font-mono tabular-nums">
            <span className="text-[#2563EB]">
              TCP: {analytics.tcpCount} ({tcpPct}%)
            </span>
            <span className="text-[#16A36A]">
              UDP / DNS: {analytics.udpCount} ({udpPct}%)
            </span>
          </div>
        </div>

        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-4 shadow-2xs">
          <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Upload vs Download Volume
          </h3>
          <div className="h-3.5 w-full rounded-full bg-[#F7F8FA] dark:bg-[#0E1116] overflow-hidden flex">
            <div style={{ width: `${upPct}%` }} className="bg-[#D99A32] h-full" />
            <div style={{ width: `${downPct}%` }} className="bg-[#16A36A] h-full" />
          </div>
          <div className="flex items-center justify-between text-xs font-mono tabular-nums">
            <span className="text-[#D99A32]">
              Upload: {formatBytes(analytics.totalUp)} ({upPct}%)
            </span>
            <span className="text-[#16A36A]">
              Download: {formatBytes(analytics.totalDown)} ({downPct}%)
            </span>
          </div>
        </div>
      </div>

      {/* Interactive Activity Timeline Chart with Tooltips */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-4 shadow-2xs">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Network Activity Over Time
          </h3>
          <span className="text-xs font-mono text-[#777E89] dark:text-[#94A3B8]">
            {hoveredBinIdx !== null
              ? `${analytics.bins[hoveredBinIdx].label} · ${analytics.bins[hoveredBinIdx].count} flows · ↑${formatBytes(
                  analytics.bins[hoveredBinIdx].upload
                )} ↓${formatBytes(analytics.bins[hoveredBinIdx].download)}`
              : 'Hover a bar to inspect interval traffic'}
          </span>
        </div>

        <div className="grid grid-cols-6 gap-3 items-end h-44 pt-4">
          {analytics.bins.map((bin, idx) => {
            const heightPct = Math.max(8, Math.round((bin.count / analytics.maxBinCount) * 100));
            const isHovered = hoveredBinIdx === idx;
            return (
              <div
                key={idx}
                onMouseEnter={() => setHoveredBinIdx(idx)}
                onMouseLeave={() => setHoveredBinIdx(null)}
                className="flex flex-col items-center justify-end h-full gap-2 cursor-pointer"
              >
                <div className="text-[11px] font-mono tabular-nums text-[#17191D] dark:text-[#F1F5F9]">
                  {bin.count}
                </div>
                <div className="w-full max-w-[56px] flex-1 flex items-end bg-[#F7F8FA] dark:bg-[#0E1116] rounded-xl p-1 border border-[rgba(20,30,50,0.07)] dark:border-white/10">
                  <div
                    style={{ height: `${heightPct}%` }}
                    className={`w-full rounded-lg transition-colors ${
                      isHovered ? 'bg-[#1D4ED8]' : 'bg-[#2563EB]'
                    }`}
                  />
                </div>
                <div className="text-[10px] font-mono tabular-nums text-[#777E89] dark:text-[#94A3B8]">
                  {bin.label}
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* Domain Frequency & Top Destination IPs */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-3 shadow-2xs">
          <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Observed Domain Frequency
          </h3>
          {analytics.topDomains.length === 0 ? (
            <p className="text-xs text-[#777E89]">
              No unencrypted DNS resolutions observed for connections in this session.
            </p>
          ) : (
            <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
              {analytics.topDomains.map(([domain, count]) => (
                <div key={domain} className="py-2 flex items-center justify-between text-xs">
                  <span className="font-mono text-[#17191D] dark:text-[#F1F5F9] truncate pr-4">
                    {domain}
                  </span>
                  <span className="font-mono tabular-nums text-[#16A36A] shrink-0">
                    {count} {count === 1 ? 'flow' : 'flows'}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 space-y-3 shadow-2xs">
          <h3 className="text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Top Destination IPs
          </h3>
          {analytics.topIps.length === 0 ? (
            <p className="text-xs text-[#777E89]">No destination IPs recorded.</p>
          ) : (
            <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
              {analytics.topIps.map(([ip, stats]) => (
                <div key={ip} className="py-2 flex items-center justify-between text-xs">
                  <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">{ip}</span>
                  <span className="font-mono tabular-nums text-[#777E89] dark:text-[#94A3B8]">
                    {stats.count} flows · {formatBytes(stats.bytes)}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
