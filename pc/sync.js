/* Nota Servis — Zero-Dependency Offline-Safe Firebase Firestore & Google Auth Sync (PC) */
(function () {
  'use strict';

  const FIREBASE_CONFIG = {
    projectId: 'gen-lang-client-0658129728',
    databaseId: 'ai-studio-android-project-b1e3f6fa-93c2-442f-9c5b-dc7e64d07513',
    apiKey: 'AIzaSyAyrzlCJ0NmB8KHxq6HRM6q_HUUusInGF4',
    webClientId: '970206740860-jrk5fef60posr5jpv41dm7r7kk1n6pmp.apps.googleusercontent.com'
  };

  const AUTH_STORAGE_KEY = 'notaservis_pc_google_auth_v1';
  const CLIENT_ID_OVERRIDE_KEY = 'notaservis_pc_oauth_client_id_v1';
  const POLL_INTERVAL_MS = 30000;

  const FIRESTORE_BASE = `https://firestore.googleapis.com/v1/projects/${FIREBASE_CONFIG.projectId}/databases/${FIREBASE_CONFIG.databaseId}/documents`;
  const FIRESTORE_COMMIT = `https://firestore.googleapis.com/v1/projects/${FIREBASE_CONFIG.projectId}/databases/${FIREBASE_CONFIG.databaseId}/documents:commit`;
  const VALID_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

  function sanitizeDocId(rawId) {
    const cleaned = String(rawId || '').replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 128);
    return cleaned || 'doc_' + Date.now();
  }

  function loadAuthSession() {
    try {
      const raw = localStorage.getItem(AUTH_STORAGE_KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      return parsed && parsed.uid && parsed.refreshToken ? parsed : null;
    } catch (_) {
      return null;
    }
  }

  function saveAuthSession(session) {
    try {
      if (!session) localStorage.removeItem(AUTH_STORAGE_KEY);
      else localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
    } catch (_) {}
  }

  function getActiveClientId() {
    try {
      const custom = (localStorage.getItem(CLIENT_ID_OVERRIDE_KEY) || '').trim();
      return custom || FIREBASE_CONFIG.webClientId;
    } catch (_) {
      return FIREBASE_CONFIG.webClientId;
    }
  }

  function setCustomClientId(val) {
    try {
      const clean = String(val || '').trim();
      if (!clean) localStorage.removeItem(CLIENT_ID_OVERRIDE_KEY);
      else localStorage.setItem(CLIENT_ID_OVERRIDE_KEY, clean);
    } catch (_) {}
  }

  // Firestore Value Encoding / Decoding
  function toFsValue(val) {
    if (val === null || val === undefined) return { nullValue: null };
    if (typeof val === 'boolean') return { booleanValue: val };
    if (typeof val === 'number') {
      if (!Number.isFinite(val)) return { integerValue: '0' };
      if (Number.isInteger(val)) return { integerValue: String(val) };
      return { doubleValue: val };
    }
    if (Array.isArray(val)) {
      return { arrayValue: { values: val.map(toFsValue) } };
    }
    if (typeof val === 'object') {
      const fields = {};
      Object.keys(val).forEach((k) => {
        fields[k] = toFsValue(val[k]);
      });
      return { mapValue: { fields } };
    }
    return { stringValue: String(val) };
  }

  function fromFsValue(v) {
    if (!v || typeof v !== 'object') return null;
    if ('stringValue' in v) return v.stringValue;
    if ('integerValue' in v) return parseInt(v.integerValue, 10);
    if ('doubleValue' in v) return Number(v.doubleValue);
    if ('booleanValue' in v) return Boolean(v.booleanValue);
    if ('nullValue' in v) return null;
    if ('timestampValue' in v) return Date.parse(v.timestampValue) || 0;
    if ('arrayValue' in v) {
      return Array.isArray(v.arrayValue.values) ? v.arrayValue.values.map(fromFsValue) : [];
    }
    if ('mapValue' in v) {
      const out = {};
      const f = v.mapValue.fields || {};
      Object.keys(f).forEach((k) => { out[k] = fromFsValue(f[k]); });
      return out;
    }
    return null;
  }

  function docToObj(doc) {
    const fields = doc.fields || {};
    const out = {};
    Object.keys(fields).forEach((k) => { out[k] = fromFsValue(fields[k]); });
    const parts = String(doc.name || '').split('/');
    out.__id = parts[parts.length - 1] || '';
    return out;
  }

  const VALID_SERVICE_STATUSES = [
    'ANTRI', 'PENGECEKAN', 'MENUNGGU_PART', 'PROSES_SERVIS',
    'SIAP_DIAMBIL', 'SELESAI', 'BATAL'
  ];

  const DEFAULT_PROGRESS = {
    ANTRI: 15,
    PENGECEKAN: 35,
    MENUNGGU_PART: 50,
    PROSES_SERVIS: 70,
    SIAP_DIAMBIL: 90,
    SELESAI: 100,
    BATAL: 100
  };

  function normalizeServiceStatus(raw) {
    const s = String(raw || '').toUpperCase();
    return VALID_SERVICE_STATUSES.includes(s) ? s : 'ANTRI';
  }

  function normalizeWhatsAppNumber(raw) {
    const digits = String(raw || '').replace(/\D/g, '');
    if (digits.length < 8) return '';
    if (digits.startsWith('62')) return digits;
    if (digits.startsWith('0')) return '62' + digits.slice(1);
    if (digits.startsWith('8')) return '62' + digits;
    return digits;
  }

  async function sha256Hex(input) {
    const enc = new TextEncoder().encode(String(input || ''));
    const buf = await crypto.subtle.digest('SHA-256', enc);
    const bytes = new Uint8Array(buf);
    let hex = '';
    for (let i = 0; i < bytes.length; i++) {
      hex += bytes[i].toString(16).padStart(2, '0');
    }
    return hex;
  }

  async function computeStoreScope(ownerUid) {
    const hex = await sha256Hex(String(ownerUid || '').trim());
    return hex.slice(0, 12);
  }

  async function computeTrackingKey(ownerUid, rawPhone) {
    const norm = normalizeWhatsAppNumber(rawPhone);
    const uid = String(ownerUid || '').trim();
    if (!uid || !norm) return null;
    const scope = await computeStoreScope(uid);
    const phoneHash = (await sha256Hex(`${scope}:${norm}`)).slice(0, 32);
    return `trk_${scope}_${phoneHash}`;
  }

  function maskCustomerName(rawName) {
    const cleaned = String(rawName || '').trim();
    if (!cleaned) return 'Pelanggan';
    return cleaned.split(/\s+/)
      .filter(Boolean)
      .slice(0, 4)
      .map((part) => (part.length <= 1 ? `${part}*` : part[0] + '*'.repeat(Math.min(part.length - 1, 4))))
      .join(' ')
      .slice(0, 80);
  }

  function buildTrackingBaseUrl(st) {
    const repo = String((st && st.githubRepo) || 'ragil3290-hub/project').trim();
    const parts = repo.split('/').filter(Boolean);
    if (parts.length >= 2) {
      return `https://${parts[0].toLowerCase()}.github.io/${parts[1]}/track.html`;
    }
    return 'https://ragil3290-hub.github.io/project/track.html';
  }

  async function buildTrackingUrl(st, rawPhone) {
    const base = buildTrackingBaseUrl(st);
    const norm = normalizeWhatsAppNumber(rawPhone);
    const params = [];
    if (session && session.uid) {
      const scope = await computeStoreScope(session.uid);
      params.push(`t=${encodeURIComponent(scope)}`);
    }
    if (norm) params.push(`wa=${encodeURIComponent(norm)}`);
    return params.length ? `${base}?${params.join('&')}` : base;
  }

  function normalizeTimeline(rawList, fallbackStatus, fallbackNote, fallbackAt) {
    const arr = Array.isArray(rawList) ? rawList : [];
    const cleaned = arr.map((e) => ({
      status: normalizeServiceStatus(e && e.status),
      note: String((e && e.note) || '').trim().slice(0, 300),
      at: Math.max(0, Math.round(Number(e && e.at) || 0))
    })).slice(-20);
    if (!cleaned.length) {
      cleaned.push({
        status: normalizeServiceStatus(fallbackStatus),
        note: String(fallbackNote || '').trim().slice(0, 300),
        at: Math.max(0, Math.round(Number(fallbackAt) || Date.now()))
      });
    }
    return cleaned;
  }

  function buildTrackingUnitObj(record) {
    const dev = record.device || {};
    const svcStatus = normalizeServiceStatus(record.serviceStatus);
    const pctRaw = Number(record.progressPercent);
    const progressPercent = Number.isFinite(pctRaw)
      ? Math.max(0, Math.min(100, Math.round(pctRaw)))
      : DEFAULT_PROGRESS[svcStatus];
    const updatedAt = Math.max(0, Math.round(Number(record.updatedAt) || Date.now()));
    const timeline = normalizeTimeline(record.serviceTimeline, svcStatus, record.technicianNote, updatedAt).slice(-10);
    return {
      receiptId: sanitizeDocId(record.id),
      invoiceNumber: String(record.invoiceNumber || '').slice(0, 100),
      date: String(record.date || '').slice(0, 20),
      deviceType: String(dev.deviceType || '').trim().slice(0, 200),
      complaint: String(dev.complaint || '').trim().slice(0, 400),
      accessories: String(dev.accessories || '').trim().slice(0, 300),
      serviceStatus: svcStatus,
      progressPercent,
      technicianNote: String(record.technicianNote || '').trim().slice(0, 1000),
      estimatedFinish: String(record.estimatedFinish || '').trim().slice(0, 40),
      paymentStatus: ['LUNAS', 'DP', 'BELUM_LUNAS'].includes(record.paymentStatus) ? record.paymentStatus : 'BELUM_LUNAS',
      timeline,
      unitUpdatedAt: updatedAt
    };
  }

  function buildReceiptFields(record) {
    const dev = record.device || {};
    const items = (Array.isArray(record.items) ? record.items : []).slice(0, 100).map((it) => ({
      id: String(it.id || 'item').slice(0, 128),
      name: String(it.name || '').slice(0, 200),
      category: it.category === 'PENJUALAN_PART' ? 'PENJUALAN_PART' : 'SERVIS',
      qty: Math.max(0, Math.round(Number(it.qty) || 0)),
      unitPrice: Math.max(0, Math.round(Number(it.unitPrice) || 0))
    }));
    const svcStatus = normalizeServiceStatus(record.serviceStatus);
    const pctRaw = Number(record.progressPercent);
    const progressPercent = Number.isFinite(pctRaw)
      ? Math.max(0, Math.min(100, Math.round(pctRaw)))
      : DEFAULT_PROGRESS[svcStatus];
    const updatedAt = Math.max(0, Math.round(Number(record.updatedAt) || Date.now()));
    const serviceTimeline = normalizeTimeline(record.serviceTimeline, svcStatus, record.technicianNote, updatedAt);
    return {
      invoiceNumber: String(record.invoiceNumber || '').slice(0, 100),
      date: String(record.date || '').slice(0, 20),
      customerName: String(record.customerName || '').slice(0, 160),
      customerPhone: String(record.customerPhone || '').slice(0, 50),
      device: {
        deviceType: String(dev.deviceType || '').slice(0, 200),
        serialNumber: String(dev.serialNumber || '').slice(0, 120),
        complaint: String(dev.complaint || '').slice(0, 1000),
        accessories: String(dev.accessories || '').slice(0, 500)
      },
      items,
      amountPaid: Math.max(0, Math.round(Number(record.amountPaid) || 0)),
      paymentMethod: record.paymentMethod === 'TRANSFER' ? 'TRANSFER' : 'TUNAI',
      paymentStatus: ['LUNAS', 'DP', 'BELUM_LUNAS'].includes(record.paymentStatus) ? record.paymentStatus : 'BELUM_LUNAS',
      notes: String(record.notes || '').slice(0, 2000),
      serviceStatus: svcStatus,
      progressPercent,
      technicianNote: String(record.technicianNote || '').slice(0, 1000),
      estimatedFinish: String(record.estimatedFinish || '').slice(0, 40),
      serviceTimeline,
      trackingEnabled: record.trackingEnabled !== false,
      clientUpdatedAt: updatedAt
    };
  }

  function buildExpenseFields(record) {
    const validCats = ['SPAREPART', 'OPERASIONAL', 'TRANSPORT', 'LAINNYA'];
    return {
      date: String(record.date || '').slice(0, 20),
      title: String(record.title || 'Pengeluaran').trim().slice(0, 200) || 'Pengeluaran',
      category: validCats.includes(record.category) ? record.category : 'OPERASIONAL',
      amount: Math.max(1, Math.round(Number(record.amount) || 1)),
      notes: String(record.notes || '').slice(0, 1000),
      clientCreatedAt: Math.max(0, Math.round(Number(record.createdAt) || Date.now()))
    };
  }

  function buildStoreFields(st, updatedAt) {
    return {
      name: String(st.name || '').slice(0, 120),
      tagline: String(st.tagline || '').slice(0, 200),
      address: String(st.address || '').slice(0, 500),
      whatsapp: String(st.whatsapp || '').slice(0, 50),
      bankName: String(st.bankName || '').slice(0, 100),
      bankAccountNumber: String(st.bankAccountNumber || '').slice(0, 80),
      bankAccountHolder: String(st.bankAccountHolder || '').slice(0, 120),
      warrantyNote: String(st.warrantyNote || '').slice(0, 2000),
      githubRepo: String(st.githubRepo || 'ragil3290-hub/project').slice(0, 160),
      clientUpdatedAt: Math.max(0, Math.round(Number(updatedAt) || Date.now()))
    };
  }

  // Controller
  let session = loadAuthSession();
  let status = session ? 'SYNCING' : 'SIGNED_OUT';
  let statusMessage = '';
  let lastSyncedAt = '';
  let authBusy = false;
  let pollTimer = null;
  let storeDebounce = null;
  let callbacks = null;
  let knownCloudReceiptIds = new Set();
  let knownCloudExpenseIds = new Set();
  let pendingDeleteReceiptIds = new Set();
  let pendingDeleteExpenseIds = new Set();
  let initialMergeDone = false;

  function timeNow() {
    const d = new Date();
    return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  }

  function emitState() {
    if (callbacks && typeof callbacks.onStateChange === 'function') {
      callbacks.onStateChange({
        user: session ? { uid: session.uid, email: session.email, displayName: session.displayName } : null,
        status,
        message: statusMessage,
        lastSyncedAt,
        authBusy,
        customClientId: (() => {
          try { return localStorage.getItem(CLIENT_ID_OVERRIDE_KEY) || ''; } catch (_) { return ''; }
        })(),
        isElectron: Boolean(window.notaServisDesktop && window.notaServisDesktop.isElectron)
      });
    }
  }

  function formatFriendlyError(err) {
    const msg = String((err && err.message) || err || '');
    if (!navigator.onLine || /Failed to fetch|NetworkError/i.test(msg)) {
      return 'Offline — perubahan tersimpan lokal dan akan sinkron saat internet aktif.';
    }
    if (/PERMISSION_DENIED|403|insufficient permission/i.test(msg)) {
      const detail = msg.replace(/\s+/g, ' ').slice(0, 320);
      return `Izin akses cloud ditolak (${detail}). Pastikan masuk dengan akun Google yang benar lalu coba Sinkron Sekarang.`;
    }
    if (/UNAUTHENTICATED|401/i.test(msg)) {
      return 'Sesi login berakhir. Silakan Hubungkan Ulang Akun Google.';
    }
    return msg || 'Sinkronisasi gagal.';
  }

  function describeTokenClaims(token, expectedUid) {
    try {
      const parts = String(token || '').split('.');
      if (parts.length !== 3) return `tokLen=${String(token || '').length},parts=${parts.length}`;
      const b64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const pad = b64 + '='.repeat((4 - (b64.length % 4)) % 4);
      const p = JSON.parse(atob(pad));
      const sub = p.sub || p.user_id || '';
      const prov = p.firebase && p.firebase.sign_in_provider ? p.firebase.sign_in_provider : 'none';
      const expIn = p.exp ? Math.round((p.exp * 1000 - Date.now()) / 1000) : 'na';
      return `aud=${p.aud || 'na'},issOk=${String(p.iss || '').endsWith(FIREBASE_CONFIG.projectId)},subMatch=${sub === expectedUid},prov=${prov},expIn=${expIn}s`;
    } catch (_) {
      return 'tokParseErr';
    }
  }

  async function ensureIdToken(forceRefresh) {
    if (!session) throw new Error('Belum terhubung dengan akun Google.');
    if (!forceRefresh && session.idToken && session.expiresAt && Date.now() < session.expiresAt - 60000) {
      return session.idToken;
    }
    const resp = await fetch(`https://securetoken.googleapis.com/v1/token?key=${encodeURIComponent(FIREBASE_CONFIG.apiKey)}`, {
      method: 'POST',
      credentials: 'omit',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'refresh_token',
        refresh_token: session.refreshToken
      }).toString()
    });
    const data = await resp.json();
    if (!resp.ok || !data.id_token) {
      throw new Error('Sesi login Google berakhir. Silakan masuk kembali.');
    }
    session.idToken = data.id_token;
    session.refreshToken = data.refresh_token || session.refreshToken;
    session.expiresAt = Date.now() + ((parseInt(data.expires_in, 10) || 3600) * 1000);
    saveAuthSession(session);
    return session.idToken;
  }

  async function exchangeGoogleIdTokenWithFirebase(googleIdToken) {
    const resp = await fetch(`https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=${encodeURIComponent(FIREBASE_CONFIG.apiKey)}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        postBody: `id_token=${encodeURIComponent(googleIdToken)}&providerId=google.com`,
        requestUri: 'http://localhost',
        returnIdpCredential: true,
        returnSecureToken: true
      })
    });
    const data = await resp.json();
    if (!resp.ok || !data.localId || !data.idToken) {
      throw new Error((data.error && data.error.message) || 'Gagal memverifikasi akun Google ke Firebase.');
    }
    session = {
      uid: data.localId,
      email: data.email || '',
      displayName: data.displayName || data.email || 'Akun Google',
      idToken: data.idToken,
      refreshToken: data.refreshToken,
      expiresAt: Date.now() + ((parseInt(data.expiresIn, 10) || 3600) * 1000)
    };
    saveAuthSession(session);
    return session;
  }

  function browserPopupGoogleSignIn(clientId) {
    return new Promise((resolve, reject) => {
      const redirectUri = `${window.location.origin}${window.location.pathname}`;
      const state = Math.random().toString(36).slice(2) + Date.now().toString(36);
      const nonce = Math.random().toString(36).slice(2) + Date.now().toString(36);
      const url = new URL('https://accounts.google.com/o/oauth2/v2/auth');
      url.searchParams.set('client_id', clientId);
      url.searchParams.set('redirect_uri', redirectUri);
      url.searchParams.set('response_type', 'id_token');
      url.searchParams.set('scope', 'openid email profile');
      url.searchParams.set('prompt', 'select_account');
      url.searchParams.set('state', state);
      url.searchParams.set('nonce', nonce);

      const popup = window.open(url.toString(), 'notaservis_google_login', 'width=500,height=640');
      if (!popup) {
        reject(new Error('Pop-up diblokir browser. Izinkan pop-up untuk login Google.'));
        return;
      }

      const timer = setInterval(() => {
        if (popup.closed) {
          clearInterval(timer);
          reject(new Error('Login Google dibatalkan.'));
          return;
        }
        try {
          if (popup.location.origin === window.location.origin && popup.location.hash) {
            const p = new URLSearchParams(popup.location.hash.replace(/^#/, ''));
            const idToken = p.get('id_token');
            const err = p.get('error');
            const returnedState = p.get('state');
            clearInterval(timer);
            popup.close();
            if (err) return reject(new Error('Login Google dibatalkan.'));
            if (!idToken || returnedState !== state) return reject(new Error('Token OAuth tidak valid.'));
            resolve({ idToken });
          }
        } catch (_) {
          // Cross-origin until redirect returns
        }
      }, 300);
    });
  }

  async function signIn() {
    if (authBusy) return;
    authBusy = true;
    statusMessage = '';
    emitState();
    try {
      const clientId = getActiveClientId();
      let oauthResult;
      if (window.notaServisDesktop && typeof window.notaServisDesktop.googleSignIn === 'function') {
        oauthResult = await window.notaServisDesktop.googleSignIn({ clientId });
      } else if (window.location.protocol === 'http:' || window.location.protocol === 'https:') {
        oauthResult = await browserPopupGoogleSignIn(clientId);
      } else {
        throw new Error('Gunakan aplikasi Nota Servis PC (.exe) atau jalankan lewat http://localhost untuk login Google.');
      }

      await exchangeGoogleIdTokenWithFirebase(oauthResult.idToken);
      authBusy = false;
      initialMergeDone = false;
      knownCloudReceiptIds.clear();
      knownCloudExpenseIds.clear();
      startPolling();
      await syncNow(false);
      if (callbacks && callbacks.onToast) {
        callbacks.onToast(`Terhubung sebagai ${session.email || session.displayName}.`);
      }
    } catch (err) {
      authBusy = false;
      status = session ? 'ERROR' : 'SIGNED_OUT';
      statusMessage = formatFriendlyError(err);
      emitState();
      if (callbacks && callbacks.onToast) callbacks.onToast(statusMessage);
    }
  }

  function signOut() {
    stopPolling();
    session = null;
    saveAuthSession(null);
    knownCloudReceiptIds.clear();
    knownCloudExpenseIds.clear();
    pendingDeleteReceiptIds.clear();
    pendingDeleteExpenseIds.clear();
    initialMergeDone = false;
    status = 'SIGNED_OUT';
    statusMessage = '';
    lastSyncedAt = '';
    emitState();
    if (callbacks && callbacks.onToast) {
      callbacks.onToast('Akun Google dilepas. Data lokal PC tetap aman.');
    }
  }

  async function fsListViaRunQuery(subPath, token) {
    const slashIdx = subPath.lastIndexOf('/');
    if (slashIdx <= 0 || slashIdx >= subPath.length - 1) return { ok: false, status: 0, docs: [], error: 'invalid path' };
    const parentPath = subPath.slice(0, slashIdx);
    const collectionId = subPath.slice(slashIdx + 1);
    const resp = await fetch(`${FIRESTORE_BASE}/${parentPath}:runQuery`, {
      method: 'POST',
      credentials: 'omit',
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        structuredQuery: {
          from: [{ collectionId }]
        }
      })
    });
    const data = await resp.json().catch(() => []);
    if (!resp.ok) {
      const errObj = Array.isArray(data) ? (data[0] && data[0].error) : (data && data.error);
      return {
        ok: false,
        status: resp.status,
        docs: [],
        error: `${(errObj && errObj.status) || ''}: ${(errObj && errObj.message) || ''}`
      };
    }
    const docs = [];
    if (Array.isArray(data)) {
      data.forEach((row) => {
        if (row && row.document) docs.push(docToObj(row.document));
      });
    }
    return { ok: true, status: resp.status, docs, error: '' };
  }

  async function fsList(subPath) {
    let token = await ensureIdToken(false);
    const out = [];
    let pageToken = '';
    let retried = false;
    do {
      const sep = pageToken ? `?pageSize=300&pageToken=${encodeURIComponent(pageToken)}` : '?pageSize=300';
      const resp = await fetch(`${FIRESTORE_BASE}/${subPath}${sep}`, {
        credentials: 'omit',
        headers: { Authorization: `Bearer ${token}` }
      });
      if (resp.status === 404) return [];
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok) {
        if ((resp.status === 403 || resp.status === 401) && !pageToken && !retried) {
          retried = true;
          token = await ensureIdToken(true);
          const rq = await fsListViaRunQuery(subPath, token);
          if (rq.ok) return rq.docs;
          const retryResp = await fetch(`${FIRESTORE_BASE}/${subPath}${sep}`, {
            credentials: 'omit',
            headers: { Authorization: `Bearer ${token}` }
          });
          if (retryResp.status === 404) return [];
          const retryData = await retryResp.json().catch(() => ({}));
          if (retryResp.ok) {
            if (Array.isArray(retryData.documents)) {
              retryData.documents.forEach((d) => out.push(docToObj(d)));
            }
            pageToken = retryData.nextPageToken || '';
            continue;
          }
          const claims = describeTokenClaims(token, session && session.uid);
          throw new Error(`[LIST ${subPath}] HTTP ${retryResp.status} ${(retryData.error && retryData.error.status) || ''}: ${(retryData.error && retryData.error.message) || ''} | rq=${rq.status} | ${claims}`);
        }
        const claims = describeTokenClaims(token, session && session.uid);
        throw new Error(`[LIST ${subPath}] HTTP ${resp.status} ${(data.error && (data.error.status || data.error.message)) || ''}: ${(data.error && data.error.message) || ''} | ${claims}`);
      }
      if (Array.isArray(data.documents)) {
        data.documents.forEach((d) => out.push(docToObj(d)));
      }
      pageToken = data.nextPageToken || '';
    } while (pageToken);
    return out;
  }

  async function fsGet(docPath) {
    const token = await ensureIdToken(false);
    const resp = await fetch(`${FIRESTORE_BASE}/${docPath}`, {
      credentials: 'omit',
      headers: { Authorization: `Bearer ${token}` }
    });
    if (resp.status === 404) return null;
    const data = await resp.json().catch(() => ({}));
    if (!resp.ok) {
      const claims = resp.status === 403 ? ` | ${describeTokenClaims(token, session && session.uid)}` : '';
      throw new Error(`[GET ${docPath}] HTTP ${resp.status} ${(data.error && data.error.status) || ''}: ${(data.error && data.error.message) || ''}${claims}`);
    }
    return docToObj(data);
  }

  async function fsCommitUpsert(docPath, mutableFields, isExisting) {
    const token = await ensureIdToken(false);
    const docName = `projects/${FIREBASE_CONFIG.projectId}/databases/${FIREBASE_CONFIG.databaseId}/documents/${docPath}`;
    const fieldsObj = {};
    Object.keys(mutableFields).forEach((k) => {
      fieldsObj[k] = toFsValue(mutableFields[k]);
    });

    const fieldTransforms = [{ fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' }];
    const write = {
      update: { name: docName, fields: fieldsObj },
      updateTransforms: fieldTransforms
    };

    if (isExisting) {
      write.updateMask = { fieldPaths: Object.keys(mutableFields) };
      write.currentDocument = { exists: true };
    } else {
      fieldsObj.ownerId = toFsValue(session.uid);
      fieldTransforms.push({ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' });
      write.currentDocument = { exists: false };
    }

    const resp = await fetch(FIRESTORE_COMMIT, {
      method: 'POST',
      credentials: 'omit',
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({ writes: [write] })
    });
    if (!resp.ok) {
      const data = await resp.json().catch(() => ({}));
      const mode = isExisting ? 'UPDATE' : 'CREATE';
      throw new Error(`[${mode} ${docPath}] HTTP ${resp.status} ${(data.error && data.error.status) || ''}: ${(data.error && data.error.message) || ''}`);
    }
  }

  async function fsUpsertSmart(docPath, mutableFields, knownExists) {
    let existsNow = knownExists;
    if (existsNow === undefined || existsNow === null) {
      const snap = await fsGet(docPath);
      existsNow = Boolean(snap);
    }
    try {
      await fsCommitUpsert(docPath, mutableFields, Boolean(existsNow));
    } catch (err) {
      const msg = String(err.message || '');
      if (/ALREADY_EXISTS|NOT_FOUND|FAILED_PRECONDITION|PERMISSION_DENIED|insufficient permission/i.test(msg)) {
        const snap = await fsGet(docPath);
        const actualExists = Boolean(snap);
        if (actualExists !== Boolean(existsNow)) {
          await fsCommitUpsert(docPath, mutableFields, actualExists);
          return;
        }
      }
      throw err;
    }
  }

  async function fsDelete(docPath) {
    const token = await ensureIdToken(false);
    const resp = await fetch(`${FIRESTORE_BASE}/${docPath}`, {
      method: 'DELETE',
      credentials: 'omit',
      headers: { Authorization: `Bearer ${token}` }
    });
    if (!resp.ok && resp.status !== 404) {
      const data = await resp.json().catch(() => ({}));
      throw new Error((data.error && data.error.message) || `HTTP ${resp.status}`);
    }
  }

  async function syncNow(silent) {
    if (!session || !callbacks) return;
    if (!navigator.onLine) {
      status = 'ERROR';
      statusMessage = 'Offline — perubahan tersimpan lokal dan akan sinkron saat internet aktif.';
      emitState();
      return;
    }

    status = 'SYNCING';
    if (!silent) statusMessage = '';
    emitState();

    try {
      const uid = session.uid;
      const [remoteReceiptsRaw, remoteExpensesRaw, remoteStoreRaw] = await Promise.all([
        fsList(`users/${uid}/receipts`),
        fsList(`users/${uid}/expenses`),
        fsGet(`users/${uid}/settings/store`)
      ]);

      const localData = callbacks.getLocalData();
      const localReceipts = localData.history || [];
      const localExpenses = localData.expenses || [];
      const localStore = localData.store || {};
      const localStoreUpdatedAt = Number(localData.storeUpdatedAt || 0);

      const remoteReceiptMap = new Map();
      remoteReceiptsRaw.forEach((r) => remoteReceiptMap.set(r.__id, r));
      const localReceiptMap = new Map();
      localReceipts.forEach((r) => localReceiptMap.set(sanitizeDocId(r.id), r));

      // Push missing or newer local receipts to cloud
      for (const local of localReceipts) {
        const docId = sanitizeDocId(local.id);
        if (pendingDeleteReceiptIds.has(docId)) continue;
        const remote = remoteReceiptMap.get(docId);
        const localTs = Number(local.updatedAt || 0);
        const remoteTs = remote ? Number(remote.clientUpdatedAt || 0) : -1;
        if (!remote || localTs > remoteTs) {
          await fsUpsertSmart(`users/${uid}/receipts/${docId}`, buildReceiptFields(local), Boolean(remote));
          knownCloudReceiptIds.add(docId);
        }
      }

      // Build merged receipt list
      let nextHistory = localReceipts.slice();
      let historyChanged = false;

      if (initialMergeDone) {
        const beforeLen = nextHistory.length;
        nextHistory = nextHistory.filter((r) => {
          const docId = sanitizeDocId(r.id);
          return !(knownCloudReceiptIds.has(docId) && !remoteReceiptMap.has(docId));
        });
        if (nextHistory.length !== beforeLen) historyChanged = true;
      }

      for (const remote of remoteReceiptsRaw) {
        const docId = remote.__id;
        if (!VALID_ID_REGEX.test(docId) || pendingDeleteReceiptIds.has(docId)) continue;
        const local = localReceiptMap.get(docId);
        const remoteTs = Number(remote.clientUpdatedAt || 0);
        const localTs = local ? Number(local.updatedAt || 0) : -1;
        if (!local || remoteTs > localTs) {
          const rStatus = normalizeServiceStatus(remote.serviceStatus);
          const rPct = Number(remote.progressPercent);
          const mapped = {
            id: docId,
            invoiceNumber: remote.invoiceNumber || '',
            date: remote.date || '',
            customerName: remote.customerName || '',
            customerPhone: remote.customerPhone || '',
            device: remote.device || { deviceType: '', serialNumber: '', complaint: '', accessories: '' },
            items: Array.isArray(remote.items) ? remote.items : [],
            amountPaid: Number(remote.amountPaid || 0),
            paymentMethod: remote.paymentMethod === 'TRANSFER' ? 'TRANSFER' : 'TUNAI',
            paymentStatus: remote.paymentStatus || 'BELUM_LUNAS',
            notes: remote.notes || '',
            serviceStatus: rStatus,
            progressPercent: Number.isFinite(rPct) ? Math.max(0, Math.min(100, Math.round(rPct))) : DEFAULT_PROGRESS[rStatus],
            technicianNote: remote.technicianNote || '',
            estimatedFinish: remote.estimatedFinish || '',
            serviceTimeline: Array.isArray(remote.serviceTimeline) ? remote.serviceTimeline : [],
            trackingEnabled: remote.trackingEnabled !== false,
            createdAt: Number(remote.createdAt || remoteTs || Date.now()),
            updatedAt: remoteTs || Date.now(),
            storeSnapshot: local ? local.storeSnapshot : null
          };
          const idx = nextHistory.findIndex((x) => sanitizeDocId(x.id) === docId);
          if (idx >= 0) nextHistory[idx] = mapped;
          else nextHistory.push(mapped);
          historyChanged = true;
        }
      }
      if (historyChanged) {
        nextHistory.sort((a, b) => Number(b.updatedAt || 0) - Number(a.updatedAt || 0));
      }

      // Expenses merge
      const remoteExpenseMap = new Map();
      remoteExpensesRaw.forEach((e) => remoteExpenseMap.set(e.__id, e));
      const localExpenseMap = new Map();
      localExpenses.forEach((e) => localExpenseMap.set(sanitizeDocId(e.id), e));

      for (const local of localExpenses) {
        const docId = sanitizeDocId(local.id);
        if (pendingDeleteExpenseIds.has(docId)) continue;
        if (!remoteExpenseMap.has(docId)) {
          await fsUpsertSmart(`users/${uid}/expenses/${docId}`, buildExpenseFields(local), false);
          knownCloudExpenseIds.add(docId);
        }
      }

      let nextExpenses = localExpenses.slice();
      let expensesChanged = false;
      if (initialMergeDone) {
        const beforeLen = nextExpenses.length;
        nextExpenses = nextExpenses.filter((e) => {
          const docId = sanitizeDocId(e.id);
          return !(knownCloudExpenseIds.has(docId) && !remoteExpenseMap.has(docId));
        });
        if (nextExpenses.length !== beforeLen) expensesChanged = true;
      }

      for (const remote of remoteExpensesRaw) {
        const docId = remote.__id;
        if (!VALID_ID_REGEX.test(docId) || pendingDeleteExpenseIds.has(docId)) continue;
        if (!localExpenseMap.has(docId)) {
          nextExpenses.push({
            id: docId,
            date: remote.date || '',
            title: remote.title || 'Pengeluaran',
            category: remote.category || 'OPERASIONAL',
            amount: Number(remote.amount || 0),
            notes: remote.notes || '',
            createdAt: Number(remote.clientCreatedAt || remote.createdAt || Date.now())
          });
          expensesChanged = true;
        }
      }
      if (expensesChanged) {
        nextExpenses.sort((a, b) => String(b.date || '').localeCompare(String(a.date || '')) || Number(b.createdAt || 0) - Number(a.createdAt || 0));
      }

      // Store merge
      let nextStore = null;
      let nextStoreUpdatedAt = localStoreUpdatedAt;
      if (!remoteStoreRaw) {
        const ts = localStoreUpdatedAt > 0 ? localStoreUpdatedAt : Date.now();
        await fsUpsertSmart(`users/${uid}/settings/store`, buildStoreFields(localStore, ts), false);
      } else {
        const remoteTs = Number(remoteStoreRaw.clientUpdatedAt || 0);
        if (remoteTs > localStoreUpdatedAt) {
          nextStore = {
            name: remoteStoreRaw.name || localStore.name,
            tagline: remoteStoreRaw.tagline !== undefined ? remoteStoreRaw.tagline : localStore.tagline,
            address: remoteStoreRaw.address !== undefined ? remoteStoreRaw.address : localStore.address,
            whatsapp: remoteStoreRaw.whatsapp !== undefined ? remoteStoreRaw.whatsapp : localStore.whatsapp,
            bankName: remoteStoreRaw.bankName !== undefined ? remoteStoreRaw.bankName : '',
            bankAccountNumber: remoteStoreRaw.bankAccountNumber !== undefined ? remoteStoreRaw.bankAccountNumber : '',
            bankAccountHolder: remoteStoreRaw.bankAccountHolder !== undefined ? remoteStoreRaw.bankAccountHolder : '',
            warrantyNote: remoteStoreRaw.warrantyNote !== undefined ? remoteStoreRaw.warrantyNote : localStore.warrantyNote,
            githubRepo: remoteStoreRaw.githubRepo || localStore.githubRepo || 'ragil3290-hub/project',
            logoDataUrl: localStore.logoDataUrl || ''
          };
          nextStoreUpdatedAt = remoteTs;
        } else if (localStoreUpdatedAt > remoteTs) {
          await fsUpsertSmart(`users/${uid}/settings/store`, buildStoreFields(localStore, localStoreUpdatedAt), true);
        }
      }

      knownCloudReceiptIds = new Set([...remoteReceiptMap.keys(), ...localReceiptMap.keys()]);
      knownCloudExpenseIds = new Set([...remoteExpenseMap.keys(), ...localExpenseMap.keys()]);
      initialMergeDone = true;

      if (historyChanged || expensesChanged || nextStore) {
        callbacks.applyCloudData({
          history: historyChanged ? nextHistory : null,
          expenses: expensesChanged ? nextExpenses : null,
          store: nextStore,
          storeUpdatedAt: nextStoreUpdatedAt
        });
      }

      status = 'SYNCED';
      lastSyncedAt = timeNow();
      statusMessage = '';
      emitState();
      if (!silent && callbacks.onToast) callbacks.onToast('Sinkronisasi akun Google selesai.');
    } catch (err) {
      status = 'ERROR';
      statusMessage = formatFriendlyError(err);
      emitState();
      if (!silent && callbacks.onToast) callbacks.onToast(statusMessage);
    }
  }

  async function upsertPublicTrackingUnit(uid, record, st) {
    if (!uid || !record) return;
    if (record.trackingEnabled === false) {
      await removePublicTrackingUnit(uid, record.id, record.customerPhone);
      return;
    }
    const key = await computeTrackingKey(uid, record.customerPhone);
    if (!key) return;
    const docPath = `publicTracking/${key}`;
    const existing = await fsGet(docPath).catch(() => null);
    const existingUnits = existing && Array.isArray(existing.units) ? existing.units : [];
    const receiptId = sanitizeDocId(record.id);
    const nextUnit = buildTrackingUnitObj(record);
    const mergedUnits = existingUnits
      .filter((u) => u && u.receiptId !== receiptId)
      .concat([nextUnit])
      .sort((a, b) => Number(b.unitUpdatedAt || 0) - Number(a.unitUpdatedAt || 0))
      .slice(0, 20);
    const payload = {
      customerNameMasked: maskCustomerName(record.customerName),
      storeName: String((st && st.name) || 'Huda Instink Comp').slice(0, 120),
      storeWhatsapp: String((st && st.whatsapp) || '').slice(0, 50),
      storeAddress: String((st && st.address) || '').slice(0, 300),
      units: mergedUnits
    };
    await fsCommitUpsert(docPath, payload, Boolean(existing));
  }

  async function removePublicTrackingUnit(uid, receiptId, customerPhone) {
    if (!uid || !customerPhone) return;
    const key = await computeTrackingKey(uid, customerPhone);
    if (!key) return;
    const docPath = `publicTracking/${key}`;
    const existing = await fsGet(docPath).catch(() => null);
    if (!existing) return;
    const existingUnits = Array.isArray(existing.units) ? existing.units : [];
    const cleanId = sanitizeDocId(receiptId);
    const filtered = existingUnits.filter((u) => u && u.receiptId !== cleanId);
    if (filtered.length === existingUnits.length) return;
    if (!filtered.length) {
      await fsDelete(docPath).catch(() => {});
      return;
    }
    const payload = {
      customerNameMasked: String(existing.customerNameMasked || 'Pelanggan').slice(0, 80),
      storeName: String(existing.storeName || 'Huda Instink Comp').slice(0, 120),
      storeWhatsapp: String(existing.storeWhatsapp || '').slice(0, 50),
      storeAddress: String(existing.storeAddress || '').slice(0, 300),
      units: filtered.slice(0, 20)
    };
    await fsCommitUpsert(docPath, payload, true).catch(() => {});
  }

  function pushReceipt(record, previousPhone) {
    if (!session) return;
    const uid = session.uid;
    const docId = sanitizeDocId(record.id);
    const activeStore = (callbacks && callbacks.getLocalData ? callbacks.getLocalData().store : null) || record.storeSnapshot || {};
    status = 'SYNCING';
    emitState();
    fsUpsertSmart(`users/${uid}/receipts/${docId}`, buildReceiptFields(record), knownCloudReceiptIds.has(docId))
      .then(async () => {
        knownCloudReceiptIds.add(docId);
        const prevNorm = normalizeWhatsAppNumber(previousPhone);
        const nextNorm = normalizeWhatsAppNumber(record.customerPhone);
        if (prevNorm && prevNorm !== nextNorm) {
          await removePublicTrackingUnit(uid, docId, previousPhone).catch(() => {});
        }
        await upsertPublicTrackingUnit(uid, record, activeStore).catch(() => {});
        status = 'SYNCED';
        lastSyncedAt = timeNow();
        statusMessage = '';
        emitState();
      })
      .catch((err) => {
        status = 'ERROR';
        statusMessage = formatFriendlyError(err);
        emitState();
      });
  }

  function deleteReceipt(id, customerPhone) {
    if (!session) return;
    const uid = session.uid;
    const docId = sanitizeDocId(id);
    pendingDeleteReceiptIds.add(docId);
    status = 'SYNCING';
    emitState();
    fsDelete(`users/${uid}/receipts/${docId}`)
      .then(async () => {
        pendingDeleteReceiptIds.delete(docId);
        knownCloudReceiptIds.delete(docId);
        if (customerPhone) {
          await removePublicTrackingUnit(uid, docId, customerPhone).catch(() => {});
        }
        status = 'SYNCED';
        lastSyncedAt = timeNow();
        statusMessage = '';
        emitState();
      })
      .catch((err) => {
        pendingDeleteReceiptIds.delete(docId);
        status = 'ERROR';
        statusMessage = formatFriendlyError(err);
        emitState();
      });
  }

  function pushExpense(record) {
    if (!session) return;
    const docId = sanitizeDocId(record.id);
    status = 'SYNCING';
    emitState();
    fsUpsertSmart(`users/${session.uid}/expenses/${docId}`, buildExpenseFields(record), knownCloudExpenseIds.has(docId))
      .then(() => {
        knownCloudExpenseIds.add(docId);
        status = 'SYNCED';
        lastSyncedAt = timeNow();
        statusMessage = '';
        emitState();
      })
      .catch((err) => {
        status = 'ERROR';
        statusMessage = formatFriendlyError(err);
        emitState();
      });
  }

  function deleteExpense(id) {
    if (!session) return;
    const docId = sanitizeDocId(id);
    pendingDeleteExpenseIds.add(docId);
    status = 'SYNCING';
    emitState();
    fsDelete(`users/${session.uid}/expenses/${docId}`)
      .then(() => {
        pendingDeleteExpenseIds.delete(docId);
        knownCloudExpenseIds.delete(docId);
        status = 'SYNCED';
        lastSyncedAt = timeNow();
        statusMessage = '';
        emitState();
      })
      .catch((err) => {
        pendingDeleteExpenseIds.delete(docId);
        status = 'ERROR';
        statusMessage = formatFriendlyError(err);
        emitState();
      });
  }

  function scheduleStorePush(st, updatedAt) {
    if (!session) return;
    if (storeDebounce) clearTimeout(storeDebounce);
    storeDebounce = setTimeout(() => {
      status = 'SYNCING';
      emitState();
      fsUpsertSmart(`users/${session.uid}/settings/store`, buildStoreFields(st, updatedAt), undefined)
        .then(() => {
          status = 'SYNCED';
          lastSyncedAt = timeNow();
          statusMessage = '';
          emitState();
        })
        .catch((err) => {
          status = 'ERROR';
          statusMessage = formatFriendlyError(err);
          emitState();
        });
    }, 800);
  }

  function startPolling() {
    stopPolling();
    pollTimer = setInterval(() => {
      if (session && navigator.onLine && status !== 'SYNCING') {
        syncNow(true);
      }
    }, POLL_INTERVAL_MS);
  }

  function stopPolling() {
    if (pollTimer) {
      clearInterval(pollTimer);
      pollTimer = null;
    }
    if (storeDebounce) {
      clearTimeout(storeDebounce);
      storeDebounce = null;
    }
  }

  function init(cbs) {
    callbacks = cbs;
    emitState();
    window.addEventListener('online', () => {
      if (session) syncNow(true);
    });
    if (session) {
      startPolling();
      syncNow(true);
    }
  }

  window.NotaServisSync = {
    init,
    signIn,
    signOut,
    syncNow: () => syncNow(false),
    pushReceipt,
    deleteReceipt,
    pushExpense,
    deleteExpense,
    scheduleStorePush,
    setCustomClientId,
    normalizeWhatsAppNumber,
    buildTrackingUrl,
    getUid: () => (session ? session.uid : null)
  };
})();
