/**
 * Loads all real Gradle, Java, Mixin, GitHub Actions, and documentation files
 * directly from the workspace via Vite's eager raw glob so the Source Explorer
 * and ZIP exporter always reflect the exact repository state on disk.
 */

export type ProjectModuleGroup = 'root' | 'common' | 'server' | 'client' | 'ci';

export interface ProjectFileEntry {
  path: string;
  module: ProjectModuleGroup;
  language: string;
  content: string;
  lineCount: number;
  byteSize: number;
}

const rootFiles = import.meta.glob<string>(
  [
    '/build.gradle',
    '/settings.gradle',
    '/gradle.properties',
    '/install.sh',
    '/gradlew',
    '/gradlew.bat',
    '/gradle/wrapper/gradle-wrapper.properties',
    '/README.md',
  ],
  { query: '?raw', import: 'default', eager: true }
);

const ciFiles = import.meta.glob<string>('/.github/workflows/*.yml', {
  query: '?raw',
  import: 'default',
  eager: true,
});

const commonFiles = import.meta.glob<string>('/common/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
});

const serverFiles = import.meta.glob<string>('/server/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
});

const clientFiles = import.meta.glob<string>('/client/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
});

function detectLanguage(filePath: string): string {
  if (filePath.endsWith('.java')) return 'Java';
  if (filePath.endsWith('.gradle')) return 'Gradle';
  if (filePath.endsWith('.json')) return 'JSON';
  if (filePath.endsWith('.yml') || filePath.endsWith('.yaml')) return 'YAML';
  if (filePath.endsWith('.sh')) return 'Shell';
  if (filePath.endsWith('.bat')) return 'Batch';
  if (filePath.endsWith('.md')) return 'Markdown';
  if (filePath.endsWith('.properties')) return 'Properties';
  return 'Text';
}

function normalizeEntries(
  globMap: Record<string, string>,
  module: ProjectModuleGroup
): ProjectFileEntry[] {
  const encoder = new TextEncoder();
  return Object.entries(globMap)
    .map(([rawPath, content]) => {
      const cleanPath = rawPath.replace(/^\/+/, '');
      return {
        path: cleanPath,
        module,
        language: detectLanguage(cleanPath),
        content,
        lineCount: content.split('\n').length,
        byteSize: encoder.encode(content).length,
      };
    })
    .sort((a, b) => a.path.localeCompare(b.path));
}

export const ALL_PROJECT_FILES: ProjectFileEntry[] = [
  ...normalizeEntries(ciFiles, 'ci'),
  ...normalizeEntries(rootFiles, 'root'),
  ...normalizeEntries(commonFiles, 'common'),
  ...normalizeEntries(serverFiles, 'server'),
  ...normalizeEntries(clientFiles, 'client'),
];

export const MODULE_LABELS: Record<ProjectModuleGroup, string> = {
  all: 'Tất cả',
  root: 'Gradle & Tài liệu',
  ci: 'GitHub Actions',
  common: 'common (Giao thức & PNG)',
  server: 'server (-server.jar)',
  client: 'client (-client.jar)',
} as Record<string, string> as Record<ProjectModuleGroup, string>;
