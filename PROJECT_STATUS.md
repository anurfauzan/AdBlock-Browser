# PROJECT_STATUS — AdBlock Browser v1.0

- **Versi:** 1.0 (versionCode 1, versionName 1.0)
- **Package:** `com.fauzan.adblockbrowser`
- **Tanggal build:** 29 November 2026
- **Perangkat uji:** iQOO 15R (vivo I2508), Snapdragon 8 Gen 5, RAM 12 GB, Android 17
- **Teknologi:** Java + Android WebView, tanpa root / Kotlin / Gradle / library eksternal
- **Build:** manual `aapt2 → javac → d8 → zipalign → apksigner` (JDK 17, build-tools 34.0.0, platform android-34)

## Status implementasi

| # | Fitur | Status |
|---|-------|--------|
| 1 | Address bar + tombol Go | SUCCESS |
| 2 | Back, Forward, Reload | SUCCESS |
| 3 | AdBlock via `shouldInterceptRequest()` | SUCCESS |
| 4 | Blocklist minimal 30 domain (aktual: 40) | SUCCESS |
| 5 | Cosmetic filtering CSS/JS | SUCCESS |
| 6 | Badge jumlah request yang diblokir | SUCCESS |
| 7 | Homepage + kolom pencarian Google | SUCCESS |
| 8 | Shortcut YouTube, Google, TikTok, Wikipedia | SUCCESS |
| 9 | Riwayat browsing | SUCCESS |
| 10 | Bookmark | SUCCESS |
| 11 | Pengaturan AdBlock ON/OFF | SUCCESS |

## Verifikasi build (29 Nov 2026, VM)

- `apksigner verify --verbose`: **SUCCESS** — skema v2 + v3, 1 signer
- `zipalign -c -v 4`: **SUCCESS** — Verification successful
- `aapt2 dump badging`: package `com.fauzan.adblockbrowser`, minSdk 24,
  targetSdk 34, izin `INTERNET` + `ACCESS_NETWORK_STATE`,
  launchable-activity `MainActivity`
- Isi APK: `classes.dex` (MainActivity), `assets/www/index.html`,
  `assets/www/js/app.js`, `assets/www/js/blocklist.js` (40 domain terhitung)
- Ukuran APK: 33.472 byte

## Verifikasi perangkat (29 Nov 2026, HP pengguna)

- APK terinstal dan terbuka normal di iQOO 15R (Android 17): **SUCCESS**
- UI tampil lengkap: toolbar, address bar, tombol Go, badge, homepage,
  shortcut, tombol bawah Beranda / Riwayat / Bookmark / Setelan
- Badge penghitung menunjukkan **17 iklan diblokir** pada pemakaian pertama:
  pemblokir terbukti bekerja di perangkat

## Peringatan (WARNING)

- Target SDK 34 = Android 14, bukan API Android 17. Platform android-34
  adalah SDK yang tersedia saat build. APK tetap kompatibel dan teruji
  jalan di Android 17 (backward compatible).
- `javac` memberi catatan API deprecated (tidak fatal, build tetap sukses).

## Belum terverifikasi (NOT VERIFIED)

- Efektivitas blokir di berbagai situs beriklan (hanya angka badge 17 pada
  pemakaian pertama yang teramati, tanpa rincian situs yang dibuka).
- Tidak ada klaim semua iklan terblokir.

## File yang TIDAK masuk repo

- `debug.keystore` — signing key debug (pribadi, jangan di-commit)
- `build-apk/` — artefak intermediate build (classes, dex, APK unsigned)
- `AdBlock_Browser.apk.idsig` — file signature apksigner
- `android/app/src/main/assets/` — salinan `www/` hasil sync build
  (sumber asli tetap `www/`)
