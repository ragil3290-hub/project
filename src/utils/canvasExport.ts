import { jsPDF } from 'jspdf';
import QRCode from 'qrcode';
import { ReceiptRecord, StoreProfile } from '../types/receipt';
import {
  buildStoreConfirmWhatsAppUrl,
  calculateReceiptTotals,
  formatDateIndo,
  formatRupiah,
  hasDeviceDetails,
} from './formatters';

function loadImage(src: string): Promise<HTMLImageElement | null> {
  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => resolve(null);
    img.src = src;
  });
}

function wrapText(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number
): string[] {
  if (!text) return [];
  const paragraphs = text.split('\n');
  const lines: string[] = [];

  for (const para of paragraphs) {
    const words = para.trim().split(/\s+/);
    if (words.length === 1 && words[0] === '') {
      lines.push('');
      continue;
    }
    let currentLine = '';
    for (const word of words) {
      const testLine = currentLine ? `${currentLine} ${word}` : word;
      if (ctx.measureText(testLine).width <= maxWidth) {
        currentLine = testLine;
      } else {
        if (currentLine) lines.push(currentLine);
        if (ctx.measureText(word).width > maxWidth) {
          let chunk = '';
          for (const ch of word) {
            if (ctx.measureText(chunk + ch).width <= maxWidth) {
              chunk += ch;
            } else {
              lines.push(chunk);
              chunk = ch;
            }
          }
          currentLine = chunk;
        } else {
          currentLine = word;
        }
      }
    }
    if (currentLine) lines.push(currentLine);
  }

  return lines;
}

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.lineTo(x + w - r, y);
  ctx.quadraticCurveTo(x + w, y, x + w, y + r);
  ctx.lineTo(x + w, y + h - r);
  ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  ctx.lineTo(x + r, y + h);
  ctx.quadraticCurveTo(x, y + h, x, y + h - r);
  ctx.lineTo(x, y + r);
  ctx.quadraticCurveTo(x, y, x + r, y);
  ctx.closePath();
}

interface RenderedReceiptResult {
  canvas: HTMLCanvasElement;
  logicalWidth: number;
  logicalHeight: number;
  qrBox: { x: number; y: number; w: number; h: number };
  waConfirmUrl: string;
}

async function renderReceiptCanvasWithMeta(
  receipt: ReceiptRecord,
  store: StoreProfile
): Promise<RenderedReceiptResult> {
  if (document.fonts && document.fonts.ready) {
    await document.fonts.ready;
  }

  const waConfirmUrl = buildStoreConfirmWhatsAppUrl(store, receipt.invoiceNumber);
  const qrDataUrl = await QRCode.toDataURL(waConfirmUrl, {
    width: 260,
    margin: 1,
    errorCorrectionLevel: 'M',
    color: {
      dark: '#0F172A',
      light: '#FFFFFF',
    },
  }).catch(() => '');

  const [logoImg, qrImg] = await Promise.all([
    store.logoDataUrl ? loadImage(store.logoDataUrl) : Promise.resolve(null),
    qrDataUrl ? loadImage(qrDataUrl) : Promise.resolve(null),
  ]);
  const logoBoxSize = 60;
  const logoGap = 16;
  const hasLogo = Boolean(logoImg);

  const width = 840;
  const padX = 48;
  const contentWidth = width - padX * 2;
  const totals = calculateReceiptTotals(receipt);
  const validItems = receipt.items.filter((i) => i.name.trim() || i.unitPrice > 0);
  const showDevice = hasDeviceDetails(receipt.device);

  const measureCanvas = document.createElement('canvas');
  const mCtx = measureCanvas.getContext('2d');
  if (!mCtx) {
    throw new Error('Canvas tidak didukung di browser ini.');
  }

  const sansFont = '"Plus Jakarta Sans", system-ui, -apple-system, sans-serif';
  const monoFont = '"JetBrains Mono", ui-monospace, monospace';

  const headerTextX = hasLogo ? padX + logoBoxSize + logoGap : padX;
  const headerTextMaxW = hasLogo ? 430 - (logoBoxSize + logoGap) : 430;

  // Calculate dynamic height
  let y = 44; // top padding

  // Store header block
  mCtx.font = `700 26px ${sansFont}`;
  const storeName = store.name.trim() || 'Huda Instink Comp';
  const storeNameLines = wrapText(mCtx, storeName, headerTextMaxW);
  y += storeNameLines.length * 32;

  mCtx.font = `400 14px ${sansFont}`;
  const addrLines = store.address.trim()
    ? wrapText(mCtx, store.address.trim(), headerTextMaxW)
    : [];
  y += addrLines.length * 20;
  if (store.whatsapp.trim()) {
    y += 22;
  }
  if (hasLogo) {
    y = Math.max(y, 44 + logoBoxSize);
  }
  y = Math.max(y, 132);
  y += 24; // divider gap

  // Customer & Transaction metadata row
  y += 88;
  y += 20;

  // Device details block
  const deviceEntries: Array<{ label: string; value: string; lines: string[] }> = [];
  if (showDevice) {
    mCtx.font = `500 13px ${sansFont}`;
    const rawEntries = [
      { label: 'Tipe Perangkat', value: receipt.device.deviceType.trim() },
      { label: 'Nomor Seri (SN)', value: receipt.device.serialNumber.trim() },
      { label: 'Keluhan Awal', value: receipt.device.complaint.trim() },
      { label: 'Kelengkapan', value: receipt.device.accessories.trim() },
    ].filter((e) => e.value);

    let deviceBoxHeight = 38;
    for (const entry of rawEntries) {
      const wrapped = wrapText(mCtx, entry.value, contentWidth - 180);
      deviceEntries.push({ ...entry, lines: wrapped });
      deviceBoxHeight += Math.max(22, wrapped.length * 19 + 4);
    }
    deviceBoxHeight += 12;
    y += deviceBoxHeight + 20;
  }

  // Table header
  y += 40;

  // Item rows
  const measuredItems: Array<{
    nameLines: string[];
    category: string;
    qty: number;
    unitPrice: number;
    subtotal: number;
    rowHeight: number;
  }> = [];

  if (validItems.length === 0) {
    y += 56;
  } else {
    for (const item of validItems) {
      mCtx.font = `600 14px ${sansFont}`;
      const nameLines = wrapText(mCtx, item.name.trim() || 'Item / Jasa', 310);
      const rowHeight = Math.max(52, nameLines.length * 20 + 26);
      const sub = (Number(item.qty) || 0) * (Number(item.unitPrice) || 0);
      measuredItems.push({
        nameLines,
        category: item.category,
        qty: Number(item.qty) || 0,
        unitPrice: Number(item.unitPrice) || 0,
        subtotal: sub,
        rowHeight,
      });
      y += rowHeight;
    }
  }

  y += 24; // space before totals

  // Totals block
  y += 146;

  // Optional notes
  mCtx.font = `400 13px ${sansFont}`;
  const noteLines = receipt.notes.trim()
    ? wrapText(mCtx, receipt.notes.trim(), contentWidth - 32)
    : [];
  if (noteLines.length > 0) {
    y += noteLines.length * 19 + 44;
  }

  // Warranty & footer
  mCtx.font = `400 12px ${sansFont}`;
  const warrantyLines = store.warrantyNote.trim()
    ? wrapText(mCtx, store.warrantyNote.trim(), contentWidth)
    : [];
  if (warrantyLines.length > 0) {
    y += warrantyLines.length * 18 + 36;
  }

  y += 48; // bottom margin

  const totalHeight = Math.max(620, y);
  const scale = 2;
  const canvas = document.createElement('canvas');
  canvas.width = width * scale;
  canvas.height = totalHeight * scale;

  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('Gagal membuat konteks gambar.');
  }

  ctx.scale(scale, scale);

  // Background
  ctx.fillStyle = '#FFFFFF';
  ctx.fillRect(0, 0, width, totalHeight);

  // Top cobalt accent rule
  ctx.fillStyle = '#1D4ED8';
  ctx.fillRect(0, 0, width, 6);

  // Header Left: Optional Store Logo + Store Info
  if (logoImg) {
    const logoX = padX;
    const logoY = 26;
    ctx.save();
    drawRoundedRect(ctx, logoX, logoY, logoBoxSize, logoBoxSize, 10);
    ctx.fillStyle = '#FFFFFF';
    ctx.fill();
    ctx.strokeStyle = '#E2E8F0';
    ctx.lineWidth = 1;
    ctx.stroke();
    ctx.clip();

    const innerPad = 4;
    const avail = logoBoxSize - innerPad * 2;
    const ratio = Math.min(avail / logoImg.width, avail / logoImg.height);
    const drawW = logoImg.width * ratio;
    const drawH = logoImg.height * ratio;
    const dx = logoX + (logoBoxSize - drawW) / 2;
    const dy = logoY + (logoBoxSize - drawH) / 2;
    ctx.drawImage(logoImg, dx, dy, drawW, drawH);
    ctx.restore();
  }

  let headerY = 44;
  ctx.fillStyle = '#0F172A';
  ctx.font = `700 26px ${sansFont}`;
  for (const line of storeNameLines) {
    ctx.fillText(line, headerTextX, headerY);
    headerY += 32;
  }

  ctx.fillStyle = '#475569';
  ctx.font = `400 14px ${sansFont}`;
  for (const line of addrLines) {
    ctx.fillText(line, headerTextX, headerY);
    headerY += 20;
  }

  if (store.whatsapp.trim()) {
    ctx.fillStyle = '#334155';
    ctx.font = `500 14px ${sansFont}`;
    ctx.fillText(`WhatsApp: ${store.whatsapp.trim()}`, headerTextX, headerY + 2);
    headerY += 22;
  }

  // Header Right: Invoice Tag & Number
  ctx.textAlign = 'right';
  ctx.fillStyle = '#1D4ED8';
  ctx.font = `700 12px ${sansFont}`;
  ctx.fillText('NOTA RESMI SERVIS & PENJUALAN', width - padX, 42);

  ctx.fillStyle = '#0F172A';
  ctx.font = `700 20px ${monoFont}`;
  ctx.fillText(receipt.invoiceNumber || 'INV-DRAFT', width - padX, 68);

  ctx.fillStyle = '#475569';
  ctx.font = `500 13px ${sansFont}`;
  ctx.fillText(formatDateIndo(receipt.date), width - padX, 90);

  // Status badge on right
  const statusColorMap: Record<string, { bg: string; border: string; text: string }> = {
    Lunas: { bg: '#ECFDF5', border: '#A7F3D0', text: '#15803D' },
    DP: { bg: '#FFFBEB', border: '#FDE68A', text: '#B45309' },
    'Belum Lunas': { bg: '#FEF2F2', border: '#FECACA', text: '#B91C1C' },
  };
  const st = statusColorMap[receipt.paymentStatus] || statusColorMap['Belum Lunas'];
  const statusText = receipt.paymentStatus.toUpperCase();
  ctx.font = `700 12px ${sansFont}`;
  const stWidth = ctx.measureText(statusText).width + 24;
  drawRoundedRect(ctx, width - padX - stWidth, 102, stWidth, 26, 6);
  ctx.fillStyle = st.bg;
  ctx.fill();
  ctx.strokeStyle = st.border;
  ctx.lineWidth = 1;
  ctx.stroke();

  ctx.fillStyle = st.text;
  ctx.textAlign = 'center';
  ctx.fillText(statusText, width - padX - stWidth / 2, 119);
  ctx.textAlign = 'left';

  // Divider line
  let curY = Math.max(headerY, 132) + 16;
  ctx.strokeStyle = '#E2E8F0';
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(padX, curY);
  ctx.lineTo(width - padX, curY);
  ctx.stroke();

  curY += 24;

  // Customer info box
  drawRoundedRect(ctx, padX, curY, contentWidth, 72, 10);
  ctx.fillStyle = '#F8FAFC';
  ctx.fill();
  ctx.strokeStyle = '#E2E8F0';
  ctx.stroke();

  ctx.fillStyle = '#64748B';
  ctx.font = `600 11px ${sansFont}`;
  ctx.fillText('PELANGGAN', padX + 18, curY + 24);
  ctx.fillText('NOMOR HP / WHATSAPP', padX + contentWidth / 2 + 12, curY + 24);

  ctx.fillStyle = '#0F172A';
  ctx.font = `600 16px ${sansFont}`;
  ctx.fillText(receipt.customerName.trim() || 'Pelanggan Umum', padX + 18, curY + 50);

  ctx.font = `500 15px ${monoFont}`;
  ctx.fillText(receipt.customerPhone.trim() || '-', padX + contentWidth / 2 + 12, curY + 50);

  curY += 92;

  // Device details section (if present)
  if (showDevice && deviceEntries.length > 0) {
    let devHeight = 38;
    for (const entry of deviceEntries) {
      devHeight += Math.max(22, entry.lines.length * 19 + 4);
    }
    devHeight += 12;

    drawRoundedRect(ctx, padX, curY, contentWidth, devHeight, 10);
    ctx.fillStyle = '#F8FAFC';
    ctx.fill();
    ctx.strokeStyle = '#E2E8F0';
    ctx.stroke();

    ctx.fillStyle = '#64748B';
    ctx.font = `600 11px ${sansFont}`;
    ctx.fillText('DETAIL PERANGKAT SERVIS', padX + 18, curY + 24);

    let dy = curY + 46;
    for (const entry of deviceEntries) {
      ctx.fillStyle = '#64748B';
      ctx.font = `500 13px ${sansFont}`;
      ctx.fillText(entry.label, padX + 18, dy);

      ctx.fillStyle = '#0F172A';
      ctx.font = `500 13px ${sansFont}`;
      let lineY = dy;
      for (const line of entry.lines) {
        ctx.fillText(line, padX + 172, lineY);
        lineY += 19;
      }
      dy += Math.max(22, entry.lines.length * 19 + 4);
    }

    curY += devHeight + 20;
  }

  // Table Header
  drawRoundedRect(ctx, padX, curY, contentWidth, 38, 8);
  ctx.fillStyle = '#0F172A';
  ctx.fill();

  const colNoX = padX + 16;
  const colNameX = padX + 50;
  const colQtyX = padX + 440;
  const colPriceX = padX + 580;
  const colSubX = width - padX - 16;

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `600 12px ${sansFont}`;
  ctx.fillText('NO', colNoX, curY + 23);
  ctx.fillText('DESKRIPSI ITEM / JASA', colNameX, curY + 23);

  ctx.textAlign = 'right';
  ctx.fillText('QTY', colQtyX, curY + 23);
  ctx.fillText('HARGA SATUAN', colPriceX, curY + 23);
  ctx.fillText('SUBTOTAL', colSubX, curY + 23);
  ctx.textAlign = 'left';

  curY += 42;

  // Table Rows
  if (measuredItems.length === 0) {
    ctx.fillStyle = '#64748B';
    ctx.font = `400 14px ${sansFont}`;
    ctx.textAlign = 'center';
    ctx.fillText('Belum ada item atau jasa yang ditambahkan.', width / 2, curY + 32);
    ctx.textAlign = 'left';
    curY += 56;
  } else {
    measuredItems.forEach((item, idx) => {
      if (idx % 2 === 1) {
        ctx.fillStyle = '#F8FAFC';
        ctx.fillRect(padX, curY, contentWidth, item.rowHeight);
      }

      ctx.fillStyle = '#64748B';
      ctx.font = `500 13px ${monoFont}`;
      ctx.fillText(String(idx + 1).padStart(2, '0'), colNoX, curY + 22);

      ctx.fillStyle = '#0F172A';
      ctx.font = `600 14px ${sansFont}`;
      let ny = curY + 22;
      for (const line of item.nameLines) {
        ctx.fillText(line, colNameX, ny);
        ny += 20;
      }

      ctx.fillStyle = '#64748B';
      ctx.font = `500 12px ${sansFont}`;
      ctx.fillText(item.category, colNameX, ny - 2);

      ctx.textAlign = 'right';
      ctx.fillStyle = '#0F172A';
      ctx.font = `500 13px ${monoFont}`;
      ctx.fillText(String(item.qty), colQtyX, curY + 22);
      ctx.fillText(formatRupiah(item.unitPrice), colPriceX, curY + 22);

      ctx.font = `700 13px ${monoFont}`;
      ctx.fillText(formatRupiah(item.subtotal), colSubX, curY + 22);
      ctx.textAlign = 'left';

      // Bottom hairline
      ctx.strokeStyle = '#E2E8F0';
      ctx.beginPath();
      ctx.moveTo(padX, curY + item.rowHeight);
      ctx.lineTo(width - padX, curY + item.rowHeight);
      ctx.stroke();

      curY += item.rowHeight;
    });
  }

  curY += 20;

  // Totals Summary Box on right
  const summaryWidth = 360;
  const summaryX = width - padX - summaryWidth;
  drawRoundedRect(ctx, summaryX, curY, summaryWidth, 134, 10);
  ctx.fillStyle = '#F8FAFC';
  ctx.fill();
  ctx.strokeStyle = '#E2E8F0';
  ctx.stroke();

  let sy = curY + 28;
  ctx.fillStyle = '#475569';
  ctx.font = `500 14px ${sansFont}`;
  ctx.fillText('Total Tagihan', summaryX + 18, sy);
  ctx.textAlign = 'right';
  ctx.fillStyle = '#0F172A';
  ctx.font = `700 16px ${monoFont}`;
  ctx.fillText(formatRupiah(totals.subtotal), summaryX + summaryWidth - 18, sy);
  ctx.textAlign = 'left';

  sy += 28;
  ctx.fillStyle = '#475569';
  ctx.font = `500 14px ${sansFont}`;
  ctx.fillText('Dibayar / DP', summaryX + 18, sy);
  ctx.textAlign = 'right';
  ctx.fillStyle = '#0F172A';
  ctx.font = `600 14px ${monoFont}`;
  ctx.fillText(formatRupiah(totals.amountPaid), summaryX + summaryWidth - 18, sy);
  ctx.textAlign = 'left';

  sy += 16;
  ctx.strokeStyle = '#CBD5E1';
  ctx.beginPath();
  ctx.moveTo(summaryX + 18, sy);
  ctx.lineTo(summaryX + summaryWidth - 18, sy);
  ctx.stroke();

  sy += 26;
  if (totals.remainingDue > 0) {
    ctx.fillStyle = '#B91C1C';
    ctx.font = `600 14px ${sansFont}`;
    ctx.fillText('Sisa Bayar', summaryX + 18, sy);
    ctx.textAlign = 'right';
    ctx.font = `700 16px ${monoFont}`;
    ctx.fillText(formatRupiah(totals.remainingDue), summaryX + summaryWidth - 18, sy);
  } else {
    ctx.fillStyle = '#15803D';
    ctx.font = `600 14px ${sansFont}`;
    ctx.fillText('Kembalian', summaryX + 18, sy);
    ctx.textAlign = 'right';
    ctx.font = `700 16px ${monoFont}`;
    ctx.fillText(formatRupiah(totals.changeDue), summaryX + summaryWidth - 18, sy);
  }
  ctx.textAlign = 'left';

  // Left side Digital Signature QR Card beside totals
  const sigBoxWidth = summaryX - padX - 18;
  const sigBoxHeight = 134;
  const qrBoxRect = { x: padX, y: curY, w: sigBoxWidth, h: sigBoxHeight };

  drawRoundedRect(ctx, padX, curY, sigBoxWidth, sigBoxHeight, 10);
  ctx.fillStyle = '#F8FAFC';
  ctx.fill();
  ctx.strokeStyle = '#E2E8F0';
  ctx.lineWidth = 1;
  ctx.stroke();

  const qrSize = 110;
  const qrX = padX + 12;
  const qrY = curY + 12;
  drawRoundedRect(ctx, qrX, qrY, qrSize, qrSize, 8);
  ctx.fillStyle = '#FFFFFF';
  ctx.fill();
  ctx.strokeStyle = '#CBD5E1';
  ctx.stroke();

  if (qrImg) {
    ctx.drawImage(qrImg, qrX + 5, qrY + 5, qrSize - 10, qrSize - 10);
  }

  const sigTextX = qrX + qrSize + 14;
  const sigTextMaxW = sigBoxWidth - (qrSize + 36);

  ctx.fillStyle = '#1D4ED8';
  ctx.font = `700 10px ${sansFont}`;
  ctx.fillText('TANDA TANGAN DIGITAL', sigTextX, curY + 26);

  ctx.fillStyle = st.text;
  ctx.font = `700 15px ${sansFont}`;
  ctx.fillText(receipt.paymentStatus.toUpperCase(), sigTextX, curY + 46);

  ctx.fillStyle = '#475569';
  ctx.font = `500 11px ${sansFont}`;
  ctx.fillText('Scan QR / klik untuk', sigTextX, curY + 68);
  ctx.fillStyle = '#0F172A';
  ctx.font = `600 12px ${sansFont}`;
  ctx.fillText('Konfirmasi WA Toko', sigTextX, curY + 84);

  const sigStoreLines = wrapText(ctx, storeName, sigTextMaxW);
  ctx.fillStyle = '#334155';
  ctx.font = `600 12px ${sansFont}`;
  if (sigStoreLines[0]) {
    ctx.fillText(sigStoreLines[0], sigTextX, curY + 106);
  }
  if (store.whatsapp.trim()) {
    ctx.fillStyle = '#64748B';
    ctx.font = `500 11px ${monoFont}`;
    ctx.fillText(store.whatsapp.trim(), sigTextX, curY + 122);
  }

  curY += 154;

  // Optional Notes
  if (noteLines.length > 0) {
    const noteBoxH = noteLines.length * 19 + 34;
    drawRoundedRect(ctx, padX, curY, contentWidth, noteBoxH, 8);
    ctx.fillStyle = '#FFFBEB';
    ctx.fill();
    ctx.strokeStyle = '#FDE68A';
    ctx.stroke();

    ctx.fillStyle = '#92400E';
    ctx.font = `600 12px ${sansFont}`;
    ctx.fillText('CATATAN TAMBAHAN', padX + 16, curY + 20);

    ctx.font = `400 13px ${sansFont}`;
    let ny = curY + 38;
    for (const line of noteLines) {
      ctx.fillText(line, padX + 16, ny);
      ny += 19;
    }
    curY += noteBoxH + 18;
  }

  // Warranty Footer
  if (warrantyLines.length > 0) {
    ctx.strokeStyle = '#E2E8F0';
    ctx.beginPath();
    ctx.moveTo(padX, curY);
    ctx.lineTo(width - padX, curY);
    ctx.stroke();

    curY += 20;
    ctx.fillStyle = '#64748B';
    ctx.font = `600 11px ${sansFont}`;
    ctx.fillText('SYARAT & KETENTUAN GARANSI', padX, curY);
    curY += 18;

    ctx.fillStyle = '#475569';
    ctx.font = `400 12px ${sansFont}`;
    for (const line of warrantyLines) {
      ctx.fillText(line, padX, curY);
      curY += 18;
    }
  }

  return {
    canvas,
    logicalWidth: width,
    logicalHeight: totalHeight,
    qrBox: qrBoxRect,
    waConfirmUrl,
  };
}

export async function renderReceiptCanvas(
  receipt: ReceiptRecord,
  store: StoreProfile
): Promise<HTMLCanvasElement> {
  const { canvas } = await renderReceiptCanvasWithMeta(receipt, store);
  return canvas;
}

export async function exportReceiptImage(
  receipt: ReceiptRecord,
  store: StoreProfile,
  format: 'png' | 'jpeg'
): Promise<void> {
  const canvas = await renderReceiptCanvas(receipt, store);
  const mimeType = format === 'jpeg' ? 'image/jpeg' : 'image/png';
  const ext = format === 'jpeg' ? 'jpg' : 'png';
  const dataUrl = canvas.toDataURL(mimeType, 0.95);

  const link = document.createElement('a');
  const safeInv = (receipt.invoiceNumber || 'Nota').replace(/[^a-zA-Z0-9_-]/g, '_');
  link.download = `Nota_${safeInv}.${ext}`;
  link.href = dataUrl;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

export async function generateReceiptPdfFile(
  receipt: ReceiptRecord,
  store: StoreProfile
): Promise<File> {
  const { canvas, logicalWidth, logicalHeight, qrBox, waConfirmUrl } =
    await renderReceiptCanvasWithMeta(receipt, store);
  const imgData = canvas.toDataURL('image/png');

  const pageWidthMm = 210;
  const marginMm = 10;
  const contentWidthMm = pageWidthMm - marginMm * 2;
  const imgHeightMm = (canvas.height / canvas.width) * contentWidthMm;
  const pageHeightMm = Math.max(297, imgHeightMm + marginMm * 2);

  const doc = new jsPDF({
    orientation: 'portrait',
    unit: 'mm',
    format: [pageWidthMm, pageHeightMm],
    compress: true,
  });

  doc.addImage(imgData, 'PNG', marginMm, marginMm, contentWidthMm, imgHeightMm, undefined, 'FAST');

  // Make the QR Digital Signature card directly clickable inside the PDF
  const mmPerLogicalPxX = contentWidthMm / logicalWidth;
  const mmPerLogicalPxY = imgHeightMm / logicalHeight;
  doc.link(
    marginMm + qrBox.x * mmPerLogicalPxX,
    marginMm + qrBox.y * mmPerLogicalPxY,
    qrBox.w * mmPerLogicalPxX,
    qrBox.h * mmPerLogicalPxY,
    { url: waConfirmUrl }
  );

  const pdfBlob = doc.output('blob');
  const safeInv = (receipt.invoiceNumber || 'Nota').replace(/[^a-zA-Z0-9_-]/g, '_');
  return new File([pdfBlob], `Nota_${safeInv}.pdf`, { type: 'application/pdf' });
}
