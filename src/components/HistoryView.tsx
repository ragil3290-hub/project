import React, { useMemo, useState } from 'react';
import {
  Eye,
  FileText,
  MessageCircle,
  Pencil,
  Plus,
  Search,
  Trash2,
} from 'lucide-react';
import { PaymentStatus, ReceiptRecord, StoreProfile } from '../types/receipt';
import {
  calculateReceiptTotals,
  formatDateIndo,
  formatRupiah,
} from '../utils/formatters';
import { sendReceiptPdfViaWhatsApp } from '../utils/whatsappPdf';

interface HistoryViewProps {
  history: ReceiptRecord[];
  store: StoreProfile;
  onLoadReceipt: (record: ReceiptRecord, openPreview: boolean) => void;
  onDeleteReceipt: (id: string) => void;
  onCreateNew: () => void;
  onNotify?: (message: string) => void;
}

type StatusFilter = 'Semua' | PaymentStatus;

export const HistoryView: React.FC<HistoryViewProps> = ({
  history,
  store,
  onLoadReceipt,
  onDeleteReceipt,
  onCreateNew,
  onNotify,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('Semua');
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [sendingWaId, setSendingWaId] = useState<string | null>(null);

  const filteredHistory = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return history.filter((item) => {
      if (statusFilter !== 'Semua' && item.paymentStatus !== statusFilter) {
        return false;
      }
      if (!q) return true;
      return (
        item.customerName.toLowerCase().includes(q) ||
        item.invoiceNumber.toLowerCase().includes(q) ||
        item.device.deviceType.toLowerCase().includes(q) ||
        item.customerPhone.toLowerCase().includes(q)
      );
    });
  }, [history, searchQuery, statusFilter]);

  const metrics = useMemo(() => {
    let totalBilling = 0;
    let totalCollected = 0;
    let totalRemaining = 0;

    for (const rec of history) {
      const t = calculateReceiptTotals(rec);
      totalBilling += t.subtotal;
      totalCollected += Math.min(t.amountPaid, t.subtotal);
      totalRemaining += t.remainingDue;
    }

    return {
      count: history.length,
      totalBilling,
      totalCollected,
      totalRemaining,
    };
  }, [history]);

  const statusTextClass: Record<PaymentStatus, string> = {
    Lunas: 'text-emerald-700',
    DP: 'text-amber-700',
    'Belum Lunas': 'text-red-700',
  };

  const handleQuickWhatsApp = async (record: ReceiptRecord) => {
    const activeStore = record.storeSnapshot || store;
    try {
      setSendingWaId(record.id);
      await sendReceiptPdfViaWhatsApp(record, activeStore, onNotify);
    } catch {
      onNotify?.('Gagal membuat file PDF untuk dikirim ke WhatsApp.');
    } finally {
      setSendingWaId(null);
    }
  };

  return (
    <div className="space-y-5">
      {/* Summary Strip */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
        <div className="bg-white border border-slate-200 rounded-xl p-4">
          <p className="text-xs font-medium text-slate-500">Total Nota Tersimpan</p>
          <p className="text-xl sm:text-2xl font-bold font-mono tabular-nums text-slate-900 mt-1">
            {metrics.count}
          </p>
        </div>
        <div className="bg-white border border-slate-200 rounded-xl p-4">
          <p className="text-xs font-medium text-slate-500">Akumulasi Tagihan</p>
          <p className="text-lg sm:text-xl font-bold font-mono tabular-nums text-slate-900 mt-1 truncate">
            {formatRupiah(metrics.totalBilling)}
          </p>
        </div>
        <div className="bg-white border border-slate-200 rounded-xl p-4">
          <p className="text-xs font-medium text-slate-500">Dana Diterima</p>
          <p className="text-lg sm:text-xl font-bold font-mono tabular-nums text-emerald-700 mt-1 truncate">
            {formatRupiah(metrics.totalCollected)}
          </p>
        </div>
        <div className="bg-white border border-slate-200 rounded-xl p-4">
          <p className="text-xs font-medium text-slate-500">Sisa Belum Lunas</p>
          <p className="text-lg sm:text-xl font-bold font-mono tabular-nums text-red-700 mt-1 truncate">
            {formatRupiah(metrics.totalRemaining)}
          </p>
        </div>
      </div>

      {/* Filter & Search Bar */}
      <div className="bg-white border border-slate-200 rounded-xl p-4 space-y-3">
        <div className="flex flex-col md:flex-row md:items-center gap-3">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Cari nama pelanggan, nomor nota, nomor HP, atau tipe laptop/PC..."
              className="w-full min-h-[44px] pl-10 pr-4 py-2 text-sm bg-slate-50 border border-slate-200 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:bg-white focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
            />
          </div>

          <div
            role="tablist"
            aria-label="Filter status pembayaran"
            className="flex items-center gap-1 p-1 bg-slate-100 rounded-lg overflow-x-auto shrink-0"
          >
            {(['Semua', 'Lunas', 'DP', 'Belum Lunas'] as StatusFilter[]).map((status) => (
              <button
                key={status}
                type="button"
                role="tab"
                aria-selected={statusFilter === status}
                onClick={() => setStatusFilter(status)}
                className={`min-h-[36px] px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  statusFilter === status
                    ? 'bg-white text-slate-900 shadow-sm'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {status}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* List or Empty State */}
      {history.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-xl py-12 px-6 text-center space-y-3">
          <div className="w-12 h-12 rounded-xl bg-slate-100 flex items-center justify-center mx-auto">
            <FileText className="w-6 h-6 text-slate-500" />
          </div>
          <div className="space-y-1">
            <h3 className="text-base font-semibold text-slate-900">
              Belum Ada Riwayat Nota
            </h3>
            <p className="text-sm text-slate-500 max-w-md mx-auto">
              Nota yang Anda simpan akan muncul di sini sehingga mudah dicari, dicetak ulang, atau dikirim ke WhatsApp pelanggan.
            </p>
          </div>
          <div className="pt-2">
            <button
              type="button"
              onClick={onCreateNew}
              className="min-h-[44px] px-5 py-2.5 rounded-lg bg-blue-700 hover:bg-blue-800 text-white text-sm font-semibold inline-flex items-center gap-2 transition-colors"
            >
              <Plus className="w-4 h-4" />
              <span>Buat Nota Pertama</span>
            </button>
          </div>
        </div>
      ) : filteredHistory.length === 0 ? (
        <div className="bg-white border border-slate-200 rounded-xl py-10 px-6 text-center space-y-2">
          <p className="text-sm font-semibold text-slate-900">
            Tidak ada nota yang cocok dengan pencarian Anda
          </p>
          <p className="text-xs text-slate-500">
            Coba ubah kata kunci pencarian atau pilih filter status &ldquo;Semua&rdquo;.
          </p>
        </div>
      ) : (
        <div className="bg-white border border-slate-200 rounded-xl divide-y divide-slate-200 overflow-hidden">
          {filteredHistory.map((record) => {
            const totals = calculateReceiptTotals(record);
            const isDeleting = confirmDeleteId === record.id;

            return (
              <div
                key={record.id}
                className="p-4 sm:p-5 hover:bg-slate-50/70 transition-colors flex flex-col lg:flex-row lg:items-center justify-between gap-4"
              >
                <div className="space-y-1 min-w-0">
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                    <span className="text-sm font-bold text-slate-900 truncate">
                      {record.customerName.trim() || 'Pelanggan Umum'}
                    </span>
                    <span className="text-slate-300" aria-hidden="true">
                      ·
                    </span>
                    <span className="text-xs font-mono font-semibold text-blue-700">
                      {record.invoiceNumber}
                    </span>
                  </div>

                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-500">
                    <span>{formatDateIndo(record.date)}</span>
                    <span aria-hidden="true">·</span>
                    <span className={`font-semibold ${statusTextClass[record.paymentStatus]}`}>
                      {record.paymentStatus}
                    </span>
                    {record.device.deviceType.trim() && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="text-slate-700 truncate max-w-[220px]">
                          {record.device.deviceType.trim()}
                        </span>
                      </>
                    )}
                    <span aria-hidden="true">·</span>
                    <span>{record.items.length} item</span>
                  </div>
                </div>

                <div className="flex flex-col sm:flex-row sm:items-center justify-between lg:justify-end gap-3 shrink-0">
                  <div className="sm:text-right">
                    <p className="text-sm sm:text-base font-bold font-mono tabular-nums text-slate-900">
                      {formatRupiah(totals.subtotal)}
                    </p>
                    {totals.remainingDue > 0 ? (
                      <p className="text-xs font-mono tabular-nums text-red-700">
                        Sisa: {formatRupiah(totals.remainingDue)}
                      </p>
                    ) : (
                      <p className="text-xs font-mono tabular-nums text-slate-500">
                        Dibayar: {formatRupiah(totals.amountPaid)}
                      </p>
                    )}
                  </div>

                  {isDeleting ? (
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          onDeleteReceipt(record.id);
                          setConfirmDeleteId(null);
                        }}
                        className="min-h-[40px] px-3 py-1.5 rounded-lg bg-red-600 hover:bg-red-700 text-white text-xs font-semibold transition-colors whitespace-nowrap"
                      >
                        Ya, Hapus
                      </button>
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteId(null)}
                        className="min-h-[40px] px-3 py-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 text-slate-700 text-xs font-medium transition-colors whitespace-nowrap"
                      >
                        Batal
                      </button>
                    </div>
                  ) : (
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => onLoadReceipt(record, true)}
                        className="min-h-[40px] px-3 py-2 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 text-slate-700 text-xs font-medium flex items-center gap-1.5 transition-colors whitespace-nowrap"
                        title="Lihat Pratinjau & Cetak"
                      >
                        <Eye className="w-4 h-4 text-slate-500" />
                        <span>Pratinjau</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => onLoadReceipt(record, false)}
                        className="min-h-[40px] px-3 py-2 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 text-slate-700 text-xs font-medium flex items-center gap-1.5 transition-colors whitespace-nowrap"
                        title="Edit Nota"
                      >
                        <Pencil className="w-4 h-4 text-slate-500" />
                        <span>Edit</span>
                      </button>
                      <button
                        type="button"
                        disabled={sendingWaId === record.id}
                        onClick={() => handleQuickWhatsApp(record)}
                        className="min-h-[40px] min-w-[40px] px-2.5 py-2 rounded-lg border border-emerald-200 bg-emerald-50 hover:bg-emerald-100 text-emerald-700 flex items-center justify-center transition-colors disabled:opacity-60"
                        aria-label="Kirim PDF ke WhatsApp"
                        title="Kirim PDF ke WhatsApp"
                      >
                        <MessageCircle className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteId(record.id)}
                        className="min-h-[40px] min-w-[40px] px-2.5 py-2 rounded-lg border border-slate-200 bg-white hover:bg-red-50 hover:border-red-200 text-slate-500 hover:text-red-700 flex items-center justify-center transition-colors"
                        aria-label="Hapus nota"
                        title="Hapus nota"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
