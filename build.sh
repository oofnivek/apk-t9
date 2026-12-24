#!/bin/bash
set -e
cd "$(dirname "$0")"
AJ=$(ls /usr/lib/android-sdk/platforms/*/android.jar | sort -V | tail -1)
rm -rf build && mkdir -p build/gen build/obj build/apk
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -A assets -I "$AJ" -F build/apk/unsigned.apk
javac --release 8 -encoding UTF-8 -nowarn -Xlint:-options -classpath "$AJ" -d build/obj $(find src build/gen -name '*.java')
dalvik-exchange --dex --output=build/apk/classes.dex build/obj
(cd build/apk && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/apk/unsigned.apk build/apk/aligned.apk
KS="${KEYSTORE:-/sdcard/Documents/debug.keystore}"
[ -f "$KS" ] || { echo "Keystore not found: $KS (set KEYSTORE=/path/to/debug.keystore)"; exit 1; }
apksigner sign --v4-signing-enabled false --ks "$KS" --ks-pass pass:android --key-pass pass:android --out T9.apk build/apk/aligned.apk
apksigner verify T9.apk && echo "Built: $PWD/T9.apk"
