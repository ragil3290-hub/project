# Nota Servis — Aplikasi Android Nota Digital Servis & Penjualan Komputer

Aplikasi Android native berbasis **Kotlin** dan **Jetpack Compose (Material 3)** untuk membuat nota digital servis laptop/PC dan penjualan sparepart komputer.

## Fitur Utama

- **Buat Nota Cepat & Responsif**: Nomor nota otomatis (`INV-YYYYMMDD-XXX`), pemilih tanggal transaksi, info pelanggan, detail perangkat servis opsional (tipe unit, SN, keluhan, kelengkapan), serta daftar item jasa servis & penjualan part dengan kalkulasi subtotal otomatis.
- **Ringkasan Pembayaran Otomatis**: Menghitung total tagihan, uang muka (DP)/tunai dibayar, sisa tagihan atau kembalian, serta status pembayaran (`Lunas`, `DP`, `Belum Lunas`).
- **Pratinjau Struk Resmi & QR Tanda Tangan Digital**: Pratinjau struk langsung dengan QR code konfirmasi WhatsApp toko.
- **Ekspor & Berbagi**: Simpan gambar struk ke Galeri (PNG/JPG), buat & bagikan PDF ke WhatsApp, cetak/simpan PDF via Android Print Manager, dan salin teks ringkasan tagihan.
- **Riwayat Transaksi Lokal (Room)**: Pencarian berdasarkan nama pelanggan, nomor nota, nomor HP, atau perangkat; filter status pembayaran; serta ringkasan metrik tagihan.
- **Identitas Toko & Logo Kustom**: Pengaturan nama toko, alamat, nomor WhatsApp, catatan garansi, dan unggah logo toko melalui Android Photo Picker (tersimpan otomatis via DataStore).
