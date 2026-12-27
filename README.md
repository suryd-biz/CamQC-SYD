# CamQC — Kamera Dokumentasi QC & Auto-Report PDF

Starter project Android (Kotlin + Jetpack Compose) offline-first dengan pipeline **GitHub Actions manual** yang langsung menerbitkan Signed APK ke **GitHub Releases** (tanpa memakan kuota GitHub Artifacts).

## Cara Setup & Build Pertama

### 1. Buat Keystore (Cukup 1x Seumur Hidup)
* **Windows:** Masuk ke folder `keystore-tools/`, jalankan `generate-keystore.bat`.
* **Linux / Git Bash / Termux:** Jalankan `bash keystore-tools/generate-keystore.sh`.
* Script akan menghasilkan `release.keystore` dan `KEYSTORE_BASE64.txt`.
* **Penting:** Jangan pernah meng-upload `release.keystore` maupun `KEYSTORE_BASE64.txt` ke GitHub (sudah otomatis diblokir di `.gitignore`).

### 2. Upload Project ke GitHub
Upload seluruh isi folder ini (kecuali hasil generate keystore) ke repositori GitHub barumu.

### 3. Masukkan 4 GitHub Secrets
Buka **Settings → Secrets and variables → Actions → New repository secret**, lalu tambahkan:
1. `KEYSTORE_BASE64` → salin seluruh isi `KEYSTORE_BASE64.txt`
2. `KEYSTORE_PASSWORD` → password keystore
3. `KEY_ALIAS` → alias key yang kamu buat
4. `KEY_PASSWORD` → password key

### 4. Jalankan Build Manual
1. Buka tab **Actions** di GitHub.
2. Pilih workflow **Build & Release CamQC APK**.
3. Klik **Run workflow** (versi boleh dikosongkan untuk otomatis `1.0.<nomor_build>`).
4. Setelah selesai, unduh file `.apk` langsung dari menu **Releases** di sisi kanan halaman repositori.
