#!/data/data/com.termux/files/usr/bin/bash
#
# build.sh - Sestavení NFC Card APK na zařízení
#

set -e

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
BUILD_DIR="$PROJECT_DIR/build"
SRC_DIR="$PROJECT_DIR/src"
LIBS_DIR="$PROJECT_DIR/libs"
R8_JAR="/data/data/com.termux/files/usr/opt/android-build/cmdline-tools/cmdline-tools/lib/r8.jar"
ANDROID_JAR="$LIBS_DIR/android.jar"

echo "=== NFC Card App Builder ==="
echo "Projekt: $PROJECT_DIR"
echo ""

# 1. Clean
echo "[1/5] Čištění..."
rm -rf "$BUILD_DIR"/*
mkdir -p "$BUILD_DIR/classes"
mkdir -p "$BUILD_DIR/dex"
mkdir -p "$BUILD_DIR/apk"

# 2. AAPT - compile resources + generate R.java
# Pro targetSdk 30+ musí být resources.arsc uncompressed (4B aligned)
echo "[2/5] Kompilace zdrojů..."
mkdir -p "$BUILD_DIR/gen"
aapt package -f \
    -M "$PROJECT_DIR/AndroidManifest.xml" \
    -S "$PROJECT_DIR/res" \
    -I "$ANDROID_JAR" \
    -0 arsc \
    -F "$BUILD_DIR/apk/resources.ap_" \
    -J "$BUILD_DIR/gen" 2>&1 || true

# Move R.java to correct package dir
mkdir -p "$BUILD_DIR/gen/com/nfccard/app"
if [ -f "$BUILD_DIR/gen/R.java" ]; then
    cp "$BUILD_DIR/gen/R.java" "$BUILD_DIR/gen/com/nfccard/app/R.java"
    echo "   R.java vygenerován"
else
    echo "   ERROR: R.java nebyl vygenerován"
    echo "   Zkontroluj: $BUILD_DIR/gen/"
    ls -la "$BUILD_DIR/gen/" 2>/dev/null || true
    exit 1
fi

# 3. Javac - compile source
echo "[3/5] Kompilace Javy..."
SRC_FILES=$(find "$SRC_DIR" -name "*.java" | tr '\n' ' ')
SRC_FILES="$SRC_FILES $BUILD_DIR/gen/com/nfccard/app/R.java"

javac -d "$BUILD_DIR/classes" \
    -classpath "$ANDROID_JAR" \
    -source 8 -target 8 \
    -Xlint:-options \
    $SRC_FILES 2>&1 || {
    echo "Javac selhal, zkouším ecj..."
    ecj -d "$BUILD_DIR/classes" \
        -classpath "$ANDROID_JAR" \
        -source 1.8 -target 1.8 \
        -nowarn \
        $SRC_FILES 2>&1 || { echo "ECJ selhal"; exit 1; }
}

CLASS_COUNT=$(find $BUILD_DIR/classes -name '*.class' | wc -l)
echo "   Třídy: $CLASS_COUNT"
if [ "$CLASS_COUNT" -eq 0 ]; then
    echo "   Chyba: žádné .class soubory!"
    exit 1
fi

# 4. D8 - convert .class to .dex
echo "[4/5] Konverze na DEX..."
cd "$BUILD_DIR/classes"
java -cp "$R8_JAR" com.android.tools.r8.D8 \
    --lib "$ANDROID_JAR" \
    --output "$BUILD_DIR/dex" \
    --release \
    --min-api 19 \
    $(find . -name "*.class") 2>&1 || {
    echo "D8 selhal"
    exit 1
}
cd "$PROJECT_DIR"
echo "   DEX: $(ls $BUILD_DIR/dex/)"

# 5. Build APK
echo "[5/5] Sestavení APK..."

# Create unsigned APK from resources
cp "$BUILD_DIR/apk/resources.ap_" "$BUILD_DIR/NfcCardApp-unsigned.apk"

# Add DEX files to APK (musí být classes.dex v kořenu APK)
cd "$BUILD_DIR/dex"
for d in *.dex; do
    if [ -f "$d" ]; then
        echo "   Přidávám: $d"
        aapt add "$BUILD_DIR/NfcCardApp-unsigned.apk" "$d" 2>&1
    fi
done
cd "$PROJECT_DIR"

# Create keystore if it doesn't exist
KEYSTORE="$BUILD_DIR/keystore.jks"
KEYSTORE_PASS="nfccard123"
KEYSTORE_ALIAS="nfccard"

if [ ! -f "$KEYSTORE" ]; then
    echo "   Vytvářím keystore..."
    keytool -genkey -v \
        -keystore "$KEYSTORE" \
        -alias "$KEYSTORE_ALIAS" \
        -keyalg RSA -keysize 2048 \
        -validity 10000 \
        -storepass "$KEYSTORE_PASS" \
        -keypass "$KEYSTORE_PASS" \
        -dname "CN=NFC Card, O=NFC, C=CZ" 2>&1
fi

# Pre-align (důležité pro správné umístění resources.arsc)
echo "   Před-zarovnání (zipalign)..."
zipalign -f -p 4 "$BUILD_DIR/NfcCardApp-unsigned.apk" "$BUILD_DIR/NfcCardApp-aligned.apk" 2>&1

# Sign
if command -v apksigner &>/dev/null; then
    apksigner sign \
        --ks "$KEYSTORE" \
        --ks-pass "pass:$KEYSTORE_PASS" \
        --key-pass "pass:$KEYSTORE_PASS" \
        --out "$BUILD_DIR/NfcCardApp.apk" \
        "$BUILD_DIR/NfcCardApp-aligned.apk" 2>&1
    echo "   Podepsáno apksigner (zachovává alignment)"
else
    jarsigner -verbose \
        -keystore "$KEYSTORE" \
        -storepass "$KEYSTORE_PASS" \
        -keypass "$KEYSTORE_PASS" \
        -sigalg SHA1withRSA -digestalg SHA1 \
        "$BUILD_DIR/NfcCardApp-aligned.apk" "$KEYSTORE_ALIAS" 2>&1
    echo "   Podepsáno jarsigner"
    # Znovu zarovnat po jarsigner (může rozbít alignment)
    zipalign -f -p 4 "$BUILD_DIR/NfcCardApp-aligned.apk" "$BUILD_DIR/NfcCardApp.apk" 2>&1
    echo "   Zarovnáno"
fi

echo ""
echo "=== Hotovo! ==="
echo "APK: $BUILD_DIR/NfcCardApp.apk"
ls -lh "$BUILD_DIR/NfcCardApp.apk"
echo ""
echo "Instalace:"
echo "  adb shell su -c 'pm install -r -i com.android.vending /data/local/tmp/NfcCardApp.apk'"