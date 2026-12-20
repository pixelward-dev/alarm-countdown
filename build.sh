#!/usr/bin/env bash
# Build Alarm Countdown APK (debug-signed).
# Requires: JDK 17, Android build-tools, android.jar (API 35 for releases).
#   export JAVA_HOME=/path/to/jdk-17
#   export ANDROID_BUILD_TOOLS=/path/to/android-sdk/build-tools/<version>
#   export ANDROID_JAR=/path/to/android-sdk/platforms/android-35/android.jar
set -e
cd "$(dirname "$0")"
: "${JAVA_HOME:?set JAVA_HOME to a JDK 17}"
: "${ANDROID_BUILD_TOOLS:?set ANDROID_BUILD_TOOLS to SDK build-tools dir}"
: "${ANDROID_JAR:?set ANDROID_JAR to platforms/android-35/android.jar}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_BUILD_TOOLS"
AJAR="$ANDROID_JAR"
rm -rf build && mkdir -p build/classes build/dex build/compiled
# Modern libxposed API 101, compileOnly: framework provides classes at
# runtime, do NOT dex libs/libxposed-api-101.jar into the APK.
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJAR" \
  -cp "libs/libxposed-api-101.jar:$AJAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --lib "$AJAR" --lib libs/libxposed-api-101.jar --min-api 31 \
  --output build/dex $(find build/classes -name '*.class')
"$BT/aapt2" compile --dir res -o build/compiled
"$BT/aapt2" link -o build/unsigned.apk -I "$AJAR" \
  --manifest AndroidManifest.xml build/compiled/*.flat
(cd build/dex && zip -q ../unsigned.apk classes.dex)
(cd meta && zip -q -r ../build/unsigned.apk META-INF/xposed)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -alias debug -keyalg RSA \
    -keysize 2048 -validity 10000 -storepass android -keypass android \
    -dname "CN=AlarmCountdown Debug" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android \
  --key-pass pass:android --out build/AlarmCountdown.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/AlarmCountdown.apk
ls -lh build/AlarmCountdown.apk
