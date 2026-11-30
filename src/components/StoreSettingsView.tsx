import React, { useRef, useState } from 'react';
import { ImagePlus, RotateCcw, Store, Upload } from 'lucide-react';
import { StoreProfile } from '../types/receipt';
import { processLogoFile } from '../utils/imageLogo';

interface StoreSettingsViewProps {
  store: StoreProfile;
  onChange: (updated: StoreProfile) => void;
  onResetDefault: () => void;
  lastSavedAt: string | null;
}

export const StoreSettingsView: React.FC<StoreSettingsViewProps> = ({
  store,
  onChange,
  onResetDefault,
  lastSavedAt,
}) => {
  const logoInputRef = useRef<HTMLInputElement | null>(null);
  const [logoError, setLogoError] = useState<string | null>(null);
  const [uploadingLogo, setUploadingLogo] = useState(false);

  const updateField = (field: keyof StoreProfile, value: string | undefined) => {
    onChange({ ...store, [field]: value });
  };

  const handleLogoUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    try {
      setUploadingLogo(true);
      setLogoError(null);
      const dataUrl = await processLogoFile(file);
      updateField('logoDataUrl', dataUrl);
    } catch (err) {
      setLogoError(
        err instanceof Error ? err.message : 'Gagal memproses gambar logo.'
      );
    } finally {
      setUploadingLogo(false);
    }
  };

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <div className="bg-white border border-slate-200 rounded-xl p-5 sm:p-7 space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 pb-4 border-b border-slate-200">
          <div className="flex items-start gap-3">
            <div className="w-10 h-10 rounded-lg bg-blue-50 border border-blue-100 flex items-center justify-center shrink-0">
              <Store className="w-5 h-5 text-blue-700" />
            </div>
            <div>
              <h2 className="text-lg font-bold text-slate-900">
                Identitas Toko &amp; Garansi
              </h2>
              <p className="text-xs sm:text-sm text-slate-500 mt-0.5">
                Perubahan otomatis tersimpan ke perangkat Anda dan langsung tampil pada header nota.
              </p>
            </div>
          </div>

          {lastSavedAt && (
            <span className="text-xs font-medium text-emerald-700 shrink-0">
              Tersimpan otomatis · {lastSavedAt}
            </span>
          )}
        </div>

        <div className="space-y-4">
          <div className="p-4 bg-slate-50 border border-slate-200 rounded-xl space-y-3">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div className="flex items-center gap-3.5 min-w-0">
                <div className="w-14 h-14 rounded-xl bg-white border border-slate-200 flex items-center justify-center overflow-hidden shrink-0">
                  <img
                    src={store.logoDataUrl || '/icon.svg'}
                    alt={store.name || 'Logo Toko'}
                    className="w-full h-full object-contain p-1"
                  />
                </div>
                <div className="min-w-0">
                  <p className="text-xs font-semibold text-slate-700 flex items-center gap-1.5">
                    <ImagePlus className="w-3.5 h-3.5 text-blue-700" />
                    <span>Logo Toko (Header &amp; Nota)</span>
                  </p>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {store.logoDataUrl
                      ? 'Logo kustom aktif pada header, struk, dan PDF.'
                      : 'Saat ini memakai logo default. Unggah PNG/JPG untuk mengubah.'}
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-2 shrink-0">
                <input
                  ref={logoInputRef}
                  type="file"
                  accept="image/*"
                  onChange={handleLogoUpload}
                  className="hidden"
                />
                <button
                  type="button"
                  disabled={uploadingLogo}
                  onClick={() => logoInputRef.current?.click()}
                  className="min-h-[40px] px-3.5 py-2 rounded-lg bg-blue-700 hover:bg-blue-800 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap disabled:opacity-60"
                >
                  <Upload className="w-3.5 h-3.5" />
                  <span>{uploadingLogo ? 'Memproses...' : 'Ubah Logo'}</span>
                </button>
                {store.logoDataUrl && (
                  <button
                    type="button"
                    onClick={() => updateField('logoDataUrl', undefined)}
                    className="min-h-[40px] px-3 py-2 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 text-slate-700 text-xs font-medium transition-colors whitespace-nowrap"
                  >
                    Hapus Logo
                  </button>
                )}
              </div>
            </div>
            {logoError && (
              <p className="text-xs font-medium text-red-700">{logoError}</p>
            )}
          </div>

          <div>
            <label
              htmlFor="store-name"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              Nama Toko / Usaha
            </label>
            <input
              id="store-name"
              type="text"
              value={store.name}
              onChange={(e) => updateField('name', e.target.value)}
              placeholder="Contoh: Huda Instink Comp"
              className="w-full min-h-[44px] px-3.5 py-2.5 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
            />
          </div>

          <div>
            <label
              htmlFor="store-whatsapp"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              Nomor WhatsApp Toko
            </label>
            <input
              id="store-whatsapp"
              type="tel"
              inputMode="tel"
              value={store.whatsapp}
              onChange={(e) => updateField('whatsapp', e.target.value)}
              placeholder="Contoh: 081234567890"
              className="w-full min-h-[44px] px-3.5 py-2.5 text-sm font-mono bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600"
            />
          </div>

          <div>
            <label
              htmlFor="store-address"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              Alamat Lengkap Toko
            </label>
            <textarea
              id="store-address"
              rows={2}
              value={store.address}
              onChange={(e) => updateField('address', e.target.value)}
              placeholder="Contoh: Jl. Merdeka No. 45, Kec. Lowokwaru, Kota Malang"
              className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600 resize-y"
            />
          </div>

          <div>
            <label
              htmlFor="store-warranty"
              className="block text-xs font-semibold text-slate-700 mb-1.5"
            >
              Catatan Garansi (Tampil di Bagian Bawah Nota)
            </label>
            <textarea
              id="store-warranty"
              rows={3}
              value={store.warrantyNote}
              onChange={(e) => updateField('warrantyNote', e.target.value)}
              placeholder="Tuliskan ketentuan garansi servis, masa klaim, dan aturan pengambilan unit..."
              className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-300 rounded-lg text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600 focus:border-blue-600 resize-y"
            />
          </div>
        </div>

        <div className="pt-4 border-t border-slate-200 flex items-center justify-between gap-4">
          <p className="text-xs text-slate-500">
            Data tersimpan secara lokal di browser (Local Storage).
          </p>
          <button
            type="button"
            onClick={onResetDefault}
            className="min-h-[44px] px-4 py-2 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-700 text-xs sm:text-sm font-medium flex items-center gap-2 transition-colors whitespace-nowrap shrink-0"
          >
            <RotateCcw className="w-4 h-4" />
            <span>Reset Default</span>
          </button>
        </div>
      </div>
    </div>
  );
};
