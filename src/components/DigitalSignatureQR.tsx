import React, { useEffect, useState } from 'react';
import QRCode from 'qrcode';
import { QrCode } from 'lucide-react';
import { StoreProfile } from '../types/receipt';
import { buildStoreConfirmWhatsAppUrl } from '../utils/formatters';

interface DigitalSignatureQRProps {
  store: StoreProfile;
  invoiceNumber: string;
  compact?: boolean;
}

export const DigitalSignatureQR: React.FC<DigitalSignatureQRProps> = ({
  store,
  invoiceNumber,
  compact = false,
}) => {
  const [qrDataUrl, setQrDataUrl] = useState<string>('');
  const waUrl = buildStoreConfirmWhatsAppUrl(store, invoiceNumber);
  const storeName = store.name.trim() || 'Huda Instink Comp';

  useEffect(() => {
    let active = true;
    QRCode.toDataURL(waUrl, {
      width: 240,
      margin: 1,
      errorCorrectionLevel: 'M',
      color: {
        dark: '#0F172A',
        light: '#FFFFFF',
      },
    })
      .then((url) => {
        if (active) setQrDataUrl(url);
      })
      .catch(() => {
        if (active) setQrDataUrl('');
      });

    return () => {
      active = false;
    };
  }, [waUrl]);

  return (
    <div className="flex items-center gap-3">
      <a
        href={waUrl}
        target="_blank"
        rel="noopener noreferrer"
        title={`Konfirmasi invoice ${invoiceNumber || 'INV-DRAFT'} via WhatsApp toko`}
        className={`shrink-0 rounded-lg border border-slate-200 bg-white p-1.5 shadow-2xs hover:border-blue-400 transition-colors flex items-center justify-center ${
          compact ? 'w-20 h-20' : 'w-22 h-22 sm:w-24 sm:h-24'
        }`}
      >
        {qrDataUrl ? (
          <img
            src={qrDataUrl}
            alt={`QR Tanda Tangan Digital ${invoiceNumber}`}
            className="w-full h-full object-contain"
          />
        ) : (
          <QrCode className="w-8 h-8 text-slate-400" />
        )}
      </a>

      <div className="text-xs text-slate-500 space-y-0.5 min-w-0">
        <p className="text-[10px] font-bold uppercase tracking-wider text-blue-700">
          Tanda Tangan Digital
        </p>
        <p className="font-semibold text-slate-900 truncate">{storeName}</p>
        <p className="text-[11px] leading-snug text-slate-600">
          Scan QR / klik untuk konfirmasi invoice via WhatsApp
        </p>
        {store.whatsapp.trim() && (
          <p className="text-[11px] font-mono text-slate-700 tabular-nums">
            WA: {store.whatsapp.trim()}
          </p>
        )}
      </div>
    </div>
  );
};
