import { DeviceDetails, ReceiptRecord, ReceiptTotals, StoreProfile } from '../types/receipt';

export function formatRupiah(amount: number): string {
  const safe = Number.isFinite(amount) ? Math.round(amount) : 0;
  return 'Rp ' + safe.toLocaleString('id-ID');
}

export function formatNumberInput(amount: number): string {
  if (!amount) return '';
  return amount.toLocaleString('id-ID');
}

export function parseNumericInput(raw: string): number {
  const digits = raw.replace(/\D/g, '');
  if (!digits) return 0;
  return parseInt(digits, 10);
}

export function getTodayDateInput(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function formatDateIndo(dateStr: string): string {
  if (!dateStr) return '-';
  const parts = dateStr.split('-');
  if (parts.length !== 3) return dateStr;
  const year = Number(parts[0]);
  const monthIndex = Number(parts[1]) - 1;
  const day = Number(parts[2]);
  const months = [
    'Januari',
    'Februari',
    'Maret',
    'April',
    'Mei',
    'Juni',
    'Juli',
    'Agustus',
    'September',
    'Oktober',
    'November',
    'Desember',
  ];
  if (monthIndex < 0 || monthIndex > 11 || Number.isNaN(day) || Number.isNaN(year)) {
    return dateStr;
  }
  return `${day} ${months[monthIndex]} ${year}`;
}

export function generateInvoiceNumber(dateStr: string, history: ReceiptRecord[]): string {
  const compactDate = (dateStr || getTodayDateInput()).replace(/-/g, '');
  const prefix = `INV-${compactDate}-`;
  let maxSeq = 0;

  for (const record of history) {
    if (record.invoiceNumber.startsWith(prefix)) {
      const suffix = record.invoiceNumber.slice(prefix.length);
      const seq = parseInt(suffix, 10);
      if (!Number.isNaN(seq) && seq > maxSeq) {
        maxSeq = seq;
      }
    }
  }

  const nextSeq = String(maxSeq + 1).padStart(3, '0');
  return `${prefix}${nextSeq}`;
}

export function calculateReceiptTotals(receipt: ReceiptRecord): ReceiptTotals {
  const subtotal = receipt.items.reduce((acc, item) => {
    const qty = Math.max(0, Number(item.qty) || 0);
    const price = Math.max(0, Number(item.unitPrice) || 0);
    return acc + qty * price;
  }, 0);

  const amountPaid = Math.max(0, Number(receipt.amountPaid) || 0);
  const diff = subtotal - amountPaid;

  return {
    subtotal,
    amountPaid,
    remainingDue: diff > 0 ? diff : 0,
    changeDue: diff < 0 ? Math.abs(diff) : 0,
  };
}

export function hasDeviceDetails(device: DeviceDetails): boolean {
  return Boolean(
    device.deviceType.trim() ||
      device.serialNumber.trim() ||
      device.complaint.trim() ||
      device.accessories.trim()
  );
}

export function normalizeWhatsAppNumber(phone: string): string {
  let digits = phone.replace(/\D/g, '');
  if (!digits) return '';
  if (digits.startsWith('0')) {
    digits = '62' + digits.slice(1);
  } else if (digits.startsWith('8')) {
    digits = '62' + digits;
  }
  return digits;
}

export function buildWhatsAppMessage(
  receipt: ReceiptRecord,
  store: StoreProfile,
  totals: ReceiptTotals
): string {
  const lines: string[] = [];
  const storeName = store.name.trim() || 'Huda Instink Comp';

  lines.push(`*${storeName.toUpperCase()}*`);
  if (store.address.trim()) {
    lines.push(store.address.trim());
  }
  if (store.whatsapp.trim()) {
    lines.push(`WA Toko: ${store.whatsapp.trim()}`);
  }
  lines.push('--------------------------------');
  lines.push(`*NOTA DIGITAL SERVIS & PENJUALAN*`);
  lines.push(`No. Nota : *${receipt.invoiceNumber}*`);
  lines.push(`Tanggal  : ${formatDateIndo(receipt.date)}`);
  lines.push(`Pelanggan: ${receipt.customerName.trim() || 'Pelanggan Umum'}`);
  if (receipt.customerPhone.trim()) {
    lines.push(`No. HP   : ${receipt.customerPhone.trim()}`);
  }

  if (hasDeviceDetails(receipt.device)) {
    lines.push('');
    lines.push('*Detail Perangkat:*');
    if (receipt.device.deviceType.trim()) {
      lines.push(`- Unit: ${receipt.device.deviceType.trim()}`);
    }
    if (receipt.device.serialNumber.trim()) {
      lines.push(`- SN: ${receipt.device.serialNumber.trim()}`);
    }
    if (receipt.device.complaint.trim()) {
      lines.push(`- Keluhan: ${receipt.device.complaint.trim()}`);
    }
    if (receipt.device.accessories.trim()) {
      lines.push(`- Kelengkapan: ${receipt.device.accessories.trim()}`);
    }
  }

  lines.push('');
  lines.push('*Rincian Item & Jasa:*');
  const validItems = receipt.items.filter((i) => i.name.trim() || i.unitPrice > 0);
  if (validItems.length === 0) {
    lines.push('- (Belum ada item)');
  } else {
    validItems.forEach((item, index) => {
      const sub = (Number(item.qty) || 0) * (Number(item.unitPrice) || 0);
      lines.push(
        `${index + 1}. ${item.name.trim() || 'Item'} (${item.category})`
      );
      lines.push(
        `   ${item.qty} x ${formatRupiah(item.unitPrice)} = *${formatRupiah(sub)}*`
      );
    });
  }

  lines.push('--------------------------------');
  lines.push(`*Total Tagihan : ${formatRupiah(totals.subtotal)}*`);
  lines.push(`Dibayar / DP  : ${formatRupiah(totals.amountPaid)}`);
  if (totals.remainingDue > 0) {
    lines.push(`Sisa Bayar    : *${formatRupiah(totals.remainingDue)}*`);
  } else if (totals.changeDue > 0) {
    lines.push(`Kembalian     : ${formatRupiah(totals.changeDue)}`);
  }
  lines.push(`Status        : *${receipt.paymentStatus.toUpperCase()}*`);

  if (receipt.notes.trim()) {
    lines.push('');
    lines.push(`Catatan: ${receipt.notes.trim()}`);
  }

  if (store.warrantyNote.trim()) {
    lines.push('');
    lines.push(`_${store.warrantyNote.trim()}_`);
  }

  lines.push('');
  lines.push(`Terima kasih telah mempercayakan perangkat Anda kepada *${storeName}*.`);

  return lines.join('\n');
}

export function buildStoreConfirmWhatsAppUrl(
  store: StoreProfile,
  invoiceNumber: string
): string {
  const inv = invoiceNumber.trim() || 'INV-DRAFT';
  const text = `konfirmasi invoice ${inv}`;
  const encoded = encodeURIComponent(text);
  const storePhone = normalizeWhatsAppNumber(store.whatsapp);
  return storePhone
    ? `https://wa.me/${storePhone}?text=${encoded}`
    : `https://wa.me/?text=${encoded}`;
}
