#!/bin/sh
# Ubuntu/Debian: sudo apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 default-jdk zip
set -eu
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/classes app/assets
cp data/bad-apps.json app/assets/
javac --release 8 -encoding UTF-8 -classpath "$JAR" -d build/classes app/src/cz/badapps/checker/*.java
dalvik-exchange --dex --output="$PWD/build/classes.dex" build/classes
aapt package -f -M app/AndroidManifest.xml -S app/res -A app/assets -I "$JAR" -F build/unaligned.apk
(cd build && zip -q unaligned.apk classes.dex)
zipalign -f 4 build/unaligned.apk build/aligned.apk
KEY="${KEYSTORE:-debug.keystore}"
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass android -keypass android \
  -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname CN=debug
apksigner sign --ks "$KEY" --ks-pass pass:android --out build/badapps.apk build/aligned.apk
echo "Hotovo: build/badapps.apk"
