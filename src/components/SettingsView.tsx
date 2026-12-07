import { Activity, ShieldAlert, Trash2 } from 'lucide-react';
import { SessionRecord, WorkbenchSettings } from '../types/analyzer';
import { formatDateTime } from '../utils/formatters';
import { ActionButton } from './Buttons';

interface SettingsViewProps {
  settings: WorkbenchSettings;
  sessions: SessionRecord[];
  activeSession: SessionRecord | null;
  onUpdateSettings: (next: WorkbenchSettings) => void;
  onClearAllSessions: () => void;
}

export function SettingsView({
  settings,
  sessions,
  activeSession,
  onUpdateSettings,
  onClearAllSessions,
}: SettingsViewProps) {
  const diag = activeSession?.diagnostics ?? sessions[0]?.diagnostics ?? null;

  return (
    <div className="max-w-3xl space-y-6">
      {/* Appearance (White Minimalism Default + Optional Dark Mode) */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-4 shadow-2xs">
        <div>
          <h2 className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">Appearance</h2>
          <p className="text-xs text-[#777E89] dark:text-[#94A3B8] mt-1">
            White Minimalism is the default theme. Toggle Dark Mode here as an optional alternative.
          </p>
        </div>

        <div className="flex items-center justify-between pt-3 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <div>
            <div className="text-sm text-[#17191D] dark:text-[#F1F5F9]">Dark Theme (Optional)</div>
            <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">
              Synchronized with Compose SettingsDataStore.kt
            </div>
          </div>
          <button
            type="button"
            onClick={() => onUpdateSettings({ ...settings, darkTheme: !settings.darkTheme })}
            className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer transition-colors ${
              settings.darkTheme
                ? 'bg-[#2563EB] text-white'
                : 'bg-[#F7F8FA] text-[#17191D] border border-[rgba(20,30,50,0.09)]'
            }`}
          >
            {settings.darkTheme ? 'Dark Active' : 'White Default'}
          </button>
        </div>
      </div>

      {/* Overlay HUD Preferences */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-5 shadow-2xs">
        <div>
          <h2 className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Overlay HUD Preferences
          </h2>
          <p className="text-xs text-[#777E89] dark:text-[#94A3B8] mt-1">
            Controls the translucent floating HUD layout preview and Android SettingsDataStore defaults.
          </p>
        </div>

        <div className="flex items-center justify-between py-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <div>
            <div className="text-sm text-[#17191D] dark:text-[#F1F5F9]">
              Enable Floating Overlay During Capture
            </div>
            <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">
              Requests SYSTEM_ALERT_WINDOW only when toggled on in Android
            </div>
          </div>
          <button
            type="button"
            onClick={() =>
              onUpdateSettings({ ...settings, overlayEnabled: !settings.overlayEnabled })
            }
            className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
              settings.overlayEnabled
                ? 'bg-[#2563EB] text-white'
                : 'bg-[#F7F8FA] dark:bg-[#0E1116] text-[#777E89] border border-[rgba(20,30,50,0.08)] dark:border-white/10'
            }`}
          >
            {settings.overlayEnabled ? 'Enabled' : 'Disabled'}
          </button>
        </div>

        <div className="space-y-2 pt-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <div className="flex justify-between text-xs">
            <span className="text-[#17191D] dark:text-[#F1F5F9]">Overlay Opacity</span>
            <span className="font-mono tabular-nums text-[#2563EB]">
              {Math.round(settings.overlayOpacity * 100)}%
            </span>
          </div>
          <input
            type="range"
            min={0.35}
            max={1}
            step={0.05}
            value={settings.overlayOpacity}
            onChange={(e) =>
              onUpdateSettings({ ...settings, overlayOpacity: Number(e.target.value) })
            }
            className="w-full accent-[#2563EB]"
          />
        </div>

        <div className="space-y-2 pt-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <div className="flex justify-between text-xs">
            <span className="text-[#17191D] dark:text-[#F1F5F9]">Overlay Scale</span>
            <span className="font-mono tabular-nums text-[#2563EB]">
              {settings.overlayScale.toFixed(2)}x
            </span>
          </div>
          <input
            type="range"
            min={0.75}
            max={1.25}
            step={0.05}
            value={settings.overlayScale}
            onChange={(e) =>
              onUpdateSettings({ ...settings, overlayScale: Number(e.target.value) })
            }
            className="w-full accent-[#2563EB]"
          />
        </div>
      </div>

      {/* Capture Diagnostics */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-4 shadow-2xs">
        <div className="flex items-center gap-2 text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">
          <Activity className="w-4 h-4 text-[#2563EB]" />
          Capture Diagnostics
        </div>

        {diag ? (
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs font-mono tabular-nums">
            <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116]">
              <div className="font-sans text-[#777E89]">VPN Health</div>
              <div className="mt-1 text-[#16A36A] font-semibold">{diag.vpnStatus}</div>
            </div>
            <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116]">
              <div className="font-sans text-[#777E89]">Packets Parsed</div>
              <div className="mt-1 text-[#17191D] dark:text-[#F1F5F9]">
                {diag.parsedPacketCount}/{diag.packetCount}
              </div>
            </div>
            <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116]">
              <div className="font-sans text-[#777E89]">Dropped / Dupes</div>
              <div className="mt-1 text-[#17191D] dark:text-[#F1F5F9]">
                {diag.droppedPackets} / {diag.duplicateEventsPrevented}
              </div>
            </div>
            <div className="p-3 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116]">
              <div className="font-sans text-[#777E89]">Last Capture</div>
              <div className="mt-1 text-[#17191D] dark:text-[#F1F5F9]">
                {diag.lastCaptureTimestamp ? formatDateTime(diag.lastCaptureTimestamp) : 'N/A'}
              </div>
            </div>
          </div>
        ) : (
          <p className="text-xs text-[#777E89] dark:text-[#94A3B8]">
            Load a session or test fixture to view capture diagnostics counters.
          </p>
        )}
      </div>

      {/* Storage & Export Defaults */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-5 shadow-2xs">
        <h2 className="text-base font-semibold text-[#17191D] dark:text-[#F1F5F9]">
          Storage & Export Defaults
        </h2>

        <div className="flex items-center justify-between py-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <div>
            <div className="text-sm text-[#17191D] dark:text-[#F1F5F9]">
              Auto-Save Imported Sessions Locally
            </div>
            <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">
              Persists imported JSON/CSV sessions in browser localStorage only
            </div>
          </div>
          <button
            type="button"
            onClick={() =>
              onUpdateSettings({ ...settings, autoSaveSessions: !settings.autoSaveSessions })
            }
            className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
              settings.autoSaveSessions
                ? 'bg-[#2563EB] text-white'
                : 'bg-[#F7F8FA] dark:bg-[#0E1116] text-[#777E89] border border-[rgba(20,30,50,0.08)] dark:border-white/10'
            }`}
          >
            {settings.autoSaveSessions ? 'On' : 'Off'}
          </button>
        </div>

        <div className="flex items-center justify-between py-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <div className="text-sm text-[#17191D] dark:text-[#F1F5F9]">Preferred Export Format</div>
          <div className="flex items-center gap-2">
            {(['JSON', 'CSV'] as const).map((fmt) => (
              <button
                key={fmt}
                type="button"
                onClick={() => onUpdateSettings({ ...settings, defaultExportFormat: fmt })}
                className={`px-3 py-1.5 rounded-xl text-xs font-medium border cursor-pointer ${
                  settings.defaultExportFormat === fmt
                    ? 'bg-[#2563EB]/10 border-[#2563EB] text-[#2563EB]'
                    : 'bg-[#F7F8FA] dark:bg-[#0E1116] border-[rgba(20,30,50,0.08)] dark:border-white/10 text-[#777E89]'
                }`}
              >
                {fmt}
              </button>
            ))}
          </div>
        </div>

        <div className="pt-2 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10 flex items-center justify-between gap-4">
          <div className="text-xs text-[#777E89] dark:text-[#94A3B8]">
            {sessions.length} {sessions.length === 1 ? 'session' : 'sessions'} stored locally in this browser.
          </div>
          <ActionButton
            variant="danger"
            onClick={onClearAllSessions}
            disabled={sessions.length === 0}
          >
            <Trash2 className="w-3.5 h-3.5" />
            Clear Local History
          </ActionButton>
        </div>
      </div>

      {/* Security & Privacy Boundary */}
      <div className="bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-6 space-y-3 shadow-2xs">
        <div className="flex items-center gap-2 text-sm font-semibold text-[#17191D] dark:text-[#F1F5F9]">
          <ShieldAlert className="w-4 h-4 text-[#16A36A]" />
          Security & Privacy Boundary
        </div>
        <p className="text-xs text-[#777E89] dark:text-[#94A3B8] leading-relaxed">
          FF Network Analyzer is strictly a non-root network metadata observer. It never installs
          custom TLS root certificates, never bypasses certificate pinning, and never attempts to
          decrypt protected HTTPS/game payloads or extract authentication tokens.
        </p>
        <div className="text-xs font-mono text-[#A0A6AF]">
          Android Target SDK 35 · Min SDK 29 (Android 10+) · Room v3
        </div>
      </div>
    </div>
  );
}
