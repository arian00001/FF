import express from 'express';
import fs from 'fs';
import path from 'path';
import JSZip from 'jszip';
import { createServer as createViteServer } from 'vite';

const PORT = 3000;
const ROOT_DIR = process.cwd();
const ANDROID_PROJECT_DIR = path.resolve(ROOT_DIR, 'android-project');

interface ProjectFileEntry {
  path: string;
  name: string;
  sizeBytes: number;
  language: string;
}

function detectLanguage(filePath: string): string {
  if (filePath.endsWith('.kt') || filePath.endsWith('.kts')) return 'kotlin';
  if (filePath.endsWith('.xml')) return 'xml';
  if (filePath.endsWith('.toml')) return 'toml';
  if (filePath.endsWith('.yml') || filePath.endsWith('.yaml')) return 'yaml';
  if (filePath.endsWith('.md')) return 'markdown';
  if (filePath.endsWith('gradlew') || filePath.endsWith('.sh')) return 'shell';
  if (filePath.endsWith('.properties') || filePath.endsWith('.pro')) return 'properties';
  return 'text';
}

const WORKFLOW_REL_PATH = '.github/workflows/android-build.yml';
const WORKFLOW_ABS_PATH = path.resolve(ROOT_DIR, WORKFLOW_REL_PATH);

function collectAndroidFiles(dir: string, baseDir: string): ProjectFileEntry[] {
  if (!fs.existsSync(dir)) return [];
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  const results: ProjectFileEntry[] = [];

  for (const entry of entries) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...collectAndroidFiles(fullPath, baseDir));
    } else if (entry.isFile()) {
      const relPath = path.relative(baseDir, fullPath).replace(/\\/g, '/');
      const stat = fs.statSync(fullPath);
      results.push({
        path: relPath,
        name: entry.name,
        sizeBytes: stat.size,
        language: detectLanguage(relPath)
      });
    }
  }

  return results.sort((a, b) => a.path.localeCompare(b.path));
}

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '5mb' }));

  app.get('/api/android-project/tree', (_req, res) => {
    try {
      const files = collectAndroidFiles(ANDROID_PROJECT_DIR, ANDROID_PROJECT_DIR);
      if (fs.existsSync(WORKFLOW_ABS_PATH) && fs.statSync(WORKFLOW_ABS_PATH).isFile()) {
        const stat = fs.statSync(WORKFLOW_ABS_PATH);
        files.unshift({
          path: WORKFLOW_REL_PATH,
          name: 'android-build.yml',
          sizeBytes: stat.size,
          language: 'yaml'
        });
      }
      const totalBytes = files.reduce((sum, f) => sum + f.sizeBytes, 0);
      res.json({
        projectName: 'FFNetworkAnalyzer',
        fileCount: files.length,
        totalBytes,
        files
      });
    } catch (err) {
      res.status(500).json({ error: 'Unable to list Android Studio project files.' });
    }
  });

  app.get('/api/android-project/file', (req, res) => {
    const requestedPath = typeof req.query.path === 'string' ? req.query.path : '';
    if (!requestedPath) {
      res.status(400).json({ error: 'Missing path parameter.' });
      return;
    }

    if (requestedPath === WORKFLOW_REL_PATH && fs.existsSync(WORKFLOW_ABS_PATH)) {
      const content = fs.readFileSync(WORKFLOW_ABS_PATH, 'utf8');
      res.json({
        path: requestedPath,
        language: 'yaml',
        content
      });
      return;
    }

    const resolved = path.resolve(ANDROID_PROJECT_DIR, requestedPath);
    if (!resolved.startsWith(ANDROID_PROJECT_DIR + path.sep)) {
      res.status(403).json({ error: 'Invalid file path.' });
      return;
    }

    if (!fs.existsSync(resolved) || !fs.statSync(resolved).isFile()) {
      res.status(404).json({ error: 'File not found.' });
      return;
    }

    const content = fs.readFileSync(resolved, 'utf8');
    res.json({
      path: requestedPath,
      language: detectLanguage(requestedPath),
      content
    });
  });

  app.get('/api/android-project/download', async (_req, res) => {
    try {
      const files = collectAndroidFiles(ANDROID_PROJECT_DIR, ANDROID_PROJECT_DIR);
      const zip = new JSZip();
      const rootFolder = zip.folder('FFNetworkAnalyzer');

      for (const file of files) {
        const fullPath = path.join(ANDROID_PROJECT_DIR, file.path);
        const content = fs.readFileSync(fullPath);
        rootFolder?.file(file.path, content);
      }

      if (fs.existsSync(WORKFLOW_ABS_PATH) && fs.statSync(WORKFLOW_ABS_PATH).isFile()) {
        rootFolder?.file(WORKFLOW_REL_PATH, fs.readFileSync(WORKFLOW_ABS_PATH));
      }

      const buffer = await zip.generateAsync({
        type: 'nodebuffer',
        compression: 'DEFLATE',
        compressionOptions: { level: 6 }
      });

      res.setHeader('Content-Type', 'application/zip');
      res.setHeader('Content-Disposition', 'attachment; filename="ff-network-analyzer-android.zip"');
      res.setHeader('Content-Length', buffer.length.toString());
      res.send(buffer);
    } catch (err) {
      res.status(500).json({ error: 'Failed to package Android Studio project archive.' });
    }
  });

  const isProd = process.env.NODE_ENV === 'production' && fs.existsSync(path.resolve(ROOT_DIR, 'dist'));

  if (isProd) {
    const distDir = path.resolve(ROOT_DIR, 'dist');
    app.use(express.static(distDir));
    app.get('/{*splat}', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa'
    });
    app.use(vite.middlewares);
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`FF Network Analyzer workbench listening on http://localhost:${PORT}`);
  });
}

startServer();
