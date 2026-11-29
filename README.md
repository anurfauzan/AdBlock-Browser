# AdBlock Browser

Browser Android berbasis WebView dengan pemblokir iklan otomatis. Tanpa root, tanpa Kotlin, tanpa library eksternal.

**Status: v1.0 — berhasil berjalan di iQOO 15R (Android 17).** Badge penghitung sudah menunjukkan 17 iklan diblokir pada pengujian pertama di perangkat. Lihat [PROJECT_STATUS.md](PROJECT_STATUS.md) untuk rincian verifikasi.

Branch ini (`work/lynn-gradle`) memigrasikan build manual v1.0 ke Gradle. Seluruh 11 fitur v1.0 dipertahankan, tanpa perubahan kode aplikasi.

## Fitur

- Address bar + tombol Go (input tanpa skema otomatis jadi `https://`)
- Back, Forward, Reload
- Pemblokir iklan lewat `WebViewClient.shouldInterceptRequest()` — 40 domain di `app/src/main/assets/www/js/blocklist.js`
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
├── build.sh                        # script build manual (legacy, referensi)
├── AdBlock_Browser.apk             # APK v1.0 — TIDAK di-commit (biner, lihat bawah)
├── settings.gradle
├── build.gradle                    # Android Gradle Plugin 8.5.2
├── gradle.properties
├── gradlew / gradlew.bat           # Gradle wrapper (Gradle 8.7)
├── gradle/wrapper/
│   └── gradle-wrapper.properties
├── .github/workflows/
│   └── android.yml                 # CI: ./gradlew assembleDebug di GitHub Actions
└── app/
    └── src/main/
        ├── AndroidManifest.xml     # package diatur di app/build.gradle (namespace)
        ├── assets/www/
        │   ├── index.html          # homepage (pencarian Google + shortcut)
        │   └── js/
        │       ├── app.js          # logika homepage + cosmetic filtering
        │       └── blocklist.js    # daftar 40 domain iklan (sumber tunggal)
        └── java/com/fauzan/adblockbrowser/
            └── MainActivity.java   # seluruh logika aplikasi (UI + WebView + AdBlock)
```

## Build dengan Gradle

Kebutuhan:

- JDK 17
- Android SDK: build-tools 34.0.0, platform android-34 (diatur lewat `local.properties`, file itu lokal dan tidak di-commit)

```bash
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

Build juga berjalan otomatis di GitHub Actions setiap push ke branch ini
dan setiap Pull Request ke `main` (lihat `.github/workflows/android.yml`).
APK hasil build disimpan sebagai workflow artifact
(`AdBlock-Browser-debug-v1.0`).

Catatan: `gradle/wrapper/gradle-wrapper.jar` belum ikut di-commit (file biner).
Workflow akan mengunduhnya dari repo resmi `gradle/gradle` tag v8.7.0 dan
memverifikasi SHA-256-nya kalau file itu belum ada. Supaya repo lengkap,
upload file `gradle-wrapper.jar` (Gradle 8.7) ke `gradle/wrapper/` lewat
web GitHub.

## Build manual (legacy, tanpa Gradle)

`build.sh` disimpan sebagai referensi sampai build Gradle terbukti berhasil.
Alur: `aapt2 link` → `javac` → `d8` → `zipalign` → `apksigner`.

```bash
./build.sh
# atau dengan toolchain di lokasi lain:
JDK=/path/ke/jdk-17 ANDROID_SDK=/path/ke/android-sdk ./build.sh
```

Verifikasi hasil build:

```bash
export PATH="$HOME/opt/jdk-17/bin:$PATH"
~/opt/android-sdk/build-tools/34.0.0/apksigner verify --verbose AdBlock_Browser.apk
~/opt/android-sdk/build-tools/34.0.0/zipalign -c -v 4 AdBlock_Browser.apk
```

## Instalasi

1. Salin APK ke HP Android (min. Android 7.0 / API 24).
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
