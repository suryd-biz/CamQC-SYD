# CamQC — Kamera Dokumentasi QC & Auto-Report PDF/Excel

**CamQC** adalah aplikasi Android *offline-first* berbasis Kotlin & Jetpack Compose yang dirancang khusus untuk **Quality Control (QC) Konstruksi**. Aplikasi ini memangkas waktu penyusunan laporan lapangan dengan menggabungkan kamera watermark teknik, pengelompokan folder proyek otomatis, serta generator laporan **PDF A4** dan **Excel (`.xlsx`)** siap kirim langsung dari HP.

---

## Fungsi Utama Aplikasi

Pekerjaan QC di proyek konstruksi sering kali habis untuk menyortir foto dari galeri pribadi, memindahkan ke laptop, lalu menyusunnya satu per satu di Word atau Excel. **CamQC** hadir untuk:
1. **Memisahkan foto proyek dari galeri pribadi** secara otomatis berdasarkan Proyek dan Jenis/Item Pekerjaan.
2. **Menyematkan stempel data teknik (Watermark) & Logo proyek** langsung saat memotret di lapangan (100% aman tanpa sinyal/offline).
3. **Menghasilkan laporan dokumentasi resmi (PDF & Excel)** dengan kop 3 logo, layout grid rapi, dan ukuran file ringan dalam hitungan detik langsung dari lokasi proyek.

---

## Fitur Lengkap

### 1. Manajemen Proyek & Jenis Pekerjaan (Offline-First)
* **Hierarki Terstruktur:** Proyek → Jenis Pekerjaan (*Struktur, Arsitektur, MEP, K3, Defect List*) → Item/Kegiatan → Foto Dokumentasi.
* **Edit & Kelola Mudah:** Nama proyek, lokasi/site, jenis pekerjaan, hingga nama kegiatan dapat diedit kapan saja langsung dari dashboard.
* **Penyimpanan Publik (`MediaStore`):** Semua foto dan hasil laporan otomatis tersimpan di folder publik HP sehingga bebas dibuka atau disalin lewat File Manager maupun kabel USB ke laptop, serta tetap aman meski aplikasi di-uninstall.

### 2. Kamera QC & Smart Watermark
* **Dukungan Penuh Landscape & Portrait:** Dilengkapi deteksi orientasi fisik perangkat (*real-time*) sehingga hasil foto lanskap tetap tersimpan dalam posisi lanskap.
* **Antrean Anti-Foto Terlewat (`PhotoCaptureQueue`):** Foto diproses secara berurutan di latar belakang tingkat aplikasi (*atomic write* & *OOM-safe*). Aman untuk memotret cepat berturut-turut tanpa risiko foto hilang atau korup.
* **Quick Label & Status:** Tombol **`+1`** untuk menaikkan nomor As/Lokasi dengan 1 ketukan (misal `As A-1` → `As A-2`), serta pilihan status (*Progress, Before, After, Approved*).
* **Kustomisasi Watermark & Logo:**
  * Pengaturan tampil/sembunyi **Nama Proyek** dan **Koordinat GPS**, serta 4 pilihan posisi stempel.
  * **Logo pada Foto:** Bisa memilih otomatis **Sesuai Kop Surat** atau upload **Logo Manual** (tampil transparan tanpa background kotak), lengkap dengan pengaturan **posisi sudut** dan **margin (1%–10%)**.

### 3. Auto-Report PDF A4 & Kompresi Anti-Pecah
* **Kop Surat Resmi 3 Logo:** Owner (Kiri), Konsultan MK (Tengah), dan Kontraktor Pelaksana (Kanan) — tampil penuh di setiap halaman (*multi-page*).
* **Semua Field Kop Bisa Diedit Manual:** Judul Dokumentasi, Proyek, Lokasi, Kegiatan, Hari/Tanggal (ketik manual atau *DatePicker*), dan Nomor Dokumen (opsional).
* **3 Mode Layout PDF:** `Grid 2x3` (6 foto/hal), `Grid 2x2` (4 foto/hal), dan `Before - After` (2 kolom).
* **Posisi Foto Fleksibel:** Default **Landscape** (4:3) agar foto tidak tertarik jadi potret, bisa diubah sekaligus ke **Portrait** atau diatur **satu-satu per foto**.
* **Kompresi Cerdas PDF:** 3 tingkat kompresi (*Ringan/WA*, *Seimbang*, *Tinggi/Cetak*) yang menekan ukuran file dari ~9 MB menjadi **~1–2 MB** tanpa membuat foto pecah.
* **Opsi Bersih:** Kolom tanda tangan (*Diperiksa Oleh & Disetujui Oleh*), footer *"Dicetak otomatis..."*, dan caption foto bersifat **opsional** (jika dikosongkan, tidak akan dimunculkan).

### 4. Export Excel (`.xlsx`) Native dengan Foto Tertanam
Tersedia **2 format Excel** tanpa library eksternal (bisa dibuka di Microsoft Excel, WPS Office, dan Google Sheets):
1. **Format Ceklis:** Layout identik dengan hasil PDF (kop 3 logo, metadata, judul, dan grid foto 2 kolom tertanam proporsional).
2. **Format Defect List (Before – After):** Tabel terstruktur lengkap (*No, Tanggal, Lokasi/As, Uraian Temuan, Foto Sebelum, Foto Sesudah, Status, GPS*) dengan pemasangan otomatis pasangan Before–After.

### 5. UI/UX Modern & Utilitas Lapangan
* **Desain Minimalis (*Photography-First*):** Tampilan bersih dengan dukungan **Light Mode & Dark Mode** kontras tinggi serta warna status bar adaptif.
* **Pemilih Foto Skala Besar:** Layar pemilih foto *full-screen* (*virtualized grid*) yang ringan untuk ratusan hingga ribuan foto, dilengkapi pencarian, sortir (*Terbaru / Terlama*), filter status, dan **Preview Zoom**.
* **Menu Hasil Export di Dashboard Utama:** Akses cepat untuk mencari, memfilter (PDF/Excel), membuka, membagikan (WhatsApp/Email), atau menghapus laporan dengan *pagination*.
* **Backup & Restore ZIP Offline:** Cadangkan seluruh database proyek dan foto ke satu file `.zip` untuk arsip laptop atau pindah HP (dilengkapi proteksi keamanan anti *Zip Slip*).

---

## Lokasi Penyimpanan di HP

| Jenis File | Lokasi Folder (Akses via File Manager / PC) |
| :--- | :--- |
| **Foto Lapangan** | `Penyimpanan Internal / Pictures / CamQC / <Nama Proyek> / <Nama Kegiatan> /` |
| **Laporan PDF & Excel** | `Penyimpanan Internal / Documents / CamQC /` |
| **Backup ZIP** | `Penyimpanan Internal / Documents / CamQC / Backups /` |

---

## Cara Menggunakan Aplikasi

1. **Pengaturan Awal (Cukup 1x):**
   * Buka ikon **Pengaturan (⚙️)** di pojok kanan atas dashboard.
   * Upload **Logo Kop Surat** (Owner, Konsultan MK, Kontraktor) dan atur preferensi **Watermark & Logo Foto**.
2. **Buat Proyek & Item Pekerjaan:**
   * Tekan **+ Proyek Baru**, isi Nama Proyek dan Lokasi/Site.
   * Masuk ke proyek, tekan **+ Item Pekerjaan**, pilih **Jenis Pekerjaan** (*Struktur, Arsitektur, MEP, K3,* atau *Defect List*), lalu isi nama kegiatan.
3. **Dokumentasi di Lapangan:**
   * Tekan ikon **Kamera** pada item pekerjaan.
   * Atur Lokasi/As (gunakan tombol **`+1`** untuk cepat berpindah titik) dan Status, lalu potret (mendukung posisi Portrait maupun Landscape).
4. **Tambah Catatan (Opsional):**
   * Buka **Galeri** item pekerjaan, ketuk foto untuk menambahkan catatan/caption atau mengubah status.
5. **Export Laporan PDF / Excel:**
   * Tekan tombol **Export** di pojok kanan atas Galeri.
   * Sesuaikan identitas kop/tanggal jika perlu, tekan **Pilih Foto (Grid)** untuk memilih foto secara manual sesuai urutan, atur posisi foto & tingkat kompresi, lalu tekan **Export PDF** atau **Export Excel**.
   * Buka atau bagikan hasilnya langsung dari **Riwayat Laporan** atau melalui pintasan **Hasil Export** di dashboard depan.

---

## Cara Build Aplikasi (GitHub Actions)

Repositori ini menggunakan **GitHub Actions manual** (`workflow_dispatch`) yang otomatis mem-build **Signed Release APK** dan menerbitkannya langsung ke menu **GitHub Releases** (0% pemakaian kuota *GitHub Artifacts*).

### 1. Siapkan Keystore & GitHub Secrets
Masuk ke **Settings → Secrets and variables → Actions → New repository secret** di repositori GitHub, lalu tambahkan 4 secret berikut:
* `KEYSTORE_BASE64` — Isi file `release.keystore` yang sudah dikonversi ke teks Base64 (satu baris).
* `KEYSTORE_PASSWORD` — Password keystore.
* `KEY_ALIAS` — Alias key yang digunakan.
* `KEY_PASSWORD` — Password key.

*(Jika belum memiliki keystore, kamu dapat membuatnya menggunakan script di folder `keystore-tools/` atau melalui workflow generator keystore).*

### 2. Jalankan Build Manual
1. Buka tab **Actions** di repositori GitHub.
2. Pilih workflow **Build & Release CamQC APK**.
3. Klik tombol **Run workflow**.
4. *(Opsional)* Isi kolom `version_name` (misal `2.5.0`), atau biarkan kosong untuk penomoran otomatis `1.0.<run_number>`.
5. Setelah proses build selesai (hijau), buka menu **Releases** di sisi kanan halaman repositori untuk mengunduh file `.apk` dan langsung menginstalnya di HP Android.

---

## Tech Stack

* **Bahasa & UI:** Kotlin, Jetpack Compose (Material 3)
* **Kamera:** AndroidX CameraX
* **Database Lokal:** Room (SQLite)
* **Media & Storage:** Android MediaStore API, ExifInterface, FileProvider
* **Image Loading:** Coil Compose
* **Document Engine:** Native Android `PdfDocument` (dengan kompresi `RGB_565`) & Native OpenXML `.xlsx` Generator
* **CI/CD:** GitHub Actions → GitHub Releases
