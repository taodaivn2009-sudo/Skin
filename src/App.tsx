import { useState } from 'react';
import { Download } from 'lucide-react';
import { OverviewSection } from './components/OverviewSection';
import { SourceExplorer } from './components/SourceExplorer';
import { SkinConverterLab } from './components/SkinConverterLab';
import { ProtocolConfigStudio } from './components/ProtocolConfigStudio';
import { ALL_PROJECT_FILES } from './lib/projectFiles';
import { buildZipArchive } from './lib/zipBuilder';

type WorkspaceTab = 'overview' | 'source' | 'converter' | 'protocol';

const NAV_TABS: { id: WorkspaceTab; label: string }[] = [
  { id: 'overview', label: 'Tổng quan' },
  { id: 'source', label: 'Mã nguồn' },
  { id: 'converter', label: 'Bộ chuyển đổi Skin' },
  { id: 'protocol', label: 'Giao thức & Config' },
];

export default function App() {
  const [activeTab, setActiveTab] = useState<WorkspaceTab>('overview');
  const [selectedFilePath, setSelectedFilePath] = useState<string>(
    'common/src/main/java/com/btwskins/common/SkinConverter.java'
  );
  const [exportStatus, setExportStatus] = useState<string | null>(null);

  const handleDownloadProjectZip = () => {
    const entries = ALL_PROJECT_FILES.map((file) => ({
      path: `btw-skinsrestorer/${file.path}`,
      content: file.content,
    }));
    const zipBytes = buildZipArchive(entries);
    const blob = new Blob([zipBytes.buffer as ArrayBuffer], { type: 'application/zip' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'btw-skinsrestorer-mc1.6.4-btw3.1.1.zip';
    a.click();
    URL.revokeObjectURL(url);
    setExportStatus(`Đã xuất ${ALL_PROJECT_FILES.length} tệp`);
    setTimeout(() => setExportStatus(null), 2500);
  };

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 flex flex-col">
      <header className="sticky top-0 z-20 bg-white/95 backdrop-blur border-b border-slate-200">
        <div className="max-w-7xl mx-auto px-6 h-16 flex items-center justify-between gap-8">
          <button
            type="button"
            onClick={() => setActiveTab('overview')}
            className="text-lg font-semibold tracking-tight text-slate-900 whitespace-nowrap shrink-0 cursor-pointer"
          >
            BTW SkinsRestorer
          </button>

          <nav aria-label="Điều hướng chính" className="hidden md:flex items-center gap-6 text-sm font-medium">
            {NAV_TABS.map((tab) => {
              const isActive = activeTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setActiveTab(tab.id)}
                  className={`py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    isActive
                      ? 'border-teal-700 text-slate-950'
                      : 'border-transparent text-slate-600 hover:text-slate-950'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </nav>

          <div className="flex items-center gap-3 shrink-0">
            <button
              type="button"
              onClick={handleDownloadProjectZip}
              className="inline-flex items-center gap-2 px-4 py-2 text-xs font-medium text-white bg-teal-700 hover:bg-teal-800 rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              {exportStatus ?? 'Tải dự án (.zip)'}
            </button>
          </div>
        </div>

        <nav
          aria-label="Điều hướng di động"
          className="md:hidden border-t border-slate-100 px-4 py-2 flex items-center gap-2 overflow-x-auto"
        >
          {NAV_TABS.map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setActiveTab(tab.id)}
              className={`px-3 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
                activeTab === tab.id ? 'bg-teal-50 text-teal-800' : 'text-slate-600'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </nav>
      </header>

      <main className="flex-1 max-w-7xl w-full mx-auto px-6 py-8">
        {activeTab === 'overview' && (
          <OverviewSection onNavigate={setActiveTab} onSelectFile={setSelectedFilePath} />
        )}
        {activeTab === 'source' && (
          <SourceExplorer selectedPath={selectedFilePath} onSelectPath={setSelectedFilePath} />
        )}
        {activeTab === 'converter' && <SkinConverterLab />}
        {activeTab === 'protocol' && <ProtocolConfigStudio />}
      </main>

      <footer className="border-t border-slate-200 bg-white">
        <div className="max-w-7xl mx-auto px-6 py-4 flex flex-wrap items-center justify-between gap-4 text-xs text-slate-500">
          <span>BTW SkinsRestorer · Minecraft 1.6.4 · Better Than Wolves CE 3.1.1 (Legacy Fabric)</span>
          <span>Phát hành tự động qua GitHub Actions (.github/workflows/build.yml)</span>
        </div>
      </footer>
    </div>
  );
}
