import React, { useRef, useState } from 'react';
import { ImagePlus, RotateCcw, Upload, X } from 'lucide-react';
import { processLogoFile } from '../utils/imageLogo';

interface LogoModalProps {
  isOpen: boolean;
  logoDataUrl?: string;
  storeName: string;
  onClose: () => void;
  onSaveLogo: (dataUrl: string | undefined) => void;
}

export const LogoModal: React.FC<LogoModalProps> = ({
  isOpen,
  logoDataUrl,
  storeName,
  onClose,
  onSaveLogo,
}) => {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [isProcessing, setIsProcessing] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  if (!isOpen) return null;

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    try {
      setIsProcessing(true);
      setErrorMsg(null);
      const processed = await processLogoFile(file);
      onSaveLogo(processed);
      onClose();
    } catch (err) {
      setErrorMsg(
        err instanceof Error ? err.message : 'Gagal memproses gambar logo.'
      );
    } finally {
      setIsProcessing(false);
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Ubah Logo Header & Nota"
      className="no-print fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 backdrop-blur-[2px] p-4"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md bg-white border border-slate-200 rounded-2xl shadow-xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-blue-50 border border-blue-100 flex items-center justify-center">
              <ImagePlus className="w-4 h-4 text-blue-700" />
            </div>
            <div>
              <h2 className="text-sm sm:text-base font-bold text-slate-900">
                Ubah Logo Toko
              </h2>
              <p className="text-xs text-slate-500">
                Tampil di header aplikasi, nota, dan file PDF
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup modal logo"
            className="min-h-[36px] min-w-[36px] rounded-lg hover:bg-slate-100 text-slate-500 hover:text-slate-800 flex items-center justify-center transition-colors"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-4">
          <div className="flex items-center gap-4 p-4 bg-slate-50 border border-slate-200 rounded-xl">
            <div className="w-16 h-16 rounded-xl bg-white border border-slate-200 flex items-center justify-center overflow-hidden shrink-0">
              <img
                src={logoDataUrl || '/icon.svg'}
                alt={storeName}
                className="w-full h-full object-contain p-1"
              />
            </div>
            <div className="min-w-0">
              <p className="text-xs font-semibold text-slate-500 uppercase tracking-wide">
                Logo Aktif
              </p>
              <p className="text-sm font-bold text-slate-900 truncate mt-0.5">
                {storeName}
              </p>
              <p className="text-xs text-slate-500 mt-0.5">
                {logoDataUrl
                  ? 'Menggunakan logo kustom toko'
                  : 'Menggunakan logo default aplikasi'}
              </p>
            </div>
          </div>

          {errorMsg && (
            <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs font-medium text-red-700">
              {errorMsg}
            </div>
          )}

          <input
            ref={fileInputRef}
            type="file"
            accept="image/*"
            onChange={handleFileChange}
            className="hidden"
          />

          <div className="flex flex-col sm:flex-row gap-2.5">
            <button
              type="button"
              disabled={isProcessing}
              onClick={() => fileInputRef.current?.click()}
              className="flex-1 min-h-[44px] px-4 py-2.5 rounded-lg bg-blue-700 hover:bg-blue-800 text-white text-sm font-semibold flex items-center justify-center gap-2 transition-colors disabled:opacity-60"
            >
              <Upload className="w-4 h-4" />
              <span>{isProcessing ? 'Memproses...' : 'Pilih Gambar Logo'}</span>
            </button>

            {logoDataUrl && (
              <button
                type="button"
                onClick={() => {
                  onSaveLogo(undefined);
                  onClose();
                }}
                className="min-h-[44px] px-4 py-2.5 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-700 text-sm font-medium flex items-center justify-center gap-2 transition-colors"
              >
                <RotateCcw className="w-4 h-4" />
                <span>Reset Default</span>
              </button>
            )}
          </div>

          <p className="text-[11px] text-slate-500 leading-relaxed">
            Format didukung: PNG, JPG, WebP, atau SVG. Gambar otomatis disesuaikan ukurannya agar ringan dan tersimpan di perangkat Anda.
          </p>
        </div>
      </div>
    </div>
  );
};
