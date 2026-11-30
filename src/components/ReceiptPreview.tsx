import React, { useState } from 'react';
import {
  Check,
  Copy,
  Download,
  FileImage,
  MessageCircle,
  Printer,
  Save,
} from 'lucide-react';
import { ReceiptRecord, StoreProfile } from '../types/receipt';
import {
  buildWhatsAppMessage,
  calculateReceiptTotals,
  formatDateIndo,
  formatRupiah,
  hasDeviceDetails,
} from '../utils/formatters';
import { exportReceiptImage } from '../utils/canvasExport';
import { sendReceiptPdfViaWhatsApp } from '../utils/whatsappPdf';
import { DigitalSignatureQR } from './DigitalSignatureQR';

interface ReceiptPreviewProps {
  receipt: ReceiptRecord;
  store: StoreProfile;
  onSaveToHistory: () => void;
  isSavedInHistory: boolean;
  onNotify: (message: string) => void;
  showActions?: boolean;
}

export const ReceiptPreview: React.FC<ReceiptPreviewProps> = ({
  receipt,
  store,
  onSaveToHistory,
  isSavedInHistory,
  onNotify,
  showActions = true,
}) => {
  const [exportingFormat, setExportingFormat] = useState<'png' | 'jpeg' | null>(null);
  const [sendingWa, setSendingWa] = useState(false);
  const [copiedWa, setCopiedWa] = useState(false);

  const totals = calculateReceiptTotals(receipt);
  const showDevice = hasDeviceDetails(receipt.device);
  const validItems = receipt.items.filter((i) => i.name.trim() || i.unitPrice > 0);
  const storeName = store.name.trim() || 'Huda Instink Comp';

  const statusStyles: Record<string, string> = {
    Lunas: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    DP: 'bg-amber-50 text-amber-800 border-amber-200',
    'Belum Lunas': 'bg-red-50 text-red-700 border-red-200',
  };

  const handleExportImage = async (format: 'png' | 'jpeg') => {
    try {
      setExportingFormat(format);
      await exportReceiptImage(receipt, store, format);
      onNotify(
        `Nota berhasil disimpan sebagai gambar ${format === 'jpeg' ? 'JPG' : 'PNG'}.`
      );
    } catch {
      onNotify('Gagal mengekspor gambar nota. Silakan coba lagi.');
    } finally {
      setExportingFormat(null);
    }
  };

  const handlePrintPdf = () => {
    window.print();
  };

  const handleSendWhatsApp = async () => {
    try {
      setSendingWa(true);
      await sendReceiptPdfViaWhatsApp(receipt, store, onNotify);
    } catch {
      onNotify('Gagal membuat file PDF untuk dikirim ke WhatsApp.');
    } finally {
      setSendingWa(false);
    }
  };

  const handleCopyWaText = async () => {
    const message = buildWhatsAppMessage(receipt, store, totals);
    try {
      await navigator.clipboard.writeText(message);
      setCopiedWa(true);
      onNotify('Teks rincian tagihan disalin ke clipboard.');
      setTimeout(() => setCopiedWa(false), 2000);
    } catch {
      onNotify('Tidak dapat menyalin otomatis. Gunakan tombol Kirim WhatsApp.');
    }
  };

  return (
    <div className="space-y-4">
      {showActions && (
        <div className="no-print bg-white border border-slate-200 rounded-xl p-3 sm:p-4 space-y-3">
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={onSaveToHistory}
              className="min-h-[44px] px-3 py-2.5 rounded-lg bg-blue-700 hover:bg-blue-800 text-white text-sm font-semibold flex items-center justify-center gap-2 transition-colors whitespace-nowrap"
            >
              <Save className="w-4 h-4 shrink-0" />
              <span>{isSavedInHistory ? 'Perbarui Riwayat' : 'Simpan Riwayat'}</span>
            </button>
            <button
              type="button"
              disabled={sendingWa}
              onClick={handleSendWhatsApp}
              title="Buat file PDF nota dan kirim ke WhatsApp"
              className="min-h-[44px] px-3 py-2.5 rounded-lg bg-emerald-700 hover:bg-emerald-800 text-white text-sm font-semibold flex items-center justify-center gap-2 transition-colors whitespace-nowrap disabled:opacity-60"
            >
              <MessageCircle className="w-4 h-4 shrink-0" />
              <span>{sendingWa ? 'Menyiapkan PDF...' : 'Kirim WhatsApp (PDF)'}</span>
            </button>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
            <button
              type="button"
              disabled={exportingFormat !== null}
              onClick={() => handleExportImage('png')}
              className="min-h-[44px] px-3 py-2 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-800 text-xs sm:text-sm font-medium flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap disabled:opacity-60"
            >
              <Download className="w-4 h-4 text-slate-600 shrink-0" />
              <span>{exportingFormat === 'png' ? 'Proses...' : 'Simpan PNG'}</span>
            </button>
            <button
              type="button"
              disabled={exportingFormat !== null}
              onClick={() => handleExportImage('jpeg')}
              className="min-h-[44px] px-3 py-2 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-800 text-xs sm:text-sm font-medium flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap disabled:opacity-60"
            >
              <FileImage className="w-4 h-4 text-slate-600 shrink-0" />
              <span>{exportingFormat === 'jpeg' ? 'Proses...' : 'Simpan JPG'}</span>
            </button>
            <button
              type="button"
              onClick={handlePrintPdf}
              className="min-h-[44px] px-3 py-2 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-800 text-xs sm:text-sm font-medium flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
            >
              <Printer className="w-4 h-4 text-slate-600 shrink-0" />
              <span>Cetak / PDF</span>
            </button>
            <button
              type="button"
              onClick={handleCopyWaText}
              className="min-h-[44px] px-3 py-2 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-800 text-xs sm:text-sm font-medium flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
            >
              {copiedWa ? (
                <Check className="w-4 h-4 text-emerald-600 shrink-0" />
              ) : (
                <Copy className="w-4 h-4 text-slate-600 shrink-0" />
              )}
              <span>{copiedWa ? 'Tersalin' : 'Salin Teks'}</span>
            </button>
          </div>
        </div>
      )}

      {/* Official Receipt Paper Container */}
      <div className="print-only-container bg-white border border-slate-200 rounded-xl overflow-hidden shadow-sm">
        <div className="h-1.5 bg-blue-700 w-full" />

        <div className="p-5 sm:p-7 space-y-5">
          {/* Store & Invoice Header */}
          <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-4 pb-5 border-b border-slate-200">
            <div className="flex items-start gap-3.5 min-w-0">
              {store.logoDataUrl && (
                <div className="w-12 h-12 sm:w-14 sm:h-14 rounded-xl border border-slate-200 bg-white flex items-center justify-center overflow-hidden shrink-0">
                  <img
                    src={store.logoDataUrl}
                    alt={storeName}
                    className="w-full h-full object-contain p-1"
                  />
                </div>
              )}
              <div className="space-y-1 min-w-0">
                <h2 className="text-lg sm:text-xl font-bold text-slate-900 tracking-tight break-words">
                  {storeName}
                </h2>
                {store.address.trim() && (
                  <p className="text-xs sm:text-sm text-slate-600 leading-relaxed break-words">
                    {store.address.trim()}
                  </p>
                )}
                {store.whatsapp.trim() && (
                  <p className="text-xs sm:text-sm font-medium text-slate-700 font-mono tabular-nums">
                    WA: {store.whatsapp.trim()}
                  </p>
                )}
              </div>
            </div>

            <div className="sm:text-right space-y-1 shrink-0">
              <p className="text-[11px] font-bold tracking-wider text-blue-700 uppercase">
                Nota Servis &amp; Penjualan
              </p>
              <p className="text-base sm:text-lg font-bold font-mono text-slate-900 tabular-nums">
                {receipt.invoiceNumber || 'INV-DRAFT'}
              </p>
              <p className="text-xs sm:text-sm text-slate-600">
                {formatDateIndo(receipt.date)}
              </p>
              <div className="pt-1">
                <span
                  className={`inline-block px-2.5 py-0.5 text-xs font-semibold rounded border ${
                    statusStyles[receipt.paymentStatus] || statusStyles['Belum Lunas']
                  }`}
                >
                  {receipt.paymentStatus.toUpperCase()}
                </span>
              </div>
            </div>
          </div>

          {/* Customer Information */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 p-3.5 bg-slate-50 border border-slate-200 rounded-lg">
            <div>
              <p className="text-[11px] font-semibold text-slate-500 uppercase tracking-wide">
                Pelanggan
              </p>
              <p className="text-sm font-semibold text-slate-900 mt-0.5 break-words">
                {receipt.customerName.trim() || 'Pelanggan Umum'}
              </p>
            </div>
            <div>
              <p className="text-[11px] font-semibold text-slate-500 uppercase tracking-wide">
                No. HP / WhatsApp
              </p>
              <p className="text-sm font-mono font-medium text-slate-900 mt-0.5 tabular-nums">
                {receipt.customerPhone.trim() || '-'}
              </p>
            </div>
          </div>

          {/* Device Details (Optional Service Info) */}
          {showDevice && (
            <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-lg space-y-2">
              <p className="text-[11px] font-semibold text-slate-500 uppercase tracking-wide">
                Detail Perangkat Servis
              </p>
              <dl className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-1.5 text-xs sm:text-sm">
                {receipt.device.deviceType.trim() && (
                  <div className="flex flex-col">
                    <dt className="text-slate-500 text-xs">Tipe Laptop / PC</dt>
                    <dd className="font-medium text-slate-900">
                      {receipt.device.deviceType.trim()}
                    </dd>
                  </div>
                )}
                {receipt.device.serialNumber.trim() && (
                  <div className="flex flex-col">
                    <dt className="text-slate-500 text-xs">Nomor Seri (SN)</dt>
                    <dd className="font-mono font-medium text-slate-900">
                      {receipt.device.serialNumber.trim()}
                    </dd>
                  </div>
                )}
                {receipt.device.complaint.trim() && (
                  <div className="flex flex-col sm:col-span-2">
                    <dt className="text-slate-500 text-xs">Keluhan Awal</dt>
                    <dd className="font-medium text-slate-900">
                      {receipt.device.complaint.trim()}
                    </dd>
                  </div>
                )}
                {receipt.device.accessories.trim() && (
                  <div className="flex flex-col sm:col-span-2">
                    <dt className="text-slate-500 text-xs">Kelengkapan</dt>
                    <dd className="font-medium text-slate-900">
                      {receipt.device.accessories.trim()}
                    </dd>
                  </div>
                )}
              </dl>
            </div>
          )}

          {/* Itemized List */}
          <div>
            <div className="hidden sm:grid sm:grid-cols-12 gap-2 px-3 py-2 bg-slate-900 text-white text-[11px] font-semibold uppercase tracking-wide rounded-t-lg">
              <div className="col-span-6">Item / Jasa</div>
              <div className="col-span-2 text-right">Qty</div>
              <div className="col-span-2 text-right">Harga</div>
              <div className="col-span-2 text-right">Subtotal</div>
            </div>

            <div className="border border-slate-200 sm:border-t-0 rounded-lg sm:rounded-t-none divide-y divide-slate-200">
              {validItems.length === 0 ? (
                <div className="py-6 px-4 text-center text-xs sm:text-sm text-slate-500">
                  Belum ada item jasa atau sparepart yang diisi.
                </div>
              ) : (
                validItems.map((item, idx) => {
                  const sub = (Number(item.qty) || 0) * (Number(item.unitPrice) || 0);
                  return (
                    <div
                      key={item.id}
                      className="p-3 sm:grid sm:grid-cols-12 sm:gap-2 sm:items-center text-xs sm:text-sm"
                    >
                      <div className="sm:col-span-6 space-y-0.5">
                        <p className="font-semibold text-slate-900 break-words">
                          <span className="font-mono text-slate-400 mr-1.5">
                            {String(idx + 1).padStart(2, '0')}.
                          </span>
                          {item.name.trim() || 'Item Tanpa Nama'}
                        </p>
                        <p className="text-xs text-slate-500">
                          {item.category}
                          <span className="sm:hidden">
                            {' '}
                            · {item.qty} × {formatRupiah(item.unitPrice)}
                          </span>
                        </p>
                      </div>

                      <div className="hidden sm:block sm:col-span-2 text-right font-mono tabular-nums text-slate-700">
                        {item.qty}
                      </div>
                      <div className="hidden sm:block sm:col-span-2 text-right font-mono tabular-nums text-slate-700">
                        {formatRupiah(item.unitPrice)}
                      </div>
                      <div className="mt-1 sm:mt-0 sm:col-span-2 text-right font-mono font-semibold tabular-nums text-slate-900">
                        {formatRupiah(sub)}
                      </div>
                    </div>
                  );
                })
              )}
            </div>
          </div>

          {/* Payment Summary & Digital QR Signature */}
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 pt-1">
            <div className="p-3 bg-slate-50 border border-slate-200 rounded-lg order-2 sm:order-1 sm:max-w-[270px]">
              <DigitalSignatureQR
                store={store}
                invoiceNumber={receipt.invoiceNumber}
              />
            </div>

            <div className="w-full sm:w-72 bg-slate-50 border border-slate-200 rounded-lg p-3.5 space-y-2 order-1 sm:order-2">
              <div className="flex items-center justify-between text-xs sm:text-sm">
                <span className="text-slate-600">Total Tagihan</span>
                <span className="font-mono font-bold text-slate-900 tabular-nums text-sm sm:text-base">
                  {formatRupiah(totals.subtotal)}
                </span>
              </div>
              <div className="flex items-center justify-between text-xs sm:text-sm">
                <span className="text-slate-600">Dibayar / DP</span>
                <span className="font-mono font-medium text-slate-800 tabular-nums">
                  {formatRupiah(totals.amountPaid)}
                </span>
              </div>
              <div className="border-t border-slate-200 pt-2 flex items-center justify-between text-xs sm:text-sm">
                {totals.remainingDue > 0 ? (
                  <>
                    <span className="font-semibold text-red-700">Sisa Bayar</span>
                    <span className="font-mono font-bold text-red-700 tabular-nums">
                      {formatRupiah(totals.remainingDue)}
                    </span>
                  </>
                ) : (
                  <>
                    <span className="font-semibold text-emerald-700">Kembalian</span>
                    <span className="font-mono font-bold text-emerald-700 tabular-nums">
                      {formatRupiah(totals.changeDue)}
                    </span>
                  </>
                )}
              </div>
            </div>
          </div>

          {/* Optional Extra Note */}
          {receipt.notes.trim() && (
            <div className="p-3 bg-amber-50 border border-amber-200 rounded-lg text-xs text-amber-900">
              <p className="font-semibold uppercase tracking-wide text-[11px] mb-0.5">
                Catatan Transaksi
              </p>
              <p className="leading-relaxed whitespace-pre-line">{receipt.notes.trim()}</p>
            </div>
          )}

          {/* Warranty Footer */}
          {store.warrantyNote.trim() && (
            <div className="pt-4 border-t border-slate-200 text-xs text-slate-500 space-y-1">
              <p className="font-semibold text-slate-700 uppercase tracking-wide text-[11px]">
                Syarat &amp; Ketentuan Garansi
              </p>
              <p className="leading-relaxed whitespace-pre-line">
                {store.warrantyNote.trim()}
              </p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
