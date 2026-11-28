# AdBlock Browser

Browser Android berbasis WebView dengan pemblokir iklan otomatis. Tanpa root, tanpa Kotlin, tanpa Gradle, tanpa library eksternal.

**Status: v1.0 — berhasil berjalan di iQOO 15R (Android 17).** Badge penghitung sudah menunjukkan 17 iklan diblokir pada pengujian pertama di perangkat. Lihat [PROJECT_STATUS.md](PROJECT_STATUS.md) untuk rincian verifikasi.

## Fitur

- Address bar + tombol Go (input tanpa skema otomatis jadi `https://`)
- Back, Forward, Reload
- Pemblokir iklan lewat `WebViewClient.shouldInterceptRequest()` — 40 domain di `www/js/blocklist.js`
- Cosmetic filtering (CSS/JS) untuk menyembunyikan sisa elemen iklan
- Badge jumlah request iklan yang berhasil diblokir
- Homepage dengan kolom pencarian Google
- Shortcut YouTube, Google, TikTok, Wikipedia
- Riwayat browsing (maks. 100 entri)
- Bookmark (maks. 100 entri)
- Pengaturan AdBlock ON/OFF

## Struktur proyek

```
AdBlock-Browser/
├── README.md
├── PROJECT_STATUS.md
├── build.sh                        # script build manual (tanpa Gradle)
├── AdBlock_Browser.apk             # APK v1.0 — TIDAK di-commit (biner, lihat bawah)
├── www/
│   ├── index.html                  # homepage (pencarian Google + shortcut)
│   └── js/
│       ├── app.js                  # logika homepage + cosmetic filtering
│       └── blocklist.js            # daftar 40 domain iklan (sumber tunggal)
└── android/app/src/main/
    ├── AndroidManifest.xml
    └── java/com/fauzan/adblockbrowser/
        └── MainActivity.java       # seluruh logika aplikasi (UI + WebView + AdBlock)
```

## Build manual (tanpa Gradle)

Kebutuhan:

- JDK 17
- Android SDK: build-tools 34.0.0, platform android-34

```bash
./build.sh
# atau dengan toolchain di lokasi lain:
JDK=/path/ke/jdk-17 ANDROID_SDK=/path/ke/android-sdk ./build.sh
```

Alur build: `aapt2 link` → `javac` → `d8` → `zipalign` → `apksigner`.
Output: `AdBlock_Browser.apk` di root proyek. Keystore debug dibuat otomatis
saat pertama kali build (`debug.keystore`, **jangan di-commit**).

Verifikasi hasil build:

```bash
export PATH="$HOME/opt/jdk-17/bin:$PATH"
~/opt/android-sdk/build-tools/34.0.0/apksigner verify --verbose AdBlock_Browser.apk
~/opt/android-sdk/build-tools/34.0.0/zipalign -c -v 4 AdBlock_Browser.apk
```

## Instalasi

1. Salin `AdBlock_Browser.apk` ke HP Android (min. Android 7.0 / API 24).
2. Buka file APK di HP, izinkan "Install unknown apps" jika diminta.
3. Buka **AdBlock Browser**, ketik alamat web atau pakai kolom pencarian Google.

Catatan: APK v1.0 di repo ini memakai debug signature. Untuk rilis
Play Store, build ulang dengan keystore rilis sendiri dan jangan pernah
commit keystore atau password-nya.

Catatan: APK v1.0 tidak ikut di-commit ke repo ini karena jalur upload
GitHub yang tersedia hanya menerima file teks (UTF-8). APK tersedia di
lampiran chat pengiriman, atau tambahkan sebagai asset di GitHub Release.

## Keamanan

- Tidak ada `JavascriptInterface` yang diekspos ke website.
- Input pengguna tanpa skema otomatis menjadi HTTPS.
- `onReceivedSslError` tidak di-override: sertifikat tidak valid membuat
  halaman dibatalkan oleh WebView (perilaku bawaan, aman).
- Badge penghitung hanya naik untuk request jaringan yang benar-benar
  dicegat di `shouldInterceptRequest()`, bukan untuk elemen yang
  disembunyikan cosmetic filtering.

## Keterbatasan

- Target SDK 34 (Android 14), bukan API Android 17 — itu platform SDK yang
  tersedia saat build. APK tetap kompatibel dan teruji jalan di Android 17.
- Tidak semua iklan bisa diblokir: iklan first-party (satu domain dengan
  kontennya) dan iklan yang menyamar bisa lolos.
- Beberapa situs dapat mendeteksi pemblokir iklan.
