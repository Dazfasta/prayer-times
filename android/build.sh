#!/bin/bash
# Builds PrayerTimes.apk with Android's own tools. Needs ANDROID_HOME and Java 17. Sign with KEY (base64 of a .p12) and KEYPASS, otherwise a throw-away key.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:?}; BT=$(ls -d "$SDK"/build-tools/3[5-9].*.* | grep -v rc | sort -V | tail -1); LIB=$SDK/platforms/android-36/android.jar
V=$(sed -n 's/^VERSION = "\(.*\)"/\1/p' ../src/core.py); IFS=. read -r a b c <<< "$V"
rm -rf build; mkdir -p build/{gen,classes,check,assets}
javac -d build/check src/io/github/dazfasta/prayertimes/{Times,World}.java test/Check.java
java -cp build/check io.github.dazfasta.prayertimes.Check ..
cp -r ../data/cities.txt ../data/lang.txt ../data/names build/assets/
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$LIB" --manifest AndroidManifest.xml --java build/gen -A build/assets --min-sdk-version 26 --target-sdk-version 36 \
    --version-code $((a * 10000 + b * 100 + c)) --version-name "$V" -o build/app.zip build/res.zip
javac -Xlint:-options -source 11 -target 11 -cp "$LIB" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$LIB" --output build $(find build/classes -name '*.class')
(cd build && zip -q app.zip classes.dex)
"$BT/zipalign" -f 4 build/app.zip build/flat.apk
if [ -n "${KEY:-}" ]; then base64 -d <<< "$KEY" > build/key.p12; else
    export KEYPASS=nothing; keytool -genkeypair -keystore build/key.p12 -storetype PKCS12 -storepass nothing -alias test -keyalg RSA -validity 99 -dname CN=test 2>/dev/null; fi
"$BT/apksigner" sign --ks build/key.p12 --ks-type PKCS12 --ks-pass env:KEYPASS --out build/PrayerTimes.apk build/flat.apk
rm -f build/key.p12; "$BT/apksigner" verify --print-certs build/PrayerTimes.apk | head -2; ls -l build/PrayerTimes.apk
