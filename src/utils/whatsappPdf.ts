import { ReceiptRecord, StoreProfile } from '../types/receipt';
import { generateReceiptPdfFile } from './canvasExport';
import {
  buildWhatsAppMessage,
  calculateReceiptTotals,
  normalizeWhatsAppNumber,
} from './formatters';

function triggerPdfDownload(file: File) {
  const blobUrl = URL.createObjectURL(file);
  const link = document.createElement('a');
  link.href = blobUrl;
  link.download = file.name;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  setTimeout(() => URL.revokeObjectURL(blobUrl), 5000);
}

function openWhatsAppChat(phone: string, text: string) {
  const encoded = encodeURIComponent(text);
  const normalized = normalizeWhatsAppNumber(phone);
  const url = normalized
    ? `https://wa.me/${normalized}?text=${encoded}`
    : `https://wa.me/?text=${encoded}`;

  const link = document.createElement('a');
  link.href = url;
  link.target = '_blank';
  link.rel = 'noopener noreferrer';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

export async function sendReceiptPdfViaWhatsApp(
  receipt: ReceiptRecord,
  store: StoreProfile,
  onNotify?: (message: string) => void
): Promise<void> {
  const totals = calculateReceiptTotals(receipt);
  const message = buildWhatsAppMessage(receipt, store, totals);
  const pdfFile = await generateReceiptPdfFile(receipt, store);

  const canShareFiles =
    typeof navigator !== 'undefined' &&
    typeof navigator.share === 'function' &&
    typeof navigator.canShare === 'function' &&
    navigator.canShare({ files: [pdfFile] });

  if (canShareFiles) {
    try {
      await navigator.share({
        files: [pdfFile],
        title: `Nota ${receipt.invoiceNumber || 'Digital'}`,
        text: message,
      });
      onNotify?.('File PDF nota siap dibagikan ke WhatsApp.');
      return;
    } catch (err) {
      if (err instanceof Error && err.name === 'AbortError') {
        return;
      }
      // Fall through to download + wa.me if native share fails (e.g. iframe restrictions)
    }
  }

  triggerPdfDownload(pdfFile);
  openWhatsAppChat(receipt.customerPhone, message);
  onNotify?.(
    `File ${pdfFile.name} diunduh. Lampirkan file PDF tersebut di chat WhatsApp.`
  );
}
