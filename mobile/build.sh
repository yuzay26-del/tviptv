#!/bin/bash
set -eu
cd "$(dirname "$0")"
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}" "${KEYSTORE:?}" "${ECJ:?}"
export PATH="$BUILD_TOOLS:$PATH"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir "$out/classes"
java -jar "$ECJ" -8 -proc:none -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$out/classes" Main.java StreamCheck.java
d8 --min-api 23 --lib "$ANDROID_JAR" --output "$out" "$out"/classes/net/yuzay/ulusal/mobil/*.class
aapt package -f -M AndroidManifest.xml -I "$ANDROID_JAR" -S res -A assets -F "$out/base.apk"
(cd "$out"; aapt add base.apk classes.dex)
zipalign -f 4 "$out/base.apk" "$out/aligned.apk"
apk=../apk/UlusalTV-Mobil-2.0.1.apk
apksigner sign --v4-signing-enabled false --ks "$KEYSTORE" --ks-pass env:KS_PASS --out "$apk" "$out/aligned.apk"
apksigner verify --verbose "$apk"
