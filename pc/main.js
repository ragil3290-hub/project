'use strict';

const { app, BrowserWindow, shell, Menu, ipcMain } = require('electron');
const path = require('path');
const http = require('http');
const crypto = require('crypto');
const otaUpdater = require('./ota-updater');

const OAUTH_LOOPBACK_PORT = 42813;
const OAUTH_TIMEOUT_MS = 180000;

function getOtaDir() {
  return path.join(app.getPath('userData'), 'web-update');
}

function isSafeExternalUrl(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' || parsed.protocol === 'mailto:';
  } catch (_) {
    return false;
  }
}

function escapeHtmlBasic(str) {
  return String(str == null ? '' : str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function startGoogleLoopbackOAuth({ clientId }) {
  if (!clientId || typeof clientId !== 'string') {
    return Promise.reject(new Error('Google OAuth Client ID belum diatur.'));
  }

  return new Promise((resolve, reject) => {
    const expectedState = crypto.randomBytes(24).toString('hex');
    const nonce = crypto.randomBytes(24).toString('hex');
    let settled = false;
    let timeoutHandle = null;

    const server = http.createServer((req, res) => {
      const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');

      if (req.method === 'GET' && reqUrl.pathname === '/callback') {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        res.end(`<!DOCTYPE html><html lang="id"><head><meta charset="utf-8"><title>Nota Servis — Login Google</title>
<style>body{font-family:system-ui,sans-serif;background:#F3F6FB;color:#0F172A;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0}
.card{background:#fff;border:1px solid #CBD5E1;border-radius:16px;padding:28px;max-width:420px;text-align:center;box-shadow:0 10px 25px rgba(15,23,42,.08)}
h2{margin:0 0 8px;color:#1D4ED8}p{margin:0;color:#475569;font-size:14px}</style></head>
<body><div class="card"><h2 id="t">Memproses Login Google...</h2><p id="m">Mohon tunggu sebentar.</p></div>
<script>
(function(){
  const p = new URLSearchParams(window.location.hash.replace(/^#/,''));
  const payload = { idToken: p.get('id_token') || '', state: p.get('state') || '', error: p.get('error') || '' };
  fetch('/token', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) })
    .then(r => r.json())
    .then(d => {
      document.getElementById('t').textContent = d.ok ? 'Berhasil Terhubung!' : 'Login Gagal';
      document.getElementById('m').textContent = d.message || (d.ok ? 'Anda dapat menutup tab browser ini dan kembali ke Nota Servis.' : 'Silakan coba lagi dari aplikasi.');
    })
    .catch(() => {
      document.getElementById('t').textContent = 'Koneksi Terputus';
      document.getElementById('m').textContent = 'Silakan kembali ke aplikasi Nota Servis dan coba lagi.';
    });
})();
</script></body></html>`);
        return;
      }

      if (req.method === 'POST' && reqUrl.pathname === '/token') {
        let body = '';
        req.on('data', (chunk) => {
          body += chunk;
          if (body.length > 32768) req.destroy();
        });
        req.on('end', () => {
          try {
            const parsed = JSON.parse(body || '{}');
            if (parsed.error) {
              res.writeHead(400, { 'Content-Type': 'application/json' });
              res.end(JSON.stringify({ ok: false, message: 'Login dibatalkan: ' + escapeHtmlBasic(parsed.error) }));
              finish(new Error('Login Google dibatalkan.'));
              return;
            }
            if (!parsed.idToken || parsed.state !== expectedState) {
              res.writeHead(400, { 'Content-Type': 'application/json' });
              res.end(JSON.stringify({ ok: false, message: 'Validasi sesi OAuth tidak cocok.' }));
              finish(new Error('Validasi sesi login Google gagal.'));
              return;
            }
            res.writeHead(200, { 'Content-Type': 'application/json' });
            res.end(JSON.stringify({ ok: true, message: 'Berhasil masuk! Anda boleh menutup jendela ini dan kembali ke Nota Servis.' }));
            finish(null, { idToken: parsed.idToken });
          } catch (_) {
            res.writeHead(400, { 'Content-Type': 'application/json' });
            res.end(JSON.stringify({ ok: false, message: 'Format respons tidak valid.' }));
            finish(new Error('Format respons login tidak valid.'));
          }
        });
        return;
      }

      res.writeHead(404);
      res.end('Not Found');
    });

    function finish(err, value) {
      if (settled) return;
      settled = true;
      if (timeoutHandle) clearTimeout(timeoutHandle);
      setTimeout(() => {
        try { server.close(); } catch (_) {}
      }, 400);
      if (err) reject(err);
      else resolve(value);
    }

    server.on('error', (err) => {
      finish(new Error(`Tidak dapat membuka port lokal untuk login Google (${err.message}).`));
    });

    server.listen(OAUTH_LOOPBACK_PORT, '127.0.0.1', () => {
      const address = server.address();
      const port = address && typeof address === 'object' ? address.port : OAUTH_LOOPBACK_PORT;
      const redirectUri = `http://127.0.0.1:${port}/callback`;

      const authUrl = new URL('https://accounts.google.com/o/oauth2/v2/auth');
      authUrl.searchParams.set('client_id', clientId.trim());
      authUrl.searchParams.set('redirect_uri', redirectUri);
      authUrl.searchParams.set('response_type', 'id_token');
      authUrl.searchParams.set('scope', 'openid email profile');
      authUrl.searchParams.set('prompt', 'select_account');
      authUrl.searchParams.set('state', expectedState);
      authUrl.searchParams.set('nonce', nonce);

      shell.openExternal(authUrl.toString()).catch(() => {
        finish(new Error('Gagal membuka browser untuk login Google.'));
      });

      timeoutHandle = setTimeout(() => {
        finish(new Error('Waktu login Google habis. Silakan coba lagi.'));
      }, OAUTH_TIMEOUT_MS);
    });
  });
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 960,
    minHeight: 640,
    title: 'Nota Servis',
    icon: path.join(__dirname, 'icon.png'),
    backgroundColor: '#F3F6FB',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: false
    }
  });

  Menu.setApplicationMenu(null);
  const initialIndex = otaUpdater.getEffectiveIndexPath(__dirname, app.getVersion(), getOtaDir());
  win.loadFile(initialIndex);

  win.webContents.setWindowOpenHandler(({ url }) => {
    if (isSafeExternalUrl(url)) {
      shell.openExternal(url);
    }
    return { action: 'deny' };
  });

  win.webContents.on('will-navigate', (event, targetUrl) => {
    if (!targetUrl.startsWith('file://')) {
      event.preventDefault();
      if (isSafeExternalUrl(targetUrl)) {
        shell.openExternal(targetUrl);
      }
    }
  });
}

ipcMain.handle('google-oauth-signin', async (_event, options) => {
  return startGoogleLoopbackOAuth({
    clientId: options && options.clientId ? String(options.clientId) : ''
  });
});

ipcMain.handle('get-app-version', () => {
  return otaUpdater.getEffectiveVersionInfo(__dirname, app.getVersion(), getOtaDir()).version;
});

ipcMain.handle('get-update-meta', () => {
  return otaUpdater.getEffectiveVersionInfo(__dirname, app.getVersion(), getOtaDir());
});

ipcMain.handle('apply-ota-update', async (event, options) => {
  const repo = options && options.repo ? String(options.repo) : '';
  const tag = options && options.tag ? String(options.tag) : '';
  return otaUpdater.applyOtaUpdate({
    repo,
    tag,
    bundledDir: __dirname,
    bundledVersion: app.getVersion(),
    otaDir: getOtaDir(),
    onProgress: (payload) => {
      try {
        if (!event.sender.isDestroyed()) {
          event.sender.send('ota-progress', payload);
        }
      } catch (_) {}
    }
  });
});

ipcMain.handle('reload-app', (event) => {
  const win = BrowserWindow.fromWebContents(event.sender);
  if (win && !win.isDestroyed()) {
    const targetIndex = otaUpdater.getEffectiveIndexPath(__dirname, app.getVersion(), getOtaDir());
    win.loadFile(targetIndex);
    return true;
  }
  return false;
});

app.whenReady().then(() => {
  createWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
