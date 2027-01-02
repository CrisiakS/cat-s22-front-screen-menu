#!/usr/bin/env bash
set -euo pipefail

PROJ_DIR="$(cd "$(dirname "$0")" && pwd)"
BUILD_DIR="$PROJ_DIR/build"

SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
if [ ! -d "$SDK_DIR" ]; then
  echo "ERROR: Android SDK not found. Set ANDROID_HOME (needs platforms/android-30 and build-tools/30.0.3)." >&2
  exit 1
fi

BT="$(ls -d "$SDK_DIR"/build-tools/* | sort -V | tail -n 1)"
ANDROID_JAR="$SDK_DIR/platforms/android-30/android.jar"
if [ ! -f "$ANDROID_JAR" ]; then
  echo "ERROR: Missing $ANDROID_JAR. Install Android SDK Platform 30." >&2
  exit 1
fi

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex"

echo "[1/6] Compiling resources (aapt2)..."
"$BT/aapt2" compile --dir "$PROJ_DIR/res" -o "$BUILD_DIR/res.zip"

echo "[2/6] Linking APK & assets..."
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest "$PROJ_DIR/AndroidManifest.xml" \
  "$BUILD_DIR/res.zip" -A "$PROJ_DIR/assets" --java "$BUILD_DIR/gen" \
  -o "$BUILD_DIR/unsigned.apk" --auto-add-overlay

echo "[3/6] Compiling Java 8 sources..."
find "$PROJ_DIR/src" "$BUILD_DIR/gen" -name "*.java" > "$BUILD_DIR/sources.txt"
javac --release 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$BUILD_DIR/classes" @"$BUILD_DIR/sources.txt"

echo "[4/6] Converting bytecode to DEX (d8)..."
find "$BUILD_DIR/classes" -name "*.class" > "$BUILD_DIR/classes.txt"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --lib "$ANDROID_JAR" --min-api 26 \
  --output "$BUILD_DIR/dex" @"$BUILD_DIR/classes.txt"

echo "[5/6] Packaging & zipalign..."
(cd "$BUILD_DIR/dex" && jar uf "$BUILD_DIR/unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"

echo "[6/6] Signing APK..."
KS="$PROJ_DIR/debug.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -alias debugkey -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=CatS22FrontScreenMenu,O=Local,C=US"
fi

OUT_APK="$BUILD_DIR/CatS22FrontScreenMenu.apk"
java -jar "$BT/lib/apksigner.jar" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT_APK" "$BUILD_DIR/aligned.apk"

echo "APK_BUILT: $OUT_APK"
if [ "${1:-}" != "--no-install" ]; then
  adb install -r "$OUT_APK"
fi
