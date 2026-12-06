import { useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode2, Search } from 'lucide-react';
import { ALL_PROJECT_FILES, ProjectFileEntry, ProjectModuleGroup } from '../lib/projectFiles';

interface SourceExplorerProps {
  selectedPath: string;
  onSelectPath: (path: string) => void;
}

type ModuleFilter = 'all' | ProjectModuleGroup;

const FILTER_OPTIONS: { id: ModuleFilter; label: string }[] = [
  { id: 'all', label: 'Tất cả' },
  { id: 'common', label: 'common' },
  { id: 'server', label: 'server' },
  { id: 'client', label: 'client' },
  { id: 'ci', label: 'GitHub Actions' },
  { id: 'root', label: 'Gradle & Docs' },
];

export function SourceExplorer({ selectedPath, onSelectPath }: SourceExplorerProps) {
  const [moduleFilter, setModuleFilter] = useState<ModuleFilter>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [copiedPath, setCopiedPath] = useState<string | null>(null);

  const filteredFiles = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return ALL_PROJECT_FILES.filter((file) => {
      if (moduleFilter !== 'all' && file.module !== moduleFilter) return false;
      if (!q) return true;
      return file.path.toLowerCase().includes(q) || file.language.toLowerCase().includes(q);
    });
  }, [moduleFilter, searchQuery]);

  const activeFile: ProjectFileEntry | undefined = useMemo(() => {
    return (
      ALL_PROJECT_FILES.find((f) => f.path === selectedPath) ??
      filteredFiles[0] ??
      ALL_PROJECT_FILES[0]
    );
  }, [selectedPath, filteredFiles]);

  const handleCopy = async () => {
    if (!activeFile) return;
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopiedPath(activeFile.path);
      setTimeout(() => setCopiedPath(null), 1600);
    } catch {
      // Fallback ignored in restricted clipboard contexts
    }
  };

  const handleDownloadSingle = () => {
    if (!activeFile) return;
    const blob = new Blob([activeFile.content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = activeFile.path.split('/').pop() || 'file.txt';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-1 p-1 bg-slate-100 rounded-lg overflow-x-auto">
          {FILTER_OPTIONS.map((opt) => (
            <button
              key={opt.id}
              type="button"
              onClick={() => setModuleFilter(opt.id)}
              className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                moduleFilter === opt.id
                  ? 'bg-white text-slate-900 shadow-sm'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>

        <div className="relative w-full sm:w-72">
          <label htmlFor="source-search-input" className="sr-only">
            Tìm kiếm tệp mã nguồn
          </label>
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
          <input
            id="source-search-input"
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Lọc theo tên tệp hoặc đường dẫn..."
            className="w-full pl-9 pr-3 py-2 text-sm bg-white border border-slate-200 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-teal-600/25 focus:border-teal-700"
          />
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <aside
          aria-label="Danh sách tệp dự án"
          className="lg:col-span-4 bg-white border border-slate-200 rounded-xl overflow-hidden"
        >
          <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between text-xs text-slate-500">
            <span className="font-medium text-slate-700">Cây thư mục dự án</span>
            <span className="font-mono tabular-nums">{filteredFiles.length} tệp</span>
          </div>

          {filteredFiles.length === 0 ? (
            <div className="p-6 text-center space-y-2">
              <p className="text-sm text-slate-600">Không tìm thấy tệp phù hợp với từ khóa.</p>
              <button
                type="button"
                onClick={() => {
                  setSearchQuery('');
                  setModuleFilter('all');
                }}
                className="text-xs font-medium text-teal-700 hover:underline"
              >
                Đặt lại bộ lọc
              </button>
            </div>
          ) : (
            <ul className="divide-y divide-slate-100 max-h-[620px] overflow-y-auto">
              {filteredFiles.map((file) => {
                const isSelected = activeFile?.path === file.path;
                const segments = file.path.split('/');
                const fileName = segments[segments.length - 1];
                const dirPath = segments.slice(0, -1).join('/');
                return (
                  <li key={file.path}>
                    <button
                      type="button"
                      onClick={() => onSelectPath(file.path)}
                      className={`w-full text-left px-4 py-2.5 transition-colors flex items-start gap-2.5 ${
                        isSelected ? 'bg-teal-50/70 text-teal-950' : 'hover:bg-slate-50 text-slate-700'
                      }`}
                    >
                      <FileCode2
                        className={`w-4 h-4 mt-0.5 shrink-0 ${
                          isSelected ? 'text-teal-700' : 'text-slate-400'
                        }`}
                      />
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-mono font-medium truncate">{fileName}</span>
                          <span className="text-[11px] text-slate-400 font-mono tabular-nums shrink-0">
                            {file.lineCount}L
                          </span>
                        </div>
                        {dirPath && (
                          <p className="text-[11px] text-slate-500 font-mono truncate mt-0.5">{dirPath}</p>
                        )}
                      </div>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </aside>

        <section
          aria-label="Trình xem mã nguồn"
          className="lg:col-span-8 bg-white border border-slate-200 rounded-xl overflow-hidden"
        >
          {activeFile && (
            <>
              <div className="px-5 py-3 border-b border-slate-200 flex flex-wrap items-center justify-between gap-3 bg-slate-50/70">
                <div className="min-w-0">
                  <p className="text-sm font-mono font-medium text-slate-900 truncate">{activeFile.path}</p>
                  <p className="text-xs text-slate-500 mt-0.5 font-mono tabular-nums">
                    {activeFile.language} · {activeFile.lineCount} dòng · {activeFile.byteSize.toLocaleString('en-US')} bytes
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={handleCopy}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-100 rounded-md transition-colors whitespace-nowrap"
                  >
                    {copiedPath === activeFile.path ? (
                      <>
                        <Check className="w-3.5 h-3.5 text-emerald-600" />
                        Đã sao chép
                      </>
                    ) : (
                      <>
                        <Copy className="w-3.5 h-3.5" />
                        Sao chép
                      </>
                    )}
                  </button>
                  <button
                    type="button"
                    onClick={handleDownloadSingle}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-100 rounded-md transition-colors whitespace-nowrap"
                  >
                    <Download className="w-3.5 h-3.5" />
                    Tải tệp
                  </button>
                </div>
              </div>

              <div className="max-h-[620px] overflow-auto bg-slate-950 text-slate-100 p-4">
                <pre className="text-xs font-mono leading-relaxed">
                  {activeFile.content.split('\n').map((line, index) => (
                    <div key={index} className="flex">
                      <span className="select-none w-10 pr-3 text-right text-slate-500 tabular-nums shrink-0">
                        {index + 1}
                      </span>
                      <code className="whitespace-pre">{line}</code>
                    </div>
                  ))}
                </pre>
              </div>
            </>
          )}
        </section>
      </div>
    </div>
  );
}
