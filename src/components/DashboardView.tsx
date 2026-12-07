import React, { useRef, useState } from 'react';
import {
  Download,
  FileUp,
  FlaskConical,
  FolderOpen,
  Layers,
  Move,
  Settings,
  ShieldCheck,
} from 'lucide-react';
import {
  AndroidProjectTree,
  SessionRecord,
  WorkbenchSettings,
} from '../types/analyzer';
import { formatBytes, formatDateTime, formatDuration } from '../utils/formatters';
import { ActionButton } from './Buttons';

interface DashboardViewProps {
  sessions: SessionRecord[];
  activeSession: SessionRecord | null;
  projectTree: AndroidProjectTree | null;
  settings: WorkbenchSettings;
  onImportFiles: (files: FileList) => void;
  onLoadTestFixture: () => void;
  onOpenSessionInExplorer: (sessionId: string) => void;
  onNavigateTab: (tab: 'home' | 'live' | 'explore' | 'history' | 'source' | 'settings') => void;
}

export function DashboardView({
  sessions,
  activeSession,
  projectTree,
  settings,
  onImportFiles,
  onLoadTestFixture,
  onOpenSessionInExplorer,
  onNavigateTab,
}: DashboardViewProps) {
  const fileInputRef = useRef<HTMLInputElement>(null);

  // Interactive preview state for the White Minimalism Glassmorphism FloatingOverlayService HUD
  const [hudMinimized, setHudMinimized] = useState(false);
  const [hudPaused, setHudPaused] = useState(false);
  const [hudScale, setHudScale] = useState(settings.overlayScale);
  const [hudPos, setHudPos] = useState({ x: 16, y: 16 });
  const dragOriginRef = useRef<{ startX: number; startY: number; origX: number; origY: number } | null>(null);

  const previewSession = activeSession ?? sessions[0] ?? null;
  const totalConnections = sessions.reduce((acc, s) => acc + s.connections.length, 0);
  const totalUpload = sessions.reduce((acc, s) => acc + s.totalUploadBytes, 0);
  const totalDownload = sessions.reduce((acc, s) => acc + s.totalDownloadBytes, 0);
  const latestSession = sessions[0] ?? null;

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if ((e.target as HTMLElement).closest('button')) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    dragOriginRef.current = {
      startX: e.clientX,
      startY: e.clientY,
      origX: hudPos.x,
      origY: hudPos.y,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dragOriginRef.current) return;
    const dx = e.clientX - dragOriginRef.current.startX;
    const dy = e.clientY - dragOriginRef.current.startY;
    setHudPos({
      x: Math.max(8, Math.min(210, dragOriginRef.current.origX + dx)),
      y: Math.max(8, Math.min(130, dragOriginRef.current.origY + dy)),
    });
  };

  const handlePointerUp = () => {
    dragOriginRef.current = null;
  };

  const previewActiveCount = previewSession
    ? previewSession.connections.filter((c) => c.connectionState !== 'CLOSED').length
    : 0;
  const previewLatestDomain =
    previewSession?.connections.find((c) => c.domain)?.domain ?? 'No DNS domain observed';
  const previewLatestConn = previewSession?.connections[0] ?? null;

  return (
    <div className="space-y-8">
      {/* Frosted Glass Hero Section */}
      <section className="bg-white/75 dark:bg-[#1A202C]/75 backdrop-blur-md border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 shadow-sm">
        <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-6">
          <div className="space-y-2 max-w-2xl">
            <div className="flex items-center gap-2 text-xs text-[#777E89] dark:text-[#94A3B8]">
              <span className="font-medium text-[#16A36A]">
                {previewSession ? 'Session Ready for Inspection' : 'Idle · Ready to Import'}
              </span>
              <span aria-hidden="true">·</span>
              <span>{previewSession?.application ?? 'Free Fire (Android 10+)'}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono">{previewSession?.packageName ?? 'com.dts.freefireth'}</span>
            </div>

            <h1 className="text-2xl sm:text-3xl font-semibold text-[#17191D] dark:text-[#F1F5F9] tracking-tight text-balance">
              Non-Root Network Metadata Analyzer
            </h1>
            <p className="text-sm text-[#777E89] dark:text-[#94A3B8] leading-relaxed">
              Upgraded Kotlin & Jetpack Compose Android Studio project with Room v3, IPv4/IPv6 +
              fragmented packet tracking, capture diagnostics, and white minimalist glassmorphism UI.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3 shrink-0">
            <input
              ref={fileInputRef}
              type="file"
              accept=".json,.csv"
              multiple
              className="hidden"
              onChange={(e) => {
                if (e.target.files && e.target.files.length > 0) {
                  onImportFiles(e.target.files);
                  e.target.value = '';
                }
              }}
            />
            <ActionButton
              variant="primary"
              onClick={() => fileInputRef.current?.click()}
            >
              <FileUp className="w-4 h-4" />
              Import Session JSON / CSV
            </ActionButton>
            <ActionButton variant="secondary" onClick={onLoadTestFixture}>
              <FlaskConical className="w-4 h-4 text-[#D99A32]" />
              Load Test Fixture
            </ActionButton>
            <ActionButton
              variant="glass"
              onClick={() => onNavigateTab('settings')}
              aria-label="Open Settings"
              className="px-3"
            >
              <Settings className="w-4 h-4 text-[#777E89] dark:text-[#94A3B8]" />
            </ActionButton>
          </div>
        </div>
      </section>

      {/* 4-Column Statistics Grid */}
      <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 shadow-2xs">
          <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">Total Connections</div>
          <div className="mt-2 text-2xl font-semibold font-mono tabular-nums text-[#17191D] dark:text-[#F1F5F9]">
            {totalConnections}
          </div>
          <div className="mt-1 text-xs text-[#A0A6AF] dark:text-[#64748B]">
            Across {sessions.length} saved {sessions.length === 1 ? 'session' : 'sessions'}
          </div>
        </div>

        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 shadow-2xs">
          <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">Active Flows</div>
          <div className="mt-2 text-2xl font-semibold font-mono tabular-nums text-[#2563EB]">
            {previewActiveCount}
          </div>
          <div className="mt-1 text-xs text-[#A0A6AF] dark:text-[#64748B]">
            In currently selected session
          </div>
        </div>

        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 shadow-2xs">
          <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">Upload Volume</div>
          <div className="mt-2 text-2xl font-semibold font-mono tabular-nums text-[#D99A32]">
            {formatBytes(totalUpload)}
          </div>
          <div className="mt-1 text-xs text-[#A0A6AF] dark:text-[#64748B]">
            Outbound L3/L4 bytes observed
          </div>
        </div>

        <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 shadow-2xs">
          <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">Download Volume</div>
          <div className="mt-2 text-2xl font-semibold font-mono tabular-nums text-[#16A36A]">
            {formatBytes(totalDownload)}
          </div>
          <div className="mt-1 text-xs text-[#A0A6AF] dark:text-[#64748B]">
            Inbound L3/L4 bytes observed
          </div>
        </div>
      </section>

      {/* Activity + Glass Overlay Preview */}
      <section className="grid grid-cols-1 xl:grid-cols-12 gap-6 items-stretch">
        {/* Left: Activity & Android Project Summary */}
        <div className="xl:col-span-7 bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 flex flex-col justify-between gap-6 shadow-2xs">
          <div className="space-y-4">
            <div className="flex items-center justify-between gap-4">
              <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
                Activity & Android Deliverable
              </h2>
              <button
                type="button"
                onClick={() => onNavigateTab('source')}
                className="text-xs font-medium text-[#2563EB] hover:underline whitespace-nowrap shrink-0 cursor-pointer"
              >
                Browse {projectTree?.fileCount ?? 48} Android Files
              </button>
            </div>

            <div className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10 text-sm">
              <div className="py-2.5 flex items-center justify-between gap-4">
                <span className="text-[#777E89] dark:text-[#94A3B8]">Latest Observed Domain</span>
                <span className="font-mono text-xs text-[#17191D] dark:text-[#F1F5F9]">
                  {previewLatestDomain}
                </span>
              </div>
              <div className="py-2.5 flex items-center justify-between gap-4">
                <span className="text-[#777E89] dark:text-[#94A3B8]">Recent Connection Event</span>
                <span className="font-mono text-xs text-[#17191D] dark:text-[#F1F5F9]">
                  {previewLatestConn
                    ? `${previewLatestConn.protocol} ${previewLatestConn.destinationIp}:${previewLatestConn.destinationPort}`
                    : 'No session loaded'}
                </span>
              </div>
              <div className="py-2.5 flex items-center justify-between gap-4">
                <span className="text-[#777E89] dark:text-[#94A3B8]">Last Session Timestamp</span>
                <span className="font-mono tabular-nums text-xs text-[#17191D] dark:text-[#F1F5F9]">
                  {latestSession ? formatDateTime(latestSession.startTimeMs) : 'None'}
                </span>
              </div>
            </div>

            <p className="text-xs text-[#777E89] dark:text-[#94A3B8] leading-relaxed">
              The Android Studio project includes Room v3 migrations, DNS RCODE parsing, Watchlist
              storage, and White Minimalism Compose glassmorphism. Download the project archive and
              run <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">./gradlew assembleDebug</span> locally
              with Android SDK 35 to build your APK.
            </p>
          </div>

          <div className="border-t border-[rgba(20,30,50,0.07)] dark:border-white/10 pt-4 flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-xs text-[#777E89] dark:text-[#94A3B8]">
              <ShieldCheck className="w-4 h-4 text-[#16A36A]" />
              <span>Non-root VpnService · Encrypted TLS respected</span>
            </div>
            <a
              href="/api/android-project/download"
              download="ff-network-analyzer-android.zip"
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-medium transition-colors whitespace-nowrap shrink-0"
            >
              <Download className="w-3.5 h-3.5" />
              Download Android Studio ZIP
            </a>
          </div>
        </div>

        {/* Right: White Glassmorphism Floating Overlay HUD Preview */}
        <div className="xl:col-span-5 bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 flex flex-col justify-between gap-4 shadow-2xs">
          <div className="flex items-center justify-between gap-2">
            <div>
              <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
                Floating Overlay Preview
              </h2>
              <p className="text-xs text-[#777E89] dark:text-[#94A3B8]">
                Compact & expanded glassmorphism HUD from FloatingOverlayService.kt
              </p>
            </div>
            <Layers className="w-4 h-4 text-[#777E89] dark:text-[#94A3B8] shrink-0" />
          </div>

          <div className="relative h-64 rounded-xl border border-[rgba(20,30,50,0.07)] dark:border-white/10 bg-[#ECEFF4] dark:bg-[#0B0E14] overflow-hidden select-none">
            <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
              <span className="text-xs text-[#777E89] dark:text-[#64748B] font-mono">
                Drag Translucent HUD Card
              </span>
            </div>

            <div
              onPointerDown={handlePointerDown}
              onPointerMove={handlePointerMove}
              onPointerUp={handlePointerUp}
              style={{
                transform: `translate(${hudPos.x}px, ${hudPos.y}px) scale(${hudScale})`,
                transformOrigin: 'top left',
                opacity: settings.overlayOpacity,
              }}
              className="absolute top-0 left-0 w-72 rounded-2xl bg-white/80 dark:bg-[#151922]/85 backdrop-blur-md border border-[rgba(20,30,50,0.09)] dark:border-white/15 p-3 shadow-lg cursor-grab active:cursor-grabbing"
            >
              {hudMinimized ? (
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-2 min-w-0">
                    <span
                      className={`w-2 h-2 rounded-full shrink-0 ${
                        hudPaused ? 'bg-[#D99A32]' : 'bg-[#16A36A]'
                      }`}
                    />
                    <span className="text-xs font-mono tabular-nums text-[#17191D] dark:text-[#F1F5F9] truncate">
                      {previewActiveCount} active · {previewSession ? `${previewSession.connections.length} flows` : '0 flows'}
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => setHudMinimized(false)}
                    className="text-xs font-medium text-[#2563EB] hover:underline cursor-pointer shrink-0"
                  >
                    Expand
                  </button>
                </div>
              ) : (
                <div className="space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2 min-w-0">
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${
                          hudPaused ? 'bg-[#D99A32]' : 'bg-[#16A36A]'
                        }`}
                      />
                      <div className="min-w-0">
                        <div className="text-xs font-semibold text-[#17191D] dark:text-[#F1F5F9] truncate flex items-center gap-1">
                          <Move className="w-3 h-3 text-[#777E89] shrink-0" />
                          {previewSession?.application ?? 'Free Fire'}
                        </div>
                        <div className="text-[10px] text-[#777E89] dark:text-[#94A3B8]">
                          {hudPaused ? 'Paused' : 'Monitoring HUD'}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        onClick={() =>
                          setHudScale((s) => (s >= 1.15 ? 0.85 : Number((s + 0.15).toFixed(2))))
                        }
                        className="text-[11px] text-[#777E89] hover:text-[#17191D] dark:hover:text-white cursor-pointer"
                      >
                        Size
                      </button>
                      <button
                        type="button"
                        onClick={() => setHudMinimized(true)}
                        className="text-[11px] text-[#777E89] hover:text-[#17191D] dark:hover:text-white cursor-pointer"
                      >
                        Min
                      </button>
                    </div>
                  </div>

                  <div className="grid grid-cols-3 gap-2 pt-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10 text-[11px] font-mono tabular-nums">
                    <div>
                      <div className="text-[10px] text-[#777E89] font-sans">Active</div>
                      <div className="text-[#17191D] dark:text-[#F1F5F9]">{previewActiveCount}</div>
                    </div>
                    <div>
                      <div className="text-[10px] text-[#777E89] font-sans">Upload</div>
                      <div className="text-[#17191D] dark:text-[#F1F5F9]">
                        {previewSession ? formatBytes(previewSession.totalUploadBytes) : '0 B'}
                      </div>
                    </div>
                    <div>
                      <div className="text-[10px] text-[#777E89] font-sans">Download</div>
                      <div className="text-[#17191D] dark:text-[#F1F5F9]">
                        {previewSession ? formatBytes(previewSession.totalDownloadBytes) : '0 B'}
                      </div>
                    </div>
                  </div>

                  <div className="text-[10px] font-mono text-[#777E89] dark:text-[#94A3B8] truncate">
                    Latest: {previewLatestDomain}
                  </div>

                  <div className="grid grid-cols-3 gap-1.5">
                    <button
                      type="button"
                      onClick={() => setHudPaused((p) => !p)}
                      className="py-1 rounded-lg bg-[#F7F8FA] dark:bg-[#1E2430] border border-[rgba(20,30,50,0.07)] dark:border-white/10 text-[11px] text-[#17191D] dark:text-[#F1F5F9] cursor-pointer"
                    >
                      {hudPaused ? 'Resume' : 'Pause'}
                    </button>
                    <button
                      type="button"
                      onClick={() => onNavigateTab('explore')}
                      className="py-1 rounded-lg bg-[#F7F8FA] dark:bg-[#1E2430] border border-[rgba(20,30,50,0.07)] dark:border-white/10 text-[11px] text-[#17191D] dark:text-[#F1F5F9] cursor-pointer"
                    >
                      Explore
                    </button>
                    <button
                      type="button"
                      onClick={() => onNavigateTab('live')}
                      className="py-1 rounded-lg bg-[#2563EB] text-white text-[11px] font-medium cursor-pointer"
                    >
                      Monitor
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      </section>

      {/* Recent Sessions */}
      <section className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl overflow-hidden shadow-2xs">
        <div className="px-6 py-4 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 flex items-center justify-between gap-4">
          <h2 className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Recent Sessions
          </h2>
          {sessions.length > 0 && (
            <button
              type="button"
              onClick={() => onNavigateTab('history')}
              className="text-xs font-medium text-[#2563EB] hover:underline whitespace-nowrap shrink-0 cursor-pointer"
            >
              Open History
            </button>
          )}
        </div>

        {sessions.length === 0 ? (
          <div className="p-8 text-center space-y-3">
            <FolderOpen className="w-8 h-8 text-[#A0A6AF] mx-auto" />
            <div className="text-sm font-medium text-[#17191D] dark:text-[#F1F5F9]">
              No sessions loaded yet
            </div>
            <p className="text-xs text-[#777E89] dark:text-[#94A3B8] max-w-md mx-auto">
              Import a JSON or CSV capture exported from FF Network Analyzer on Android, or load the
              RFC 5737 test fixture to inspect connection records and timelines.
            </p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-sm">
              <thead>
                <tr className="border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 text-xs text-[#777E89] dark:text-[#94A3B8]">
                  <th className="py-3 px-6 font-medium">Session</th>
                  <th className="py-3 px-4 font-medium">Application</th>
                  <th className="py-3 px-4 font-medium">Started</th>
                  <th className="py-3 px-4 font-medium text-right">Duration</th>
                  <th className="py-3 px-4 font-medium text-right">Connections</th>
                  <th className="py-3 px-4 font-medium text-right">Traffic</th>
                  <th className="py-3 px-6 font-medium text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[rgba(20,30,50,0.07)] dark:divide-white/10">
                {sessions.slice(0, 5).map((session) => (
                  <tr
                    key={session.sessionId}
                    className="hover:bg-[#F7F8FA] dark:hover:bg-white/5 transition-colors"
                  >
                    <td className="py-3 px-6">
                      <div className="font-medium text-[#17191D] dark:text-[#F1F5F9]">
                        {session.sessionName}
                      </div>
                      <div className="text-xs font-mono text-[#777E89] dark:text-[#94A3B8]">
                        {session.sessionId}
                        {session.isTestFixture ? ' · Test Fixture' : ''}
                      </div>
                    </td>
                    <td className="py-3 px-4">
                      <div className="text-[#17191D] dark:text-[#F1F5F9]">{session.application}</div>
                      <div className="text-xs font-mono text-[#777E89] dark:text-[#94A3B8]">
                        {session.packageName}
                      </div>
                    </td>
                    <td className="py-3 px-4 font-mono tabular-nums text-xs text-[#777E89] dark:text-[#94A3B8]">
                      {formatDateTime(session.startTimeMs)}
                    </td>
                    <td className="py-3 px-4 text-right font-mono tabular-nums text-xs text-[#17191D] dark:text-[#F1F5F9]">
                      {formatDuration(session.startTimeMs, session.endTimeMs)}
                    </td>
                    <td className="py-3 px-4 text-right font-mono tabular-nums text-[#2563EB] font-medium">
                      {session.connections.length}
                    </td>
                    <td className="py-3 px-4 text-right font-mono tabular-nums text-xs text-[#17191D] dark:text-[#F1F5F9]">
                      {formatBytes(session.totalUploadBytes + session.totalDownloadBytes)}
                    </td>
                    <td className="py-3 px-6 text-right">
                      <button
                        type="button"
                        onClick={() => onOpenSessionInExplorer(session.sessionId)}
                        className="text-xs font-medium text-[#2563EB] hover:underline whitespace-nowrap shrink-0 cursor-pointer"
                      >
                        Explore
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
