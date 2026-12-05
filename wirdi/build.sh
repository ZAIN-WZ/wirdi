#!/usr/bin/env bash
set -e
BT=/mnt/Data/android-sdk/build-tools/35.0.0
AJ=/mnt/Data/android-sdk/platforms/android-35/android.jar
cd "$(dirname "$0")"

# مفتاح التوقيع وكلمته يبقيان خارج المستودع
KS=".keystore/wirdi.jks"
if [ -f keystore.env ]; then . ./keystore.env; fi
: "${WIRDI_KS_PASS:=wirdi123}"
: "${WIRDI_KEY_PASS:=wirdi123}"

# يمكن تجاوزها من سطر الأوامر لبناء نسخة إصلاح دون المساس بالنسخة الحالية
VERSION_CODE="${VERSION_CODE:-10}"
VERSION_NAME="${VERSION_NAME:-1.7.2}"
OUT="${OUT:-../وردي.apk}"

rm -rf build/res.zip build/base.apk build/classes build/dex build/app.apk build/aligned.apk
mkdir -p build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml -R build/res.zip \
  --java gen --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" --auto-add-overlay
javac --release 17 -encoding UTF-8 -cp "$AJ" -d build/classes src/com/wirdi/daily/*.java gen/com/wirdi/daily/R.java
$BT/d8 --release --lib "$AJ" --min-api 26 --output build/dex build/classes/com/wirdi/daily/*.class
cp build/base.apk build/app.apk
(cd build/dex && zip -q -j ../app.apk classes.dex)
$BT/zipalign -f -p 4 build/app.apk build/aligned.apk
mkdir -p .keystore
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -alias wirdi -keyalg RSA -keysize 2048 \
  -validity 10000 -storepass "$WIRDI_KS_PASS" -keypass "$WIRDI_KEY_PASS" -dname "CN=Wirdi, O=Wirdi, C=SA" >/dev/null 2>&1
$BT/apksigner sign --ks "$KS" --ks-pass pass:"$WIRDI_KS_PASS" --key-pass pass:"$WIRDI_KEY_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT" build/aligned.apk
echo "APK: $OUT  ($(du -h "$OUT" | cut -f1))"
