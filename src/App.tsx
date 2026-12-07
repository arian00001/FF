import { useEffect, useState } from 'react';
import {
  Activity,
  BarChart3,
  Code2,
  Compass,
  Download,
  History,
  Home,
  Settings as SettingsIcon,
} from 'lucide-react';
import { AnalyticsView } from './components/AnalyticsView';
import { AndroidSourceView } from './components/AndroidSourceView';
import { BrandLogo } from './components/BrandLogo';
import { DashboardView } from './components/DashboardView';
import { ExplorerView } from './components/ExplorerView';
import { LiveMonitorView } from './components/LiveMonitorView';
import { SessionsView } from './components/SessionsView';
import { SettingsView } from './components/SettingsView';
import { createIllustrativeTestFixture, parseImportedSessionFile } from './data/testFixture';
import {
  AndroidProjectTree,
  SessionRecord,
  WatchlistItem,
  WorkbenchSettings,
} from './types/analyzer';

type NavTab = 'home' | 'live' | 'explore' | 'history' | 'analytics' | 'source' | 'settings';

const STORAGE_SESSIONS_KEY = 'ff_analyzer_sessions_v1';
const STORAGE_SETTINGS_KEY = 'ff_analyzer_settings_v2';
const STORAGE_WATCHLIST_KEY = 'ff_analyzer_watchlist_v1';

const DEFAULT_SETTINGS: WorkbenchSettings = {
  darkTheme: false, // White Minimalism default
  overlayEnabled: true,
  overlayOpacity: 0.88,
  overlayScale: 1.0,
  autoSaveSessions: true,
  defaultExportFormat: 'JSON',
};

const NAV_ITEMS: { id: NavTab; label: string; icon: typeof Home }[] = [
  { id: 'home', label: 'Home', icon: Home },
  { id: 'live', label: 'Live', icon: Activity },
  { id: 'explore', label: 'Explore', icon: Compass },
  { id: 'history', label: 'History', icon: History },
  { id: 'analytics', label: 'Analytics', icon: BarChart3 },
  { id: 'source', label: 'Android Source', icon: Code2 },
  { id: 'settings', label: 'Settings', icon: SettingsIcon },
];

export default function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('home');
  const [sessions, setSessions] = useState<SessionRecord[]>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_SESSIONS_KEY);
      return saved ? (JSON.parse(saved) as SessionRecord[]) : [];
    } catch {
      return [];
    }
  });
  const [activeSessionId, setActiveSessionId] = useState<string | null>(() => {
    return sessions[0]?.sessionId ?? null;
  });
  const [watchlist, setWatchlist] = useState<WatchlistItem[]>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_WATCHLIST_KEY);
      return saved ? (JSON.parse(saved) as WatchlistItem[]) : [];
    } catch {
      return [];
    }
  });
  const [settings, setSettings] = useState<WorkbenchSettings>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_SETTINGS_KEY);
      return saved ? { ...DEFAULT_SETTINGS, ...JSON.parse(saved) } : DEFAULT_SETTINGS;
    } catch {
      return DEFAULT_SETTINGS;
    }
  });
  const [projectTree, setProjectTree] = useState<AndroidProjectTree | null>(null);
  const [importError, setImportError] = useState<string | null>(null);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', settings.darkTheme);
  }, [settings.darkTheme]);

  useEffect(() => {
    fetch('/api/android-project/tree')
      .then((res) => res.json())
      .then((data: AndroidProjectTree) => setProjectTree(data))
      .catch(() => {
        // Keep null gracefully if offline
      });
  }, []);

  useEffect(() => {
    if (!settings.autoSaveSessions) return;
    try {
      localStorage.setItem(STORAGE_SESSIONS_KEY, JSON.stringify(sessions));
    } catch {
      // Ignore storage quota errors
    }
  }, [sessions, settings.autoSaveSessions]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_WATCHLIST_KEY, JSON.stringify(watchlist));
    } catch {
      // Ignore storage quota errors
    }
  }, [watchlist]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_SETTINGS_KEY, JSON.stringify(settings));
    } catch {
      // Ignore storage quota errors
    }
  }, [settings]);

  const activeSession =
    sessions.find((s) => s.sessionId === activeSessionId) ?? sessions[0] ?? null;

  const handleImportFiles = async (fileList: FileList) => {
    setImportError(null);
    const imported: SessionRecord[] = [];
    for (const file of Array.from(fileList)) {
      try {
        const text = await file.text();
        const parsed = parseImportedSessionFile(file.name, text);
        imported.push(parsed);
      } catch (err) {
        setImportError(err instanceof Error ? err.message : `Failed to parse ${file.name}.`);
      }
    }
    if (imported.length > 0) {
      setSessions((prev) => {
        const existingIds = new Set(imported.map((i) => i.sessionId));
        return [...imported, ...prev.filter((p) => !existingIds.has(p.sessionId))];
      });
      setActiveSessionId(imported[0].sessionId);
      setActiveTab('explore');
    }
  };

  const handleLoadTestFixture = () => {
    setImportError(null);
    const fixture = createIllustrativeTestFixture();
    setSessions((prev) => [
      fixture,
      ...prev.filter((s) => s.sessionId !== fixture.sessionId),
    ]);
    setActiveSessionId(fixture.sessionId);
    setActiveTab('explore');
  };

  const handleAddBookmark = (sessionId: string, label: string, note: string) => {
    const now = Date.now();
    setSessions((prev) =>
      prev.map((s) =>
        s.sessionId === sessionId
          ? {
              ...s,
              bookmarks: [
                ...s.bookmarks,
                {
                  id: `bm-${now}`,
                  timestamp: new Date(now).toISOString(),
                  timestampMs: now,
                  label,
                  note,
                },
              ],
            }
          : s
      )
    );
  };

  const handleToggleWatchlist = (itemType: 'DOMAIN' | 'IP', value: string) => {
    setWatchlist((prev) => {
      const exists = prev.some((w) => w.itemType === itemType && w.value === value);
      if (exists) {
        return prev.filter((w) => !(w.itemType === itemType && w.value === value));
      }
      return [
        { id: `wl-${Date.now()}`, itemType, value, createdAtMs: Date.now() },
        ...prev,
      ];
    });
  };

  const handleRenameSession = (sessionId: string, newName: string) => {
    setSessions((prev) =>
      prev.map((s) => (s.sessionId === sessionId ? { ...s, sessionName: newName } : s))
    );
  };

  const handleDeleteSession = (sessionId: string) => {
    setSessions((prev) => prev.filter((s) => s.sessionId !== sessionId));
    if (activeSessionId === sessionId) {
      setActiveSessionId(null);
    }
  };

  const handleClearAllSessions = () => {
    setSessions([]);
    setActiveSessionId(null);
    localStorage.removeItem(STORAGE_SESSIONS_KEY);
  };

  const activeNavTitle = NAV_ITEMS.find((n) => n.id === activeTab)?.label ?? 'Home';

  return (
    <div className="min-h-screen bg-[#F7F8FA] dark:bg-[#0E1116] text-[#17191D] dark:text-[#F1F5F9] flex flex-col lg:flex-row transition-colors">
      {/* Sidebar Navigation */}
      <aside className="lg:w-64 lg:shrink-0 bg-white/80 dark:bg-[#151922]/85 backdrop-blur-md border-b lg:border-b-0 lg:border-r border-[rgba(20,30,50,0.07)] dark:border-white/10 flex flex-col">
        <div className="h-16 px-5 flex items-center gap-3 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
          <BrandLogo className="w-7 h-7 shrink-0" />
          <span className="font-display font-semibold text-base tracking-tight text-[#17191D] dark:text-[#F1F5F9] whitespace-nowrap">
            FF Network Analyzer
          </span>
        </div>

        <nav className="p-3 flex lg:flex-col gap-1 overflow-x-auto">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                className={`flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  active
                    ? 'bg-[#2563EB]/10 text-[#2563EB]'
                    : 'text-[#777E89] dark:text-[#94A3B8] hover:text-[#17191D] dark:hover:text-white hover:bg-[#F7F8FA] dark:hover:bg-white/5'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </nav>

        <div className="mt-auto hidden lg:block p-4 border-t border-[rgba(20,30,50,0.07)] dark:border-white/10 text-xs text-[#777E89] dark:text-[#94A3B8] space-y-1">
          <div className="text-[#17191D] dark:text-[#F1F5F9] font-medium">
            Android 10+ Non-Root
          </div>
          <div>VpnService · Compose · Room v3</div>
        </div>
      </aside>

      {/* Main Content Area */}
      <div className="flex-1 min-w-0 flex flex-col">
        <header className="h-16 px-6 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 bg-white/75 dark:bg-[#151922]/80 backdrop-blur-md flex items-center justify-between gap-8 sticky top-0 z-20">
          <div className="text-sm font-medium text-[#777E89] dark:text-[#94A3B8] whitespace-nowrap truncate">
            FF Network Analyzer /{' '}
            <span className="text-[#17191D] dark:text-[#F1F5F9]">{activeNavTitle}</span>
          </div>

          <a
            href="/api/android-project/download"
            download="ff-network-analyzer-android.zip"
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold transition-colors whitespace-nowrap shrink-0"
          >
            <Download className="w-3.5 h-3.5" />
            Download Android Project
          </a>
        </header>

        <main className="flex-1 p-6 max-w-7xl w-full mx-auto space-y-6">
          {importError && (
            <div className="bg-[#DC5252]/10 border border-[#DC5252]/30 rounded-xl px-4 py-3 text-xs text-[#DC5252] flex items-center justify-between">
              <span>{importError}</span>
              <button
                type="button"
                onClick={() => setImportError(null)}
                className="underline cursor-pointer"
              >
                Dismiss
              </button>
            </div>
          )}

          {activeTab === 'home' && (
            <DashboardView
              sessions={sessions}
              activeSession={activeSession}
              projectTree={projectTree}
              settings={settings}
              onImportFiles={handleImportFiles}
              onLoadTestFixture={handleLoadTestFixture}
              onOpenSessionInExplorer={(sid) => {
                setActiveSessionId(sid);
                setActiveTab('explore');
              }}
              onNavigateTab={setActiveTab}
            />
          )}

          {activeTab === 'live' && (
            <LiveMonitorView
              session={activeSession}
              onAddBookmark={handleAddBookmark}
              onLoadTestFixture={handleLoadTestFixture}
              onOpenExplorer={() => setActiveTab('explore')}
            />
          )}

          {activeTab === 'explore' && (
            <ExplorerView
              session={activeSession}
              watchlist={watchlist}
              onToggleWatchlist={handleToggleWatchlist}
              onAddBookmark={handleAddBookmark}
              onLoadTestFixture={handleLoadTestFixture}
            />
          )}

          {activeTab === 'history' && (
            <SessionsView
              sessions={sessions}
              onInspectSession={(sid) => {
                setActiveSessionId(sid);
                setActiveTab('explore');
              }}
              onRenameSession={handleRenameSession}
              onDeleteSession={handleDeleteSession}
            />
          )}

          {activeTab === 'analytics' && (
            <AnalyticsView
              session={activeSession}
              onLoadTestFixture={handleLoadTestFixture}
            />
          )}

          {activeTab === 'source' && <AndroidSourceView projectTree={projectTree} />}

          {activeTab === 'settings' && (
            <SettingsView
              settings={settings}
              sessions={sessions}
              activeSession={activeSession}
              onUpdateSettings={setSettings}
              onClearAllSessions={handleClearAllSessions}
            />
          )}
        </main>
      </div>
    </div>
  );
}
