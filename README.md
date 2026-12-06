# WiFi Booster Pro — Tahap 1–3 (v0.1.0)

Aplikasi Android hybrid: UI WebView (HTML/CSS/JS) + jembatan Kotlin ke API Android asli.
Tanpa dependensi AndroidX. minSdk 29 (Android 10), targetSdk 34.

## Isi tahap ini
- Dashboard dark/neon glassmorphism
- Info WiFi nyata: SSID, BSSID, RSSI (dBm), frekuensi, band, channel, link speed, IP, gateway, DNS, status internet
- Grafik RSSI real-time
- Quick Optimize: ping, jitter, packet loss (TCP connect ke 1.1.1.1:443) + diagnosis berbasis pengukuran
- Nilai yang tidak bisa dibaca ditampilkan "Tidak tersedia" (tidak ada data palsu)

## Build APK dari HP (tanpa PC) — GitHub Actions
1. Buat akun GitHub, buat repo baru (misal `WifiBoosterPro`).
2. Di Termux:
   ```
   pkg install git unzip
   termux-setup-storage
   cd ~/storage/downloads
   unzip WifiBoosterPro-tahap1.zip && cd WifiBoosterPro
   git init && git add . && git commit -m "tahap 1"
   git branch -M main
   git remote add origin https://github.com/USERNAME/WifiBoosterPro.git
   git push -u origin main
   ```
   (password = Personal Access Token GitHub, buat di Settings → Developer settings)
3. Buka repo → tab **Actions** → workflow **Build APK** akan jalan otomatis (±3–6 menit).
4. Setelah hijau, buka run tersebut → bagian **Artifacts** → unduh `WifiBoosterPro-debug-apk` (zip berisi `app-debug.apk`).
5. Ekstrak, buka APK di HP, izinkan "Instal dari sumber ini", lalu instal.
6. Saat pertama dibuka, tekan **Izinkan** untuk izin lokasi (diperlukan Android untuk membaca nama WiFi).

Jika build merah, buka log langkah "Build debug APK" dan kirim pesan error-nya; itu bahan perbaikan.
