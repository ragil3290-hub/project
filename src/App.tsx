import React, { useEffect, useMemo, useState } from 'react';
import {
  Camera,
  ChevronDown,
  ChevronUp,
  Eye,
  FilePlus2,
  History,
  Laptop,
  Minus,
  Plus,
  RefreshCw,
  Save,
  Settings,
  Trash2,
  X,
} from 'lucide-react';
import {
  ItemCategory,
  LineItem,
  PaymentStatus,
  ReceiptRecord,
  StoreProfile,
} from './types/receipt';
import {
  calculateReceiptTotals,
  formatDateIndo,
  formatNumberInput,
  formatRupiah,
  generateInvoiceNumber,
  getTodayDateInput,
  hasDeviceDetails,
  parseNumericInput,
} from './utils/formatters';
import { ReceiptPreview } from './components/ReceiptPreview';
import { StoreSettingsView } from './components/StoreSettingsView';
import { HistoryView } from './components/HistoryView';
import { PWAInstallButton } from './components/PWAInstallButton';
import { OfflineIndicator } from './components/OfflineIndicator';
import { LogoModal } from './components/LogoModal';
import { DigitalSignatureQR } from './components/DigitalSignatureQR';

const STORAGE_KEYS = {
  STORE: 'hic_store_profile_v1',
  HISTORY: 'hic_receipt_history_v1',
  DRAFT: 'hic_draft_receipt_v1',
};

const DEFAULT_STORE: StoreProfile = {
  name: 'Huda Instink Comp',
  address: 'Jl. Merdeka No. 45, Kec. Lowokwaru, Kota Malang',
  whatsapp: '081234567890',
  warrantyNote:
    'Garansi servis & sparepart berlaku sesuai kesepakatan nota (wajib menunjukkan nota ini saat klaim). Barang servis yang tidak diambil lebih dari 30 hari di luar tanggung jawab toko.',
};

function createId(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return `id_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
}

function createEmptyItem(category: ItemCategory = 'Servis'): LineItem {
  return {
    id: createId(),
    name: '',
    category,
    qty: 1,
    unitPrice: 0,
  };
}

function createFreshDraft(history: ReceiptRecord[]): ReceiptRecord {
  const today = getTodayDateInput();
  const nowIso = new Date().toISOString();
  return {
    id: createId(),
    invoiceNumber: generateInvoiceNumber(today, history),
    date: today,
    customerName: '',
    customerPhone: '',
    device: {
      deviceType: '',
      serialNumber: '',
      complaint: '',
      accessories: '',
    },
    items: [createEmptyItem('Servis')],
    amountPaid: 0,
    paymentStatus: 'Belum Lunas',
    notes: '',
    createdAt: nowIso,
    updatedAt: nowIso,
  };
}

function loadFromStorage<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

type ActiveTab = 'editor' | 'history' | 'settings';

export default function App() {
  const [store, setStore] = useState<StoreProfile>(() =>
    loadFromStorage<StoreProfile>(STORAGE_KEYS.STORE, DEFAULT_STORE)
  );
  const [history, setHistory] = useState<ReceiptRecord[]>(() =>
    loadFromStorage<ReceiptRecord[]>(STORAGE_KEYS.HISTORY, [])
  );
  const [draft, setDraft] = useState<ReceiptRecord>(() => {
    const savedHistory = loadFromStorage<ReceiptRecord[]>(STORAGE_KEYS.HISTORY, []);
    const savedDraft = loadFromStorage<ReceiptRecord | null>(STORAGE_KEYS.DRAFT, null);
    if (savedDraft && savedDraft.id) {
      return savedDraft;
    }
    return createFreshDraft(savedHistory);
  });

  const [activeTab, setActiveTab] = useState<ActiveTab>('editor');
  const [mobilePreviewOpen, setMobilePreviewOpen] = useState(false);
  const [logoModalOpen, setLogoModalOpen] = useState(false);
  const [showDeviceSection, setShowDeviceSection] = useState(true);
  const [storeSavedAt, setStoreSavedAt] = useState<string | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  // Auto-save store profile
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.STORE, JSON.stringify(store));
    } catch {
      // Ignore storage quota errors
    }
  }, [store]);

  // Auto-save history
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.HISTORY, JSON.stringify(history));
    } catch {
      // Ignore storage quota errors
    }
  }, [history]);

  // Auto-save draft
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.DRAFT, JSON.stringify(draft));
    } catch {
      // Ignore storage quota errors
    }
  }, [draft]);

  const showToast = (msg: string) => {
    setToastMessage(msg);
  };

  useEffect(() => {
    if (!toastMessage) return;
    const timer = setTimeout(() => setToastMessage(null), 2600);
    return () => clearTimeout(timer);
  }, [toastMessage]);

  const totals = useMemo(() => calculateReceiptTotals(draft), [draft]);
  const isSavedInHistory = useMemo(
    () => history.some((item) => item.id === draft.id),
    [history, draft.id]
  );

  const handleStoreChange = (updated: StoreProfile) => {
    setStore(updated);
    const now = new Date();
    const hh = String(now.getHours()).padStart(2, '0');
    const mm = String(now.getMinutes()).padStart(2, '0');
    setStoreSavedAt(`${hh}:${mm}`);
  };

  const handleResetStore = () => {
    setStore(DEFAULT_STORE);
    showToast('Pengaturan toko dikembalikan ke default.');
  };

  const handleSaveLogo = (logoDataUrl: string | undefined) => {
    handleStoreChange({ ...store, logoDataUrl });
    showToast(
      logoDataUrl
        ? 'Logo toko berhasil diperbarui.'
        : 'Logo dikembalikan ke default.'
    );
  };

  const updateDraft = (updater: (prev: ReceiptRecord) => ReceiptRecord) => {
    setDraft((prev) => ({
      ...updater(prev),
      updatedAt: new Date().toISOString(),
    }));
  };

  const handleDateChange = (newDate: string) => {
    updateDraft((prev) => {
      const shouldUpdateInv = !isSavedInHistory;
      return {
        ...prev,
        date: newDate,
        invoiceNumber: shouldUpdateInv
          ? generateInvoiceNumber(newDate, history)
          : prev.invoiceNumber,
      };
    });
  };

  const handleRegenerateInvoice = () => {
    updateDraft((prev) => ({
      ...prev,
      invoiceNumber: generateInvoiceNumber(prev.date, history),
    }));
    showToast('Nomor nota baru dibuat otomatis.');
  };

  const handleItemChange = (
    itemId: string,
    patch: Partial<Omit<LineItem, 'id'>>
  ) => {
    updateDraft((prev) => {
      const nextItems = prev.items.map((item) =>
        item.id === itemId ? { ...item, ...patch } : item
      );
      return { ...prev, items: nextItems };
    });
  };

  const handleAddItem = (category: ItemCategory = 'Servis') => {
    updateDraft((prev) => ({
      ...prev,
      items: [...prev.items, createEmptyItem(category)],
    }));
  };

  const handleRemoveItem = (itemId: string) => {
    updateDraft((prev) => {
      if (prev.items.length <= 1) {
        return { ...prev, items: [createEmptyItem('Servis')] };
      }
      return {
        ...prev,
        items: prev.items.filter((item) => item.id !== itemId),
      };
    });
  };

  const handleAmountPaidChange = (paid: number) => {
    updateDraft((prev) => {
      const currentSubtotal = prev.items.reduce(
        (sum, i) => sum + (Number(i.qty) || 0) * (Number(i.unitPrice) || 0),
        0
      );
      let autoStatus: PaymentStatus = prev.paymentStatus;
      if (paid <= 0) {
        autoStatus = 'Belum Lunas';
      } else if (currentSubtotal > 0 && paid >= currentSubtotal) {
        autoStatus = 'Lunas';
      } else if (paid > 0 && paid < currentSubtotal) {
        autoStatus = 'DP';
      }
      return {
        ...prev,
        amountPaid: paid,
        paymentStatus: autoStatus,
      };
    });
  };

  const handleSetFullPayment = () => {
    updateDraft((prev) => ({
      ...prev,
      amountPaid: totals.subtotal,
      paymentStatus: 'Lunas',
    }));
  };

  const handleSaveToHistory = () => {
    const nowIso = new Date().toISOString();
    const recordToSave: ReceiptRecord = {
      ...draft,
      updatedAt: nowIso,
      storeSnapshot: { ...store },
    };

    setHistory((prev) => {
      const existsIndex = prev.findIndex((r) => r.id === recordToSave.id);
      if (existsIndex >= 0) {
        const copy = [...prev];
        copy[existsIndex] = recordToSave;
        return copy;
      }
      return [recordToSave, ...prev];
    });

    showToast(
      isSavedInHistory
        ? `Nota ${draft.invoiceNumber} diperbarui di riwayat.`
        : `Nota ${draft.invoiceNumber} disimpan ke riwayat.`
    );
  };

  const handleCreateNewDraft = () => {
    const fresh = createFreshDraft(history);
    setDraft(fresh);
    setActiveTab('editor');
    setMobilePreviewOpen(false);
    showToast(`Siap membuat nota baru (${fresh.invoiceNumber}).`);
  };

  const handleLoadFromHistory = (record: ReceiptRecord, openPreview: boolean) => {
    setDraft(record);
    setShowDeviceSection(hasDeviceDetails(record.device));
    setActiveTab('editor');
    if (openPreview) {
      setMobilePreviewOpen(true);
    } else {
      setMobilePreviewOpen(false);
    }
    showToast(`Nota ${record.invoiceNumber} dimuat.`);
  };

  const handleDeleteFromHistory = (id: string) => {
    setHistory((prev) => prev.filter((item) => item.id !== id));
    showToast('Nota dihapus dari riwayat.');
  };

  const activeStoreName = store.name.trim() || 'Huda Instink Comp';
  const showDeviceInPrint = hasDeviceDetails(draft.device);
  const validPrintItems = draft.items.filter((i) => i.name.trim() || i.unitPrice > 0);

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 flex flex-col">
      {/* Top Navigation Bar (Desktop Sticky, Mobile Natural Flow to respect 15% sticky cap) */}
      <header className="no-print bg-white border-b border-slate-200 lg:sticky lg:top-0 lg:z-30">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-14 sm:h-16 flex items-center justify-between gap-4 sm:gap-8">
          {/* Zone 1: Editable Logo & Brand Title */}
          <div className="flex items-center gap-2.5 min-w-0 shrink-0">
            <button
              type="button"
              onClick={() => setLogoModalOpen(true)}
              title="Ubah logo toko"
              aria-label="Ubah logo toko"
              className="relative group w-9 h-9 sm:w-10 sm:h-10 rounded-xl border border-slate-200 bg-white hover:border-blue-400 flex items-center justify-center overflow-hidden shrink-0 transition-colors"
            >
              <img
                src={store.logoDataUrl || '/icon.svg'}
                alt={activeStoreName}
                className="w-full h-full object-contain p-0.5"
              />
              <span className="absolute -bottom-0.5 -right-0.5 w-4 h-4 rounded-tl-md bg-slate-900/80 group-hover:bg-blue-700 text-white flex items-center justify-center transition-colors">
                <Camera className="w-2.5 h-2.5" />
              </span>
            </button>
            <button
              type="button"
              onClick={() => {
                setActiveTab('editor');
                setMobilePreviewOpen(false);
              }}
              className="text-base sm:text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap truncate max-w-[140px] sm:max-w-[230px] text-left"
            >
              {activeStoreName}
            </button>
          </div>

          {/* Zone 2: Desktop Navigation Tabs */}
          <nav
            aria-label="Navigasi utama"
            className="hidden lg:flex items-center gap-6 text-sm font-medium"
          >
            <button
              type="button"
              onClick={() => setActiveTab('editor')}
              className={`py-2 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                activeTab === 'editor'
                  ? 'border-blue-700 text-blue-700 font-semibold'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              Buat Nota
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('history')}
              className={`py-2 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                activeTab === 'history'
                  ? 'border-blue-700 text-blue-700 font-semibold'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              Riwayat Transaksi ({history.length})
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('settings')}
              className={`py-2 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                activeTab === 'settings'
                  ? 'border-blue-700 text-blue-700 font-semibold'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              Identitas Toko
            </button>
          </nav>

          {/* Zone 3: Primary Actions */}
          <div className="flex items-center gap-2 shrink-0">
            <PWAInstallButton />
            <button
              type="button"
              onClick={handleCreateNewDraft}
              className="min-h-[40px] px-3.5 sm:px-4 py-2 rounded-lg bg-slate-900 hover:bg-slate-800 text-white text-xs sm:text-sm font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0"
            >
              <FilePlus2 className="w-4 h-4 shrink-0" />
              <span>Nota Baru</span>
            </button>
          </div>
        </div>
      </header>

      <OfflineIndicator />

      {/* Non-blocking Toast Banner */}
      {toastMessage && (
        <div
          role="status"
          aria-live="polite"
          className="no-print fixed top-4 right-4 z-50 max-w-sm bg-slate-900 text-white text-xs sm:text-sm font-medium px-4 py-3 rounded-xl shadow-lg border border-slate-700"
        >
          {toastMessage}
        </div>
      )}

      {/* Main Workspace */}
      <main className="no-print flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 py-5 sm:py-7 pb-24 lg:pb-10">
        {activeTab === 'editor' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
            {/* Left Column: Receipt Form */}
            <div className="lg:col-span-7 space-y-5">
              {/* Compact Store Identity Strip */}
              <div className="bg-white border border-slate-200 rounded-xl p-4 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <button
                    type="button"
                    onClick={() => setLogoModalOpen(true)}
                    title="Ubah logo toko"
                    className="w-10 h-10 rounded-lg border border-slate-200 bg-slate-50 hover:border-blue-400 flex items-center justify-center overflow-hidden shrink-0 transition-colors"
                  >
                    <img
                      src={store.logoDataUrl || '/icon.svg'}
                      alt={activeStoreName}
                      className="w-full h-full object-contain p-0.5"
                    />
                  </button>
                  <div className="min-w-0">
                    <p className="text-xs font-medium text-slate-500">Header Nota Aktif</p>
                    <p className="text-sm font-bold text-slate-900 truncate">
                      {activeStoreName}
                      {store.whatsapp.trim() && (
                        <span className="font-normal text-slate-500">
                          {' '}
                          · WA {store.whatsapp.trim()}
                        </span>
                      )}
                    </p>
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => setLogoModalOpen(true)}
                    className="min-h-[40px] px-3 py-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 text-xs font-semibold transition-colors whitespace-nowrap"
                  >
                    Ubah Logo
                  </button>
                  <button
                    type="button"
                    onClick={() => setActiveTab('settings')}
                    className="min-h-[40px] px-3 py-1.5 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-700 text-xs font-semibold transition-colors whitespace-nowrap"
                  >
                    Edit Toko
                  </button>
                </div>
              </div>

              {/* Section 1: Info Transaksi & Pelanggan */}
              <section className="bg-white border border-slate-200 rounded-xl p-4 sm:p-6 space-y-4">
                <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-100">
                  <h2 className="text-base font-bold text-slate-900">
                    1. Info Transaksi &amp; Pelanggan
                  </h2>
                  <span className="text-xs text-slate-500">Wajib diisi</span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label
                      htmlFor="invoice-number"
                      className="block text-xs font-semibold text-slate-700 mb-1.5"
                    >
                      Nomor Nota (Otomatis)
                    </label>
                    <div className="flex items-center gap-2">
                      <input
                        id="invoice-number"
                        type="text"
                        value={draft.invoiceNumber}
                        onChange={(e) =>
                          updateDraft((prev) => ({
                            ...prev,
                            invoiceNumber: e.target.value,
                          }))
                        }
                        className="w-full min-h-[44px] px-3 py-2 text-sm font-mono font-semibold bg-slate-50 border border-slate-300 rounded-lg text-slate-900 focus:outline-none focus:bg-white focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                      />
                      <button
                        type="button"
                        onClick={handleRegenerateInvoice}
                        title="Buat nomor nota otomatis terbaru"
                        aria-label="Buat nomor nota otomatis terbaru"
                        className="min-h-[44px] min-w-[44px] rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-slate-700 flex items-center justify-center shrink-0 transition-colors"
                      >
                        <RefreshCw className="w-4 h-4" />
                      </button>
                    </div>
                  </div>

                  <div>
                    <label
                      htmlFor="invoice-date"
                      className="block text-xs font-semibold text-slate-700 mb-1.5"
                    >
                      Tanggal Transaksi
                    </label>
                    <input
                      id="invoice-date"
                      type="date"
                      value={draft.date}
                      onChange={(e) => handleDateChange(e.target.value)}
                      className="w-full min-h-[44px] px-3 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                    />
                  </div>

                  <div>
                    <label
                      htmlFor="customer-name"
                      className="block text-xs font-semibold text-slate-700 mb-1.5"
                    >
                      Nama Pelanggan
                    </label>
                    <input
                      id="customer-name"
                      type="text"
                      value={draft.customerName}
                      onChange={(e) =>
                        updateDraft((prev) => ({
                          ...prev,
                          customerName: e.target.value,
                        }))
                      }
                      placeholder="Contoh: Budi Santoso"
                      className="w-full min-h-[44px] px-3.5 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                    />
                  </div>

                  <div>
                    <label
                      htmlFor="customer-phone"
                      className="block text-xs font-semibold text-slate-700 mb-1.5"
                    >
                      No. HP / WhatsApp Pelanggan
                    </label>
                    <input
                      id="customer-phone"
                      type="tel"
                      inputMode="tel"
                      value={draft.customerPhone}
                      onChange={(e) =>
                        updateDraft((prev) => ({
                          ...prev,
                          customerPhone: e.target.value,
                        }))
                      }
                      placeholder="Contoh: 081234567890"
                      className="w-full min-h-[44px] px-3.5 py-2 text-sm font-mono bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                    />
                  </div>
                </div>
              </section>

              {/* Section 2: Detail Perangkat (Khusus Servis - Opsional) */}
              <section className="bg-white border border-slate-200 rounded-xl p-4 sm:p-6">
                <button
                  type="button"
                  onClick={() => setShowDeviceSection((prev) => !prev)}
                  className="w-full min-h-[44px] flex items-center justify-between gap-3 text-left"
                >
                  <div className="flex items-center gap-2.5 min-w-0">
                    <Laptop className="w-4 h-4 text-blue-700 shrink-0" />
                    <div className="min-w-0">
                      <h2 className="text-base font-bold text-slate-900">
                        2. Detail Perangkat (Khusus Servis)
                      </h2>
                      <p className="text-xs text-slate-500">
                        Opsional — kosongkan jika hanya penjualan sparepart
                      </p>
                    </div>
                  </div>
                  <span className="text-xs font-medium text-slate-600 flex items-center gap-1 shrink-0">
                    {showDeviceSection ? (
                      <>
                        <span>Tutup</span>
                        <ChevronUp className="w-4 h-4" />
                      </>
                    ) : (
                      <>
                        <span>Isi Detail</span>
                        <ChevronDown className="w-4 h-4" />
                      </>
                    )}
                  </span>
                </button>

                {showDeviceSection && (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-4 mt-3 border-t border-slate-100">
                    <div>
                      <label
                        htmlFor="device-type"
                        className="block text-xs font-semibold text-slate-700 mb-1.5"
                      >
                        Tipe Laptop / PC
                      </label>
                      <input
                        id="device-type"
                        type="text"
                        value={draft.device.deviceType}
                        onChange={(e) =>
                          updateDraft((prev) => ({
                            ...prev,
                            device: { ...prev.device, deviceType: e.target.value },
                          }))
                        }
                        placeholder="Contoh: Asus Vivobook A412 / PC Rakitan"
                        className="w-full min-h-[44px] px-3.5 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                      />
                    </div>

                    <div>
                      <label
                        htmlFor="device-sn"
                        className="block text-xs font-semibold text-slate-700 mb-1.5"
                      >
                        Nomor Seri (SN)
                      </label>
                      <input
                        id="device-sn"
                        type="text"
                        value={draft.device.serialNumber}
                        onChange={(e) =>
                          updateDraft((prev) => ({
                            ...prev,
                            device: { ...prev.device, serialNumber: e.target.value },
                          }))
                        }
                        placeholder="Contoh: L8N0CX123456"
                        className="w-full min-h-[44px] px-3.5 py-2 text-sm font-mono bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                      />
                    </div>

                    <div>
                      <label
                        htmlFor="device-complaint"
                        className="block text-xs font-semibold text-slate-700 mb-1.5"
                      >
                        Keluhan Awal
                      </label>
                      <input
                        id="device-complaint"
                        type="text"
                        value={draft.device.complaint}
                        onChange={(e) =>
                          updateDraft((prev) => ({
                            ...prev,
                            device: { ...prev.device, complaint: e.target.value },
                          }))
                        }
                        placeholder="Contoh: Tidak tampil gambar / Panas & lemot"
                        className="w-full min-h-[44px] px-3.5 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                      />
                    </div>

                    <div>
                      <label
                        htmlFor="device-accessories"
                        className="block text-xs font-semibold text-slate-700 mb-1.5"
                      >
                        Kelengkapan
                      </label>
                      <input
                        id="device-accessories"
                        type="text"
                        value={draft.device.accessories}
                        onChange={(e) =>
                          updateDraft((prev) => ({
                            ...prev,
                            device: { ...prev.device, accessories: e.target.value },
                          }))
                        }
                        placeholder="Contoh: Unit + Charger + Tas"
                        className="w-full min-h-[44px] px-3.5 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                      />
                    </div>
                  </div>
                )}
              </section>

              {/* Section 3: Input Item (Jasa Servis & Sparepart/Penjualan) */}
              <section className="bg-white border border-slate-200 rounded-xl p-4 sm:p-6 space-y-4">
                <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-100">
                  <div>
                    <h2 className="text-base font-bold text-slate-900">
                      3. Rincian Jasa Servis &amp; Penjualan Part
                    </h2>
                    <p className="text-xs text-slate-500">
                      Tambahkan satu atau beberapa baris item
                    </p>
                  </div>
                  <span className="text-xs font-mono font-semibold text-slate-600 tabular-nums">
                    {draft.items.length} baris
                  </span>
                </div>

                <div className="space-y-4">
                  {draft.items.map((item, idx) => {
                    const rowSubtotal =
                      (Number(item.qty) || 0) * (Number(item.unitPrice) || 0);

                    return (
                      <div
                        key={item.id}
                        className="p-3.5 sm:p-4 bg-slate-50 border border-slate-200 rounded-xl space-y-3"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div className="flex items-center gap-2">
                            <span className="text-xs font-mono font-bold text-slate-500">
                              Item #{String(idx + 1).padStart(2, '0')}
                            </span>
                            <div className="flex items-center p-0.5 bg-slate-200/80 rounded-lg">
                              {(['Servis', 'Penjualan Part'] as ItemCategory[]).map(
                                (cat) => (
                                  <button
                                    key={cat}
                                    type="button"
                                    onClick={() =>
                                      handleItemChange(item.id, { category: cat })
                                    }
                                    className={`min-h-[34px] px-2.5 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                                      item.category === cat
                                        ? 'bg-white text-slate-900 shadow-sm'
                                        : 'text-slate-600 hover:text-slate-900'
                                    }`}
                                  >
                                    {cat}
                                  </button>
                                )
                              )}
                            </div>
                          </div>

                          <button
                            type="button"
                            onClick={() => handleRemoveItem(item.id)}
                            aria-label={`Hapus baris item ${idx + 1}`}
                            className="min-h-[40px] min-w-[40px] px-2.5 rounded-lg border border-slate-200 bg-white hover:bg-red-50 hover:border-red-200 text-slate-500 hover:text-red-700 flex items-center justify-center gap-1 text-xs font-medium transition-colors"
                          >
                            <Trash2 className="w-4 h-4" />
                            <span className="hidden sm:inline">Hapus</span>
                          </button>
                        </div>

                        <div>
                          <label
                            htmlFor={`item-name-${item.id}`}
                            className="block text-xs font-semibold text-slate-700 mb-1"
                          >
                            Nama Item / Jasa
                          </label>
                          <input
                            id={`item-name-${item.id}`}
                            type="text"
                            value={item.name}
                            onChange={(e) =>
                              handleItemChange(item.id, { name: e.target.value })
                            }
                            placeholder={
                              item.category === 'Servis'
                                ? 'Contoh: Install Ulang Windows 11 + Repasta Thermal'
                                : 'Contoh: SSD NVMe 512GB Kingston / RAM DDR4 8GB'
                            }
                            className="w-full min-h-[44px] px-3.5 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                          />
                        </div>

                        <div className="grid grid-cols-12 gap-3 items-end">
                          <div className="col-span-5 sm:col-span-4">
                            <label
                              htmlFor={`item-qty-${item.id}`}
                              className="block text-xs font-semibold text-slate-700 mb-1"
                            >
                              Qty
                            </label>
                            <div className="flex items-center">
                              <button
                                type="button"
                                onClick={() =>
                                  handleItemChange(item.id, {
                                    qty: Math.max(1, (item.qty || 1) - 1),
                                  })
                                }
                                aria-label="Kurangi jumlah"
                                className="min-h-[44px] min-w-[40px] rounded-l-lg border border-r-0 border-slate-300 bg-white hover:bg-slate-100 text-slate-700 flex items-center justify-center"
                              >
                                <Minus className="w-3.5 h-3.5" />
                              </button>
                              <input
                                id={`item-qty-${item.id}`}
                                type="number"
                                inputMode="numeric"
                                min={1}
                                value={item.qty}
                                onChange={(e) =>
                                  handleItemChange(item.id, {
                                    qty: Math.max(1, parseInt(e.target.value, 10) || 1),
                                  })
                                }
                                className="w-full min-h-[44px] px-1 py-2 text-center text-sm font-mono font-semibold bg-white border border-slate-300 text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:z-10 tabular-nums"
                              />
                              <button
                                type="button"
                                onClick={() =>
                                  handleItemChange(item.id, {
                                    qty: (item.qty || 0) + 1,
                                  })
                                }
                                aria-label="Tambah jumlah"
                                className="min-h-[44px] min-w-[40px] rounded-r-lg border border-l-0 border-slate-300 bg-white hover:bg-slate-100 text-slate-700 flex items-center justify-center"
                              >
                                <Plus className="w-3.5 h-3.5" />
                              </button>
                            </div>
                          </div>

                          <div className="col-span-7 sm:col-span-4">
                            <label
                              htmlFor={`item-price-${item.id}`}
                              className="block text-xs font-semibold text-slate-700 mb-1"
                            >
                              Harga Satuan (Rp)
                            </label>
                            <input
                              id={`item-price-${item.id}`}
                              type="text"
                              inputMode="numeric"
                              value={formatNumberInput(item.unitPrice)}
                              onChange={(e) =>
                                handleItemChange(item.id, {
                                  unitPrice: parseNumericInput(e.target.value),
                                })
                              }
                              placeholder="0"
                              className="w-full min-h-[44px] px-3 py-2 text-right text-sm font-mono font-semibold bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600 tabular-nums"
                            />
                          </div>

                          <div className="col-span-12 sm:col-span-4 flex sm:flex-col items-center sm:items-end justify-between sm:justify-end pt-1 sm:pt-0">
                            <span className="text-xs text-slate-500">Subtotal</span>
                            <span className="text-sm sm:text-base font-mono font-bold text-slate-900 tabular-nums">
                              {formatRupiah(rowSubtotal)}
                            </span>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-1">
                  <button
                    type="button"
                    onClick={() => handleAddItem('Servis')}
                    className="min-h-[44px] px-4 py-2.5 rounded-lg border border-dashed border-blue-300 bg-blue-50/60 hover:bg-blue-50 text-blue-800 text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                  >
                    <Plus className="w-4 h-4" />
                    <span>Tambah Jasa Servis</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => handleAddItem('Penjualan Part')}
                    className="min-h-[44px] px-4 py-2.5 rounded-lg border border-dashed border-slate-300 bg-slate-50 hover:bg-slate-100 text-slate-800 text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                  >
                    <Plus className="w-4 h-4" />
                    <span>Tambah Penjualan Part</span>
                  </button>
                </div>
              </section>

              {/* Section 4: Ringkasan Pembayaran */}
              <section className="bg-white border border-slate-200 rounded-xl p-4 sm:p-6 space-y-4">
                <div className="pb-3 border-b border-slate-100">
                  <h2 className="text-base font-bold text-slate-900">
                    4. Ringkasan Pembayaran
                  </h2>
                </div>

                <div className="p-4 bg-slate-900 text-white rounded-xl flex items-center justify-between gap-4">
                  <span className="text-sm font-medium text-slate-300">
                    Total Keseluruhan
                  </span>
                  <span className="text-xl sm:text-2xl font-bold font-mono tabular-nums">
                    {formatRupiah(totals.subtotal)}
                  </span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 items-start">
                  <div>
                    <div className="flex items-center justify-between mb-1.5">
                      <label
                        htmlFor="amount-paid"
                        className="text-xs font-semibold text-slate-700"
                      >
                        Uang Muka (DP) / Tunai Dibayar (Rp)
                      </label>
                      <button
                        type="button"
                        onClick={handleSetFullPayment}
                        className="text-xs font-semibold text-blue-700 hover:underline"
                      >
                        Bayar Pas
                      </button>
                    </div>
                    <input
                      id="amount-paid"
                      type="text"
                      inputMode="numeric"
                      value={formatNumberInput(draft.amountPaid)}
                      onChange={(e) =>
                        handleAmountPaidChange(parseNumericInput(e.target.value))
                      }
                      placeholder="0"
                      className="w-full min-h-[44px] px-3.5 py-2 text-right text-base font-mono font-bold bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600 tabular-nums"
                    />
                  </div>

                  <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-lg flex items-center justify-between sm:block">
                    <p className="text-xs font-semibold text-slate-500">
                      {totals.remainingDue > 0
                        ? 'Sisa yang Harus Dibayar'
                        : 'Kembalian Pelanggan'}
                    </p>
                    <p
                      className={`text-lg font-mono font-bold tabular-nums sm:mt-1 ${
                        totals.remainingDue > 0 ? 'text-red-700' : 'text-emerald-700'
                      }`}
                    >
                      {totals.remainingDue > 0
                        ? formatRupiah(totals.remainingDue)
                        : formatRupiah(totals.changeDue)}
                    </p>
                  </div>
                </div>

                <div>
                  <span className="block text-xs font-semibold text-slate-700 mb-1.5">
                    Status Pembayaran
                  </span>
                  <div className="grid grid-cols-3 gap-2">
                    {(['Lunas', 'DP', 'Belum Lunas'] as PaymentStatus[]).map(
                      (status) => {
                        const isActive = draft.paymentStatus === status;
                        const activeStyle =
                          status === 'Lunas'
                            ? 'bg-emerald-700 text-white border-emerald-700'
                            : status === 'DP'
                            ? 'bg-amber-600 text-white border-amber-600'
                            : 'bg-red-700 text-white border-red-700';

                        return (
                          <button
                            key={status}
                            type="button"
                            onClick={() =>
                              updateDraft((prev) => ({
                                ...prev,
                                paymentStatus: status,
                              }))
                            }
                            className={`min-h-[44px] px-3 py-2 rounded-lg border text-xs sm:text-sm font-semibold transition-colors whitespace-nowrap ${
                              isActive
                                ? activeStyle
                                : 'bg-white border-slate-300 text-slate-700 hover:bg-slate-50'
                            }`}
                          >
                            {status}
                          </button>
                        );
                      }
                    )}
                  </div>
                </div>

                <div>
                  <label
                    htmlFor="receipt-notes"
                    className="block text-xs font-semibold text-slate-700 mb-1.5"
                  >
                    Catatan Tambahan Nota (Opsional)
                  </label>
                  <input
                    id="receipt-notes"
                    type="text"
                    value={draft.notes}
                    onChange={(e) =>
                      updateDraft((prev) => ({ ...prev, notes: e.target.value }))
                    }
                    placeholder="Contoh: Estimasi selesai 2 hari kerja / Garansi part 1 tahun"
                    className="w-full min-h-[44px] px-3.5 py-2 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
                  />
                </div>
              </section>

              {/* Mobile Action Trigger Row at Bottom of Form */}
              <div className="lg:hidden grid grid-cols-2 gap-3 pt-1">
                <button
                  type="button"
                  onClick={handleSaveToHistory}
                  className="min-h-[48px] px-4 py-3 rounded-xl border border-slate-300 bg-white hover:bg-slate-50 text-slate-900 text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                >
                  <Save className="w-4 h-4 text-slate-700" />
                  <span>{isSavedInHistory ? 'Perbarui' : 'Simpan Nota'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => setMobilePreviewOpen(true)}
                  className="min-h-[48px] px-4 py-3 rounded-xl bg-blue-700 hover:bg-blue-800 text-white text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                >
                  <Eye className="w-4 h-4" />
                  <span>Pratinjau Nota</span>
                </button>
              </div>
            </div>

            {/* Right Column: Live Desktop Receipt Preview */}
            <aside className="hidden lg:block lg:col-span-5 lg:sticky lg:top-20">
              <ReceiptPreview
                receipt={draft}
                store={store}
                onSaveToHistory={handleSaveToHistory}
                isSavedInHistory={isSavedInHistory}
                onNotify={showToast}
              />
            </aside>
          </div>
        )}

        {activeTab === 'history' && (
          <HistoryView
            history={history}
            store={store}
            onLoadReceipt={handleLoadFromHistory}
            onDeleteReceipt={handleDeleteFromHistory}
            onCreateNew={handleCreateNewDraft}
            onNotify={showToast}
          />
        )}

        {activeTab === 'settings' && (
          <StoreSettingsView
            store={store}
            onChange={handleStoreChange}
            onResetDefault={handleResetStore}
            lastSavedAt={storeSavedAt}
          />
        )}
      </main>

      <LogoModal
        isOpen={logoModalOpen}
        logoDataUrl={store.logoDataUrl}
        storeName={activeStoreName}
        onClose={() => setLogoModalOpen(false)}
        onSaveLogo={handleSaveLogo}
      />

      {/* Mobile Full-Screen Preview Modal */}
      {mobilePreviewOpen && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Pratinjau Nota Digital"
          className="no-print lg:hidden fixed inset-0 z-50 bg-slate-100 flex flex-col"
        >
          <div className="bg-white border-b border-slate-200 px-4 h-14 flex items-center justify-between shrink-0">
            <h2 className="text-base font-bold text-slate-900">Pratinjau Nota</h2>
            <button
              type="button"
              onClick={() => setMobilePreviewOpen(false)}
              className="min-h-[40px] px-3 py-1.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-800 text-xs font-semibold flex items-center gap-1.5"
            >
              <X className="w-4 h-4" />
              <span>Tutup</span>
            </button>
          </div>
          <div className="flex-1 overflow-y-auto p-4 pb-8">
            <ReceiptPreview
              receipt={draft}
              store={store}
              onSaveToHistory={handleSaveToHistory}
              isSavedInHistory={isSavedInHistory}
              onNotify={showToast}
            />
          </div>
        </div>
      )}

      {/* Mobile Fixed Bottom Thumb Navigation (64px height <= 15% cap) */}
      <nav
        aria-label="Menu bawah seluler"
        className="no-print lg:hidden fixed bottom-0 left-0 right-0 z-40 h-16 bg-white/95 backdrop-blur-md border-t border-slate-200 grid grid-cols-4 items-center"
      >
        <button
          type="button"
          onClick={() => {
            setActiveTab('editor');
            setMobilePreviewOpen(false);
          }}
          className={`h-full flex flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${
            activeTab === 'editor' && !mobilePreviewOpen
              ? 'text-blue-700 font-semibold'
              : 'text-slate-600'
          }`}
        >
          <FilePlus2 className="w-5 h-5" />
          <span>Buat Nota</span>
        </button>

        <button
          type="button"
          onClick={() => {
            setActiveTab('editor');
            setMobilePreviewOpen(true);
          }}
          className={`h-full flex flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${
            mobilePreviewOpen ? 'text-blue-700 font-semibold' : 'text-slate-600'
          }`}
        >
          <Eye className="w-5 h-5" />
          <span>Pratinjau</span>
        </button>

        <button
          type="button"
          onClick={() => {
            setActiveTab('history');
            setMobilePreviewOpen(false);
          }}
          className={`h-full flex flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${
            activeTab === 'history' ? 'text-blue-700 font-semibold' : 'text-slate-600'
          }`}
        >
          <History className="w-5 h-5" />
          <span>Riwayat ({history.length})</span>
        </button>

        <button
          type="button"
          onClick={() => {
            setActiveTab('settings');
            setMobilePreviewOpen(false);
          }}
          className={`h-full flex flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${
            activeTab === 'settings' ? 'text-blue-700 font-semibold' : 'text-slate-600'
          }`}
        >
          <Settings className="w-5 h-5" />
          <span>Toko</span>
        </button>
      </nav>

      {/* Dedicated Single Print-Only Receipt Layout for Clean PDF/Print Output */}
      <div className="hidden print:block p-2 max-w-[780px] mx-auto bg-white text-slate-900">
        <div className="h-1.5 bg-blue-700 w-full mb-5" />
        <div className="flex items-start justify-between gap-6 pb-4 border-b border-slate-300">
          <div className="flex items-start gap-3">
            {store.logoDataUrl && (
              <img
                src={store.logoDataUrl}
                alt={activeStoreName}
                className="w-12 h-12 object-contain rounded border border-slate-200 p-0.5 shrink-0"
              />
            )}
            <div>
              <h1 className="text-xl font-bold text-slate-900">{activeStoreName}</h1>
              {store.address.trim() && (
                <p className="text-xs text-slate-600 mt-1">{store.address.trim()}</p>
              )}
              {store.whatsapp.trim() && (
                <p className="text-xs font-mono text-slate-700 mt-0.5">
                  WA: {store.whatsapp.trim()}
                </p>
              )}
            </div>
          </div>
          <div className="text-right">
            <p className="text-[11px] font-bold uppercase tracking-wider text-blue-700">
              Nota Resmi Servis &amp; Penjualan
            </p>
            <p className="text-lg font-bold font-mono tabular-nums">
              {draft.invoiceNumber}
            </p>
            <p className="text-xs text-slate-600">{formatDateIndo(draft.date)}</p>
            <p className="text-xs font-bold uppercase mt-1">{draft.paymentStatus}</p>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-4 py-3 border-b border-slate-200 text-xs">
          <div>
            <span className="text-slate-500 block">Pelanggan</span>
            <span className="font-semibold text-sm">
              {draft.customerName.trim() || 'Pelanggan Umum'}
            </span>
          </div>
          <div>
            <span className="text-slate-500 block">No. HP / WhatsApp</span>
            <span className="font-mono font-medium text-sm">
              {draft.customerPhone.trim() || '-'}
            </span>
          </div>
        </div>

        {showDeviceInPrint && (
          <div className="py-3 border-b border-slate-200 text-xs space-y-1">
            <p className="font-bold text-slate-600 uppercase text-[11px]">
              Detail Perangkat Servis
            </p>
            <div className="grid grid-cols-2 gap-2">
              {draft.device.deviceType.trim() && (
                <p>
                  <span className="text-slate-500">Unit:</span>{' '}
                  {draft.device.deviceType.trim()}
                </p>
              )}
              {draft.device.serialNumber.trim() && (
                <p>
                  <span className="text-slate-500">SN:</span>{' '}
                  <span className="font-mono">{draft.device.serialNumber.trim()}</span>
                </p>
              )}
              {draft.device.complaint.trim() && (
                <p className="col-span-2">
                  <span className="text-slate-500">Keluhan:</span>{' '}
                  {draft.device.complaint.trim()}
                </p>
              )}
              {draft.device.accessories.trim() && (
                <p className="col-span-2">
                  <span className="text-slate-500">Kelengkapan:</span>{' '}
                  {draft.device.accessories.trim()}
                </p>
              )}
            </div>
          </div>
        )}

        <table className="w-full text-xs mt-4 border-collapse">
          <thead>
            <tr className="border-b-2 border-slate-900 text-left">
              <th className="py-2 pr-2">No</th>
              <th className="py-2 pr-2">Item / Jasa</th>
              <th className="py-2 pr-2">Kategori</th>
              <th className="py-2 text-right pr-2">Qty</th>
              <th className="py-2 text-right pr-2">Harga</th>
              <th className="py-2 text-right">Subtotal</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-200">
            {validPrintItems.map((item, idx) => {
              const sub = (Number(item.qty) || 0) * (Number(item.unitPrice) || 0);
              return (
                <tr key={item.id}>
                  <td className="py-2 pr-2 font-mono">{idx + 1}</td>
                  <td className="py-2 pr-2 font-medium">
                    {item.name.trim() || 'Item Tanpa Nama'}
                  </td>
                  <td className="py-2 pr-2 text-slate-600">{item.category}</td>
                  <td className="py-2 pr-2 text-right font-mono tabular-nums">
                    {item.qty}
                  </td>
                  <td className="py-2 pr-2 text-right font-mono tabular-nums">
                    {formatRupiah(item.unitPrice)}
                  </td>
                  <td className="py-2 text-right font-mono font-semibold tabular-nums">
                    {formatRupiah(sub)}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>

        <div className="mt-5 flex items-end justify-between gap-6">
          <div className="p-2.5 border border-slate-200 rounded-lg max-w-[300px]">
            <DigitalSignatureQR
              store={store}
              invoiceNumber={draft.invoiceNumber}
              compact
            />
          </div>

          <div className="w-64 space-y-1.5 text-xs border-t border-slate-300 pt-3">
            <div className="flex justify-between">
              <span>Total Tagihan</span>
              <span className="font-mono font-bold text-sm tabular-nums">
                {formatRupiah(totals.subtotal)}
              </span>
            </div>
            <div className="flex justify-between">
              <span>Dibayar / DP</span>
              <span className="font-mono tabular-nums">
                {formatRupiah(totals.amountPaid)}
              </span>
            </div>
            <div className="flex justify-between border-t border-slate-200 pt-1.5 font-bold">
              <span>{totals.remainingDue > 0 ? 'Sisa Bayar' : 'Kembalian'}</span>
              <span className="font-mono tabular-nums">
                {totals.remainingDue > 0
                  ? formatRupiah(totals.remainingDue)
                  : formatRupiah(totals.changeDue)}
              </span>
            </div>
          </div>
        </div>

        {draft.notes.trim() && (
          <div className="mt-4 p-2.5 border border-slate-300 rounded text-xs">
            <strong>Catatan:</strong> {draft.notes.trim()}
          </div>
        )}

        {store.warrantyNote.trim() && (
          <div className="mt-5 pt-3 border-t border-slate-300 text-[11px] text-slate-600">
            <p className="font-semibold text-slate-800 uppercase mb-0.5">
              Syarat &amp; Ketentuan Garansi
            </p>
            <p className="whitespace-pre-line">{store.warrantyNote.trim()}</p>
          </div>
        )}
      </div>
    </div>
  );
}
