set -e
export JAVA_HOME=$HOME/workspace/tools/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$PATH
BT=$HOME/workspace/tools/android/android-15
AJAR=$HOME/workspace/tools/android/android-35/android.jar
cd $HOME/workspace/alarm-countdown
rm -rf build && mkdir -p build/classes build/dex build/compiled
# Modern libxposed API 101, compileOnly: framework provides classes at runtime,
# do NOT dex libs/libxposed-api-101.jar into the APK.
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath $AJAR -cp libs/libxposed-api-101.jar:$AJAR -d build/classes $(find src -name '*.java')
$BT/d8 --lib $AJAR --lib libs/libxposed-api-101.jar --min-api 31 --output build/dex $(find build/classes -name '*.class')
$BT/aapt2 compile --dir res -o build/compiled
$BT/aapt2 link -o build/unsigned.apk -I $AJAR -A assets --manifest AndroidManifest.xml build/compiled/*.flat
cd build/dex && zip -q ../unsigned.apk classes.dex && cd ../..
cd meta && zip -q -r ../build/unsigned.apk META-INF/xposed && cd ..
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f debug.keystore ]; then keytool -genkeypair -keystore debug.keystore -alias debug -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=AlarmCountdown Debug" >/dev/null 2>&1; fi
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out $HOME/workspace/your_files/AlarmCountdown-Pixel.apk build/aligned.apk
$BT/apksigner verify --verbose $HOME/workspace/your_files/AlarmCountdown-Pixel.apk
$BT/aapt dump badging $HOME/workspace/your_files/AlarmCountdown-Pixel.apk | head -5
unzip -l $HOME/workspace/your_files/AlarmCountdown-Pixel.apk
ls -lh $HOME/workspace/your_files/AlarmCountdown-Pixel.apk
