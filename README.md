# WiFi Booster Pro 2.0 — Ultimate AI Edition

Upgrade dari proyek Tahap 1. UI WebView neon biru + Kotlin API Android, tanpa dependensi eksternal.

## Fitur versi 2.0
- Dashboard WiFi: SSID, RSSI, band, channel, link speed, IP, gateway, DNS, status internet.
- Grafik historis RSSI di sesi aplikasi.
- WiFi scanner: SSID, BSSID, RSSI, frekuensi, band, channel, kemampuan keamanan.
- Urutan jaringan berdasarkan sinyal terkuat.
- Channel advisor sederhana berdasarkan jaringan 2.4 GHz yang terdeteksi.
- Quick Connect menggunakan Android WifiNetworkSpecifier; Android tetap menampilkan dialog/otorisasi sistem. Tidak mem-bypass password atau keamanan.
- Tes stabilitas TCP connect ke 1.1.1.1:443: rata-rata, min/max, jitter estimasi, dan kegagalan koneksi.
- AI Network Coach lokal berbasis aturan: diagnosis dan rekomendasi dari metrik aktual; bukan LLM generatif dan tidak mengirim data ke server.
- Network tools: refresh, tes 20 sampel, salin ringkasan.

## Batasan Android penting
- Pemindaian WiFi tunduk pada izin lokasi, Location Services, kebijakan throttling, dan versi Android/vendor. Hasil bisa berasal dari cache dan bukan semua SSID selalu muncul.
- Quick Connect meminta persetujuan Android dan tidak menjamin koneksi berhasil. API aplikasi biasa tidak bisa memaksa koneksi diam-diam.
- Aplikasi tidak bisa memperbesar bandwidth ISP atau memperkuat radio WiFi secara software. Optimasi berupa pengukuran dan saran.
- AI Coach adalah sistem diagnosis lokal berbasis aturan, bukan chatbot AI online.

## Build via GitHub Actions
Push branch `main`; workflow `.github/workflows/build-apk.yml` membangun `app-debug.apk` dan mengunggah artifact `WifiBoosterPro-debug-apk`.

## Build lokal
Dengan JDK 17 dan Android SDK/Gradle yang sesuai: `gradle assembleDebug --no-daemon`.

**Status:** source upgrade disiapkan, belum dikompilasi atau diuji di perangkat fisik. Jalankan GitHub Actions untuk validasi build sebelum instalasi.
