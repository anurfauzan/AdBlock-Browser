#!/bin/bash
# build.sh — Build manual AdBlock Browser TANPA Gradle.
# Alur: aapt2 link -> javac -> d8 -> zipalign -> apksigner.
# Toolchain bisa di-override: JDK=/path/ke/jdk-17 ANDROID_SDK=/path/ke/android-sdk ./build.sh
set -euo pipefail

JDK="${JDK:-$HOME/opt/jdk-17}"
SDK="${ANDROID_SDK:-$HOME/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
AJAR="$SDK/platforms/android-34/android.jar"

for p in "$JDK/bin/javac" "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$AJAR"; do
  [ -e "$p" ] || { echo "TOOLCHAIN HILANG: $p"; exit 1; }
done
export PATH="$JDK/bin:$PATH"

PROJECT="$(cd "$(dirname "$0")" && pwd)"
APP="$PROJECT/android/app"
MANIFEST="$APP/src/main/AndroidManifest.xml"
MAIN_JAVA="$(find "$APP/src/main/java" -name 'MainActivity.java' | head -1)"
BUILD="$PROJECT/build-apk"
OUT="$PROJECT/AdBlock_Browser.apk"
KS="$PROJECT/debug.keystore"

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$APP/src/main/assets"

echo "[0/6] sync www -> assets..."
rm -rf "$APP/src/main/assets/www"
cp -r "$PROJECT/www" "$APP/src/main/assets/www"

echo "[1/6] aapt2 link..."
"$BT/aapt2" link -o "$BUILD/app-unsigned.apk" \
  --manifest "$MANIFEST" \
  -I "$AJAR" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 1 --version-name 1.0

echo "[2/6] javac..."
"$JDK/bin/javac" -source 11 -target 11 -nowarn \
  -cp "$AJAR" -d "$BUILD/classes" "$MAIN_JAVA"

echo "[3/6] d8 (dex)..."
"$BT/d8" --lib "$AJAR" --min-api 24 \
  $(find "$BUILD/classes" -name "*.class") \
  --output "$BUILD/dex/"

echo "[4/6] tambah classes.dex + assets..."
cp "$BUILD/app-unsigned.apk" "$BUILD/app.apk"
( cd "$BUILD/dex" && zip -q -0 "$BUILD/app.apk" classes.dex )
( cd "$APP/src/main" && zip -qr "$BUILD/app.apk" assets )

echo "[5/6] zipalign..."
"$BT/zipalign" -f 4 "$BUILD/app.apk" "$BUILD/app-aligned.apk"

echo "[6/6] sign (debug keystore, dibuat sekali lalu dipakai ulang)..."
if [ ! -f "$KS" ]; then
  "$JDK/bin/keytool" -genkeypair -keystore "$KS" \
    -alias androiddebugkey -storepass android -keypass android \
    -keyalg RSA -keysize 2048 -validity 10950 \
    -dname "CN=Android Debug,O=Android,C=US" 2>/dev/null
fi
"$BT/apksigner" sign --ks "$KS" \
  --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" "$BUILD/app-aligned.apk"

echo "--- verifikasi ---"
"$BT/apksigner" verify --print-certs "$OUT" | head -4
ls -la "$OUT"
echo "OK: $OUT"
