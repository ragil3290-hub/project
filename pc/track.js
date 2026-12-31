/* Nota Servis — Customer Realtime Service Progress Tracker (Exact GET + onSnapshot) */
import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-app.js';
import { getFirestore, doc, onSnapshot } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';

const FIREBASE_CONFIG = {
  apiKey: 'AIzaSyAyrzlCJ0NmB8KHxq6HRM6q_HUUusInGF4',
  projectId: 'gen-lang-client-0658129728',
  appId: '1:970206740860:android:a78e8280581a07f70764f9'
};
const DATABASE_ID = 'ai-studio-android-project-b1e3f6fa-93c2-442f-9c5b-dc7e64d07513';
const DEFAULT_STORE_SCOPE = '4a53757975ca';
const DEFAULT_STORE_WA = '6281359296780';
const STORE_SCOPE_STORAGE_KEY = 'notaservis_track_store_scope_v1';

const STATUS_META = {
  ANTRI: { label: 'Unit Diterima / Antri', short: 'Antri', pct: 15, color: '#64748B', step: 0 },
  PENGECEKAN: { label: 'Sedang Dicek Teknisi', short: 'Dicek', pct: 35, color: '#2563EB', step: 1 },
  MENUNGGU_PART: { label: 'Menunggu Sparepart', short: 'Tunggu Part', pct: 50, color: '#D97706', step: 2 },
  PROSES_SERVIS: { label: 'Sedang Dikerjakan', short: 'Dikerjakan', pct: 70, color: '#1D4ED8', step: 2 },
  SIAP_DIAMBIL: { label: 'Siap Diambil', short: 'Siap Diambil', pct: 90, color: '#16A34A', step: 3 },
  SELESAI: { label: 'Sudah Diambil / Selesai', short: 'Selesai', pct: 100, color: '#15803D', step: 4 },
  BATAL: { label: 'Servis Dibatalkan', short: 'Dibatalkan', pct: 100, color: '#DC2626', step: -1 }
};

const STEP_LABELS = ['Antri', 'Dicek', 'Proses', 'Siap', 'Selesai'];
const PAY_LABELS = { LUNAS: 'Lunas', DP: 'DP', BELUM_LUNAS: 'Belum Lunas' };
const MONTHS_ID = ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'];

const app = initializeApp(FIREBASE_CONFIG);
const db = getFirestore(app, DATABASE_ID);

let unsubscribeSnapshot = null;
let currentPhone = '';
let activeStoreScope = resolveStoreScope();
let activeStoreWa = DEFAULT_STORE_WA;

function resolveStoreScope() {
  const params = new URLSearchParams(window.location.search);
  const fromUrl = (params.get('t') || '').trim().toLowerCase();
  if (/^[a-f0-9]{12}$/.test(fromUrl)) {
    try { localStorage.setItem(STORE_SCOPE_STORAGE_KEY, fromUrl); } catch (_) {}
    return fromUrl;
  }
  try {
    const saved = (localStorage.getItem(STORE_SCOPE_STORAGE_KEY) || '').trim().toLowerCase();
    if (/^[a-f0-9]{12}$/.test(saved)) return saved;
  } catch (_) {}
  return DEFAULT_STORE_SCOPE;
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
  const data = new TextEncoder().encode(String(input || ''));
  const hashBuffer = await crypto.subtle.digest('SHA-256', data);
  const hashArray = new Uint8Array(hashBuffer);
  return Array.from(hashArray).map((b) => b.toString(16).padStart(2, '0')).join('');
}

async function computeTrackingKey(storeScope, rawPhone) {
  const norm = normalizeWhatsAppNumber(rawPhone);
  if (!/^[a-f0-9]{12}$/.test(storeScope) || !norm) return null;
  const phoneHash = (await sha256Hex(`${storeScope}:${norm}`)).slice(0, 32);
  return `trk_${storeScope}_${phoneHash}`;
}

function escapeHtml(str) {
  return String(str == null ? '' : str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function formatDateIndo(dateStr) {
  const parts = String(dateStr || '').split('-');
  if (parts.length !== 3) return dateStr || '-';
  const y = parseInt(parts[0], 10);
  const m = parseInt(parts[1], 10) - 1;
  const d = parseInt(parts[2], 10);
  if (isNaN(y) || isNaN(m) || isNaN(d) || m < 0 || m > 11) return dateStr;
  return `${d} ${MONTHS_ID[m]} ${y}`;
}

function formatTimeStamp(ms) {
  const n = Number(ms || 0);
  if (!n) return '';
  const d = new Date(n);
  if (isNaN(d.getTime())) return '';
  const dd = String(d.getDate()).padStart(2, '0');
  const mo = MONTHS_ID[d.getMonth()];
  const hh = String(d.getHours()).padStart(2, '0');
  const mi = String(d.getMinutes()).padStart(2, '0');
  return `${dd} ${mo} ${hh}:${mi}`;
}

function setBadge(mode, text) {
  const pill = document.getElementById('liveBadge');
  const label = document.getElementById('liveBadgeText');
  pill.classList.remove('is-live', 'is-offline');
  if (mode === 'live') pill.classList.add('is-live');
  if (mode === 'offline') pill.classList.add('is-offline');
  label.textContent = text;
}

function showView(view) {
  document.getElementById('stateLoading').style.display = view === 'loading' ? '' : 'none';
  document.getElementById('stateEmpty').style.display = view === 'empty' ? '' : 'none';
  document.getElementById('stateError').style.display = view === 'error' ? '' : 'none';
  document.getElementById('resultsWrap').style.display = view === 'results' ? '' : 'none';
}

function updateStoreLinks(storeName, storeWa, storeAddress) {
  const name = (storeName || 'Huda Instink Comp').trim();
  const normWa = normalizeWhatsAppNumber(storeWa) || DEFAULT_STORE_WA;
  activeStoreWa = normWa;
  const waText = encodeURIComponent(`Halo ${name}, saya ingin menanyakan progres servis unit saya.`);
  const waUrl = `https://wa.me/${normWa}?text=${waText}`;

  document.getElementById('storeName').textContent = name;
  document.getElementById('footerStoreName').textContent = name;
  document.title = `Pantau Progres Servis — ${name}`;
  if (storeAddress) document.getElementById('footerStoreAddress').textContent = storeAddress;
  document.getElementById('headerWaLink').href = waUrl;
  document.getElementById('emptyWaBtn').href = waUrl;
  document.getElementById('footerWaBtn').href = waUrl;
}

function renderUnitCard(unit) {
  const statusKey = STATUS_META[unit.serviceStatus] ? unit.serviceStatus : 'ANTRI';
  const meta = STATUS_META[statusKey];
  const pctRaw = Number(unit.progressPercent);
  const pct = Number.isFinite(pctRaw) ? Math.max(0, Math.min(100, Math.round(pctRaw))) : meta.pct;
  const payKey = PAY_LABELS[unit.paymentStatus] ? unit.paymentStatus : 'BELUM_LUNAS';
  const payLabel = PAY_LABELS[payKey];

  const stepsHtml = meta.step >= 0 ? `
    <div class="steps-row">
      ${STEP_LABELS.map((lbl, idx) => {
        const cls = idx < meta.step ? 'done' : idx === meta.step ? 'current' : '';
        return `<div class="step-dot-wrap ${cls}"><div class="step-dot"></div>${escapeHtml(lbl)}</div>`;
      }).join('')}
    </div>
  ` : '';

  const details = [];
  if (unit.complaint) {
    details.push(`<div class="detail-row"><strong>Keluhan</strong>${escapeHtml(unit.complaint)}</div>`);
  }
  if (unit.accessories) {
    details.push(`<div class="detail-row"><strong>Kelengkapan</strong>${escapeHtml(unit.accessories)}</div>`);
  }
  const detailHtml = details.length ? `<div class="detail-grid">${details.join('')}</div>` : '';

  const etaHtml = unit.estimatedFinish
    ? `<div class="eta-chip">Estimasi selesai: ${escapeHtml(unit.estimatedFinish)}</div>`
    : '';

  const noteHtml = unit.technicianNote
    ? `<div class="tech-note-box"><strong>Catatan Teknisi</strong>${escapeHtml(unit.technicianNote)}</div>`
    : '';

  const timelineArr = Array.isArray(unit.timeline) ? unit.timeline.slice().reverse() : [];
  const timelineHtml = timelineArr.length ? `
    <div class="timeline-box">
      <div class="timeline-title">Riwayat Pembaruan</div>
      <ul class="timeline-list">
        ${timelineArr.map((entry) => {
          const eMeta = STATUS_META[entry.status] || STATUS_META.ANTRI;
          const timeStr = formatTimeStamp(entry.at);
          return `
            <li class="timeline-item">
              <span class="timeline-marker"></span>
              <div>
                <span class="timeline-status">${escapeHtml(eMeta.label)}</span>
                ${timeStr ? `<span class="timeline-time">${escapeHtml(timeStr)}</span>` : ''}
                ${entry.note ? `<div class="timeline-note">${escapeHtml(entry.note)}</div>` : ''}
              </div>
            </li>
          `;
        }).join('')}
      </ul>
    </div>
  ` : '';

  return `
    <article class="unit-card">
      <div class="unit-top">
        <div>
          <div class="unit-inv">${escapeHtml(unit.invoiceNumber || '-')}</div>
          <h3 class="unit-device">${escapeHtml(unit.deviceType || 'Unit Servis')}</h3>
          <div class="unit-date">Masuk: ${escapeHtml(formatDateIndo(unit.date))}</div>
        </div>
        <div class="unit-badges">
          <span class="status-badge ${statusKey.toLowerCase()}">${escapeHtml(meta.short)}</span>
          <span class="pay-badge ${payKey.toLowerCase()}">Bayar: ${escapeHtml(payLabel)}</span>
        </div>
      </div>

      <div class="progress-head">
        <span style="color:${meta.color};">${escapeHtml(meta.label)}</span>
        <span style="color:${meta.color}; font-family:var(--mono);">${pct}%</span>
      </div>
      <div class="progress-track">
        <div class="progress-fill" style="width:${pct}%; background-color:${meta.color};"></div>
      </div>

      ${stepsHtml}
      ${etaHtml}
      ${noteHtml}
      ${detailHtml}
      ${timelineHtml}
    </article>
  `;
}

function renderData(data) {
  const units = Array.isArray(data.units) ? data.units.slice() : [];
  units.sort((a, b) => Number(b.unitUpdatedAt || 0) - Number(a.unitUpdatedAt || 0));

  updateStoreLinks(data.storeName, data.storeWhatsapp, data.storeAddress);

  if (!units.length) {
    showView('empty');
    return;
  }

  document.getElementById('customerMaskedName').textContent = data.customerNameMasked || 'Pelanggan';
  document.getElementById('unitCountPill').textContent = `${units.length} Unit`;
  const now = new Date();
  document.getElementById('lastUpdateText').textContent =
    `Update ${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`;
  document.getElementById('unitsList').innerHTML = units.map(renderUnitCard).join('');
  showView('results');
}

async function startTracking(rawPhone) {
  const norm = normalizeWhatsAppNumber(rawPhone);
  if (!norm) {
    document.getElementById('emptyDesc').textContent =
      'Masukkan nomor WhatsApp yang valid (minimal 8 digit, contoh: 081234567890).';
    showView('empty');
    setBadge('idle', 'SIAP');
    return;
  }

  currentPhone = norm;
  const trackingKey = await computeTrackingKey(activeStoreScope, norm);
  if (!trackingKey) {
    showView('error');
    setBadge('offline', 'GAGAL');
    return;
  }

  // Keep shareable URL clean
  try {
    const nextUrl = new URL(window.location.href);
    nextUrl.searchParams.set('t', activeStoreScope);
    nextUrl.searchParams.set('wa', norm);
    window.history.replaceState({}, '', nextUrl.toString());
  } catch (_) {}

  if (unsubscribeSnapshot) {
    unsubscribeSnapshot();
    unsubscribeSnapshot = null;
  }

  showView('loading');
  setBadge('idle', 'MEMUAT');
  document.getElementById('btnRefresh').style.display = '';

  const ref = doc(db, 'publicTracking', trackingKey);
  unsubscribeSnapshot = onSnapshot(
    ref,
    (snap) => {
      if (!navigator.onLine) setBadge('offline', 'OFFLINE');
      else setBadge('live', 'LIVE');

      if (!snap.exists()) {
        document.getElementById('emptyDesc').textContent =
          'Tidak ditemukan unit aktif untuk nomor WhatsApp ini. Pastikan nomor sesuai dengan nota servis atau hubungi toko.';
        showView('empty');
        return;
      }
      renderData(snap.data() || {});
    },
    (err) => {
      console.error('Tracking snapshot error:', err);
      setBadge('offline', 'OFFLINE');
      document.getElementById('errorDesc').textContent = navigator.onLine
        ? 'Tidak dapat terhubung ke layanan progres servis saat ini. Silakan coba lagi sebentar.'
        : 'Koneksi internet terputus. Sambungkan internet lalu tekan Coba Lagi.';
      showView('error');
    }
  );
}

// Wire UI
document.getElementById('trackForm').addEventListener('submit', (e) => {
  e.preventDefault();
  startTracking(document.getElementById('waInput').value);
});

document.getElementById('btnRefresh').addEventListener('click', () => {
  if (currentPhone) startTracking(currentPhone);
});

document.getElementById('btnRetry').addEventListener('click', () => {
  if (currentPhone) startTracking(currentPhone);
});

window.addEventListener('online', () => {
  if (currentPhone) startTracking(currentPhone);
});
window.addEventListener('offline', () => {
  setBadge('offline', 'OFFLINE');
});

// Auto-start if ?wa= is present
const params = new URLSearchParams(window.location.search);
const initialWa = (params.get('wa') || '').trim();
if (initialWa) {
  document.getElementById('waInput').value = initialWa;
  startTracking(initialWa);
}
