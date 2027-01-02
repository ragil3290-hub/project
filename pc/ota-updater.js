'use strict';

const fs = require('fs');
const path = require('path');
const https = require('https');
const crypto = require('crypto');

const CORE_VERSION = 1;
const MAX_REDIRECTS = 5;
const REQUEST_TIMEOUT_MS = 20000;
const MAX_FILE_BYTES = 10 * 1024 * 1024; // 10 MB per static UI file

// Strictly allowlisted static UI files — NEVER include main.js or preload.js
const OTA_FILES = [
  'index.html',
  'styles.css',
  'app.js',
  'sync.js',
  'qr.js',
  'manifest.webmanifest',
  'icon.png',
  'icon-192.png',
  'icon.svg'
];

const REPO_SLUG_REGEX = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
const PC_TAG_REGEX = /^pc-v[0-9A-Za-z._-]+$/;
const SHA256_REGEX = /^[a-f0-9]{64}$/;
const ALLOWED_HOSTS = new Set([
  'github.com',
  'objects.githubusercontent.com',
  'release-assets.githubusercontent.com'
]);

function compareVersions(remote, local) {
  const norm = (v) => String(v || '')
    .trim()
    .replace(/^pc-v/i, '')
    .replace(/^v/i, '')
    .split(/[.\-_]+/)
    .map((n) => parseInt(n, 10) || 0);
  const a = norm(remote);
  const b = norm(local);
  const maxLen = Math.max(a.length, b.length);
  for (let i = 0; i < maxLen; i += 1) {
    const av = a[i] || 0;
    const bv = b[i] || 0;
    if (av !== bv) return av > bv ? 1 : -1;
  }
  return 0;
}

function sha256Buffer(buf) {
  return crypto.createHash('sha256').update(buf).digest('hex');
}

function sha256FileIfExists(filePath) {
  try {
    if (!fs.existsSync(filePath)) return null;
    const buf = fs.readFileSync(filePath);
    return { sha256: sha256Buffer(buf), size: buf.length, buffer: buf };
  } catch (_) {
    return null;
  }
}

function isAllowedGithubUrl(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    return parsed.protocol === 'https:' && ALLOWED_HOSTS.has(parsed.hostname.toLowerCase());
  } catch (_) {
    return false;
  }
}

function fetchHttpsBuffer(url, redirectsLeft = MAX_REDIRECTS) {
  return new Promise((resolve, reject) => {
    if (!isAllowedGithubUrl(url)) {
      reject(new Error(`URL pembaruan tidak diizinkan: ${url}`));
      return;
    }

    const req = https.get(url, {
      headers: {
        'User-Agent': 'NotaServis-PC-OTA/1.0',
        Accept: '*/*'
      }
    }, (res) => {
      const code = res.statusCode || 0;
      if (code >= 300 && code < 400 && res.headers.location) {
        res.resume();
        if (redirectsLeft <= 0) {
          reject(new Error('Terlalu banyak pengalihan (redirect) saat mengunduh dari GitHub.'));
          return;
        }
        const nextUrl = new URL(res.headers.location, url).toString();
        fetchHttpsBuffer(nextUrl, redirectsLeft - 1).then(resolve).catch(reject);
        return;
      }

      if (code < 200 || code >= 300) {
        res.resume();
        reject(new Error(`Gagal mengunduh file dari GitHub (HTTP ${code}).`));
        return;
      }

      const chunks = [];
      let total = 0;
      res.on('data', (chunk) => {
        total += chunk.length;
        if (total > MAX_FILE_BYTES) {
          req.destroy(new Error('Ukuran file pembaruan melebihi batas aman.'));
          return;
        }
        chunks.push(chunk);
      });
      res.on('end', () => resolve(Buffer.concat(chunks)));
      res.on('error', reject);
    });

    req.setTimeout(REQUEST_TIMEOUT_MS, () => {
      req.destroy(new Error('Waktu unduh habis (timeout). Pastikan koneksi internet stabil.'));
    });
    req.on('error', reject);
  });
}

function validateManifest(raw) {
  if (!raw || typeof raw !== 'object') {
    throw new Error('Format pc-update-manifest.json tidak valid.');
  }
  const version = String(raw.version || '').trim().replace(/^pc-v/i, '').replace(/^v/i, '');
  if (!version || !/^\d+(\.\d+)*$/.test(version)) {
    throw new Error('Nomor versi pada manifest tidak valid.');
  }
  const coreVersion = Number(raw.coreVersion);
  if (!Number.isInteger(coreVersion) || coreVersion < 1) {
    throw new Error('coreVersion pada manifest tidak valid.');
  }
  if (!raw.files || typeof raw.files !== 'object') {
    throw new Error('Daftar file pada manifest tidak ditemukan.');
  }

  const normalizedFiles = {};
  for (const name of OTA_FILES) {
    const entry = raw.files[name];
    if (!entry || typeof entry !== 'object') {
      throw new Error(`File wajib "${name}" tidak tercantum di manifest pembaruan.`);
    }
    const sha256 = String(entry.sha256 || '').trim().toLowerCase();
    const size = Number(entry.size || 0);
    if (!SHA256_REGEX.test(sha256)) {
      throw new Error(`Checksum SHA-256 tidak valid untuk file "${name}".`);
    }
    if (!Number.isFinite(size) || size <= 0 || size > MAX_FILE_BYTES) {
      throw new Error(`Ukuran file tidak valid untuk "${name}".`);
    }
    normalizedFiles[name] = { sha256, size };
  }

  return {
    version,
    coreVersion,
    tag: String(raw.tag || '').trim(),
    files: normalizedFiles
  };
}

function readValidOtaManifest(otaDir, bundledVersion) {
  try {
    const manifestPath = path.join(otaDir, 'pc-update-manifest.json');
    if (!fs.existsSync(manifestPath)) return null;
    const raw = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
    const manifest = validateManifest(raw);
    if (manifest.coreVersion !== CORE_VERSION) return null;
    if (compareVersions(manifest.version, bundledVersion) <= 0) return null;

    // Verify every required file exists and matches its SHA-256 hash
    for (const name of OTA_FILES) {
      const target = path.join(otaDir, name);
      const info = sha256FileIfExists(target);
      if (!info || info.sha256 !== manifest.files[name].sha256) {
        return null;
      }
    }
    return manifest;
  } catch (_) {
    return null;
  }
}

function getEffectiveVersionInfo(bundledDir, bundledVersion, otaDir) {
  const ota = otaDir ? readValidOtaManifest(otaDir, bundledVersion) : null;
  return {
    version: ota ? ota.version : bundledVersion,
    bundledVersion,
    coreVersion: CORE_VERSION,
    isOtaActive: !!ota,
    indexPath: ota ? path.join(otaDir, 'index.html') : path.join(bundledDir, 'index.html')
  };
}

function getEffectiveIndexPath(bundledDir, bundledVersion, otaDir) {
  return getEffectiveVersionInfo(bundledDir, bundledVersion, otaDir).indexPath;
}

function removeDirSafe(dirPath) {
  try {
    if (fs.existsSync(dirPath)) {
      fs.rmSync(dirPath, { recursive: true, force: true });
    }
  } catch (_) {}
}

async function applyOtaUpdate({ repo, tag, bundledDir, bundledVersion, otaDir, onProgress }) {
  const cleanRepo = String(repo || '').trim();
  const cleanTag = String(tag || '').trim();
  if (!REPO_SLUG_REGEX.test(cleanRepo)) {
    return { ok: false, message: 'Format repositori GitHub tidak valid.' };
  }
  if (!PC_TAG_REGEX.test(cleanTag)) {
    return { ok: false, message: 'Tag rilis PC tidak valid.' };
  }

  const report = (payload) => {
    if (typeof onProgress === 'function') {
      try { onProgress(payload); } catch (_) {}
    }
  };

  const baseDownloadUrl = `https://github.com/${cleanRepo}/releases/download/${encodeURIComponent(cleanTag)}`;
  const stagingDir = `${otaDir}-staging`;
  const backupDir = `${otaDir}-bak`;

  try {
    report({ stage: 'manifest', message: 'Mengunduh daftar file pembaruan...', current: 0, total: OTA_FILES.length });
    const manifestBuf = await fetchHttpsBuffer(`${baseDownloadUrl}/pc-update-manifest.json`);
    const manifestRaw = JSON.parse(manifestBuf.toString('utf8'));
    const manifest = validateManifest(manifestRaw);

    if (manifest.coreVersion > CORE_VERSION) {
      return {
        ok: false,
        requiresFullInstaller: true,
        message: `Pembaruan v${manifest.version} membutuhkan inti aplikasi terbaru. Silakan unduh installer (.exe) satu kali.`
      };
    }

    const currentInfo = getEffectiveVersionInfo(bundledDir, bundledVersion, otaDir);
    if (compareVersions(manifest.version, currentInfo.version) <= 0) {
      return {
        ok: true,
        upToDate: true,
        version: currentInfo.version,
        downloadedCount: 0,
        reusedCount: OTA_FILES.length,
        downloadedBytes: 0,
        message: `Aplikasi sudah berada pada versi terbaru (v${currentInfo.version}).`
      };
    }

    removeDirSafe(stagingDir);
    fs.mkdirSync(stagingDir, { recursive: true });

    let downloadedCount = 0;
    let reusedCount = 0;
    let downloadedBytes = 0;

    for (let i = 0; i < OTA_FILES.length; i += 1) {
      const name = OTA_FILES[i];
      const expected = manifest.files[name];

      // Reuse unchanged file locally from active OTA dir or bundled dir (0 bytes downloaded!)
      const localCandidates = [
        path.join(otaDir, name),
        path.join(bundledDir, name)
      ];
      let matchedBuffer = null;
      for (const candidate of localCandidates) {
        const localInfo = sha256FileIfExists(candidate);
        if (localInfo && localInfo.sha256 === expected.sha256) {
          matchedBuffer = localInfo.buffer;
          break;
        }
      }

      if (matchedBuffer) {
        fs.writeFileSync(path.join(stagingDir, name), matchedBuffer);
        reusedCount += 1;
        report({
          stage: 'file',
          file: name,
          reused: true,
          current: i + 1,
          total: OTA_FILES.length,
          message: `Melewati ${name} (tidak berubah)...`
        });
      } else {
        report({
          stage: 'file',
          file: name,
          reused: false,
          current: i + 1,
          total: OTA_FILES.length,
          message: `Mengunduh ${name} (${i + 1}/${OTA_FILES.length})...`
        });
        const buf = await fetchHttpsBuffer(`${baseDownloadUrl}/${encodeURIComponent(name)}`);
        const actualHash = sha256Buffer(buf);
        if (actualHash !== expected.sha256) {
          throw new Error(`Validasi checksum gagal untuk file "${name}". Pembaruan dibatalkan agar aplikasi tetap aman.`);
        }
        fs.writeFileSync(path.join(stagingDir, name), buf);
        downloadedCount += 1;
        downloadedBytes += buf.length;
      }
    }

    fs.writeFileSync(
      path.join(stagingDir, 'pc-update-manifest.json'),
      JSON.stringify(manifest, null, 2),
      'utf8'
    );

    // Atomic directory swap
    removeDirSafe(backupDir);
    if (fs.existsSync(otaDir)) {
      fs.renameSync(otaDir, backupDir);
    }
    try {
      fs.renameSync(stagingDir, otaDir);
    } catch (swapErr) {
      if (fs.existsSync(backupDir) && !fs.existsSync(otaDir)) {
        fs.renameSync(backupDir, otaDir);
      }
      throw swapErr;
    }
    removeDirSafe(backupDir);

    report({ stage: 'done', current: OTA_FILES.length, total: OTA_FILES.length, message: `Berhasil diperbarui ke v${manifest.version}!` });

    return {
      ok: true,
      upToDate: false,
      version: manifest.version,
      downloadedCount,
      reusedCount,
      downloadedBytes,
      message: `Berhasil diperbarui ke v${manifest.version} (${downloadedCount} file diunduh, ${reusedCount} file tidak berubah).`
    };
  } catch (err) {
    removeDirSafe(stagingDir);
    return {
      ok: false,
      message: (err && err.message) || 'Gagal menerapkan pembaruan file dari GitHub.'
    };
  }
}

module.exports = {
  CORE_VERSION,
  OTA_FILES,
  compareVersions,
  validateManifest,
  readValidOtaManifest,
  getEffectiveVersionInfo,
  getEffectiveIndexPath,
  applyOtaUpdate
};
