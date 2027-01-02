/* Nota Servis — PC Offline Edition */
(function () {
  'use strict';

  const STORAGE_KEYS = {
    store: 'notaservis_pc_store_v1',
    storeUpdatedAt: 'notaservis_pc_store_updated_at_v1',
    history: 'notaservis_pc_history_v1',
    expenses: 'notaservis_pc_expenses_v1'
  };

  const DEFAULT_STORE = {
    name: 'Huda Instink Comp',
    tagline: 'Servis Laptop, Komputer & Printer',
    address: 'Dsn. Jati RT.001 RW.002 Ngampel Ngusikan Jombang',
    whatsapp: '081359296780',
    bankName: '',
    bankAccountNumber: '',
    bankAccountHolder: '',
    warrantyNote: 'Garansi servis & sparepart berlaku sesuai kesepakatan nota (wajib menunjukkan nota ini saat klaim). Barang servis yang tidak diambil lebih dari 30 hari di luar tanggung jawab toko.',
    githubRepo: 'ragil3290-hub/project',
    logoDataUrl: ''
  };

  const LEGACY_DEFAULT_STORE = {
    address: 'Jl. Merdeka No. 45, Kec. Lowokwaru, Kota Malang',
    whatsapp: '081234567890'
  };

  function migrateLegacyStoreDefaults(rawStore) {
    const base = (rawStore && typeof rawStore === 'object') ? rawStore : {};
    const merged = Object.assign({}, DEFAULT_STORE, base);
    let migrated = false;
    if (String(merged.address || '').trim() === LEGACY_DEFAULT_STORE.address) {
      merged.address = DEFAULT_STORE.address;
      migrated = true;
    }
    if (String(merged.whatsapp || '').trim() === LEGACY_DEFAULT_STORE.whatsapp) {
      merged.whatsapp = DEFAULT_STORE.whatsapp;
      migrated = true;
    }
    return { store: merged, migrated };
  }

  const EXPENSE_LABELS = {
    SPAREPART: 'Modal / Sparepart',
    OPERASIONAL: 'Operasional Toko',
    TRANSPORT: 'Transport / Ongkir',
    LAINNYA: 'Lainnya'
  };

  const STATUS_LABELS = {
    LUNAS: 'Lunas',
    DP: 'DP',
    BELUM_LUNAS: 'Belum Lunas'
  };

  const SVC_STATUS_META = {
    ANTRI: { label: 'Unit Diterima / Antri', short: 'Antri', pct: 15, color: '#64748B' },
    PENGECEKAN: { label: 'Sedang Dicek Teknisi', short: 'Dicek', pct: 35, color: '#2563EB' },
    MENUNGGU_PART: { label: 'Menunggu Sparepart', short: 'Tunggu Part', pct: 50, color: '#D97706' },
    PROSES_SERVIS: { label: 'Sedang Dikerjakan', short: 'Dikerjakan', pct: 70, color: '#1D4ED8' },
    SIAP_DIAMBIL: { label: 'Siap Diambil', short: 'Siap Diambil', pct: 90, color: '#16A34A' },
    SELESAI: { label: 'Sudah Diambil / Selesai', short: 'Selesai', pct: 100, color: '#15803D' },
    BATAL: { label: 'Servis Dibatalkan', short: 'Dibatalkan', pct: 100, color: '#DC2626' }
  };

  function getSvcMeta(status) {
    return SVC_STATUS_META[status] || SVC_STATUS_META.ANTRI;
  }

  function appendTimelineIfChanged(current, newStatus, note, ts) {
    const arr = Array.isArray(current) ? current.slice() : [];
    const cleanNote = String(note || '').trim().slice(0, 300);
    const last = arr[arr.length - 1];
    if (!last || last.status !== newStatus || String(last.note || '') !== cleanNote) {
      arr.push({ status: newStatus, note: cleanNote, at: ts || Date.now() });
    }
    return arr.slice(-20);
  }

  function svcBadgeHtml(status, pct) {
    const key = SVC_STATUS_META[status] ? status : 'ANTRI';
    const meta = getSvcMeta(key);
    const p = Number.isFinite(Number(pct)) ? Number(pct) : meta.pct;
    return `<span class="svc-badge ${key.toLowerCase()}">${escapeHtml(meta.short)} · ${p}%</span>`;
  }

  async function copyTrackingLinkFor(phone) {
    try {
      const url = window.NotaServisSync && window.NotaServisSync.buildTrackingUrl
        ? await window.NotaServisSync.buildTrackingUrl(store, phone)
        : 'https://ragil3290-hub.github.io/project/track.html';
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(url);
        showToast('Link pantau servis disalin ke clipboard.');
      } else {
        window.prompt('Salin link pantau servis:', url);
      }
    } catch (_) {
      showToast('Gagal menyalin link pantau servis.');
    }
  }

  async function shareTrackingLinkWaFor(rec) {
    const norm = window.NotaServisSync && window.NotaServisSync.normalizeWhatsAppNumber
      ? window.NotaServisSync.normalizeWhatsAppNumber(rec.customerPhone)
      : normalizeWa(rec.customerPhone);
    if (!norm || norm.length < 8) {
      return showToast('Isi nomor WhatsApp pelanggan terlebih dahulu.');
    }
    const url = window.NotaServisSync && window.NotaServisSync.buildTrackingUrl
      ? await window.NotaServisSync.buildTrackingUrl(store, norm)
      : `https://ragil3290-hub.github.io/project/track.html?wa=${encodeURIComponent(norm)}`;
    const meta = getSvcMeta(rec.serviceStatus);
    const pct = Number.isFinite(Number(rec.progressPercent)) ? Number(rec.progressPercent) : meta.pct;
    const storeName = (store.name || DEFAULT_STORE.name).trim();
    const unitLabel = (rec.device && rec.device.deviceType ? rec.device.deviceType.trim() : '') || 'Unit Servis';
    const etaLine = (rec.estimatedFinish || '').trim() ? `\nEstimasi selesai: ${rec.estimatedFinish.trim()}` : '';
    const noteLine = (rec.technicianNote || '').trim() ? `\nCatatan teknisi: ${rec.technicianNote.trim()}` : '';
    const msg = `Halo ${(rec.customerName || '').trim() || 'Kak'},\nBerikut status terbaru servis Anda di *${storeName}*:\n\nNo. Nota: ${rec.invoiceNumber}\nUnit: ${unitLabel}\nStatus: *${meta.label}* (${pct}%)${etaLine}${noteLine}\n\nPantau progres secara realtime di sini:\n${url}`;
    window.open(`https://wa.me/${norm}?text=${encodeURIComponent(msg)}`, '_blank', 'noopener,noreferrer');
  }

  let svcModalTargetId = null;
  let svcModalStatus = 'ANTRI';
  let previewDocMode = 'NOTA';
  let cachedTrackingUrl = 'https://ragil3290-hub.github.io/project/track.html';
  let cachedTrackingUrlKey = '';

  function buildFallbackTrackingUrl(st, rawPhone) {
    const repo = String((st && st.githubRepo) || DEFAULT_STORE.githubRepo).trim();
    const parts = repo.split('/').filter(Boolean);
    const base = parts.length >= 2
      ? `https://${parts[0].toLowerCase()}.github.io/${parts[1]}/track.html`
      : 'https://ragil3290-hub.github.io/project/track.html';
    const norm = normalizeWa(rawPhone);
    return norm.length >= 8 ? `${base}?wa=${encodeURIComponent(norm)}` : base;
  }

  async function resolveTrackingUrl(st, rawPhone) {
    if (window.NotaServisSync && window.NotaServisSync.buildTrackingUrl) {
      try {
        return await window.NotaServisSync.buildTrackingUrl(st, rawPhone);
      } catch (_) {}
    }
    return buildFallbackTrackingUrl(st, rawPhone);
  }

  function refreshTrackingUrlForPreview(activeStore) {
    const st = activeStore || store;
    const phone = (draft && draft.customerPhone) || '';
    const key = `${st.githubRepo || ''}|${phone}|${window.NotaServisSync && window.NotaServisSync.getUid ? (window.NotaServisSync.getUid() || '') : ''}`;
    if (key === cachedTrackingUrlKey) return;
    cachedTrackingUrlKey = key;
    cachedTrackingUrl = buildFallbackTrackingUrl(st, phone);
    resolveTrackingUrl(st, phone).then((url) => {
      if (key === cachedTrackingUrlKey && url !== cachedTrackingUrl) {
        cachedTrackingUrl = url;
        if (previewDocMode === 'TANDA_TERIMA') renderReceiptPreview();
      }
    });
  }

  const MONTHS_ID = [
    'Januari', 'Februari', 'Maret', 'April', 'Mei', 'Juni',
    'Juli', 'Agustus', 'September', 'Oktober', 'November', 'Desember'
  ];

  // State
  const initialSavedStore = loadJson(STORAGE_KEYS.store, null);
  const initialStoreMigration = migrateLegacyStoreDefaults(initialSavedStore);
  let store = initialStoreMigration.store;
  let storeUpdatedAt = Number(loadJson(STORAGE_KEYS.storeUpdatedAt, 0)) || 0;
  let history = loadJson(STORAGE_KEYS.history, []);
  let expenses = loadJson(STORAGE_KEYS.expenses, []);
  let draft = createEmptyDraft();
  let isSavedInHistory = false;
  let showDeviceSection = true;
  let historyFilter = 'ALL';
  let bkPreset = 'ALL';
  let bkCategory = 'ALL';
  let deferredInstallPrompt = null;
  let toastTimer = null;

  if (initialStoreMigration.migrated) {
    saveJson(STORAGE_KEYS.store, store);
    if (storeUpdatedAt > 0) {
      storeUpdatedAt = Date.now();
      saveJson(STORAGE_KEYS.storeUpdatedAt, storeUpdatedAt);
    }
  }

  // Helpers
  function loadJson(key, fallback) {
    try {
      const raw = localStorage.getItem(key);
      if (!raw) return fallback;
      const parsed = JSON.parse(raw);
      return parsed !== null && parsed !== undefined ? parsed : fallback;
    } catch (_) {
      return fallback;
    }
  }

  function saveJson(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch (_) {
      showToast('Penyimpanan lokal penuh. Hapus sebagian data atau logo berukuran besar.');
    }
  }

  function escapeHtml(str) {
    return String(str == null ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function escapeCsvCell(val) {
    const cleaned = String(val == null ? '' : val).replace(/\r\n/g, ' ').replace(/[\r\n]/g, ' ');
    if (cleaned.includes(';') || cleaned.includes('"') || cleaned.includes(',')) {
      return '"' + cleaned.replace(/"/g, '""') + '"';
    }
    return cleaned;
  }

  function uuid() {
    if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID();
    return 'id-' + Date.now() + '-' + Math.random().toString(16).slice(2);
  }

  function todayIso() {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  function formatDateIndo(dateStr) {
    if (!dateStr) return '-';
    const parts = String(dateStr).split('-');
    if (parts.length !== 3) return dateStr;
    const y = parseInt(parts[0], 10);
    const m = parseInt(parts[1], 10) - 1;
    const d = parseInt(parts[2], 10);
    if (isNaN(y) || isNaN(m) || isNaN(d) || m < 0 || m > 11) return dateStr;
    return `${d} ${MONTHS_ID[m]} ${y}`;
  }

  function formatRupiah(amount) {
    const num = Math.round(Number(amount) || 0);
    return 'Rp ' + num.toLocaleString('id-ID');
  }

  function generateInvoiceNumber(dateStr) {
    const compact = (dateStr || todayIso()).replace(/-/g, '');
    const prefix = `INV-${compact}-`;
    let maxSeq = 0;
    for (const r of history) {
      if (r.invoiceNumber && r.invoiceNumber.startsWith(prefix)) {
        const seq = parseInt(r.invoiceNumber.slice(prefix.length), 10);
        if (!isNaN(seq) && seq > maxSeq) maxSeq = seq;
      }
    }
    return prefix + String(maxSeq + 1).padStart(3, '0');
  }

  function normalizeWa(phone) {
    const digits = String(phone || '').replace(/\D/g, '');
    if (!digits) return '';
    if (digits.startsWith('0')) return '62' + digits.slice(1);
    if (digits.startsWith('8')) return '62' + digits;
    return digits;
  }

  function hasBankAccount(st) {
    return Boolean((st.bankName || '').trim() || (st.bankAccountNumber || '').trim() || (st.bankAccountHolder || '').trim());
  }

  function formatBankAccount(st) {
    const parts = [];
    if ((st.bankName || '').trim()) parts.push(st.bankName.trim());
    if ((st.bankAccountNumber || '').trim()) parts.push(st.bankAccountNumber.trim());
    const main = parts.join(' · ');
    const holder = (st.bankAccountHolder || '').trim();
    if (main && holder) return `${main} (a.n. ${holder})`;
    if (main) return main;
    if (holder) return `a.n. ${holder}`;
    return '';
  }

  function hasDeviceDetails(dev) {
    return Boolean(
      (dev.deviceType || '').trim() ||
      (dev.serialNumber || '').trim() ||
      (dev.complaint || '').trim() ||
      (dev.accessories || '').trim()
    );
  }

  function calcTotals(rec) {
    const subtotal = (rec.items || []).reduce((sum, it) => {
      const qty = Math.max(0, Number(it.qty) || 0);
      const price = Math.max(0, Number(it.unitPrice) || 0);
      return sum + qty * price;
    }, 0);
    const amountPaid = Math.max(0, Number(rec.amountPaid) || 0);
    const diff = subtotal - amountPaid;
    return {
      subtotal,
      amountPaid,
      remainingDue: diff > 0 ? diff : 0,
      changeDue: diff < 0 ? Math.abs(diff) : 0
    };
  }

  function createEmptyItem(category) {
    return { id: uuid(), name: '', category: category || 'SERVIS', qty: 1, unitPrice: 0 };
  }

  function createEmptyDraft() {
    const date = todayIso();
    const now = Date.now();
    return {
      id: uuid(),
      invoiceNumber: generateInvoiceNumber(date),
      date,
      customerName: '',
      customerPhone: '',
      device: { deviceType: '', serialNumber: '', complaint: '', accessories: '' },
      items: [createEmptyItem('SERVIS')],
      amountPaid: 0,
      paymentMethod: 'TUNAI',
      paymentStatus: 'BELUM_LUNAS',
      notes: '',
      serviceStatus: 'ANTRI',
      progressPercent: 15,
      technicianNote: '',
      estimatedFinish: '',
      serviceTimeline: [],
      trackingEnabled: true,
      createdAt: now,
      updatedAt: now
    };
  }

  function buildWhatsAppConfirmUrl(st, invoiceNo) {
    const inv = (invoiceNo || 'INV-DRAFT').trim();
    const encoded = encodeURIComponent(`konfirmasi invoice ${inv}`);
    const phone = normalizeWa(st.whatsapp);
    return phone ? `https://wa.me/${phone}?text=${encoded}` : `https://wa.me/?text=${encoded}`;
  }

  function buildWhatsAppMessage(rec, st) {
    const totals = calcTotals(rec);
    const storeName = (st.name || DEFAULT_STORE.name).trim();
    const lines = [
      `*${storeName.toUpperCase()}*`
    ];
    if ((st.tagline || '').trim()) lines.push(st.tagline.trim());
    if ((st.address || '').trim()) lines.push(st.address.trim());
    if ((st.whatsapp || '').trim()) lines.push(`WA Toko: ${st.whatsapp.trim()}`);
    lines.push('--------------------------------');
    lines.push('*NOTA DIGITAL SERVIS & PENJUALAN*');
    lines.push(`No. Nota : *${rec.invoiceNumber}*`);
    lines.push(`Tanggal  : ${formatDateIndo(rec.date)}`);
    lines.push(`Pelanggan: ${(rec.customerName || '').trim() || 'Pelanggan Umum'}`);
    if ((rec.customerPhone || '').trim()) lines.push(`No. HP   : ${rec.customerPhone.trim()}`);
    if (hasDeviceDetails(rec.device || {})) {
      lines.push('');
      lines.push('*Detail Perangkat:*');
      if (rec.device.deviceType.trim()) lines.push(`- Unit: ${rec.device.deviceType.trim()}`);
      if (rec.device.serialNumber.trim()) lines.push(`- SN: ${rec.device.serialNumber.trim()}`);
      if (rec.device.complaint.trim()) lines.push(`- Keluhan: ${rec.device.complaint.trim()}`);
      if (rec.device.accessories.trim()) lines.push(`- Kelengkapan: ${rec.device.accessories.trim()}`);
    }
    lines.push('');
    lines.push('*Rincian Item & Jasa:*');
    const validItems = (rec.items || []).filter((it) => (it.name || '').trim() || Number(it.unitPrice) > 0);
    if (!validItems.length) {
      lines.push('- (Belum ada item)');
    } else {
      validItems.forEach((it, idx) => {
        const sub = Math.max(0, Number(it.qty) || 0) * Math.max(0, Number(it.unitPrice) || 0);
        const cat = it.category === 'PENJUALAN_PART' ? 'Penjualan Part' : 'Servis';
        lines.push(`${idx + 1}. ${(it.name || '').trim() || 'Item'} (${cat})`);
        lines.push(`   ${it.qty} x ${formatRupiah(it.unitPrice)} = *${formatRupiah(sub)}*`);
      });
    }
    lines.push('--------------------------------');
    lines.push(`*Total Tagihan : ${formatRupiah(totals.subtotal)}*`);
    lines.push(`Dibayar / DP  : ${formatRupiah(totals.amountPaid)}`);
    if (totals.remainingDue > 0) lines.push(`Sisa Bayar    : *${formatRupiah(totals.remainingDue)}*`);
    else if (totals.changeDue > 0) lines.push(`Kembalian     : ${formatRupiah(totals.changeDue)}`);
    lines.push(`Metode Bayar  : ${rec.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai'}`);
    if (rec.paymentMethod === 'TRANSFER' && hasBankAccount(st)) {
      lines.push(`Rekening Toko : ${formatBankAccount(st)}`);
    }
    lines.push(`Status        : *${(STATUS_LABELS[rec.paymentStatus] || 'BELUM LUNAS').toUpperCase()}*`);
    if ((rec.notes || '').trim()) {
      lines.push('');
      lines.push(`Catatan: ${rec.notes.trim()}`);
    }
    if ((st.warrantyNote || '').trim()) {
      lines.push('');
      lines.push(`_${st.warrantyNote.trim()}_`);
    }
    lines.push('');
    lines.push(`Terima kasih telah mempercayakan perangkat Anda kepada *${storeName}*.`);
    return lines.join('\n');
  }

  function buildIntakeWhatsAppMessage(rec, st, trackingUrl) {
    const storeName = (st.name || DEFAULT_STORE.name).trim();
    const svcMeta = getSvcMeta(rec.serviceStatus);
    const lines = [`*${storeName.toUpperCase()}*`];
    if ((st.tagline || '').trim()) lines.push(st.tagline.trim());
    if ((st.address || '').trim()) lines.push(st.address.trim());
    if ((st.whatsapp || '').trim()) lines.push(`WA Toko: ${st.whatsapp.trim()}`);
    lines.push('--------------------------------');
    lines.push('*TANDA TERIMA LAYANAN SERVIS*');
    lines.push(`No. Nota  : *${rec.invoiceNumber || 'INV-DRAFT'}*`);
    lines.push(`Tgl Masuk : ${formatDateIndo(rec.date)}`);
    lines.push(`Pelanggan : ${(rec.customerName || '').trim() || 'Pelanggan Umum'}`);
    if ((rec.customerPhone || '').trim()) lines.push(`No. HP    : ${rec.customerPhone.trim()}`);
    lines.push(`Status    : *${svcMeta.label}*`);
    lines.push('');
    lines.push('*Detail Unit Diterima:*');
    if (hasDeviceDetails(rec.device || {})) {
      if ((rec.device.deviceType || '').trim()) lines.push(`- Unit        : ${rec.device.deviceType.trim()}`);
      if ((rec.device.serialNumber || '').trim()) lines.push(`- No. Seri/SN : ${rec.device.serialNumber.trim()}`);
      if ((rec.device.complaint || '').trim()) lines.push(`- Keluhan     : ${rec.device.complaint.trim()}`);
      if ((rec.device.accessories || '').trim()) lines.push(`- Kelengkapan : ${rec.device.accessories.trim()}`);
    } else {
      lines.push('- (Detail perangkat belum diisi)');
    }
    if ((rec.estimatedFinish || '').trim()) {
      lines.push('');
      lines.push(`Estimasi Selesai: *${rec.estimatedFinish.trim()}*`);
    }
    if (Number(rec.amountPaid) > 0) {
      lines.push(`Uang Muka / DP  : *${formatRupiah(rec.amountPaid)}* (${rec.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai'})`);
    } else {
      lines.push('');
      lines.push('_Biaya servis akan diinformasikan setelah pengecekan teknisi._');
    }
    const extraNote = ((rec.technicianNote || '').trim() || (rec.notes || '').trim());
    if (extraNote) {
      lines.push('');
      lines.push(`Catatan: ${extraNote}`);
    }
    if (trackingUrl) {
      lines.push('');
      lines.push('Pantau progres servis secara realtime:');
      lines.push(trackingUrl);
    }
    if ((st.warrantyNote || '').trim()) {
      lines.push('');
      lines.push(`_${st.warrantyNote.trim()}_`);
    }
    lines.push('');
    lines.push(`Harap simpan tanda terima ini sebagai bukti pengambilan unit di *${storeName}*.`);
    return lines.join('\n');
  }

  function showToast(msg) {
    const el = document.getElementById('toast');
    if (!el) return;
    el.textContent = msg;
    el.classList.add('show');
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2800);
  }

  function statusBadgeHtml(status) {
    const cls = status === 'LUNAS' ? 'badge-lunas' : status === 'DP' ? 'badge-dp' : 'badge-belum';
    const label = STATUS_LABELS[status] || 'Belum Lunas';
    return `<span class="badge ${cls}">${escapeHtml(label)}</span>`;
  }

  function initials(name) {
    const words = String(name || 'NS').trim().split(/\s+/).filter(Boolean);
    if (!words.length) return 'NS';
    if (words.length === 1) return words[0].slice(0, 2).toUpperCase();
    return (words[0][0] + words[1][0]).toUpperCase();
  }

  function renderLogoInto(el, st) {
    if (!el) return;
    if (st.logoDataUrl) {
      el.innerHTML = `<img src="${escapeHtml(st.logoDataUrl)}" alt="Logo Toko" />`;
    } else {
      el.textContent = initials(st.name || DEFAULT_STORE.name);
    }
  }

  function switchTab(tab) {
    document.body.dataset.activeTab = tab;
    document.querySelectorAll('.nav-btn').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.tab === tab);
    });
    const paneTarget = tab === 'preview' ? 'editor' : tab;
    document.querySelectorAll('.tab-pane').forEach((pane) => {
      pane.classList.toggle('active', pane.id === `tab-${paneTarget}`);
    });
    if (tab === 'history') renderHistory();
    if (tab === 'bookkeeping') renderBookkeeping();
    if (tab === 'settings') renderSettingsForm();
  }

  function renderHeader() {
    const name = (store.name || DEFAULT_STORE.name).trim();
    const tagline = (store.tagline || '').trim();
    const whatsapp = (store.whatsapp || '').trim();
    document.getElementById('headerStoreName').textContent = name;
    document.getElementById('headerStoreTagline').textContent = tagline;
    renderLogoInto(document.getElementById('headerLogo'), store);
    document.getElementById('navHistoryCount').textContent = String(history.length);
    const mobileCount = document.getElementById('mobileHistoryCount');
    if (mobileCount) mobileCount.textContent = ` (${history.length})`;

    const heroName = document.getElementById('mobileHeroName');
    if (heroName) heroName.textContent = name;
    const heroTag = document.getElementById('mobileHeroTagline');
    if (heroTag) {
      heroTag.textContent = tagline;
      heroTag.style.display = tagline ? '' : 'none';
    }
    const heroWa = document.getElementById('mobileHeroWa');
    if (heroWa) {
      heroWa.textContent = whatsapp ? `WA ${whatsapp}` : '';
      heroWa.style.display = whatsapp ? '' : 'none';
    }
    renderLogoInto(document.getElementById('mobileHeroLogo'), store);
  }

  function renderEditorFields() {
    document.getElementById('inputInvoiceNumber').value = draft.invoiceNumber;
    document.getElementById('inputDate').value = draft.date;
    document.getElementById('inputCustomerName').value = draft.customerName;
    document.getElementById('inputCustomerPhone').value = draft.customerPhone;
    document.getElementById('inputDeviceType').value = draft.device.deviceType;
    document.getElementById('inputSerialNumber').value = draft.device.serialNumber;
    document.getElementById('inputComplaint').value = draft.device.complaint;
    document.getElementById('inputAccessories').value = draft.device.accessories;
    document.getElementById('inputAmountPaid').value = draft.amountPaid > 0 ? String(draft.amountPaid) : '';
    document.getElementById('inputNotes').value = draft.notes;
    document.getElementById('btnSaveHistory').textContent = isSavedInHistory ? 'Perbarui Riwayat' : 'Simpan ke Riwayat';

    document.querySelectorAll('#paymentMethodGroup .seg-btn').forEach((b) => {
      b.classList.toggle('active', b.dataset.method === draft.paymentMethod);
    });
    document.querySelectorAll('#paymentStatusGroup .seg-btn').forEach((b) => {
      b.classList.toggle('active', b.dataset.status === draft.paymentStatus);
    });

    const wrap = document.getElementById('deviceFieldsWrap');
    wrap.style.display = showDeviceSection ? '' : 'none';
    document.getElementById('btnToggleDevice').textContent = showDeviceSection ? 'Sembunyikan' : 'Tampilkan';

    renderDraftServiceProgress();
    renderItemsList();
    renderReceiptPreview();
    renderEditorWarrantyAlert();
  }

  let warrantyBlockPrevRecord = null;

  function findActiveWarrantyConflictForDraft() {
    if (isSavedInHistory || history.some((r) => r.id === draft.id)) return null;
    const rawSn = (draft.device && draft.device.serialNumber) || '';
    const refDate = (draft.date || '').trim() || todayIso();
    const res = checkWarrantyBySn(rawSn, refDate, draft.id);
    return res && res.status === 'ACTIVE' ? res : null;
  }

  function renderEditorWarrantyAlert() {
    const inlineEl = document.getElementById('editorWarrantyAlert');
    const saveAlertEl = document.getElementById('editorSaveWarrantyAlert');
    const saveBtn = document.getElementById('btnSaveHistory');
    const conflict = findActiveWarrantyConflictForDraft();

    if (saveBtn) {
      saveBtn.classList.toggle('btn-warranty-blocked', !!conflict);
    }

    if (!conflict) {
      if (inlineEl) { inlineEl.style.display = 'none'; inlineEl.innerHTML = ''; }
      if (saveAlertEl) { saveAlertEl.style.display = 'none'; saveAlertEl.innerHTML = ''; }
      return;
    }

    const prev = conflict.matchedReceipt;
    if (inlineEl) {
      inlineEl.style.display = '';
      inlineEl.innerHTML = `
        <div class="warranty-block-banner">
          <div class="warranty-block-title">Unit Masih dalam Masa Garansi</div>
          <div>
            Nota baru tidak dapat dibuat. SN <span class="mono"><strong>${escapeHtml(conflict.normalizedSn)}</strong></span>
            tercatat pada nota <span class="mono"><strong>${escapeHtml(prev.invoiceNumber)}</strong></span>
            (${escapeHtml(formatDateIndo(prev.date))}) — kembali <strong>${conflict.daysElapsed} hari</strong>,
            sisa garansi <strong>${conflict.remainingDays} hari</strong> (s/d ${escapeHtml(formatDateIndo(conflict.warrantyUntilDate))}).
          </div>
          <div>
            <button type="button" class="btn btn-outline btn-sm" id="btnEditorOpenWarrantyPrev" style="border-color:var(--red-600); color:var(--red-700);">Lihat Nota Sebelumnya</button>
          </div>
        </div>
      `;
      const btn = document.getElementById('btnEditorOpenWarrantyPrev');
      if (btn) btn.addEventListener('click', () => openReceiptInEditor(prev));
    }
    if (saveAlertEl) {
      saveAlertEl.style.display = '';
      saveAlertEl.innerHTML = `
        <div class="warranty-block-banner" style="padding:9px 12px;">
          <strong>Tidak dapat membuat nota baru:</strong> SN masih garansi (${escapeHtml(prev.invoiceNumber)}, sisa ${conflict.remainingDays} hari).
        </div>
      `;
    }
  }

  function showWarrantyBlockModal(conflict) {
    const modal = document.getElementById('warrantyBlockModal');
    const body = document.getElementById('warrantyBlockModalBody');
    if (!modal || !body || !conflict) return;
    const prev = conflict.matchedReceipt;
    warrantyBlockPrevRecord = prev;
    const unitText = (prev.device && prev.device.deviceType) || 'Unit Servis';
    const custText = prev.customerName || 'Pelanggan Umum';
    body.innerHTML = `
      <div class="warranty-result-title">SN: ${escapeHtml(conflict.normalizedSn)}</div>
      <div class="warranty-result-meta">
        <span class="mono"><strong>${escapeHtml(prev.invoiceNumber)}</strong></span> · ${escapeHtml(custText)}<br/>
        ${escapeHtml(unitText)} · Terbit: ${escapeHtml(formatDateIndo(prev.date))}
      </div>
      <div>
        Kembali <strong>${conflict.daysElapsed} hari</strong> · Sisa garansi <strong>${conflict.remainingDays} hari</strong>
        (s/d ${escapeHtml(formatDateIndo(conflict.warrantyUntilDate))})
      </div>
    `;
    modal.classList.add('open');
  }

  function renderDraftServiceProgress() {
    const status = SVC_STATUS_META[draft.serviceStatus] ? draft.serviceStatus : 'ANTRI';
    const meta = getSvcMeta(status);
    draft.serviceStatus = status;
    draft.progressPercent = meta.pct;
    const enabled = draft.trackingEnabled !== false;

    const badge = document.getElementById('draftTrackingBadge');
    if (badge) {
      badge.textContent = enabled ? 'LIVE' : 'NONAKTIF';
      badge.style.background = enabled ? '#EFF6FF' : '#F1F5F9';
      badge.style.color = enabled ? '#1D4ED8' : '#64748B';
      badge.style.border = `1px solid ${enabled ? '#BFDBFE' : '#CBD5E1'}`;
    }
    const chk = document.getElementById('inputTrackingEnabled');
    if (chk) chk.checked = enabled;
    const lbl = document.getElementById('draftSvcStatusLabel');
    if (lbl) { lbl.textContent = meta.label; lbl.style.color = meta.color; }
    const pct = document.getElementById('draftSvcProgressPct');
    if (pct) { pct.textContent = `${meta.pct}%`; pct.style.color = meta.color; }
    const fill = document.getElementById('draftSvcProgressFill');
    if (fill) { fill.style.width = `${meta.pct}%`; fill.style.backgroundColor = meta.color; }
    document.querySelectorAll('#draftSvcStatusGroup .svc-chip').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.svc === status);
    });
    const eta = document.getElementById('inputEstimatedFinish');
    if (eta && document.activeElement !== eta) eta.value = draft.estimatedFinish || '';
    const note = document.getElementById('inputTechnicianNote');
    if (note && document.activeElement !== note) note.value = draft.technicianNote || '';
  }

  function renderItemsList() {
    const container = document.getElementById('itemsContainer');
    container.innerHTML = draft.items.map((item, idx) => {
      const sub = Math.max(0, Number(item.qty) || 0) * Math.max(0, Number(item.unitPrice) || 0);
      return `
        <div class="item-row" data-item-id="${escapeHtml(item.id)}">
          <div class="item-row-top">
            <div style="display:flex; align-items:center; gap:8px;">
              <span class="mono" style="font-size:12px; font-weight:800; color:var(--slate-500);">#${String(idx + 1).padStart(2, '0')}</span>
              <select class="item-cat" style="width:auto; padding:5px 8px; font-size:12px;">
                <option value="SERVIS" ${item.category === 'SERVIS' ? 'selected' : ''}>Jasa Servis</option>
                <option value="PENJUALAN_PART" ${item.category === 'PENJUALAN_PART' ? 'selected' : ''}>Penjualan Part</option>
              </select>
            </div>
            <button type="button" class="btn btn-ghost-danger btn-sm item-remove">Hapus</button>
          </div>
          <div class="item-fields">
            <div class="field">
              <label>Nama Item / Jasa</label>
              <input type="text" class="item-name" value="${escapeHtml(item.name)}" placeholder="Contoh: Install Windows / SSD 256GB" />
            </div>
            <div class="field">
              <label>Qty</label>
              <input type="number" class="item-qty mono" min="1" value="${escapeHtml(item.qty)}" />
            </div>
            <div class="field">
              <label>Harga Satuan (Rp)</label>
              <input type="number" class="item-price mono" min="0" step="1000" value="${item.unitPrice > 0 ? escapeHtml(item.unitPrice) : ''}" placeholder="0" />
            </div>
            <div class="field" style="text-align:right;">
              <label>Subtotal</label>
              <div class="mono item-sub" style="padding:9px 2px; font-weight:800; font-size:13px; color:var(--slate-900);">${formatRupiah(sub)}</div>
            </div>
          </div>
        </div>
      `;
    }).join('');

    container.querySelectorAll('.item-row').forEach((rowEl) => {
      const id = rowEl.dataset.itemId;
      const item = draft.items.find((it) => it.id === id);
      if (!item) return;

      rowEl.querySelector('.item-cat').addEventListener('change', (e) => {
        item.category = e.target.value;
        renderReceiptPreview();
      });
      rowEl.querySelector('.item-name').addEventListener('input', (e) => {
        item.name = e.target.value;
        renderReceiptPreview();
      });
      rowEl.querySelector('.item-qty').addEventListener('input', (e) => {
        item.qty = Math.max(0, parseInt(e.target.value || '0', 10) || 0);
        rowEl.querySelector('.item-sub').textContent = formatRupiah(item.qty * (Number(item.unitPrice) || 0));
        renderReceiptPreview();
      });
      rowEl.querySelector('.item-price').addEventListener('input', (e) => {
        item.unitPrice = Math.max(0, parseInt(e.target.value || '0', 10) || 0);
        rowEl.querySelector('.item-sub').textContent = formatRupiah((Number(item.qty) || 0) * item.unitPrice);
        renderReceiptPreview();
      });
      rowEl.querySelector('.item-remove').addEventListener('click', () => {
        if (draft.items.length <= 1) {
          draft.items = [createEmptyItem('SERVIS')];
        } else {
          draft.items = draft.items.filter((it) => it.id !== id);
        }
        renderItemsList();
        renderReceiptPreview();
      });
    });
  }

  function renderReceiptPreview() {
    const totals = calcTotals(draft);
    document.getElementById('displaySubtotal').value = formatRupiah(totals.subtotal);

    const activeStore = draft.storeSnapshot && draft.storeSnapshot.name
      ? Object.assign({}, draft.storeSnapshot, {
          bankName: hasBankAccount(draft.storeSnapshot) ? draft.storeSnapshot.bankName : store.bankName,
          bankAccountNumber: hasBankAccount(draft.storeSnapshot) ? draft.storeSnapshot.bankAccountNumber : store.bankAccountNumber,
          bankAccountHolder: hasBankAccount(draft.storeSnapshot) ? draft.storeSnapshot.bankAccountHolder : store.bankAccountHolder
        })
      : store;

    const storeName = (activeStore.name || DEFAULT_STORE.name).trim();
    const paperEl = document.getElementById('receiptPreview');
    const btnPrint = document.getElementById('btnPrintReceipt');
    const btnCopyWa = document.getElementById('btnCopyWaText');
    if (btnPrint) btnPrint.textContent = previewDocMode === 'TANDA_TERIMA' ? 'Cetak Tanda Terima' : 'Cetak / PDF';
    if (btnCopyWa) btnCopyWa.textContent = previewDocMode === 'TANDA_TERIMA' ? 'Salin Teks Tanda Terima WA' : 'Salin Teks Nota WhatsApp';

    const logoHtml = activeStore.logoDataUrl
      ? `<img class="receipt-logo" src="${escapeHtml(activeStore.logoDataUrl)}" alt="Logo" />`
      : '';

    if (previewDocMode === 'TANDA_TERIMA') {
      paperEl.classList.add('intake-mode');
      refreshTrackingUrlForPreview(activeStore);
      const trackUrl = cachedTrackingUrl || buildFallbackTrackingUrl(activeStore, draft.customerPhone);
      const qrSvg = window.NotaQR ? window.NotaQR.toSvg(trackUrl, 92) : '';
      const hasPhone = normalizeWa(draft.customerPhone).length >= 8;
      const dev = draft.device || {};
      const extraNote = (draft.technicianNote || '').trim() || (draft.notes || '').trim();
      const dpHtml = Number(draft.amountPaid) > 0
        ? `<div class="intake-banner dp"><div><strong style="font-size:10px; letter-spacing:0.05em;">UANG MUKA / DP DITERIMA</strong><div style="font-size:11.5px;">Metode: ${draft.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai'}</div></div><strong class="mono" style="font-size:16px;">${formatRupiah(draft.amountPaid)}</strong></div>`
        : `<div class="intake-banner">Biaya perbaikan / penggantian sparepart akan dikonfirmasi terlebih dahulu kepada pelanggan setelah proses pengecekan selesai.</div>`;
      const intakeNoteHtml = extraNote
        ? `<div class="receipt-notes"><div style="font-size:10px; font-weight:800; letter-spacing:0.05em;">CATATAN PENERIMAAN</div><div style="margin-top:3px;">${escapeHtml(extraNote)}</div></div>`
        : '';
      const intakeTermsHtml = (activeStore.warrantyNote || '').trim()
        ? `<div class="receipt-warranty"><strong>SYARAT &amp; KETENTUAN PENERIMAAN:</strong><br/>${escapeHtml(activeStore.warrantyNote.trim())}</div>`
        : '';

      paperEl.innerHTML = `
        <div class="receipt-header">
          <div class="receipt-store">
            ${logoHtml}
            <div>
              <h3>${escapeHtml(storeName)}</h3>
              ${(activeStore.tagline || '').trim() ? `<div class="receipt-tagline">${escapeHtml(activeStore.tagline.trim())}</div>` : ''}
              <div class="receipt-meta-text">
                ${(activeStore.address || '').trim() ? `${escapeHtml(activeStore.address.trim())}<br/>` : ''}
                ${(activeStore.whatsapp || '').trim() ? `WhatsApp: ${escapeHtml(activeStore.whatsapp.trim())}` : ''}
              </div>
            </div>
          </div>
          <div class="receipt-inv-col">
            <div class="receipt-doc-label">TANDA TERIMA LAYANAN</div>
            <div class="receipt-inv-no">${escapeHtml(draft.invoiceNumber || 'INV-DRAFT')}</div>
            <div class="receipt-date">Masuk: ${escapeHtml(formatDateIndo(draft.date))}</div>
            ${svcBadgeHtml(draft.serviceStatus, getSvcMeta(draft.serviceStatus).pct)}
          </div>
        </div>

        <div class="receipt-box">
          <div class="receipt-cust-grid">
            <div>
              <div class="receipt-box-title">Nama Pelanggan</div>
              <div style="font-weight:800; font-size:13px;">${escapeHtml((draft.customerName || '').trim() || 'Pelanggan Umum')}</div>
            </div>
            <div>
              <div class="receipt-box-title">No. HP / WhatsApp</div>
              <div class="mono" style="font-size:12.5px;">${escapeHtml((draft.customerPhone || '').trim() || '-')}</div>
            </div>
          </div>
        </div>

        <table class="intake-table">
          <thead>
            <tr>
              <th colspan="2" style="display:flex; justify-content:space-between; align-items:center;">
                <span>DETAIL UNIT DITERIMA</span>
                <span style="color:#38bdf8;">KONDISI AWAL</span>
              </th>
            </tr>
          </thead>
          <tbody>
            <tr><td class="intake-lbl">Tipe / Merk Unit</td><td><strong>${escapeHtml((dev.deviceType || '').trim() || '-')}</strong></td></tr>
            <tr><td class="intake-lbl">Nomor Seri (SN)</td><td class="mono">${escapeHtml((dev.serialNumber || '').trim() || '-')}</td></tr>
            <tr><td class="intake-lbl">Keluhan / Kerusakan</td><td>${escapeHtml((dev.complaint || '').trim() || '-')}</td></tr>
            <tr><td class="intake-lbl">Kelengkapan</td><td>${escapeHtml((dev.accessories || '').trim() || 'Unit saja')}</td></tr>
            <tr><td class="intake-lbl">Estimasi Selesai</td><td>${escapeHtml((draft.estimatedFinish || '').trim() || 'Setelah pengecekan teknisi')}</td></tr>
          </tbody>
        </table>

        ${dpHtml}
        ${intakeNoteHtml}

        <div class="qr-card" style="margin-top:12px;">
          <div class="qr-frame">${qrSvg}</div>
          <div style="font-size:10.5px; line-height:1.4; min-width:0;">
            <div style="font-weight:800; color:var(--blue-700);">PANTAU PROGRES SERVIS REALTIME</div>
            <div style="font-weight:700; color:var(--slate-900); margin:2px 0;">${hasPhone ? 'Scan QR untuk cek status unit Anda' : 'Scan QR lalu masukkan No. WA pelanggan'}</div>
            <div class="mono" style="font-size:9.5px; color:var(--slate-500); word-break:break-all;">${escapeHtml(trackUrl)}</div>
          </div>
        </div>

        <div class="intake-signatures">
          <div class="intake-sig-box">
            <div>Yang Menyerahkan,</div>
            <div class="intake-sig-space"></div>
            <div class="intake-sig-name">${escapeHtml((draft.customerName || '').trim() || 'Pelanggan')}</div>
          </div>
          <div class="intake-sig-box">
            <div>Penerima / Teknisi,</div>
            <div class="intake-sig-space"></div>
            <div class="intake-sig-name">${escapeHtml(storeName)}</div>
          </div>
        </div>

        ${intakeTermsHtml}
      `;
      return;
    }

    paperEl.classList.remove('intake-mode');
    const validItems = draft.items.filter((it) => (it.name || '').trim() || Number(it.unitPrice) > 0);
    const qrUrl = buildWhatsAppConfirmUrl(activeStore, draft.invoiceNumber);
    const qrSvg = window.NotaQR ? window.NotaQR.toSvg(qrUrl, 92) : '';

    const deviceHtml = hasDeviceDetails(draft.device) ? `
      <div class="receipt-box">
        <div class="receipt-box-title">Detail Perangkat Servis</div>
        <div style="display:grid; gap:3px; font-size:11.5px;">
          ${draft.device.deviceType.trim() ? `<div><span style="color:var(--slate-500);">Tipe:</span> <strong>${escapeHtml(draft.device.deviceType.trim())}</strong></div>` : ''}
          ${draft.device.serialNumber.trim() ? `<div><span style="color:var(--slate-500);">SN:</span> <span class="mono">${escapeHtml(draft.device.serialNumber.trim())}</span></div>` : ''}
          ${draft.device.complaint.trim() ? `<div><span style="color:var(--slate-500);">Keluhan:</span> ${escapeHtml(draft.device.complaint.trim())}</div>` : ''}
          ${draft.device.accessories.trim() ? `<div><span style="color:var(--slate-500);">Kelengkapan:</span> ${escapeHtml(draft.device.accessories.trim())}</div>` : ''}
        </div>
      </div>
    ` : '';

    const itemsRowsHtml = validItems.length
      ? validItems.map((it, i) => {
          const sub = Math.max(0, Number(it.qty) || 0) * Math.max(0, Number(it.unitPrice) || 0);
          const catLabel = it.category === 'PENJUALAN_PART' ? 'Penjualan Part' : 'Servis';
          return `
            <tr>
              <td class="mono" style="color:var(--slate-500);">${String(i + 1).padStart(2, '0')}</td>
              <td><strong>${escapeHtml((it.name || '').trim() || 'Item / Jasa')}</strong><br/><span style="font-size:10.5px; color:var(--slate-500);">${catLabel}</span></td>
              <td class="right mono">${escapeHtml(it.qty)}</td>
              <td class="right mono">${formatRupiah(it.unitPrice)}</td>
              <td class="right mono"><strong>${formatRupiah(sub)}</strong></td>
            </tr>
          `;
        }).join('')
      : `<tr><td colspan="5" style="text-align:center; color:var(--slate-500); padding:16px;">Belum ada item atau jasa yang ditambahkan.</td></tr>`;

    const bankHtml = (draft.paymentMethod === 'TRANSFER' && hasBankAccount(activeStore)) ? `
      <div class="receipt-bank">
        <div style="font-size:10px; font-weight:800; color:var(--blue-700); letter-spacing:0.05em;">REKENING PEMBAYARAN TRANSFER</div>
        <div class="mono" style="font-weight:800; color:var(--slate-900); margin-top:3px;">${escapeHtml(formatBankAccount(activeStore))}</div>
      </div>
    ` : '';

    const notesHtml = (draft.notes || '').trim() ? `
      <div class="receipt-notes">
        <div style="font-size:10px; font-weight:800; letter-spacing:0.05em;">CATATAN TAMBAHAN</div>
        <div style="margin-top:3px;">${escapeHtml(draft.notes.trim())}</div>
      </div>
    ` : '';

    const warrantyHtml = (activeStore.warrantyNote || '').trim() ? `
      <div class="receipt-warranty">
        <strong>SYARAT &amp; KETENTUAN GARANSI:</strong><br/>
        ${escapeHtml(activeStore.warrantyNote.trim())}
      </div>
    ` : '';

    document.getElementById('receiptPreview').innerHTML = `
      <div class="receipt-header">
        <div class="receipt-store">
          ${logoHtml}
          <div>
            <h3>${escapeHtml(storeName)}</h3>
            ${(activeStore.tagline || '').trim() ? `<div class="receipt-tagline">${escapeHtml(activeStore.tagline.trim())}</div>` : ''}
            <div class="receipt-meta-text">
              ${(activeStore.address || '').trim() ? `${escapeHtml(activeStore.address.trim())}<br/>` : ''}
              ${(activeStore.whatsapp || '').trim() ? `WhatsApp: ${escapeHtml(activeStore.whatsapp.trim())}` : ''}
            </div>
          </div>
        </div>
        <div class="receipt-inv-col">
          <div class="receipt-doc-label">NOTA SERVIS &amp; PENJUALAN</div>
          <div class="receipt-inv-no">${escapeHtml(draft.invoiceNumber || 'INV-DRAFT')}</div>
          <div class="receipt-date">${escapeHtml(formatDateIndo(draft.date))}</div>
          ${statusBadgeHtml(draft.paymentStatus)}
        </div>
      </div>

      <div class="receipt-box">
        <div class="receipt-cust-grid">
          <div>
            <div class="receipt-box-title">Pelanggan</div>
            <div style="font-weight:800; font-size:13px;">${escapeHtml((draft.customerName || '').trim() || 'Pelanggan Umum')}</div>
          </div>
          <div>
            <div class="receipt-box-title">No. HP / WhatsApp</div>
            <div class="mono" style="font-size:12.5px;">${escapeHtml((draft.customerPhone || '').trim() || '-')}</div>
          </div>
        </div>
      </div>

      ${deviceHtml}

      <table class="receipt-table">
        <thead>
          <tr>
            <th style="width:32px;">NO</th>
            <th>DESKRIPSI ITEM / JASA</th>
            <th class="right" style="width:42px;">QTY</th>
            <th class="right" style="width:100px;">HARGA</th>
            <th class="right" style="width:105px;">SUBTOTAL</th>
          </tr>
        </thead>
        <tbody>${itemsRowsHtml}</tbody>
      </table>

      <div class="receipt-bottom">
        <div class="qr-card">
          <div class="qr-frame">${qrSvg}</div>
          <div style="font-size:10.5px; line-height:1.35;">
            <div style="font-weight:800; color:var(--blue-700);">TANDA TANGAN DIGITAL</div>
            <div style="font-weight:800; margin:2px 0;">${escapeHtml((STATUS_LABELS[draft.paymentStatus] || '').toUpperCase())}</div>
            <div style="color:var(--slate-600);">Scan QR untuk<br/><strong>Konfirmasi WA Toko</strong></div>
          </div>
        </div>
        <div class="totals-card">
          <div class="totals-row"><span>Total Tagihan</span><strong class="mono">${formatRupiah(totals.subtotal)}</strong></div>
          <div class="totals-row"><span>Dibayar / DP</span><strong class="mono">${formatRupiah(totals.amountPaid)}</strong></div>
          <div class="totals-row"><span>Metode Bayar</span><strong>${draft.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai'}</strong></div>
          <div class="totals-divider"></div>
          ${totals.remainingDue > 0
            ? `<div class="totals-row" style="color:var(--red-700); font-weight:800;"><span>Sisa Bayar</span><span class="mono">${formatRupiah(totals.remainingDue)}</span></div>`
            : `<div class="totals-row" style="color:var(--emerald-700); font-weight:800;"><span>Kembalian</span><span class="mono">${formatRupiah(totals.changeDue)}</span></div>`
          }
        </div>
      </div>

      ${bankHtml}
      ${notesHtml}
      ${warrantyHtml}
    `;
  }

  // Offline Canvas Receipt Image Export (PNG / JPG)
  function wrapCanvasText(ctx, text, maxWidth) {
    if (!text) return [];
    const lines = [];
    String(text).split('\n').forEach((para) => {
      const words = para.trim().split(/\s+/).filter(Boolean);
      if (!words.length) {
        lines.push('');
        return;
      }
      let cur = '';
      for (const word of words) {
        const test = cur ? `${cur} ${word}` : word;
        if (ctx.measureText(test).width <= maxWidth) {
          cur = test;
        } else {
          if (cur) lines.push(cur);
          cur = word;
        }
      }
      if (cur) lines.push(cur);
    });
    return lines;
  }

  async function exportIntakeReceiptImage(isJpeg) {
    const activeStore = store;
    const storeName = (activeStore.name || DEFAULT_STORE.name).trim();
    const trackUrl = await resolveTrackingUrl(activeStore, draft.customerPhone);
    const width = 820;
    const padX = 44;
    const contentW = width - padX * 2;
    const scale = 2;
    const dev = draft.device || {};
    const extraNote = (draft.technicianNote || '').trim() || (draft.notes || '').trim();
    const hasPhone = normalizeWa(draft.customerPhone).length >= 8;

    const measCanvas = document.createElement('canvas');
    const mctx = measCanvas.getContext('2d');
    mctx.font = '13px "Segoe UI", Arial, sans-serif';
    const warrantyLines = activeStore.warrantyNote ? wrapCanvasText(mctx, activeStore.warrantyNote, contentW) : [];
    const noteLines = extraNote ? wrapCanvasText(mctx, extraNote, contentW - 28) : [];
    const detailRows = [
      ['Tipe / Merk Unit', (dev.deviceType || '').trim() || '-'],
      ['Nomor Seri (SN)', (dev.serialNumber || '').trim() || '-'],
      ['Keluhan / Kerusakan', (dev.complaint || '').trim() || '-'],
      ['Kelengkapan', (dev.accessories || '').trim() || 'Unit saja'],
      ['Estimasi Selesai', (draft.estimatedFinish || '').trim() || 'Setelah pengecekan teknisi']
    ].map(([lbl, val]) => ({ lbl, lines: wrapCanvasText(mctx, val, contentW - 220).length ? wrapCanvasText(mctx, val, contentW - 220) : ['-'] }));
    const unitBoxH = 38 + detailRows.reduce((s, r) => s + Math.max(32, r.lines.length * 19 + 13), 0);
    const dpH = Number(draft.amountPaid) > 0 ? 64 : 52;
    const totalH = 148 + 86 + unitBoxH + 18 + dpH + 18 + (noteLines.length ? 42 + noteLines.length * 19 + 16 : 0)
      + 134 + 20 + 108 + 20 + (warrantyLines.length ? 42 + warrantyLines.length * 18 : 0) + 38;

    const canvas = document.createElement('canvas');
    canvas.width = width * scale;
    canvas.height = totalH * scale;
    const ctx = canvas.getContext('2d');
    ctx.scale(scale, scale);

    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(0, 0, width, totalH);
    ctx.fillStyle = '#0F172A';
    ctx.fillRect(0, 0, width, 7);
    ctx.fillStyle = '#1D4ED8';
    ctx.fillRect(0, 7, width, 3);

    // Header
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 24px "Segoe UI", Arial, sans-serif';
    ctx.fillText(storeName, padX, 46);
    let hy = 68;
    if ((activeStore.tagline || '').trim()) {
      ctx.fillStyle = '#1D4ED8';
      ctx.font = 'bold 13px "Segoe UI", Arial, sans-serif';
      ctx.fillText(activeStore.tagline.trim(), padX, hy);
      hy += 20;
    }
    ctx.fillStyle = '#475569';
    ctx.font = '13px "Segoe UI", Arial, sans-serif';
    if ((activeStore.address || '').trim()) {
      ctx.fillText(activeStore.address.trim().slice(0, 62), padX, hy);
      hy += 19;
    }
    if ((activeStore.whatsapp || '').trim()) ctx.fillText(`WhatsApp: ${activeStore.whatsapp.trim()}`, padX, hy);

    ctx.textAlign = 'right';
    ctx.fillStyle = '#1D4ED8';
    ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
    ctx.fillText('TANDA TERIMA LAYANAN SERVIS', width - padX, 38);
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 19px Consolas, monospace';
    ctx.fillText(draft.invoiceNumber || 'INV-DRAFT', width - padX, 64);
    ctx.fillStyle = '#475569';
    ctx.font = '13px "Segoe UI", Arial, sans-serif';
    ctx.fillText(`Masuk: ${formatDateIndo(draft.date)}`, width - padX, 84);
    const svcMeta = getSvcMeta(draft.serviceStatus);
    ctx.fillStyle = svcMeta.color;
    ctx.font = 'bold 11.5px "Segoe UI", Arial, sans-serif';
    ctx.fillText(svcMeta.label.toUpperCase(), width - padX, 108);
    ctx.textAlign = 'left';

    let y = 132;
    ctx.strokeStyle = '#E2E8F0';
    ctx.beginPath(); ctx.moveTo(padX, y); ctx.lineTo(width - padX, y); ctx.stroke();
    y += 18;

    // Customer
    ctx.fillStyle = '#F8FAFC';
    ctx.fillRect(padX, y, contentW, 68);
    ctx.strokeRect(padX, y, contentW, 68);
    ctx.fillStyle = '#64748B';
    ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
    ctx.fillText('NAMA PELANGGAN', padX + 16, y + 22);
    ctx.fillText('NO. HP / WHATSAPP', padX + contentW / 2, y + 22);
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 15px "Segoe UI", Arial, sans-serif';
    ctx.fillText((draft.customerName || '').trim() || 'Pelanggan Umum', padX + 16, y + 48);
    ctx.font = '14px Consolas, monospace';
    ctx.fillText((draft.customerPhone || '').trim() || '-', padX + contentW / 2, y + 48);
    y += 86;

    // Unit details table
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(padX, y, contentW, unitBoxH);
    ctx.strokeStyle = '#CBD5E1';
    ctx.strokeRect(padX, y, contentW, unitBoxH);
    ctx.fillStyle = '#0F172A';
    ctx.fillRect(padX, y, contentW, 36);
    ctx.fillStyle = '#FFFFFF';
    ctx.font = 'bold 11.5px "Segoe UI", Arial, sans-serif';
    ctx.fillText('DETAIL UNIT DITERIMA', padX + 14, y + 23);
    ctx.textAlign = 'right';
    ctx.fillStyle = '#38BDF8';
    ctx.fillText('KONDISI AWAL', width - padX - 14, y + 23);
    ctx.textAlign = 'left';

    let dy = y + 36;
    detailRows.forEach((r, idx) => {
      const rh = Math.max(32, r.lines.length * 19 + 13);
      if (idx % 2 === 1) {
        ctx.fillStyle = '#F8FAFC';
        ctx.fillRect(padX + 1, dy, contentW - 2, rh);
      }
      ctx.fillStyle = '#64748B';
      ctx.font = 'bold 12px "Segoe UI", Arial, sans-serif';
      ctx.fillText(r.lbl, padX + 14, dy + 21);
      ctx.fillStyle = '#0F172A';
      ctx.font = idx === 0 ? 'bold 13.5px "Segoe UI", Arial, sans-serif' : idx === 1 ? '13px Consolas, monospace' : '13px "Segoe UI", Arial, sans-serif';
      let ly = dy + 21;
      r.lines.forEach((ln) => { ctx.fillText(ln, padX + 200, ly); ly += 19; });
      if (idx < detailRows.length - 1) {
        ctx.strokeStyle = '#E2E8F0';
        ctx.beginPath(); ctx.moveTo(padX + 10, dy + rh); ctx.lineTo(width - padX - 10, dy + rh); ctx.stroke();
      }
      dy += rh;
    });
    y += unitBoxH + 18;

    // DP or Cost Banner
    if (Number(draft.amountPaid) > 0) {
      ctx.fillStyle = '#ECFDF5';
      ctx.fillRect(padX, y, contentW, dpH);
      ctx.strokeStyle = '#A7F3D0';
      ctx.strokeRect(padX, y, contentW, dpH);
      ctx.fillStyle = '#15803D';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('UANG MUKA / DP DITERIMA', padX + 16, y + 23);
      ctx.fillStyle = '#166534';
      ctx.font = '12.5px "Segoe UI", Arial, sans-serif';
      ctx.fillText(`Metode: ${draft.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai'}`, padX + 16, y + 45);
      ctx.textAlign = 'right';
      ctx.font = 'bold 17px Consolas, monospace';
      ctx.fillText(formatRupiah(draft.amountPaid), width - padX - 16, y + 40);
      ctx.textAlign = 'left';
    } else {
      ctx.fillStyle = '#EFF6FF';
      ctx.fillRect(padX, y, contentW, dpH);
      ctx.strokeStyle = '#BFDBFE';
      ctx.strokeRect(padX, y, contentW, dpH);
      ctx.fillStyle = '#1E3A8A';
      ctx.font = '12.5px "Segoe UI", Arial, sans-serif';
      ctx.fillText('Biaya perbaikan & sparepart akan diinformasikan setelah pengecekan teknisi selesai.', padX + 16, y + 31);
    }
    y += dpH + 18;

    if (noteLines.length) {
      const h = 34 + noteLines.length * 19;
      ctx.fillStyle = '#FFFBEB';
      ctx.fillRect(padX, y, contentW, h);
      ctx.strokeStyle = '#FDE68A';
      ctx.strokeRect(padX, y, contentW, h);
      ctx.fillStyle = '#92400E';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('CATATAN PENERIMAAN', padX + 14, y + 19);
      ctx.font = '12.5px "Segoe UI", Arial, sans-serif';
      let ny = y + 38;
      noteLines.forEach((l) => { ctx.fillText(l, padX + 14, ny); ny += 19; });
      y += h + 16;
    }

    // QR Tracking Box
    const qrCanvas = document.createElement('canvas');
    if (window.NotaQR) window.NotaQR.drawToCanvas(qrCanvas, trackUrl, 116, 2);
    ctx.fillStyle = '#F8FAFC';
    ctx.fillRect(padX, y, contentW, 134);
    ctx.strokeStyle = '#E2E8F0';
    ctx.strokeRect(padX, y, contentW, 134);
    if (qrCanvas.width) ctx.drawImage(qrCanvas, padX + 14, y + 12, 110, 110);
    ctx.fillStyle = '#1D4ED8';
    ctx.font = 'bold 11.5px "Segoe UI", Arial, sans-serif';
    ctx.fillText('PANTAU PROGRES SERVIS REALTIME', padX + 140, y + 36);
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 14px "Segoe UI", Arial, sans-serif';
    ctx.fillText(hasPhone ? 'Scan QR ini untuk memantau status unit Anda' : 'Scan QR lalu masukkan No. WA pelanggan', padX + 140, y + 62);
    ctx.fillStyle = '#64748B';
    ctx.font = '11px Consolas, monospace';
    wrapCanvasText(ctx, trackUrl, contentW - 160).slice(0, 2).forEach((ln, i) => {
      ctx.fillText(ln, padX + 140, y + 86 + i * 16);
    });
    y += 154;

    // Signatures
    const sigGap = 20;
    const sigW = (contentW - sigGap) / 2;
    ctx.fillStyle = '#F8FAFC';
    ctx.strokeStyle = '#E2E8F0';
    ctx.fillRect(padX, y, sigW, 108); ctx.strokeRect(padX, y, sigW, 108);
    ctx.fillRect(padX + sigW + sigGap, y, sigW, 108); ctx.strokeRect(padX + sigW + sigGap, y, sigW, 108);
    ctx.textAlign = 'center';
    ctx.fillStyle = '#475569';
    ctx.font = '12px "Segoe UI", Arial, sans-serif';
    ctx.fillText('Yang Menyerahkan,', padX + sigW / 2, y + 24);
    ctx.fillText('Penerima / Teknisi,', padX + sigW + sigGap + sigW / 2, y + 24);
    ctx.strokeStyle = '#94A3B8';
    ctx.beginPath();
    ctx.moveTo(padX + 26, y + 76); ctx.lineTo(padX + sigW - 26, y + 76);
    ctx.moveTo(padX + sigW + sigGap + 26, y + 76); ctx.lineTo(padX + contentW - 26, y + 76);
    ctx.stroke();
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 12.5px "Segoe UI", Arial, sans-serif';
    ctx.fillText(((draft.customerName || '').trim() || 'Pelanggan').slice(0, 28), padX + sigW / 2, y + 95);
    ctx.fillText(storeName.slice(0, 28), padX + sigW + sigGap + sigW / 2, y + 95);
    ctx.textAlign = 'left';
    y += 128;

    if (warrantyLines.length) {
      ctx.strokeStyle = '#E2E8F0';
      ctx.beginPath(); ctx.moveTo(padX, y); ctx.lineTo(width - padX, y); ctx.stroke();
      y += 18;
      ctx.fillStyle = '#64748B';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('SYARAT & KETENTUAN PENERIMAAN', padX, y);
      y += 18;
      ctx.font = '12px "Segoe UI", Arial, sans-serif';
      warrantyLines.forEach((l) => { ctx.fillText(l, padX, y); y += 18; });
    }

    const mime = isJpeg ? 'image/jpeg' : 'image/png';
    const ext = isJpeg ? 'jpg' : 'png';
    const safeInv = (draft.invoiceNumber || 'Nota').replace(/[^a-zA-Z0-9_-]/g, '_');
    canvas.toBlob((blob) => {
      if (!blob) return showToast('Gagal membuat gambar tanda terima.');
      triggerDownload(blob, `TandaTerima_${safeInv}.${ext}`);
      showToast(`Gambar TandaTerima_${safeInv}.${ext} berhasil diunduh.`);
    }, mime, 0.95);
  }

  function exportReceiptImage(isJpeg) {
    if (previewDocMode === 'TANDA_TERIMA') {
      exportIntakeReceiptImage(isJpeg);
      return;
    }
    const totals = calcTotals(draft);
    const activeStore = store;
    const storeName = (activeStore.name || DEFAULT_STORE.name).trim();
    const validItems = draft.items.filter((it) => (it.name || '').trim() || Number(it.unitPrice) > 0);
    const width = 820;
    const padX = 44;
    const contentW = width - padX * 2;
    const scale = 2;

    const measCanvas = document.createElement('canvas');
    const mctx = measCanvas.getContext('2d');
    mctx.font = '13px "Segoe UI", Arial, sans-serif';
    const warrantyLines = activeStore.warrantyNote ? wrapCanvasText(mctx, activeStore.warrantyNote, contentW) : [];
    const noteLines = draft.notes.trim() ? wrapCanvasText(mctx, draft.notes.trim(), contentW - 28) : [];
    const bankLine = draft.paymentMethod === 'TRANSFER' && hasBankAccount(activeStore) ? formatBankAccount(activeStore) : '';
    const itemHeight = Math.max(1, validItems.length) * 48;
    const devRows = [];
    if (draft.device.deviceType.trim()) devRows.push(`Tipe: ${draft.device.deviceType.trim()}`);
    if (draft.device.serialNumber.trim()) devRows.push(`SN: ${draft.device.serialNumber.trim()}`);
    if (draft.device.complaint.trim()) devRows.push(`Keluhan: ${draft.device.complaint.trim()}`);
    if (draft.device.accessories.trim()) devRows.push(`Kelengkapan: ${draft.device.accessories.trim()}`);
    const devBoxH = devRows.length ? 36 + devRows.length * 22 : 0;

    const totalH = 155 + 88 + (devBoxH ? devBoxH + 16 : 0) + 46 + itemHeight + 170
      + (bankLine ? 70 : 0)
      + (noteLines.length ? 42 + noteLines.length * 19 : 0)
      + (warrantyLines.length ? 42 + warrantyLines.length * 18 : 0) + 40;

    const canvas = document.createElement('canvas');
    canvas.width = width * scale;
    canvas.height = totalH * scale;
    const ctx = canvas.getContext('2d');
    ctx.scale(scale, scale);

    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(0, 0, width, totalH);
    ctx.fillStyle = '#1D4ED8';
    ctx.fillRect(0, 0, width, 7);

    // Header
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 24px "Segoe UI", Arial, sans-serif';
    ctx.fillText(storeName, padX, 46);
    let hy = 68;
    if ((activeStore.tagline || '').trim()) {
      ctx.fillStyle = '#1D4ED8';
      ctx.font = 'bold 13px "Segoe UI", Arial, sans-serif';
      ctx.fillText(activeStore.tagline.trim(), padX, hy);
      hy += 20;
    }
    ctx.fillStyle = '#475569';
    ctx.font = '13px "Segoe UI", Arial, sans-serif';
    if ((activeStore.address || '').trim()) {
      ctx.fillText(activeStore.address.trim().slice(0, 62), padX, hy);
      hy += 19;
    }
    if ((activeStore.whatsapp || '').trim()) {
      ctx.fillText(`WhatsApp: ${activeStore.whatsapp.trim()}`, padX, hy);
    }

    ctx.textAlign = 'right';
    ctx.fillStyle = '#1D4ED8';
    ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
    ctx.fillText('NOTA RESMI SERVIS & PENJUALAN', width - padX, 38);
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 19px Consolas, monospace';
    ctx.fillText(draft.invoiceNumber || 'INV-DRAFT', width - padX, 64);
    ctx.fillStyle = '#475569';
    ctx.font = '13px "Segoe UI", Arial, sans-serif';
    ctx.fillText(formatDateIndo(draft.date), width - padX, 84);
    ctx.fillStyle = draft.paymentStatus === 'LUNAS' ? '#15803D' : draft.paymentStatus === 'DP' ? '#B45309' : '#B91C1C';
    ctx.font = 'bold 12px "Segoe UI", Arial, sans-serif';
    ctx.fillText((STATUS_LABELS[draft.paymentStatus] || 'BELUM LUNAS').toUpperCase(), width - padX, 108);
    ctx.textAlign = 'left';

    let y = 132;
    ctx.strokeStyle = '#E2E8F0';
    ctx.beginPath(); ctx.moveTo(padX, y); ctx.lineTo(width - padX, y); ctx.stroke();
    y += 18;

    // Customer box
    ctx.fillStyle = '#F8FAFC';
    ctx.fillRect(padX, y, contentW, 68);
    ctx.strokeRect(padX, y, contentW, 68);
    ctx.fillStyle = '#64748B';
    ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
    ctx.fillText('PELANGGAN', padX + 16, y + 22);
    ctx.fillText('NO. HP / WHATSAPP', padX + contentW / 2, y + 22);
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 15px "Segoe UI", Arial, sans-serif';
    ctx.fillText(draft.customerName.trim() || 'Pelanggan Umum', padX + 16, y + 48);
    ctx.font = '14px Consolas, monospace';
    ctx.fillText(draft.customerPhone.trim() || '-', padX + contentW / 2, y + 48);
    y += 86;

    if (devRows.length) {
      ctx.fillStyle = '#F8FAFC';
      ctx.fillRect(padX, y, contentW, devBoxH);
      ctx.strokeRect(padX, y, contentW, devBoxH);
      ctx.fillStyle = '#64748B';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('DETAIL PERANGKAT SERVIS', padX + 16, y + 20);
      ctx.fillStyle = '#0F172A';
      ctx.font = '13px "Segoe UI", Arial, sans-serif';
      let dy = y + 40;
      devRows.forEach((line) => {
        ctx.fillText(line.slice(0, 88), padX + 16, dy);
        dy += 22;
      });
      y += devBoxH + 16;
    }

    // Items header
    ctx.fillStyle = '#0F172A';
    ctx.fillRect(padX, y, contentW, 36);
    ctx.fillStyle = '#FFFFFF';
    ctx.font = 'bold 12px "Segoe UI", Arial, sans-serif';
    ctx.fillText('NO', padX + 14, y + 23);
    ctx.fillText('DESKRIPSI ITEM / JASA', padX + 54, y + 23);
    ctx.textAlign = 'right';
    ctx.fillText('QTY', padX + 430, y + 23);
    ctx.fillText('HARGA', padX + 575, y + 23);
    ctx.fillText('SUBTOTAL', width - padX - 14, y + 23);
    ctx.textAlign = 'left';
    y += 38;

    if (!validItems.length) {
      ctx.fillStyle = '#64748B';
      ctx.font = '13px "Segoe UI", Arial, sans-serif';
      ctx.fillText('Belum ada item atau jasa yang ditambahkan.', padX + 14, y + 28);
      y += 48;
    } else {
      validItems.forEach((it, idx) => {
        if (idx % 2 === 1) {
          ctx.fillStyle = '#F8FAFC';
          ctx.fillRect(padX, y, contentW, 48);
        }
        const sub = Math.max(0, Number(it.qty) || 0) * Math.max(0, Number(it.unitPrice) || 0);
        ctx.fillStyle = '#64748B';
        ctx.font = '12px Consolas, monospace';
        ctx.fillText(String(idx + 1).padStart(2, '0'), padX + 14, y + 22);
        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 13.5px "Segoe UI", Arial, sans-serif';
        ctx.fillText((it.name || 'Item / Jasa').slice(0, 44), padX + 54, y + 22);
        ctx.fillStyle = '#64748B';
        ctx.font = '11px "Segoe UI", Arial, sans-serif';
        ctx.fillText(it.category === 'PENJUALAN_PART' ? 'Penjualan Part' : 'Servis', padX + 54, y + 39);
        ctx.textAlign = 'right';
        ctx.fillStyle = '#0F172A';
        ctx.font = '13px Consolas, monospace';
        ctx.fillText(String(it.qty), padX + 430, y + 24);
        ctx.fillText(formatRupiah(it.unitPrice), padX + 575, y + 24);
        ctx.font = 'bold 13px Consolas, monospace';
        ctx.fillText(formatRupiah(sub), width - padX - 14, y + 24);
        ctx.textAlign = 'left';
        ctx.strokeStyle = '#E2E8F0';
        ctx.beginPath(); ctx.moveTo(padX, y + 48); ctx.lineTo(width - padX, y + 48); ctx.stroke();
        y += 48;
      });
    }

    y += 20;
    // QR left box
    const qrCanvas = document.createElement('canvas');
    if (window.NotaQR) {
      window.NotaQR.drawToCanvas(qrCanvas, buildWhatsAppConfirmUrl(activeStore, draft.invoiceNumber), 116, 2);
    }
    ctx.fillStyle = '#F8FAFC';
    ctx.fillRect(padX, y, 350, 134);
    ctx.strokeStyle = '#E2E8F0';
    ctx.strokeRect(padX, y, 350, 134);
    if (qrCanvas.width) ctx.drawImage(qrCanvas, padX + 12, y + 12, 110, 110);
    ctx.fillStyle = '#1D4ED8';
    ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
    ctx.fillText('TANDA TANGAN DIGITAL', padX + 134, y + 36);
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 14px "Segoe UI", Arial, sans-serif';
    ctx.fillText((STATUS_LABELS[draft.paymentStatus] || '').toUpperCase(), padX + 134, y + 58);
    ctx.fillStyle = '#475569';
    ctx.font = '12px "Segoe UI", Arial, sans-serif';
    ctx.fillText('Scan QR untuk konfirmasi', padX + 134, y + 82);
    ctx.fillText('WhatsApp Toko', padX + 134, y + 100);

    // Totals right box
    const tx = width - padX - 350;
    ctx.fillStyle = '#F8FAFC';
    ctx.fillRect(tx, y, 350, 134);
    ctx.strokeRect(tx, y, 350, 134);
    ctx.fillStyle = '#475569';
    ctx.font = '13px "Segoe UI", Arial, sans-serif';
    ctx.fillText('Total Tagihan', tx + 16, y + 28);
    ctx.fillText('Dibayar / DP', tx + 16, y + 54);
    ctx.fillText('Metode Bayar', tx + 16, y + 80);
    ctx.textAlign = 'right';
    ctx.fillStyle = '#0F172A';
    ctx.font = 'bold 14px Consolas, monospace';
    ctx.fillText(formatRupiah(totals.subtotal), tx + 334, y + 28);
    ctx.fillText(formatRupiah(totals.amountPaid), tx + 334, y + 54);
    ctx.font = 'bold 13px "Segoe UI", Arial, sans-serif';
    ctx.fillText(draft.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai', tx + 334, y + 80);
    ctx.textAlign = 'left';
    ctx.strokeStyle = '#CBD5E1';
    ctx.beginPath(); ctx.moveTo(tx + 16, y + 94); ctx.lineTo(tx + 334, y + 94); ctx.stroke();
    ctx.font = 'bold 14px "Segoe UI", Arial, sans-serif';
    if (totals.remainingDue > 0) {
      ctx.fillStyle = '#B91C1C';
      ctx.fillText('Sisa Bayar', tx + 16, y + 118);
      ctx.textAlign = 'right';
      ctx.font = 'bold 15px Consolas, monospace';
      ctx.fillText(formatRupiah(totals.remainingDue), tx + 334, y + 118);
    } else {
      ctx.fillStyle = '#15803D';
      ctx.fillText('Kembalian', tx + 16, y + 118);
      ctx.textAlign = 'right';
      ctx.font = 'bold 15px Consolas, monospace';
      ctx.fillText(formatRupiah(totals.changeDue), tx + 334, y + 118);
    }
    ctx.textAlign = 'left';
    y += 154;

    if (bankLine) {
      ctx.fillStyle = '#EFF6FF';
      ctx.fillRect(padX, y, contentW, 54);
      ctx.strokeStyle = '#BFDBFE';
      ctx.strokeRect(padX, y, contentW, 54);
      ctx.fillStyle = '#1D4ED8';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('REKENING PEMBAYARAN TRANSFER', padX + 14, y + 20);
      ctx.fillStyle = '#0F172A';
      ctx.font = 'bold 14px Consolas, monospace';
      ctx.fillText(bankLine, padX + 14, y + 40);
      y += 70;
    }

    if (noteLines.length) {
      const h = 30 + noteLines.length * 19;
      ctx.fillStyle = '#FFFBEB';
      ctx.fillRect(padX, y, contentW, h);
      ctx.strokeStyle = '#FDE68A';
      ctx.strokeRect(padX, y, contentW, h);
      ctx.fillStyle = '#92400E';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('CATATAN TAMBAHAN', padX + 14, y + 18);
      ctx.font = '12.5px "Segoe UI", Arial, sans-serif';
      let ny = y + 36;
      noteLines.forEach((l) => { ctx.fillText(l, padX + 14, ny); ny += 19; });
      y += h + 16;
    }

    if (warrantyLines.length) {
      ctx.strokeStyle = '#E2E8F0';
      ctx.beginPath(); ctx.moveTo(padX, y); ctx.lineTo(width - padX, y); ctx.stroke();
      y += 18;
      ctx.fillStyle = '#64748B';
      ctx.font = 'bold 11px "Segoe UI", Arial, sans-serif';
      ctx.fillText('SYARAT & KETENTUAN GARANSI', padX, y);
      y += 18;
      ctx.font = '12px "Segoe UI", Arial, sans-serif';
      warrantyLines.forEach((l) => { ctx.fillText(l, padX, y); y += 18; });
    }

    const mime = isJpeg ? 'image/jpeg' : 'image/png';
    const ext = isJpeg ? 'jpg' : 'png';
    const safeInv = (draft.invoiceNumber || 'Nota').replace(/[^a-zA-Z0-9_-]/g, '_');
    canvas.toBlob((blob) => {
      if (!blob) return showToast('Gagal membuat gambar nota.');
      triggerDownload(blob, `Nota_${safeInv}.${ext}`);
      showToast(`Gambar Nota_${safeInv}.${ext} berhasil diunduh.`);
    }, mime, 0.95);
  }

  function triggerDownload(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    setTimeout(() => {
      a.remove();
      URL.revokeObjectURL(url);
    }, 300);
  }

  // Service Warranty Check (90 days from receipt issue date by SN)
  const WARRANTY_DAYS = 90;
  const IGNORED_SN_VALUES = new Set(['-', '--', 'NA', 'N/A', 'NONE', 'TIDAKADA', 'TIDAK ADA', 'NULL', '0', '00', '000', '0000']);

  function normalizeSn(raw) {
    const upper = String(raw || '').trim().toUpperCase();
    if (!upper || IGNORED_SN_VALUES.has(upper)) return '';
    const cleaned = upper.replace(/[\s-]+/g, '');
    if (cleaned.length < 3 || IGNORED_SN_VALUES.has(cleaned)) return '';
    return cleaned;
  }

  function parseIsoEpochDay(isoDate) {
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(isoDate || '').trim());
    if (!m) return null;
    const y = Number(m[1]);
    const mo = Number(m[2]);
    const d = Number(m[3]);
    if (mo < 1 || mo > 12 || d < 1 || d > 31) return null;
    const dt = new Date(Date.UTC(y, mo - 1, d));
    if (dt.getUTCFullYear() !== y || dt.getUTCMonth() !== mo - 1 || dt.getUTCDate() !== d) return null;
    return Math.floor(dt.getTime() / 86400000);
  }

  function addDaysIso(isoDate, days) {
    const day = parseIsoEpochDay(isoDate);
    if (day === null) return isoDate;
    const dt = new Date((day + days) * 86400000);
    const y = dt.getUTCFullYear();
    const mo = String(dt.getUTCMonth() + 1).padStart(2, '0');
    const d = String(dt.getUTCDate()).padStart(2, '0');
    return `${y}-${mo}-${d}`;
  }

  function checkWarrantyBySn(sn, referenceDate = todayIso(), excludeReceiptId = null) {
    const normalizedSn = normalizeSn(sn);
    if (!normalizedSn) return { status: 'INVALID' };
    const refDay = parseIsoEpochDay(referenceDate) ?? parseIsoEpochDay(todayIso());
    if (refDay === null) return { status: 'NOT_FOUND', normalizedSn };

    const candidates = history
      .filter((r) => r.id !== excludeReceiptId && r.serviceStatus !== 'BATAL')
      .map((r) => ({
        rec: r,
        sn: normalizeSn(r.device && r.device.serialNumber),
        day: parseIsoEpochDay(r.date),
        createdAt: Number(r.createdAt || 0)
      }))
      .filter((x) => x.sn === normalizedSn && x.day !== null);

    if (!candidates.length) return { status: 'NOT_FOUND', normalizedSn };

    const past = candidates.filter((x) => x.day <= refDay);
    const pool = past.length ? past : candidates;
    pool.sort((a, b) => (b.day - a.day) || (b.createdAt - a.createdAt));
    const chosen = pool[0];
    const daysElapsed = Math.max(0, refDay - chosen.day);
    const isActive = daysElapsed < WARRANTY_DAYS;
    return {
      status: isActive ? 'ACTIVE' : 'EXPIRED',
      isActiveWarranty: isActive,
      matchedReceipt: chosen.rec,
      normalizedSn,
      daysElapsed,
      remainingDays: isActive ? WARRANTY_DAYS - daysElapsed : 0,
      expiredDaysAgo: isActive ? 0 : daysElapsed - WARRANTY_DAYS,
      warrantyUntilDate: addDaysIso(chosen.rec.date, WARRANTY_DAYS)
    };
  }

  function findActiveWarrantyForReceipts() {
    const grouped = new Map();
    for (const rec of history) {
      if (rec.serviceStatus === 'BATAL') continue;
      const sn = normalizeSn(rec.device && rec.device.serialNumber);
      if (!sn) continue;
      const day = parseIsoEpochDay(rec.date);
      if (day === null) continue;
      if (!grouped.has(sn)) grouped.set(sn, []);
      grouped.get(sn).push({ rec, day, createdAt: Number(rec.createdAt || 0) });
    }
    const result = new Map();
    for (const [sn, entries] of grouped.entries()) {
      if (entries.length < 2) continue;
      entries.sort((a, b) => (a.day - b.day) || (a.createdAt - b.createdAt));
      for (let i = 1; i < entries.length; i += 1) {
        const cur = entries[i];
        const prev = entries[i - 1];
        const daysElapsed = cur.day - prev.day;
        if (daysElapsed >= 0 && daysElapsed < WARRANTY_DAYS) {
          result.set(cur.rec.id, {
            isActiveWarranty: true,
            matchedReceipt: prev.rec,
            normalizedSn: sn,
            daysElapsed,
            remainingDays: WARRANTY_DAYS - daysElapsed,
            warrantyUntilDate: addDaysIso(prev.rec.date, WARRANTY_DAYS)
          });
        }
      }
    }
    return result;
  }

  function openReceiptInEditor(rec) {
    if (!rec) return;
    draft = JSON.parse(JSON.stringify(rec));
    isSavedInHistory = true;
    showDeviceSection = hasDeviceDetails(draft.device || {});
    renderEditorFields();
    switchTab('editor');
    showToast(`Nota ${rec.invoiceNumber} dimuat.`);
  }

  function renderWarrantyResult(res) {
    const box = document.getElementById('warrantyResultBox');
    const clearBtn = document.getElementById('btnClearWarranty');
    const inputEl = document.getElementById('warrantySnInput');
    if (!box) return;
    if (clearBtn) clearBtn.style.display = (inputEl && inputEl.value.trim()) ? '' : 'none';

    if (!res || res.status === 'IDLE') {
      box.innerHTML = '';
      return;
    }
    if (res.status === 'INVALID') {
      box.innerHTML = `<div class="warranty-result warranty-notfound">Masukkan nomor seri (SN) yang valid minimal 3 karakter.</div>`;
      return;
    }
    if (res.status === 'NOT_FOUND') {
      box.innerHTML = `<div class="warranty-result warranty-notfound">Nomor seri <span class="mono"><strong>${escapeHtml(res.normalizedSn)}</strong></span> tidak ditemukan di riwayat nota.</div>`;
      return;
    }

    const rec = res.matchedReceipt;
    const unitText = (rec.device && rec.device.deviceType) || 'Unit Servis';
    const custText = rec.customerName || 'Pelanggan Umum';

    if (res.status === 'ACTIVE') {
      box.innerHTML = `
        <div class="warranty-result warranty-active">
          <div class="warranty-result-title">MASIH GARANSI SERVIS</div>
          <div>Kembali <strong>${res.daysElapsed} hari</strong> setelah nota terbit · Sisa garansi <strong>${res.remainingDays} hari</strong></div>
          <div class="warranty-result-meta">
            <span class="mono"><strong>${escapeHtml(rec.invoiceNumber)}</strong></span> · ${escapeHtml(custText)}<br/>
            ${escapeHtml(unitText)} · Terbit: ${escapeHtml(formatDateIndo(rec.date))} · Berlaku s/d: <strong>${escapeHtml(formatDateIndo(res.warrantyUntilDate))}</strong>
          </div>
          <div class="warranty-result-actions">
            <button type="button" class="btn btn-outline btn-sm" id="btnOpenWarrantyReceipt">Lihat Nota Sebelumnya</button>
          </div>
        </div>
      `;
    } else {
      box.innerHTML = `
        <div class="warranty-result warranty-expired">
          <div class="warranty-result-title">GARANSI SERVIS BERAKHIR</div>
          <div>Sudah <strong>${res.daysElapsed} hari</strong> sejak nota terbit (lewat <strong>${res.expiredDaysAgo} hari</strong> dari batas ${WARRANTY_DAYS} hari)</div>
          <div class="warranty-result-meta">
            <span class="mono"><strong>${escapeHtml(rec.invoiceNumber)}</strong></span> · ${escapeHtml(custText)} · ${escapeHtml(unitText)} · Terbit: ${escapeHtml(formatDateIndo(rec.date))}
          </div>
          <div class="warranty-result-actions">
            <button type="button" class="btn btn-outline btn-sm" id="btnOpenWarrantyReceipt">Lihat Nota Sebelumnya</button>
          </div>
        </div>
      `;
    }

    const openBtn = document.getElementById('btnOpenWarrantyReceipt');
    if (openBtn) openBtn.addEventListener('click', () => openReceiptInEditor(rec));
  }

  function runWarrantyCheck(rawSn) {
    const inputEl = document.getElementById('warrantySnInput');
    if (inputEl && typeof rawSn === 'string') inputEl.value = rawSn;
    const sn = inputEl ? inputEl.value : String(rawSn || '');
    const res = checkWarrantyBySn(sn);
    renderWarrantyResult(res);
    if (res.status === 'ACTIVE') {
      showToast(`Masih Garansi Servis! Kembali ${res.daysElapsed} hari setelah ${res.matchedReceipt.invoiceNumber} (sisa ${res.remainingDays} hari).`);
    } else if (res.status === 'EXPIRED') {
      showToast(`Garansi servis berakhir (${res.daysElapsed} hari sejak ${res.matchedReceipt.invoiceNumber}).`);
    } else if (res.status === 'NOT_FOUND') {
      showToast('Nomor seri tidak ditemukan di riwayat nota.');
    } else if (res.status === 'INVALID') {
      showToast('Masukkan nomor seri (SN) minimal 3 karakter.');
    }
  }

  // History
  function renderHistory() {
    let totalBilling = 0;
    let totalCollected = 0;
    let totalRemaining = 0;
    history.forEach((rec) => {
      const t = calcTotals(rec);
      totalBilling += t.subtotal;
      totalCollected += Math.min(t.amountPaid, t.subtotal);
      totalRemaining += t.remainingDue;
    });
    document.getElementById('historyTotalBilling').textContent = formatRupiah(totalBilling);
    document.getElementById('historySummarySub').textContent = `${history.length} nota tersimpan`;
    document.getElementById('historyCollected').textContent = formatRupiah(totalCollected);
    document.getElementById('historyRemaining').textContent = formatRupiah(totalRemaining);

    const activeWarrantyMap = findActiveWarrantyForReceipts();
    const q = document.getElementById('historySearch').value.trim().toLowerCase();
    const qNorm = normalizeSn(q);
    const filtered = history.filter((r) => {
      if (historyFilter !== 'ALL' && r.paymentStatus !== historyFilter) return false;
      if (!q) return true;
      const rawSn = (r.device && r.device.serialNumber) || '';
      const snHit = rawSn.toLowerCase().includes(q) || (qNorm && normalizeSn(rawSn).includes(qNorm));
      return (r.customerName || '').toLowerCase().includes(q)
        || (r.invoiceNumber || '').toLowerCase().includes(q)
        || (r.customerPhone || '').toLowerCase().includes(q)
        || ((r.device && r.device.deviceType) || '').toLowerCase().includes(q)
        || snHit;
    });

    const listEl = document.getElementById('historyList');
    if (!filtered.length) {
      listEl.innerHTML = `<div class="card empty-state">${history.length ? 'Tidak ada nota yang cocok dengan filter.' : 'Belum ada riwayat nota tersimpan.'}</div>`;
      return;
    }

    listEl.innerHTML = filtered.map((rec) => {
      const t = calcTotals(rec);
      const cls = rec.paymentStatus === 'LUNAS' ? 'lunas' : rec.paymentStatus === 'DP' ? 'dp' : 'belum';
      const snText = (rec.device && rec.device.serialNumber ? String(rec.device.serialNumber).trim() : '');
      const wInfo = activeWarrantyMap.get(rec.id);
      return `
        <div class="history-card ${cls}" data-id="${escapeHtml(rec.id)}">
          <div>
            <div style="font-weight:800; font-size:15px;">${escapeHtml(rec.customerName || 'Pelanggan Umum')}</div>
            <div class="mono" style="font-size:12.5px; color:var(--blue-700); font-weight:700;">${escapeHtml(rec.invoiceNumber)}</div>
            <div style="font-size:12px; color:var(--slate-500); margin-top:2px;">
              ${escapeHtml(formatDateIndo(rec.date))} · ${(rec.items || []).length} item · ${rec.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai'}
              ${rec.device && rec.device.deviceType ? ` · ${escapeHtml(rec.device.deviceType)}` : ''}
            </div>
            ${snText ? `<button type="button" class="warranty-sn-chip mono h-sn" data-sn="${escapeHtml(snText)}">SN: ${escapeHtml(snText)}</button>` : ''}
            ${wInfo ? `
              <div class="warranty-card-banner">
                <span>Masih Garansi Servis · Kembali ${wInfo.daysElapsed} hari dari ${escapeHtml(wInfo.matchedReceipt.invoiceNumber)} (sisa ${wInfo.remainingDays} hari)</span>
                <button type="button" class="warranty-card-link h-warranty-prev" data-prev-id="${escapeHtml(wInfo.matchedReceipt.id)}">Lihat Nota</button>
              </div>
            ` : ''}
          </div>
          <div style="display:flex; align-items:center; gap:14px; flex-wrap:wrap;">
            <div style="text-align:right;">
              <div class="mono" style="font-weight:800; font-size:15px;">${formatRupiah(t.subtotal)}</div>
              ${statusBadgeHtml(rec.paymentStatus)}<br/>
              ${svcBadgeHtml(rec.serviceStatus, rec.progressPercent)}
            </div>
            <div style="display:flex; gap:6px; flex-wrap:wrap;">
              <button type="button" class="btn btn-outline btn-sm h-edit">Edit / Pratinjau</button>
              <button type="button" class="btn btn-soft-blue btn-sm h-prog">Progres</button>
              <button type="button" class="btn btn-soft-green btn-sm h-wa">WA</button>
              <button type="button" class="btn btn-ghost-danger btn-sm h-del">Hapus</button>
            </div>
          </div>
        </div>
      `;
    }).join('');

    listEl.querySelectorAll('.history-card').forEach((card) => {
      const id = card.dataset.id;
      const rec = history.find((r) => r.id === id);
      if (!rec) return;
      const snBtn = card.querySelector('.h-sn');
      if (snBtn) {
        snBtn.addEventListener('click', () => {
          runWarrantyCheck(snBtn.dataset.sn || '');
        });
      }
      const prevBtn = card.querySelector('.h-warranty-prev');
      if (prevBtn) {
        prevBtn.addEventListener('click', () => {
          const prevRec = history.find((r) => r.id === prevBtn.dataset.prevId);
          if (prevRec) openReceiptInEditor(prevRec);
        });
      }
      card.querySelector('.h-edit').addEventListener('click', () => openReceiptInEditor(rec));
      card.querySelector('.h-prog').addEventListener('click', () => {
        openServiceProgressModal(rec);
      });
      card.querySelector('.h-wa').addEventListener('click', () => {
        openWhatsAppForReceipt(rec, rec.storeSnapshot || store);
      });
      card.querySelector('.h-del').addEventListener('click', () => {
        if (!confirm(`Hapus nota ${rec.invoiceNumber}?`)) return;
        const phoneToRemove = rec.customerPhone || '';
        history = history.filter((r) => r.id !== id);
        saveJson(STORAGE_KEYS.history, history);
        if (window.NotaServisSync) window.NotaServisSync.deleteReceipt(id, phoneToRemove);
        if (draft.id === id) isSavedInHistory = false;
        renderHeader();
        renderHistory();
        showToast('Nota dihapus dari riwayat.');
      });
    });
  }

  function openServiceProgressModal(rec) {
    const modal = document.getElementById('serviceProgressModal');
    if (!modal || !rec) return;
    svcModalTargetId = rec.id;
    svcModalStatus = SVC_STATUS_META[rec.serviceStatus] ? rec.serviceStatus : 'ANTRI';
    const meta = getSvcMeta(svcModalStatus);
    document.getElementById('svcModalMeta').textContent =
      `${rec.invoiceNumber} · ${(rec.device && rec.device.deviceType) || 'Unit Servis'}`;
    document.getElementById('svcModalEta').value = rec.estimatedFinish || '';
    document.getElementById('svcModalNote').value = rec.technicianNote || '';
    document.getElementById('svcModalEnabled').checked = rec.trackingEnabled !== false;
    const fill = document.getElementById('svcModalFill');
    fill.style.width = `${meta.pct}%`;
    fill.style.backgroundColor = meta.color;
    document.querySelectorAll('#svcModalStatusGroup .svc-chip').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.svc === svcModalStatus);
    });
    modal.classList.add('open');
  }

  // Bookkeeping Engine (Mirrors Android BookkeepingEngine.kt)
  function buildBookkeepingReport() {
    const startDate = document.getElementById('bkStartDate').value.trim();
    const endDate = document.getElementById('bkEndDate').value.trim();
    const q = document.getElementById('bkQuery').value.trim().toLowerCase();

    const inRange = (dateStr) => {
      const d = (dateStr || '').trim();
      if (!d) return !startDate && !endDate;
      if (startDate && d < startDate) return false;
      if (endDate && d > endDate) return false;
      return true;
    };

    const rows = [];
    for (const rec of history) {
      if (!inRange(rec.date)) continue;
      if (q) {
        const hit = (rec.customerName || '').toLowerCase().includes(q)
          || (rec.customerPhone || '').toLowerCase().includes(q)
          || (rec.invoiceNumber || '').toLowerCase().includes(q);
        if (!hit) continue;
      }

      const activeItems = (rec.items || []).filter((it) => (it.name || '').trim() || Number(it.unitPrice) > 0);
      const relevant = bkCategory === 'ALL'
        ? activeItems
        : activeItems.filter((it) => bkCategory === 'SERVIS_ONLY' ? it.category === 'SERVIS' : it.category === 'PENJUALAN_PART');

      if (bkCategory !== 'ALL' && !relevant.length) continue;

      let serviceAmount = 0;
      let salesAmount = 0;
      let hasService = false;
      let hasSales = false;
      for (const it of relevant) {
        const amt = Math.max(0, Number(it.qty) || 0) * Math.max(0, Number(it.unitPrice) || 0);
        if (it.category === 'PENJUALAN_PART') {
          hasSales = true;
          salesAmount += amt;
        } else {
          hasService = true;
          serviceAmount += amt;
        }
      }

      const typeLabel = hasService && hasSales
        ? 'Servis & Penjualan'
        : hasService
          ? 'Servis'
          : hasSales
            ? 'Penjualan'
            : (rec.device && (rec.device.complaint || rec.device.deviceType) ? 'Servis' : 'Umum');

      const itemSummary = relevant.map((it) => {
        const nm = (it.name || '').trim() || (it.category === 'PENJUALAN_PART' ? 'Part' : 'Servis');
        return Number(it.qty) > 1 ? `${nm} (${it.qty}x)` : nm;
      }).join(', ');
      const complaint = bkCategory !== 'PENJUALAN_ONLY' && rec.device && (rec.device.complaint || '').trim()
        ? `Keluhan: ${rec.device.complaint.trim()}`
        : '';
      const detailsSummary = [itemSummary, complaint].filter(Boolean).join(' | ') || '-';

      rows.push({
        id: rec.id,
        date: rec.date,
        invoiceNumber: rec.invoiceNumber,
        customerName: (rec.customerName || '').trim() || 'Pelanggan Umum',
        customerPhone: (rec.customerPhone || '').trim() || '-',
        transactionTypeLabel: typeLabel,
        detailsSummary,
        paymentMethodLabel: rec.paymentMethod === 'TRANSFER' ? 'Transfer' : 'Tunai',
        paymentStatus: rec.paymentStatus,
        serviceAmount,
        salesAmount,
        totalAmount: serviceAmount + salesAmount
      });
    }

    rows.sort((a, b) => (b.date || '').localeCompare(a.date || '') || (b.invoiceNumber || '').localeCompare(a.invoiceNumber || ''));

    const filteredExpenses = expenses.filter((exp) => {
      if (!inRange(exp.date)) return false;
      if (!q) return true;
      return (exp.title || '').toLowerCase().includes(q)
        || (exp.notes || '').toLowerCase().includes(q)
        || (EXPENSE_LABELS[exp.category] || '').toLowerCase().includes(q);
    }).sort((a, b) => (b.date || '').localeCompare(a.date || '') || (b.createdAt || 0) - (a.createdAt || 0));

    const serviceIncome = rows.reduce((s, r) => s + r.serviceAmount, 0);
    const salesIncome = rows.reduce((s, r) => s + r.salesAmount, 0);
    const grossTurnover = serviceIncome + salesIncome;
    const totalExpense = filteredExpenses.reduce((s, e) => s + Math.max(0, Number(e.amount) || 0), 0);
    const netIncome = grossTurnover - totalExpense;

    const dateDesc = startDate && endDate
      ? `${startDate} s/d ${endDate}`
      : startDate
        ? `Mulai ${startDate}`
        : endDate
          ? `Sampai ${endDate}`
          : 'Semua Tanggal';
    const catLabel = bkCategory === 'SERVIS_ONLY' ? 'Servis Saja' : bkCategory === 'PENJUALAN_ONLY' ? 'Penjualan Saja' : 'Semua';
    const filterDescription = `${dateDesc} | Kategori: ${catLabel}${q ? ' | Pencarian: ' + q : ''}`;

    return {
      rows,
      expenses: filteredExpenses,
      filterDescription,
      summary: { serviceIncome, salesIncome, grossTurnover, totalExpense, netIncome }
    };
  }

  function renderBookkeeping() {
    const report = buildBookkeepingReport();
    document.getElementById('bkNetIncome').textContent = formatRupiah(report.summary.netIncome);
    document.getElementById('bkNetSub').textContent = `Pendapatan Bersih (Omzet ${formatRupiah(report.summary.grossTurnover)})`;
    document.getElementById('bkServiceIncome').textContent = formatRupiah(report.summary.serviceIncome);
    document.getElementById('bkSalesIncome').textContent = formatRupiah(report.summary.salesIncome);
    document.getElementById('bkTotalExpense').textContent = formatRupiah(report.summary.totalExpense);
    document.getElementById('bkGrossTurnover').textContent = formatRupiah(report.summary.grossTurnover);
    document.getElementById('bkRowCountLabel').textContent = `${report.rows.length} transaksi ditampilkan`;
    document.getElementById('bkExpenseCountLabel').textContent = `${report.expenses.length} catatan pengeluaran · Total ${formatRupiah(report.summary.totalExpense)}`;

    const tbody = document.getElementById('bkTableBody');
    const tfoot = document.getElementById('bkTableFoot');
    if (!report.rows.length) {
      tbody.innerHTML = `<tr><td colspan="8" style="text-align:center; padding:24px; color:var(--slate-500);">Belum ada transaksi sesuai filter aktif.</td></tr>`;
      tfoot.innerHTML = '';
    } else {
      tbody.innerHTML = report.rows.map((r) => `
        <tr>
          <td class="mono">${escapeHtml(r.date)}</td>
          <td class="mono" style="color:var(--blue-700); font-weight:700;">${escapeHtml(r.invoiceNumber)}</td>
          <td><strong>${escapeHtml(r.customerName)}</strong><br/><span class="mono" style="font-size:11px; color:var(--slate-500);">${escapeHtml(r.customerPhone)}</span></td>
          <td>${escapeHtml(r.transactionTypeLabel)}</td>
          <td style="max-width:260px;">${escapeHtml(r.detailsSummary)}</td>
          <td>${escapeHtml(r.paymentMethodLabel)}</td>
          <td>${statusBadgeHtml(r.paymentStatus)}</td>
          <td class="right mono"><strong>${formatRupiah(r.totalAmount)}</strong></td>
        </tr>
      `).join('');
      tfoot.innerHTML = `
        <tr>
          <td colspan="7">TOTAL PEMASUKAN (${report.rows.length} TRANSAKSI)</td>
          <td class="right mono">${formatRupiah(report.summary.grossTurnover)}</td>
        </tr>
      `;
    }

    const expWrap = document.getElementById('bkExpensesContainer');
    if (!report.expenses.length) {
      expWrap.innerHTML = `<div class="empty-state" style="padding:18px;">Belum ada pengeluaran operasional pada periode/filter ini.</div>`;
    } else {
      expWrap.innerHTML = report.expenses.map((exp) => `
        <div class="history-card dp" style="margin-bottom:10px;" data-exp-id="${escapeHtml(exp.id)}">
          <div>
            <div style="font-weight:800;">${escapeHtml(exp.title)}</div>
            <div style="font-size:12px; color:var(--slate-500);">
              <strong style="color:var(--amber-700);">${escapeHtml(EXPENSE_LABELS[exp.category] || 'Operasional Toko')}</strong> · ${escapeHtml(formatDateIndo(exp.date))}
              ${exp.notes ? ` · ${escapeHtml(exp.notes)}` : ''}
            </div>
          </div>
          <div style="display:flex; align-items:center; gap:12px;">
            <span class="mono" style="font-weight:800; color:var(--amber-700);">-${formatRupiah(exp.amount)}</span>
            <button type="button" class="btn btn-ghost-danger btn-sm exp-del">Hapus</button>
          </div>
        </div>
      `).join('');

      expWrap.querySelectorAll('.exp-del').forEach((btn) => {
        btn.addEventListener('click', () => {
          const card = btn.closest('[data-exp-id]');
          const id = card ? card.dataset.expId : '';
          if (!id || !confirm('Hapus catatan pengeluaran ini?')) return;
          expenses = expenses.filter((e) => e.id !== id);
          saveJson(STORAGE_KEYS.expenses, expenses);
          if (window.NotaServisSync) window.NotaServisSync.deleteExpense(id);
          renderBookkeeping();
          showToast('Catatan pengeluaran dihapus.');
        });
      });
    }
  }

  // Offline Excel Export (.xls HTML-to-XLS and .csv UTF-8 BOM semicolon-delimited)
  function exportBookkeepingExcel(format) {
    const report = buildBookkeepingReport();
    const today = todayIso();
    const storeName = (store.name || DEFAULT_STORE.name).trim();

    if (format === 'csv') {
      const rows = [];
      const pushRow = (arr) => rows.push(arr.map(escapeCsvCell).join(';'));
      pushRow(['LAPORAN PEMBUKUAN KEUANGAN', storeName]);
      pushRow(['Filter Aktif', report.filterDescription]);
      pushRow(['Tanggal Export', formatDateIndo(today)]);
      pushRow(['']);
      pushRow(['RINCIAN TRANSAKSI']);
      pushRow(['No', 'Tanggal', 'No. Nota', 'Nama Pelanggan', 'No. HP', 'Jenis Transaksi', 'Rincian Item / Keluhan', 'Metode Pembayaran', 'Status', 'Total Nominal']);
      report.rows.forEach((r, i) => {
        pushRow([i + 1, r.date, r.invoiceNumber, r.customerName, r.customerPhone, r.transactionTypeLabel, r.detailsSummary, r.paymentMethodLabel, STATUS_LABELS[r.paymentStatus] || '', r.totalAmount]);
      });
      if (report.expenses.length) {
        pushRow(['']);
        pushRow(['PENGELUARAN OPERASIONAL / MODAL']);
        pushRow(['No', 'Tanggal', 'Keterangan', 'Kategori', 'Catatan', 'Nominal']);
        report.expenses.forEach((e, i) => {
          pushRow([i + 1, e.date, e.title, EXPENSE_LABELS[e.category] || '', e.notes || '-', e.amount]);
        });
      }
      pushRow(['']);
      pushRow(['RINGKASAN KEUANGAN']);
      pushRow(['TOTAL PEMASUKAN SERVIS', '', '', '', '', '', '', '', '', report.summary.serviceIncome]);
      pushRow(['TOTAL PEMASUKAN PENJUALAN', '', '', '', '', '', '', '', '', report.summary.salesIncome]);
      pushRow(['TOTAL OMZET KESELURUHAN', '', '', '', '', '', '', '', '', report.summary.grossTurnover]);
      pushRow(['TOTAL PENGELUARAN / MODAL', '', '', '', '', '', '', '', '', report.summary.totalExpense]);
      pushRow(['TOTAL PENDAPATAN BERSIH', '', '', '', '', '', '', '', '', report.summary.netIncome]);

      const blob = new Blob(['\uFEFF' + rows.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
      const fileName = `Laporan_Pembukuan_${today}.csv`;
      triggerDownload(blob, fileName);
      showToast(`File ${fileName} berhasil diunduh.`);
      return;
    }

    const txRowsHtml = report.rows.length
      ? report.rows.map((r, i) => `
          <tr>
            <td>${i + 1}</td>
            <td>${escapeHtml(r.date)}</td>
            <td>${escapeHtml(r.invoiceNumber)}</td>
            <td>${escapeHtml(r.customerName)}</td>
            <td>${escapeHtml(r.customerPhone)}</td>
            <td>${escapeHtml(r.transactionTypeLabel)}</td>
            <td>${escapeHtml(r.detailsSummary)}</td>
            <td>${escapeHtml(r.paymentMethodLabel)}</td>
            <td>${escapeHtml(STATUS_LABELS[r.paymentStatus] || '')}</td>
            <td class="num">${r.totalAmount}</td>
          </tr>`).join('')
      : `<tr><td colspan="10">Tidak ada transaksi sesuai filter aktif.</td></tr>`;

    const expTableHtml = report.expenses.length ? `
      <h3>Rincian Pengeluaran Operasional</h3>
      <table>
        <thead>
          <tr>
            <th style="background:#B45309;">No</th>
            <th style="background:#B45309;">Tanggal</th>
            <th style="background:#B45309;">Keterangan</th>
            <th style="background:#B45309;">Kategori</th>
            <th style="background:#B45309;">Catatan</th>
            <th style="background:#B45309;">Nominal (Rp)</th>
          </tr>
        </thead>
        <tbody>
          ${report.expenses.map((e, i) => `
            <tr>
              <td>${i + 1}</td>
              <td>${escapeHtml(e.date)}</td>
              <td>${escapeHtml(e.title)}</td>
              <td>${escapeHtml(EXPENSE_LABELS[e.category] || '')}</td>
              <td>${escapeHtml(e.notes || '-')}</td>
              <td class="num">${e.amount}</td>
            </tr>`).join('')}
        </tbody>
        <tfoot>
          <tr class="total-row">
            <td colspan="5">TOTAL PENGELUARAN OPERASIONAL</td>
            <td class="num">${report.summary.totalExpense}</td>
          </tr>
        </tfoot>
      </table>` : '';

    const html = `<html xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:x="urn:schemas-microsoft-com:office:excel" xmlns="http://www.w3.org/TR/REC-html40">
<head><meta charset="UTF-8" />
<style>
  body { font-family: Arial, sans-serif; font-size: 11pt; color: #0F172A; }
  table { border-collapse: collapse; width: 100%; margin-bottom: 16px; }
  th { background-color: #1D4ED8; color: #FFFFFF; border: 1px solid #CBD5E1; padding: 8px; text-align: left; }
  td { border: 1px solid #CBD5E1; padding: 7px 8px; vertical-align: top; }
  .num { text-align: right; mso-number-format:"\\#\\,\\#\\#0"; }
  .total-row td { background-color: #EFF6FF; font-weight: bold; }
  .net-row td { background-color: #ECFDF5; font-weight: bold; color: #166534; }
</style></head><body>
<h2>Laporan Pembukuan Keuangan - ${escapeHtml(storeName)}</h2>
<p>Filter: ${escapeHtml(report.filterDescription)}<br/>Tanggal Export: ${escapeHtml(formatDateIndo(today))}</p>
<table>
  <thead><tr>
    <th>No</th><th>Tanggal</th><th>No. Nota</th><th>Nama Pelanggan</th><th>No. HP</th>
    <th>Jenis Transaksi</th><th>Rincian Item / Keluhan</th><th>Metode Pembayaran</th><th>Status</th><th>Total Nominal (Rp)</th>
  </tr></thead>
  <tbody>${txRowsHtml}</tbody>
  <tfoot>
    <tr class="total-row"><td colspan="9">TOTAL PEMASUKAN SERVIS</td><td class="num">${report.summary.serviceIncome}</td></tr>
    <tr class="total-row"><td colspan="9">TOTAL PEMASUKAN PENJUALAN</td><td class="num">${report.summary.salesIncome}</td></tr>
    <tr class="total-row"><td colspan="9">TOTAL OMZET KESELURUHAN</td><td class="num">${report.summary.grossTurnover}</td></tr>
    <tr class="total-row"><td colspan="9">TOTAL PENGELUARAN / MODAL</td><td class="num">${report.summary.totalExpense}</td></tr>
    <tr class="net-row"><td colspan="9">TOTAL PENDAPATAN BERSIH</td><td class="num">${report.summary.netIncome}</td></tr>
  </tfoot>
</table>
${expTableHtml}
</body></html>`;

    const blob = new Blob([html], { type: 'application/vnd.ms-excel;charset=utf-8;' });
    const fileName = `Laporan_Pembukuan_${today}.xls`;
    triggerDownload(blob, fileName);
    showToast(`File ${fileName} berhasil diunduh.`);
  }

  function renderSettingsForm() {
    document.getElementById('storeName').value = store.name || '';
    document.getElementById('storeTagline').value = store.tagline || '';
    document.getElementById('storeAddress').value = store.address || '';
    document.getElementById('storeWhatsapp').value = store.whatsapp || '';
    document.getElementById('storeBankName').value = store.bankName || '';
    document.getElementById('storeBankNumber').value = store.bankAccountNumber || '';
    document.getElementById('storeBankHolder').value = store.bankAccountHolder || '';
    document.getElementById('storeWarranty').value = store.warrantyNote || '';
    const repoInput = document.getElementById('storeGithubRepo');
    if (repoInput) repoInput.value = store.githubRepo || DEFAULT_STORE.githubRepo;
    renderLogoInto(document.getElementById('settingsLogoPreview'), store);
  }

  function openWhatsAppForReceipt(rec, st) {
    const msg = buildWhatsAppMessage(rec, st);
    const phone = normalizeWa(rec.customerPhone);
    const url = phone
      ? `https://wa.me/${phone}?text=${encodeURIComponent(msg)}`
      : `https://wa.me/?text=${encodeURIComponent(msg)}`;
    window.open(url, '_blank', 'noopener,noreferrer');
  }

  function applyPreset(preset) {
    bkPreset = preset;
    const now = new Date();
    const toIso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    const today = toIso(now);
    let s = '';
    let e = '';
    if (preset === 'TODAY') {
      s = today; e = today;
    } else if (preset === '7D') {
      const start = new Date(now);
      start.setDate(start.getDate() - 6);
      s = toIso(start); e = today;
    } else if (preset === 'MONTH') {
      const start = new Date(now.getFullYear(), now.getMonth(), 1);
      s = toIso(start); e = today;
    }
    document.getElementById('bkStartDate').value = s;
    document.getElementById('bkEndDate').value = e;
    document.querySelectorAll('#bkPresetGroup .seg-btn').forEach((b) => {
      b.classList.toggle('active', b.dataset.preset === preset);
    });
    renderBookkeeping();
  }

  function bindEvents() {
    document.getElementById('brandHome').addEventListener('click', () => switchTab('editor'));
    document.querySelectorAll('.nav-btn').forEach((btn) => {
      btn.addEventListener('click', () => switchTab(btn.dataset.tab));
    });

    const startNew = () => {
      draft = createEmptyDraft();
      isSavedInHistory = false;
      showDeviceSection = true;
      renderEditorFields();
      switchTab('editor');
      showToast(`Nota baru siap (${draft.invoiceNumber}).`);
    };
    document.getElementById('btnNewReceipt').addEventListener('click', startNew);
    document.getElementById('btnHistoryNew').addEventListener('click', startNew);
    document.getElementById('btnResetDraft').addEventListener('click', startNew);

    document.getElementById('btnRegenerateInvoice').addEventListener('click', () => {
      draft.invoiceNumber = generateInvoiceNumber(draft.date);
      renderEditorFields();
      showToast('Nomor nota baru dibuat otomatis.');
    });

    document.getElementById('inputInvoiceNumber').addEventListener('input', (e) => {
      draft.invoiceNumber = e.target.value;
      renderReceiptPreview();
    });
    document.getElementById('inputDate').addEventListener('change', (e) => {
      draft.date = e.target.value || todayIso();
      if (!isSavedInHistory) {
        draft.invoiceNumber = generateInvoiceNumber(draft.date);
        document.getElementById('inputInvoiceNumber').value = draft.invoiceNumber;
      }
      renderReceiptPreview();
      renderEditorWarrantyAlert();
    });
    document.getElementById('inputCustomerName').addEventListener('input', (e) => {
      draft.customerName = e.target.value;
      renderReceiptPreview();
    });
    document.getElementById('inputCustomerPhone').addEventListener('input', (e) => {
      draft.customerPhone = e.target.value;
      renderReceiptPreview();
    });

    document.getElementById('btnToggleDevice').addEventListener('click', () => {
      showDeviceSection = !showDeviceSection;
      renderEditorFields();
    });
    document.getElementById('inputDeviceType').addEventListener('input', (e) => { draft.device.deviceType = e.target.value; renderReceiptPreview(); });
    document.getElementById('inputSerialNumber').addEventListener('input', (e) => {
      draft.device.serialNumber = e.target.value;
      renderReceiptPreview();
      renderEditorWarrantyAlert();
    });
    document.getElementById('inputComplaint').addEventListener('input', (e) => { draft.device.complaint = e.target.value; renderReceiptPreview(); });
    document.getElementById('inputAccessories').addEventListener('input', (e) => { draft.device.accessories = e.target.value; renderReceiptPreview(); });

    document.getElementById('btnAddServis').addEventListener('click', () => {
      draft.items.push(createEmptyItem('SERVIS'));
      renderItemsList();
      renderReceiptPreview();
    });
    document.getElementById('btnAddPart').addEventListener('click', () => {
      draft.items.push(createEmptyItem('PENJUALAN_PART'));
      renderItemsList();
      renderReceiptPreview();
    });

    document.querySelectorAll('#paymentMethodGroup .seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        draft.paymentMethod = btn.dataset.method;
        document.querySelectorAll('#paymentMethodGroup .seg-btn').forEach((b) => b.classList.toggle('active', b === btn));
        renderReceiptPreview();
      });
    });

    document.querySelectorAll('#paymentStatusGroup .seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        draft.paymentStatus = btn.dataset.status;
        document.querySelectorAll('#paymentStatusGroup .seg-btn').forEach((b) => b.classList.toggle('active', b === btn));
        renderReceiptPreview();
      });
    });

    document.getElementById('inputAmountPaid').addEventListener('input', (e) => {
      const paid = Math.max(0, parseInt(e.target.value || '0', 10) || 0);
      draft.amountPaid = paid;
      const subtotal = calcTotals(draft).subtotal;
      if (paid <= 0) draft.paymentStatus = 'BELUM_LUNAS';
      else if (subtotal > 0 && paid >= subtotal) draft.paymentStatus = 'LUNAS';
      else if (paid > 0 && paid < subtotal) draft.paymentStatus = 'DP';
      document.querySelectorAll('#paymentStatusGroup .seg-btn').forEach((b) => b.classList.toggle('active', b.dataset.status === draft.paymentStatus));
      renderReceiptPreview();
    });

    document.getElementById('btnFullPay').addEventListener('click', () => {
      const subtotal = calcTotals(draft).subtotal;
      draft.amountPaid = subtotal;
      draft.paymentStatus = 'LUNAS';
      renderEditorFields();
    });

    document.getElementById('inputNotes').addEventListener('input', (e) => {
      draft.notes = e.target.value;
      renderReceiptPreview();
    });

    // Service progress controls (editor)
    document.getElementById('inputTrackingEnabled').addEventListener('change', (e) => {
      draft.trackingEnabled = Boolean(e.target.checked);
      renderDraftServiceProgress();
    });
    document.querySelectorAll('#draftSvcStatusGroup .svc-chip').forEach((btn) => {
      btn.addEventListener('click', () => {
        draft.serviceStatus = btn.dataset.svc;
        draft.progressPercent = getSvcMeta(draft.serviceStatus).pct;
        renderDraftServiceProgress();
        if (previewDocMode === 'TANDA_TERIMA') renderReceiptPreview();
      });
    });
    document.getElementById('inputEstimatedFinish').addEventListener('input', (e) => {
      draft.estimatedFinish = e.target.value.slice(0, 40);
      if (previewDocMode === 'TANDA_TERIMA') renderReceiptPreview();
    });
    document.getElementById('inputTechnicianNote').addEventListener('input', (e) => {
      draft.technicianNote = e.target.value.slice(0, 1000);
      if (previewDocMode === 'TANDA_TERIMA') renderReceiptPreview();
    });
    document.getElementById('btnCopyTrackingLink').addEventListener('click', () => {
      copyTrackingLinkFor(draft.customerPhone);
    });
    document.getElementById('btnShareTrackingWa').addEventListener('click', () => {
      shareTrackingLinkWaFor(draft);
    });
    document.querySelectorAll('#previewDocModeGroup .seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        previewDocMode = btn.dataset.docMode === 'TANDA_TERIMA' ? 'TANDA_TERIMA' : 'NOTA';
        document.querySelectorAll('#previewDocModeGroup .seg-btn').forEach((b) => {
          b.classList.toggle('active', b === btn);
        });
        renderReceiptPreview();
      });
    });

    // Service progress modal (history quick update)
    const svcModal = document.getElementById('serviceProgressModal');
    if (svcModal) {
      document.querySelectorAll('#svcModalStatusGroup .svc-chip').forEach((btn) => {
        btn.addEventListener('click', () => {
          svcModalStatus = btn.dataset.svc;
          const meta = getSvcMeta(svcModalStatus);
          const fill = document.getElementById('svcModalFill');
          fill.style.width = `${meta.pct}%`;
          fill.style.backgroundColor = meta.color;
          document.querySelectorAll('#svcModalStatusGroup .svc-chip').forEach((b) => {
            b.classList.toggle('active', b === btn);
          });
        });
      });
      document.getElementById('btnCloseSvcModal').addEventListener('click', () => svcModal.classList.remove('open'));
      svcModal.addEventListener('click', (e) => {
        if (e.target === svcModal) svcModal.classList.remove('open');
      });
      document.getElementById('btnSvcModalCopy').addEventListener('click', () => {
        const rec = history.find((r) => r.id === svcModalTargetId);
        if (rec) copyTrackingLinkFor(rec.customerPhone);
      });
      document.getElementById('btnSvcModalWa').addEventListener('click', () => {
        const rec = history.find((r) => r.id === svcModalTargetId);
        if (!rec) return;
        const previewRec = Object.assign({}, rec, {
          serviceStatus: svcModalStatus,
          progressPercent: getSvcMeta(svcModalStatus).pct,
          estimatedFinish: document.getElementById('svcModalEta').value.trim(),
          technicianNote: document.getElementById('svcModalNote').value.trim(),
          trackingEnabled: document.getElementById('svcModalEnabled').checked
        });
        shareTrackingLinkWaFor(previewRec);
      });
      document.getElementById('btnSaveSvcModal').addEventListener('click', () => {
        const idx = history.findIndex((r) => r.id === svcModalTargetId);
        if (idx < 0) return;
        const existing = history[idx];
        const now = Date.now();
        const note = document.getElementById('svcModalNote').value.trim().slice(0, 1000);
        const eta = document.getElementById('svcModalEta').value.trim().slice(0, 40);
        const enabled = document.getElementById('svcModalEnabled').checked;
        const updated = Object.assign({}, existing, {
          serviceStatus: svcModalStatus,
          progressPercent: getSvcMeta(svcModalStatus).pct,
          technicianNote: note,
          estimatedFinish: eta,
          trackingEnabled: enabled,
          serviceTimeline: appendTimelineIfChanged(existing.serviceTimeline, svcModalStatus, note, now),
          updatedAt: now
        });
        history[idx] = updated;
        saveJson(STORAGE_KEYS.history, history);
        if (draft.id === updated.id) {
          draft = JSON.parse(JSON.stringify(updated));
          renderDraftServiceProgress();
        }
        if (window.NotaServisSync) window.NotaServisSync.pushReceipt(updated, existing.customerPhone);
        svcModal.classList.remove('open');
        renderHistory();
        showToast(`Progres ${updated.invoiceNumber}: ${getSvcMeta(svcModalStatus).short} (${updated.progressPercent}%).`);
      });
    }

    const warrantyBlockModal = document.getElementById('warrantyBlockModal');
    const closeWarrantyBlockModal = () => {
      if (warrantyBlockModal) warrantyBlockModal.classList.remove('open');
      warrantyBlockPrevRecord = null;
    };
    const btnCloseWarrantyBlock = document.getElementById('btnCloseWarrantyBlockModal');
    if (btnCloseWarrantyBlock) btnCloseWarrantyBlock.addEventListener('click', closeWarrantyBlockModal);
    const btnOpenWarrantyBlockPrev = document.getElementById('btnOpenWarrantyBlockPrev');
    if (btnOpenWarrantyBlockPrev) {
      btnOpenWarrantyBlockPrev.addEventListener('click', () => {
        const rec = warrantyBlockPrevRecord;
        closeWarrantyBlockModal();
        if (rec) openReceiptInEditor(rec);
      });
    }
    if (warrantyBlockModal) {
      warrantyBlockModal.addEventListener('click', (e) => {
        if (e.target === warrantyBlockModal) closeWarrantyBlockModal();
      });
    }

    document.getElementById('btnSaveHistory').addEventListener('click', () => {
      const warrantyConflict = findActiveWarrantyConflictForDraft();
      if (warrantyConflict) {
        showToast(`Nota baru tidak dapat dibuat: unit masih dalam masa garansi servis (${warrantyConflict.matchedReceipt.invoiceNumber}, sisa ${warrantyConflict.remainingDays} hari).`);
        showWarrantyBlockModal(warrantyConflict);
        return;
      }
      const copy = JSON.parse(JSON.stringify(draft));
      const now = Date.now();
      const idx = history.findIndex((r) => r.id === copy.id);
      const existing = idx >= 0 ? history[idx] : null;
      const svcStatus = SVC_STATUS_META[copy.serviceStatus] ? copy.serviceStatus : 'ANTRI';
      copy.serviceStatus = svcStatus;
      copy.progressPercent = getSvcMeta(svcStatus).pct;
      copy.technicianNote = String(copy.technicianNote || '').trim().slice(0, 1000);
      copy.estimatedFinish = String(copy.estimatedFinish || '').trim().slice(0, 40);
      copy.trackingEnabled = copy.trackingEnabled !== false;
      copy.serviceTimeline = appendTimelineIfChanged(
        (copy.serviceTimeline && copy.serviceTimeline.length) ? copy.serviceTimeline : (existing ? existing.serviceTimeline : []),
        svcStatus,
        copy.technicianNote,
        now
      );
      copy.updatedAt = now;
      copy.storeSnapshot = Object.assign({}, store);
      if (idx >= 0) history[idx] = copy;
      else history.unshift(copy);
      draft = JSON.parse(JSON.stringify(copy));
      saveJson(STORAGE_KEYS.history, history);
      if (window.NotaServisSync) window.NotaServisSync.pushReceipt(copy, existing ? existing.customerPhone : null);
      isSavedInHistory = true;
      renderHeader();
      renderEditorFields();
      showToast(idx >= 0 ? `Nota ${copy.invoiceNumber} diperbarui.` : `Nota ${copy.invoiceNumber} disimpan ke riwayat.`);
    });

    // Export / Print / WhatsApp
    document.getElementById('btnPrintReceipt').addEventListener('click', () => window.print());
    document.getElementById('btnDownloadPng').addEventListener('click', () => exportReceiptImage(false));
    document.getElementById('btnDownloadJpg').addEventListener('click', () => exportReceiptImage(true));
    document.getElementById('btnShareWhatsApp').addEventListener('click', async () => {
      if (previewDocMode === 'TANDA_TERIMA') {
        const trackUrl = await resolveTrackingUrl(store, draft.customerPhone);
        const msg = buildIntakeWhatsAppMessage(draft, store, trackUrl);
        const phone = normalizeWa(draft.customerPhone);
        const url = phone
          ? `https://wa.me/${phone}?text=${encodeURIComponent(msg)}`
          : `https://wa.me/?text=${encodeURIComponent(msg)}`;
        window.open(url, '_blank', 'noopener,noreferrer');
      } else {
        openWhatsAppForReceipt(draft, store);
      }
    });
    document.getElementById('btnCopyWaText').addEventListener('click', async () => {
      const text = previewDocMode === 'TANDA_TERIMA'
        ? buildIntakeWhatsAppMessage(draft, store, await resolveTrackingUrl(store, draft.customerPhone))
        : buildWhatsAppMessage(draft, store);
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(() => showToast(
          previewDocMode === 'TANDA_TERIMA' ? 'Teks tanda terima disalin untuk WhatsApp.' : 'Teks nota disalin untuk WhatsApp.'
        )).catch(() => showToast('Gagal menyalin teks.'));
      } else {
        showToast('Salin teks tidak didukung di browser ini.');
      }
    });

    // History filters & Warranty check
    document.getElementById('historySearch').addEventListener('input', renderHistory);
    const btnCheckWarranty = document.getElementById('btnCheckWarranty');
    const btnClearWarranty = document.getElementById('btnClearWarranty');
    const warrantySnInput = document.getElementById('warrantySnInput');
    if (btnCheckWarranty) {
      btnCheckWarranty.addEventListener('click', () => runWarrantyCheck());
    }
    if (btnClearWarranty) {
      btnClearWarranty.addEventListener('click', () => {
        if (warrantySnInput) warrantySnInput.value = '';
        renderWarrantyResult({ status: 'IDLE' });
      });
    }
    if (warrantySnInput) {
      warrantySnInput.addEventListener('keydown', (e) => {
        if (e.key === 'Enter') {
          e.preventDefault();
          runWarrantyCheck();
        }
      });
      warrantySnInput.addEventListener('input', () => {
        if (btnClearWarranty) btnClearWarranty.style.display = warrantySnInput.value.trim() ? '' : 'none';
        if (!warrantySnInput.value.trim()) renderWarrantyResult({ status: 'IDLE' });
      });
    }
    document.querySelectorAll('#historyStatusGroup .seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        historyFilter = btn.dataset.filter;
        document.querySelectorAll('#historyStatusGroup .seg-btn').forEach((b) => b.classList.toggle('active', b === btn));
        renderHistory();
      });
    });

    // Bookkeeping filters
    document.querySelectorAll('#bkPresetGroup .seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => applyPreset(btn.dataset.preset));
    });
    document.querySelectorAll('#bkCategoryGroup .seg-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        bkCategory = btn.dataset.cat;
        document.querySelectorAll('#bkCategoryGroup .seg-btn').forEach((b) => b.classList.toggle('active', b === btn));
        renderBookkeeping();
      });
    });
    ['bkStartDate', 'bkEndDate', 'bkQuery'].forEach((id) => {
      document.getElementById(id).addEventListener('input', () => {
        if (id !== 'bkQuery') {
          bkPreset = 'ALL';
          document.querySelectorAll('#bkPresetGroup .seg-btn').forEach((b) => b.classList.toggle('active', b.dataset.preset === 'ALL'));
        }
        renderBookkeeping();
      });
    });

    // Expense modal
    const expModal = document.getElementById('expenseModal');
    const openExp = () => {
      document.getElementById('expDate').value = todayIso();
      document.getElementById('expTitle').value = '';
      document.getElementById('expAmount').value = '';
      document.getElementById('expNotes').value = '';
      expModal.classList.add('open');
    };
    document.getElementById('btnOpenAddExpense').addEventListener('click', openExp);
    document.getElementById('btnAddExpenseSecondary').addEventListener('click', openExp);
    document.getElementById('btnCloseExpenseModal').addEventListener('click', () => expModal.classList.remove('open'));
    document.getElementById('btnSaveExpense').addEventListener('click', () => {
      const title = document.getElementById('expTitle').value.trim();
      const amount = Math.max(0, parseInt(document.getElementById('expAmount').value || '0', 10) || 0);
      if (!title || amount <= 0) return showToast('Isi keterangan dan nominal pengeluaran dengan benar.');
      const newExpense = {
        id: uuid(),
        date: document.getElementById('expDate').value || todayIso(),
        title,
        category: document.getElementById('expCategory').value,
        amount,
        notes: document.getElementById('expNotes').value.trim(),
        createdAt: Date.now()
      };
      expenses.unshift(newExpense);
      saveJson(STORAGE_KEYS.expenses, expenses);
      if (window.NotaServisSync) window.NotaServisSync.pushExpense(newExpense);
      expModal.classList.remove('open');
      renderBookkeeping();
      showToast(`Pengeluaran "${title}" dicatat.`);
    });

    // Export Excel modal
    const exportModal = document.getElementById('exportModal');
    document.getElementById('btnOpenExportExcel').addEventListener('click', () => {
      const r = buildBookkeepingReport();
      document.getElementById('exportModalDesc').textContent =
        `Menyertakan ${r.rows.length} transaksi dan ${r.expenses.length} pengeluaran sesuai filter aktif. Berjalan 100% offline.`;
      exportModal.classList.add('open');
    });
    document.getElementById('btnCloseExportModal').addEventListener('click', () => exportModal.classList.remove('open'));
    document.getElementById('btnDoExportXls').addEventListener('click', () => { exportBookkeepingExcel('xls'); exportModal.classList.remove('open'); });
    document.getElementById('btnDoExportCsv').addEventListener('click', () => { exportBookkeepingExcel('csv'); exportModal.classList.remove('open'); });

    // Store settings auto-save
    const storeBindings = [
      ['storeName', 'name'],
      ['storeTagline', 'tagline'],
      ['storeAddress', 'address'],
      ['storeWhatsapp', 'whatsapp'],
      ['storeBankName', 'bankName'],
      ['storeBankNumber', 'bankAccountNumber'],
      ['storeBankHolder', 'bankAccountHolder'],
      ['storeWarranty', 'warrantyNote'],
      ['storeGithubRepo', 'githubRepo']
    ];
    storeBindings.forEach(([id, field]) => {
      document.getElementById(id).addEventListener('input', (e) => {
        store[field] = e.target.value;
        storeUpdatedAt = Date.now();
        saveJson(STORAGE_KEYS.store, store);
        saveJson(STORAGE_KEYS.storeUpdatedAt, storeUpdatedAt);
        if (window.NotaServisSync) window.NotaServisSync.scheduleStorePush(store, storeUpdatedAt);
        renderHeader();
        renderReceiptPreview();
        renderLogoInto(document.getElementById('settingsLogoPreview'), store);
      });
    });

    document.getElementById('inputLogoFile').addEventListener('change', (e) => {
      const file = e.target.files && e.target.files[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        const img = new Image();
        img.onload = () => {
          const maxDim = 240;
          const ratio = Math.min(1, maxDim / Math.max(img.width, img.height));
          const c = document.createElement('canvas');
          c.width = Math.max(1, Math.round(img.width * ratio));
          c.height = Math.max(1, Math.round(img.height * ratio));
          c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
          store.logoDataUrl = c.toDataURL('image/png');
          saveJson(STORAGE_KEYS.store, store);
          renderHeader();
          renderSettingsForm();
          renderReceiptPreview();
          showToast('Logo toko berhasil diperbarui.');
        };
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });

    document.getElementById('btnRemoveLogo').addEventListener('click', () => {
      store.logoDataUrl = '';
      saveJson(STORAGE_KEYS.store, store);
      renderHeader();
      renderSettingsForm();
      renderReceiptPreview();
      showToast('Logo toko dihapus.');
    });

    document.getElementById('btnResetStore').addEventListener('click', () => {
      if (!confirm('Kembalikan pengaturan toko ke default?')) return;
      store = Object.assign({}, DEFAULT_STORE);
      storeUpdatedAt = Date.now();
      saveJson(STORAGE_KEYS.store, store);
      saveJson(STORAGE_KEYS.storeUpdatedAt, storeUpdatedAt);
      if (window.NotaServisSync) window.NotaServisSync.scheduleStorePush(store, storeUpdatedAt);
      renderHeader();
      renderSettingsForm();
      renderReceiptPreview();
      showToast('Pengaturan toko dikembalikan ke default.');
    });

    // Backup & Restore JSON
    document.getElementById('btnBackupJson').addEventListener('click', () => {
      const payload = { version: 1, exportedAt: todayIso(), store, history, expenses };
      const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
      triggerDownload(blob, `Backup_NotaServis_${todayIso()}.json`);
      showToast('Backup data berhasil diunduh.');
    });

    document.getElementById('inputRestoreJson').addEventListener('change', (e) => {
      const file = e.target.files && e.target.files[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        try {
          const data = JSON.parse(String(reader.result || '{}'));
          if (data.store && typeof data.store === 'object') store = migrateLegacyStoreDefaults(data.store).store;
          if (Array.isArray(data.history)) history = data.history;
          if (Array.isArray(data.expenses)) expenses = data.expenses;
          saveJson(STORAGE_KEYS.store, store);
          storeUpdatedAt = Date.now();
          saveJson(STORAGE_KEYS.storeUpdatedAt, storeUpdatedAt);
          saveJson(STORAGE_KEYS.history, history);
          saveJson(STORAGE_KEYS.expenses, expenses);
          renderHeader();
          renderSettingsForm();
          renderHistory();
          renderBookkeeping();
          renderReceiptPreview();
          if (window.NotaServisSync) window.NotaServisSync.syncNow();
          showToast('Data backup berhasil dipulihkan.');
        } catch (_) {
          showToast('File backup JSON tidak valid.');
        }
      };
      reader.readAsText(file);
    });

    // PWA Install Prompt (disabled in web preview mode)
    const isWebPreviewMode = () => document.body.classList.contains('preview-readonly');
    window.addEventListener('beforeinstallprompt', (e) => {
      e.preventDefault();
      if (isWebPreviewMode()) {
        const installBtn = document.getElementById('btnInstallPwa');
        if (installBtn) {
          installBtn.disabled = true;
          installBtn.setAttribute('aria-disabled', 'true');
          installBtn.setAttribute('tabindex', '-1');
          installBtn.title = 'Tombol instal dinonaktifkan di mode web preview';
        }
        return;
      }
      deferredInstallPrompt = e;
      document.getElementById('btnInstallPwa').style.display = '';
    });
    document.getElementById('btnInstallPwa').addEventListener('click', async () => {
      if (isWebPreviewMode() || !deferredInstallPrompt) return;
      deferredInstallPrompt.prompt();
      await deferredInstallPrompt.userChoice;
      deferredInstallPrompt = null;
      document.getElementById('btnInstallPwa').style.display = 'none';
    });

    // Close modals on backdrop click
    [expModal, exportModal].forEach((m) => {
      m.addEventListener('click', (e) => {
        if (e.target === m) m.classList.remove('open');
      });
    });

    if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.hostname === 'localhost')) {
      navigator.serviceWorker.register('./sw.js').catch(() => {});
    }
  }

  function renderSyncState(s) {
    const pill = document.getElementById('syncStatusPill');
    const topBtn = document.getElementById('btnTopbarSyncStatus');
    const infoBox = document.getElementById('syncAccountInfo');
    const nameEl = document.getElementById('syncAccountName');
    const emailEl = document.getElementById('syncAccountEmail');
    const msgEl = document.getElementById('syncStatusMessage');
    const signInBtn = document.getElementById('btnGoogleSignIn');
    const syncNowBtn = document.getElementById('btnGoogleSyncNow');
    const signOutBtn = document.getElementById('btnGoogleSignOut');
    const clientInput = document.getElementById('inputCustomOAuthClientId');

    if (clientInput && document.activeElement !== clientInput) {
      clientInput.value = s.customClientId || '';
    }

    const labelMap = {
      SYNCED: s.lastSyncedAt ? `Sinkron · ${s.lastSyncedAt}` : 'Terhubung',
      SYNCING: 'Menyinkronkan...',
      ERROR: 'Gagal Sinkron',
      SIGNED_OUT: 'Lokal Saja'
    };
    const colorMap = {
      SYNCED: { bg: '#ECFDF5', fg: '#047857', bd: '#A7F3D0' },
      SYNCING: { bg: '#EFF6FF', fg: '#1D4ED8', bd: '#BFDBFE' },
      ERROR: { bg: '#FEF2F2', fg: '#B91C1C', bd: '#FECACA' },
      SIGNED_OUT: { bg: '#F8FAFC', fg: '#475569', bd: '#CBD5E1' }
    };
    const label = labelMap[s.status] || 'Lokal Saja';
    const colors = colorMap[s.status] || colorMap.SIGNED_OUT;

    if (pill) {
      pill.textContent = label;
      pill.style.background = colors.bg;
      pill.style.color = colors.fg;
      pill.style.border = `1px solid ${colors.bd}`;
    }
    if (topBtn) {
      topBtn.textContent = label;
      topBtn.style.background = colors.bg;
      topBtn.style.color = colors.fg;
      topBtn.style.borderColor = colors.bd;
    }

    const signedIn = Boolean(s.user);
    if (infoBox) infoBox.style.display = signedIn ? '' : 'none';
    if (signedIn && nameEl) nameEl.textContent = s.user.displayName || 'Akun Google';
    if (signedIn && emailEl) emailEl.textContent = s.user.email || '';

    if (msgEl) {
      if (s.message) {
        msgEl.style.display = '';
        msgEl.textContent = s.message;
        msgEl.style.background = s.status === 'ERROR' ? '#FEF2F2' : '#EFF6FF';
        msgEl.style.color = s.status === 'ERROR' ? '#B91C1C' : '#1E40AF';
        msgEl.style.border = `1px solid ${s.status === 'ERROR' ? '#FECACA' : '#BFDBFE'}`;
      } else {
        msgEl.style.display = 'none';
      }
    }

    if (signInBtn) {
      signInBtn.style.display = signedIn ? 'none' : '';
      signInBtn.disabled = Boolean(s.authBusy);
      signInBtn.textContent = s.authBusy ? 'Menghubungkan...' : 'Hubungkan Akun Google';
    }
    if (syncNowBtn) {
      syncNowBtn.style.display = signedIn ? '' : 'none';
      syncNowBtn.disabled = Boolean(s.authBusy || s.status === 'SYNCING');
    }
    if (signOutBtn) {
      signOutBtn.style.display = signedIn ? '' : 'none';
      signOutBtn.disabled = Boolean(s.authBusy);
    }
  }

  function bindSyncEvents() {
    const topBtn = document.getElementById('btnTopbarSyncStatus');
    if (topBtn) topBtn.addEventListener('click', () => switchTab('settings'));

    const signInBtn = document.getElementById('btnGoogleSignIn');
    if (signInBtn) signInBtn.addEventListener('click', () => {
      if (window.NotaServisSync) window.NotaServisSync.signIn();
    });
    const syncNowBtn = document.getElementById('btnGoogleSyncNow');
    if (syncNowBtn) syncNowBtn.addEventListener('click', () => {
      if (window.NotaServisSync) window.NotaServisSync.syncNow();
    });
    const signOutBtn = document.getElementById('btnGoogleSignOut');
    if (signOutBtn) signOutBtn.addEventListener('click', () => {
      if (window.NotaServisSync) window.NotaServisSync.signOut();
    });
    const clientInput = document.getElementById('inputCustomOAuthClientId');
    if (clientInput) {
      clientInput.addEventListener('input', (e) => {
        if (window.NotaServisSync) window.NotaServisSync.setCustomClientId(e.target.value);
      });
    }

    if (window.NotaServisSync) {
      window.NotaServisSync.init({
        onStateChange: renderSyncState,
        onToast: showToast,
        getLocalData: () => ({ history, expenses, store, storeUpdatedAt }),
        applyCloudData: (incoming) => {
          if (Array.isArray(incoming.history)) {
            history = incoming.history;
            saveJson(STORAGE_KEYS.history, history);
          }
          if (Array.isArray(incoming.expenses)) {
            expenses = incoming.expenses;
            saveJson(STORAGE_KEYS.expenses, expenses);
          }
          if (incoming.store) {
            const cloudMigration = migrateLegacyStoreDefaults(incoming.store);
            store = cloudMigration.store;
            storeUpdatedAt = cloudMigration.migrated
              ? Math.max(Number(incoming.storeUpdatedAt || 0), Date.now())
              : Number(incoming.storeUpdatedAt || Date.now());
            saveJson(STORAGE_KEYS.store, store);
            saveJson(STORAGE_KEYS.storeUpdatedAt, storeUpdatedAt);
          }
          renderHeader();
          renderSettingsForm();
          renderHistory();
          renderBookkeeping();
          renderReceiptPreview();
        }
      });
    }
  }

  // GitHub PC Release Update Checker (prefers delta file-only OTA, falls back to .exe)
  let pcInstalledVersion = '1.0.0';
  let pcCheckingUpdate = false;
  let pcApplyingOta = false;
  let pcOtaRequiresFullExe = false;
  let pcAvailableUpdate = null;

  function canUseDesktopOta() {
    return !!(window.notaServisDesktop
      && typeof window.notaServisDesktop.applyOtaUpdate === 'function'
      && typeof window.notaServisDesktop.reloadApp === 'function');
  }

  function normalizeRepoSlug(raw) {
    const clean = String(raw || '')
      .trim()
      .replace(/^https?:\/\/github\.com\//i, '')
      .replace(/\.git$/i, '')
      .replace(/^\/+|\/+$/g, '');
    return /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(clean) ? clean : '';
  }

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
    for (let i = 0; i < maxLen; i++) {
      const av = a[i] || 0;
      const bv = b[i] || 0;
      if (av !== bv) return av > bv ? 1 : -1;
    }
    return 0;
  }

  function isSafeHttpsUrl(rawUrl) {
    try {
      const parsed = new URL(String(rawUrl || ''));
      return parsed.protocol === 'https:' || parsed.protocol === 'http:';
    } catch (_) {
      return false;
    }
  }

  function openExternalSafe(url) {
    if (!isSafeHttpsUrl(url)) return showToast('Tautan unduhan tidak valid.');
    window.open(url, '_blank', 'noopener,noreferrer');
  }

  function renderOtaProgress(visible, percent, text) {
    const pct = Math.max(0, Math.min(100, Math.round(Number(percent) || 0)));
    [
      ['pcUpdateProgressWrap', 'pcUpdateProgressBar', 'pcUpdateProgressText'],
      ['pcModalProgressWrap', 'pcModalProgressBar', 'pcModalProgressText']
    ].forEach(([wrapId, barId, textId]) => {
      const wrap = document.getElementById(wrapId);
      const bar = document.getElementById(barId);
      const txt = document.getElementById(textId);
      if (wrap) wrap.style.display = visible ? '' : 'none';
      if (bar) bar.style.width = `${pct}%`;
      if (txt) txt.textContent = text || '';
    });
  }

  function renderPcUpdateUi(statusText, tone) {
    const verEl = document.getElementById('pcInstalledVersion');
    if (verEl) verEl.textContent = `v${pcInstalledVersion}`;

    const badge = document.getElementById('pcUpdateBadge');
    const msgEl = document.getElementById('pcUpdateStatusMsg');
    const checkBtn = document.getElementById('btnCheckPcUpdate');
    const otaBtn = document.getElementById('btnApplyOtaUpdate');
    const setupBtn = document.getElementById('btnDownloadPcSetup');
    const portableBtn = document.getElementById('btnDownloadPcPortable');

    const showOta = !!(pcAvailableUpdate && pcAvailableUpdate.hasOtaManifest && canUseDesktopOta() && !pcOtaRequiresFullExe);
    const showExeButtons = !!(pcAvailableUpdate && !showOta);

    if (checkBtn) {
      checkBtn.disabled = pcCheckingUpdate || pcApplyingOta;
      checkBtn.textContent = pcCheckingUpdate ? 'Memeriksa...' : 'Cek Pembaruan';
    }
    if (otaBtn) {
      otaBtn.style.display = showOta ? '' : 'none';
      otaBtn.disabled = pcApplyingOta;
      otaBtn.textContent = pcApplyingOta ? 'Memperbarui...' : 'Perbarui Sekarang';
    }

    if (badge) {
      badge.style.display = pcAvailableUpdate ? '' : 'none';
      badge.textContent = pcAvailableUpdate ? `Tersedia v${pcAvailableUpdate.version}` : '';
      badge.style.background = '#EFF6FF';
      badge.style.color = '#1D4ED8';
      badge.style.border = '1px solid #BFDBFE';
    }

    if (msgEl) {
      if (statusText) {
        const palettes = {
          info: { bg: '#EFF6FF', fg: '#1E40AF', bd: '#BFDBFE' },
          success: { bg: '#ECFDF5', fg: '#047857', bd: '#A7F3D0' },
          error: { bg: '#FEF2F2', fg: '#B91C1C', bd: '#FECACA' }
        };
        const pal = palettes[tone] || palettes.info;
        msgEl.style.display = '';
        msgEl.textContent = statusText;
        msgEl.style.background = pal.bg;
        msgEl.style.color = pal.fg;
        msgEl.style.border = `1px solid ${pal.bd}`;
      } else {
        msgEl.style.display = 'none';
      }
    }

    if (setupBtn) {
      setupBtn.style.display = showExeButtons && (pcAvailableUpdate.setupUrl || pcAvailableUpdate.releaseUrl) ? '' : 'none';
      setupBtn.classList.toggle('btn-primary', showExeButtons);
      setupBtn.classList.toggle('btn-outline', !showExeButtons);
    }
    if (portableBtn) {
      portableBtn.style.display = showExeButtons && pcAvailableUpdate.portableUrl ? '' : 'none';
    }
  }

  function showPcUpdateModal(info) {
    const modal = document.getElementById('pcUpdateModal');
    if (!modal || !info) return;
    const showOta = !!(info.hasOtaManifest && canUseDesktopOta() && !pcOtaRequiresFullExe);
    document.getElementById('pcUpdateModalTitle').textContent = `Pembaruan Nota Servis PC v${info.version}`;
    document.getElementById('pcUpdateModalDesc').textContent = showOta
      ? `Versi terbaru v${info.version} tersedia (saat ini v${pcInstalledVersion}). Klik Perbarui Sekarang untuk mengunduh hanya file yang berubah dari GitHub tanpa unduh ulang .exe.`
      : `Versi terbaru v${info.version} sudah tersedia (saat ini v${pcInstalledVersion}). Data lokal Anda tetap aman saat memperbarui.`;
    const notesEl = document.getElementById('pcUpdateModalNotes');
    if (info.notes) {
      notesEl.style.display = '';
      notesEl.textContent = info.notes;
    } else {
      notesEl.style.display = 'none';
    }
    const mOta = document.getElementById('btnModalApplyOta');
    const mSetup = document.getElementById('btnModalDownloadSetup');
    const mPort = document.getElementById('btnModalDownloadPortable');
    if (mOta) {
      mOta.style.display = showOta ? '' : 'none';
      mOta.disabled = pcApplyingOta;
      mOta.textContent = pcApplyingOta ? 'Memperbarui...' : 'Perbarui Sekarang';
    }
    if (mSetup) {
      mSetup.style.display = !showOta && (info.setupUrl || info.releaseUrl) ? '' : 'none';
      mSetup.classList.toggle('btn-primary', !showOta);
      mSetup.classList.toggle('btn-outline', showOta);
    }
    if (mPort) {
      mPort.style.display = !showOta && info.portableUrl ? '' : 'none';
    }
    renderOtaProgress(false, 0, '');
    modal.classList.add('open');
  }

  async function applyPcOtaUpdate() {
    if (pcApplyingOta || !pcAvailableUpdate || !canUseDesktopOta()) return;
    if (!navigator.onLine) {
      renderPcUpdateUi('Tidak ada koneksi internet untuk mengunduh file pembaruan.', 'error');
      return;
    }

    pcApplyingOta = true;
    renderPcUpdateUi('Menyiapkan pembaruan file dari GitHub...', 'info');
    renderOtaProgress(true, 8, 'Menghubungi GitHub Releases...');
    const mOta = document.getElementById('btnModalApplyOta');
    if (mOta) {
      mOta.disabled = true;
      mOta.textContent = 'Memperbarui...';
    }

    try {
      const res = await window.notaServisDesktop.applyOtaUpdate({
        repo: pcAvailableUpdate.repo,
        tag: pcAvailableUpdate.tag
      });

      pcApplyingOta = false;
      if (!res || !res.ok) {
        if (res && res.requiresFullInstaller) {
          pcOtaRequiresFullExe = true;
          renderOtaProgress(false, 0, '');
          renderPcUpdateUi(res.message, 'info');
          showPcUpdateModal(pcAvailableUpdate);
          return;
        }
        renderOtaProgress(false, 0, '');
        renderPcUpdateUi((res && res.message) || 'Gagal mengunduh file pembaruan.', 'error');
        if (mOta) {
          mOta.disabled = false;
          mOta.textContent = 'Perbarui Sekarang';
        }
        return;
      }

      const kb = res.downloadedBytes > 0 ? ` (${(res.downloadedBytes / 1024).toFixed(1)} KB)` : '';
      const summary = res.upToDate
        ? res.message
        : `Berhasil diperbarui ke v${res.version}! Mengunduh ${res.downloadedCount} file${kb}, ${res.reusedCount} file tidak berubah. Memuat ulang...`;
      renderOtaProgress(true, 100, summary);
      renderPcUpdateUi(summary, 'success');
      showToast(summary);

      setTimeout(() => {
        window.notaServisDesktop.reloadApp();
      }, 1200);
    } catch (err) {
      pcApplyingOta = false;
      renderOtaProgress(false, 0, '');
      renderPcUpdateUi((err && err.message) || 'Terjadi kesalahan saat memperbarui.', 'error');
      if (mOta) {
        mOta.disabled = false;
        mOta.textContent = 'Perbarui Sekarang';
      }
    }
  }

  async function checkForPcUpdate(silent) {
    if (pcCheckingUpdate || pcApplyingOta) return;
    const repo = normalizeRepoSlug(store.githubRepo || DEFAULT_STORE.githubRepo);
    if (!repo) {
      if (!silent) {
        renderPcUpdateUi('Format repositori harus owner/nama-repo (contoh: ragil3290-hub/project).', 'error');
      }
      return;
    }
    if (!navigator.onLine) {
      if (!silent) {
        renderPcUpdateUi('Tidak ada koneksi internet. Cek pembaruan membutuhkan koneksi internet.', 'error');
      }
      return;
    }

    pcCheckingUpdate = true;
    pcOtaRequiresFullExe = false;
    if (!silent) renderPcUpdateUi('Memeriksa rilis terbaru PC di GitHub...', 'info');
    try {
      const resp = await fetch(`https://api.github.com/repos/${repo}/releases?per_page=20`, {
        headers: { Accept: 'application/vnd.github+json' }
      });
      if (resp.status === 404) {
        throw new Error(`Repositori atau rilis tidak ditemukan (${repo}).`);
      }
      if (!resp.ok) {
        throw new Error(`Gagal memeriksa GitHub (HTTP ${resp.status}).`);
      }
      const releases = await resp.json();
      const pcReleases = (Array.isArray(releases) ? releases : []).filter((rel) => {
        if (!rel || rel.draft || rel.prerelease) return false;
        const tag = String(rel.tag_name || '');
        const hasAsset = Array.isArray(rel.assets) && rel.assets.some((a) => {
          const n = String(a.name || '');
          return /\.exe$/i.test(n) || /^pc-update-manifest\.json$/i.test(n);
        });
        return /^pc-v/i.test(tag) || hasAsset;
      });

      pcCheckingUpdate = false;
      if (!pcReleases.length) {
        pcAvailableUpdate = null;
        if (!silent) {
          renderPcUpdateUi(`Belum ada rilis PC Windows yang dipublikasikan di GitHub (${repo}).`, 'error');
        }
        return;
      }

      pcReleases.sort((a, b) => compareVersions(
        String(b.tag_name || b.name || ''),
        String(a.tag_name || a.name || '')
      ));

      const latest = pcReleases[0];
      const latestTag = String(latest.tag_name || '').trim();
      const latestVer = String(latestTag || latest.name || '')
        .replace(/^pc-v/i, '')
        .replace(/^v/i, '')
        .trim() || pcInstalledVersion;
      const assets = Array.isArray(latest.assets) ? latest.assets : [];
      const hasOtaManifest = assets.some((a) => /^pc-update-manifest\.json$/i.test(String(a.name || '')));
      const setupAsset = assets.find((a) => /setup.*\.exe$/i.test(String(a.name || '')));
      const portableAsset = assets.find((a) => /portable.*\.exe$/i.test(String(a.name || '')));
      const anyExe = assets.find((a) => /\.exe$/i.test(String(a.name || '')));

      const info = {
        repo,
        tag: latestTag,
        version: latestVer,
        hasOtaManifest,
        notes: String(latest.body || '').trim(),
        setupUrl: (setupAsset && setupAsset.browser_download_url) || (anyExe && anyExe.browser_download_url) || '',
        portableUrl: (portableAsset && portableAsset.browser_download_url) || '',
        releaseUrl: latest.html_url || `https://github.com/${repo}/releases`
      };

      const isNewer = compareVersions(latestVer, pcInstalledVersion) > 0;
      if (isNewer) {
        pcAvailableUpdate = info;
        const msg = hasOtaManifest && canUseDesktopOta()
          ? `Tersedia versi baru v${latestVer} (saat ini v${pcInstalledVersion}). Klik Perbarui Sekarang untuk update file saja tanpa unduh ulang .exe.`
          : `Tersedia versi baru v${latestVer} (saat ini v${pcInstalledVersion}).`;
        renderPcUpdateUi(msg, 'info');
        showPcUpdateModal(info);
      } else {
        pcAvailableUpdate = null;
        if (!silent) {
          renderPcUpdateUi(`Aplikasi PC sudah versi terbaru (v${pcInstalledVersion}).`, 'success');
        }
      }
    } catch (err) {
      pcCheckingUpdate = false;
      if (!silent) {
        renderPcUpdateUi((err && err.message) || 'Gagal memeriksa pembaruan GitHub.', 'error');
      }
    }
  }

  function bindPcUpdateEvents() {
    const checkBtn = document.getElementById('btnCheckPcUpdate');
    if (checkBtn) checkBtn.addEventListener('click', () => checkForPcUpdate(false));

    const otaBtn = document.getElementById('btnApplyOtaUpdate');
    const modalOtaBtn = document.getElementById('btnModalApplyOta');
    if (otaBtn) otaBtn.addEventListener('click', applyPcOtaUpdate);
    if (modalOtaBtn) modalOtaBtn.addEventListener('click', applyPcOtaUpdate);

    if (window.notaServisDesktop && typeof window.notaServisDesktop.onOtaProgress === 'function') {
      window.notaServisDesktop.onOtaProgress((payload) => {
        if (!payload) return;
        const total = Math.max(1, Number(payload.total) || 1);
        const cur = Math.max(0, Number(payload.current) || 0);
        const pct = payload.stage === 'done' ? 100 : payload.stage === 'manifest' ? 8 : Math.min(96, 10 + (cur / total) * 85);
        renderOtaProgress(true, pct, payload.message || 'Memperbarui file...');
      });
    }

    const openSetup = () => {
      if (pcAvailableUpdate) openExternalSafe(pcAvailableUpdate.setupUrl || pcAvailableUpdate.releaseUrl);
    };
    const openPortable = () => {
      if (pcAvailableUpdate && pcAvailableUpdate.portableUrl) openExternalSafe(pcAvailableUpdate.portableUrl);
    };

    const s1 = document.getElementById('btnDownloadPcSetup');
    const p1 = document.getElementById('btnDownloadPcPortable');
    const s2 = document.getElementById('btnModalDownloadSetup');
    const p2 = document.getElementById('btnModalDownloadPortable');
    const closeModalBtn = document.getElementById('btnClosePcUpdateModal');
    const modal = document.getElementById('pcUpdateModal');

    if (s1) s1.addEventListener('click', openSetup);
    if (p1) p1.addEventListener('click', openPortable);
    if (s2) s2.addEventListener('click', openSetup);
    if (p2) p2.addEventListener('click', openPortable);
    if (closeModalBtn && modal) {
      closeModalBtn.addEventListener('click', () => {
        if (!pcApplyingOta) modal.classList.remove('open');
      });
    }
    if (modal) {
      modal.addEventListener('click', (e) => {
        if (e.target === modal && !pcApplyingOta) modal.classList.remove('open');
      });
    }

    const isDesktopApp = !!(window.notaServisDesktop && typeof window.notaServisDesktop.getAppVersion === 'function');
    const isHttp = window.location.protocol === 'http:' || window.location.protocol === 'https:';
    const previewParam = new URLSearchParams(window.location.search).get('preview');
    const isWebPreview = !isDesktopApp && (isHttp || previewParam === '1');
    if (!isDesktopApp) {
      const footer = document.querySelector('.sidebar-footer');
      if (footer) {
        footer.innerHTML = isWebPreview
          ? '<strong>Mode Web Preview</strong><br />Semua tombol aktif, kecuali tombol instal.'
          : '<strong>Mode Offline PC</strong><br />Data tersimpan lokal di perangkat ini tanpa butuh internet.';
      }
    }

    const versionPromise = isDesktopApp
      ? window.notaServisDesktop.getAppVersion().catch(() => '1.0.0')
      : isHttp
        ? fetch('./web-version.json', { cache: 'no-store' })
            .then((r) => (r.ok ? r.json() : null))
            .then((d) => (d && d.version ? String(d.version) : '1.0.0'))
            .catch(() => '1.0.0')
        : Promise.resolve('1.0.0');

    versionPromise.then((ver) => {
      pcInstalledVersion = String(ver || '1.0.0');
      renderPcUpdateUi('', 'info');
    });
  }

  function setupPreviewReadOnlyMode() {
    const isDesktopApp = !!(window.notaServisDesktop && typeof window.notaServisDesktop.getAppVersion === 'function');
    const isHttp = window.location.protocol === 'http:' || window.location.protocol === 'https:';
    const previewParam = new URLSearchParams(window.location.search).get('preview');
    const isWebPreview = !isDesktopApp && (isHttp || previewParam === '1');
    if (!isWebPreview) return;

    document.body.classList.add('preview-readonly');

    const content = document.querySelector('main.content');
    if (content && !document.getElementById('previewReadonlyBanner')) {
      const banner = document.createElement('div');
      banner.id = 'previewReadonlyBanner';
      banner.className = 'preview-readonly-banner no-print';
      banner.setAttribute('role', 'status');
      banner.textContent = 'Mode Web Preview — Semua tombol aktif, kecuali tombol instal.';
      content.insertBefore(banner, content.firstChild);
    }

    const installBtn = document.getElementById('btnInstallPwa');
    if (installBtn) {
      installBtn.disabled = true;
      installBtn.setAttribute('aria-disabled', 'true');
      installBtn.setAttribute('tabindex', '-1');
      installBtn.title = 'Tombol instal dinonaktifkan di mode web preview';
    }

    const blockInstallEvent = (e) => {
      const target = e.target;
      if (target && target.closest && target.closest('#btnInstallPwa')) {
        e.preventDefault();
        e.stopPropagation();
      }
    };
    ['click', 'keydown'].forEach((evt) => {
      document.addEventListener(evt, blockInstallEvent, true);
    });
  }

  // Boot
  document.body.dataset.activeTab = 'editor';
  renderHeader();
  renderSettingsForm();
  renderEditorFields();
  bindEvents();
  bindSyncEvents();
  bindPcUpdateEvents();
  setupPreviewReadOnlyMode();
})();
