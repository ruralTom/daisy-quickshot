#!/usr/bin/env bash
# Daisy's Quick Shot Calculator & Unit Converter - dependency-free APK build
# aapt2 -> javac -> d8 -> zip -> zipalign -> apksigner
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
OPT=/home/tom/.local/opt
BT=$OPT/build-tools/android-14
JAR=$OPT/sdk-platforms/android-36/android-36/android.jar
JAVA=/home/tom/.local/opt/jdk-17.0.21.1+2/bin/java
JAVAC=/home/tom/.local/opt/jdk-17.0.21.1+2/bin/javac
KEYTOOL=/home/tom/.local/opt/jdk-17.0.21.1+2/bin/keytool
AAPT2=$BT/aapt2
D8=$BT/d8
ZIPALIGN=$BT/zipalign
APKSIGNER=$BT/apksigner

APP=$ROOT/app
export JAVA_HOME=/home/tom/.local/opt/jdk-17.0.21.1+2
export PATH="$JAVA_HOME/bin:$PATH"
OUT=$ROOT/build
DIST=$ROOT/dist
KS=$ROOT/keystore/daisy-quickshot.jks
# Keystore password is never committed. Put it in keystore/pass (gitignored)
# or export QS_KS_PASS for a one-off build.
KS_PASS=${QS_KS_PASS:-}
if [ -z "$KS_PASS" ] && [ -f "$ROOT/keystore/pass" ]; then
  KS_PASS=$(cat "$ROOT/keystore/pass")
fi
if [ -z "$KS_PASS" ]; then
  echo "error: no keystore password - write it to keystore/pass or set QS_KS_PASS" >&2
  exit 1
fi
KS_ALIAS=daisy

VERSION_CODE=${VERSION_CODE:-2}
VERSION_NAME=${VERSION_NAME:-0.2.0}

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$DIST"

echo "==> aapt2 compile (res)"
"$AAPT2" compile --dir "$APP/res" -o "$OUT/res.zip"

echo "==> aapt2 link"
"$AAPT2" link \
  -o "$OUT/base.apk" \
  -I "$JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 30 \
  --target-sdk-version 36 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --no-version-vectors \
  --no-version-transitions \
  "$OUT/res.zip"

echo "==> javac"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVAC" -nowarn -classpath "$JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"
if [ ! -d "$OUT/classes/com" ] && [ ! -d "$OUT/classes/daisy" ]; then
  echo "javac produced no output"; exit 1
fi

echo "==> d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$D8" --min-api 30 --output "$OUT/dex" @"$OUT/classes.txt" "$JAR" --lib "$JAR" 2>/dev/null || \
"$D8" --min-api 30 --output "$OUT/dex" @"$OUT/classes.txt"

echo "==> package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes.dex)

echo "==> zipalign"
"$ZIPALIGN" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$KS" ]; then
  echo "==> keytool (new signing key)"
  mkdir -p "$ROOT/keystore"
  "$KEYTOOL" -genkeypair -v -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Daisy Sheridan, O=Daisy, OU=Quick Shot, L=Centralia, ST=WA, C=US" 2>&1 | tail -2
fi

echo "==> sign"
"$APKSIGNER" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" --out "$DIST/daisy-quickshot-$VERSION_NAME.apk" "$OUT/aligned.apk"
"$APKSIGNER" verify --print-certs "$DIST/daisy-quickshot-$VERSION_NAME.apk" | head -3

ls -l "$DIST/daisy-quickshot-$VERSION_NAME.apk"
echo "==> done"
