import { useEffect, useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode, Search } from 'lucide-react';
import { AndroidProjectTree } from '../types/analyzer';
import { formatBytes } from '../utils/formatters';

interface AndroidSourceViewProps {
  projectTree: AndroidProjectTree | null;
}

export function AndroidSourceView({ projectTree }: AndroidSourceViewProps) {
  const [search, setSearch] = useState('');
  const [selectedPath, setSelectedPath] = useState<string>(
    'app/src/main/java/com/ffanalyzer/network/NetworkMonitorService.kt'
  );
  const [fileContent, setFileContent] = useState<string>('');
  const [isLoadingFile, setIsLoadingFile] = useState<boolean>(false);
  const [copied, setCopied] = useState(false);

  const filteredFiles = useMemo(() => {
    if (!projectTree) return [];
    const q = search.trim().toLowerCase();
    if (!q) return projectTree.files;
    return projectTree.files.filter(
      (f) => f.path.toLowerCase().includes(q) || f.name.toLowerCase().includes(q)
    );
  }, [projectTree, search]);

  useEffect(() => {
    if (!selectedPath) return;
    let cancelled = false;
    setIsLoadingFile(true);
    fetch(`/api/android-project/file?path=${encodeURIComponent(selectedPath)}`)
      .then((res) => res.json())
      .then((data) => {
        if (!cancelled) {
          setFileContent(typeof data.content === 'string' ? data.content : '// Unable to load file.');
          setIsLoadingFile(false);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setFileContent('// Failed to fetch file from local workbench server.');
          setIsLoadingFile(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selectedPath]);

  const handleCopy = async () => {
    if (!fileContent) return;
    await navigator.clipboard.writeText(fileContent);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div className="space-y-6">
      <div className="bg-white/75 dark:bg-[#1A202C]/75 backdrop-blur-md border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl p-5 flex flex-col md:flex-row md:items-center justify-between gap-4 shadow-sm">
        <div>
          <h2 className="text-lg font-semibold text-[#17191D] dark:text-[#F1F5F9]">
            Android Studio Project Source ({projectTree?.fileCount ?? 0} files)
          </h2>
          <p className="text-xs text-[#777E89] dark:text-[#94A3B8] mt-1">
            Full Kotlin, Jetpack Compose, Room v3, VpnService, and Gradle build files ready for Android Studio &{' '}
            <span className="font-mono text-[#17191D] dark:text-[#F1F5F9]">./gradlew assembleDebug</span>.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setSelectedPath('.github/workflows/android-build.yml')}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-white dark:bg-[#151922] hover:bg-[#F7F8FA] dark:hover:bg-white/5 border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs font-medium text-[#17191D] dark:text-[#F1F5F9] transition-colors whitespace-nowrap cursor-pointer"
          >
            <FileCode className="w-3.5 h-3.5 text-[#2563EB]" />
            View CI/CD Workflow
          </button>
          <a
            href="/api/android-project/download"
            download="ff-network-analyzer-android.zip"
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold transition-colors whitespace-nowrap"
          >
            <Download className="w-3.5 h-3.5" />
            Download Project ZIP
          </a>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <div className="lg:col-span-4 bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl overflow-hidden shadow-2xs">
          <div className="p-3 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10">
            <div className="relative">
              <Search className="w-3.5 h-3.5 text-[#A0A6AF] absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Filter Kotlin / Gradle files..."
                className="w-full pl-8 pr-3 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#17191D] dark:text-[#F1F5F9] placeholder-[#A0A6AF] focus:outline-none focus:border-[#2563EB]"
              />
            </div>
          </div>

          <div className="max-h-[580px] overflow-y-auto divide-y divide-[rgba(20,30,50,0.06)] dark:divide-white/5">
            {filteredFiles.map((file) => {
              const active = file.path === selectedPath;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`w-full text-left px-3 py-2.5 flex items-center justify-between gap-2 transition-colors cursor-pointer ${
                    active
                      ? 'bg-[#2563EB]/8 text-[#2563EB]'
                      : 'hover:bg-[#F7F8FA] dark:hover:bg-white/5 text-[#17191D] dark:text-[#F1F5F9]'
                  }`}
                >
                  <div className="min-w-0">
                    <div className="text-xs font-medium truncate flex items-center gap-1.5">
                      <FileCode className="w-3.5 h-3.5 shrink-0 opacity-75" />
                      <span className="truncate">{file.name}</span>
                    </div>
                    <div className="text-[10px] font-mono text-[#777E89] dark:text-[#94A3B8] truncate pl-5">
                      {file.path}
                    </div>
                  </div>
                  <span className="text-[10px] font-mono tabular-nums text-[#777E89] shrink-0">
                    {formatBytes(file.sizeBytes)}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="lg:col-span-8 bg-white dark:bg-[#151922] border border-[rgba(20,30,50,0.07)] dark:border-white/10 rounded-2xl overflow-hidden shadow-2xs">
          <div className="px-4 py-3 border-b border-[rgba(20,30,50,0.07)] dark:border-white/10 flex items-center justify-between gap-4">
            <span className="text-xs font-mono text-[#17191D] dark:text-[#F1F5F9] truncate">
              {selectedPath}
            </span>
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#F7F8FA] dark:bg-[#0E1116] hover:bg-[#ECEFF4] dark:hover:bg-white/5 border border-[rgba(20,30,50,0.08)] dark:border-white/10 text-xs text-[#17191D] dark:text-[#F1F5F9] whitespace-nowrap shrink-0 cursor-pointer"
            >
              {copied ? (
                <>
                  <Check className="w-3.5 h-3.5 text-[#16A36A]" />
                  Copied
                </>
              ) : (
                <>
                  <Copy className="w-3.5 h-3.5 text-[#777E89]" />
                  Copy
                </>
              )}
            </button>
          </div>

          <div className="max-h-[580px] overflow-auto bg-[#F7F8FA] dark:bg-[#0E1116] p-4">
            {isLoadingFile ? (
              <div className="text-xs font-mono text-[#777E89]">Loading source file...</div>
            ) : (
              <pre className="text-xs font-mono leading-relaxed text-[#17191D] dark:text-[#F1F5F9] whitespace-pre overflow-x-auto">
                <code>{fileContent}</code>
              </pre>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
