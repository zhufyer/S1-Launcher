#!/bin/sh
# Builds the launcher APK without Gradle (works on arm64 Linux hosts).
set -e
T=${TOOLS:-/workspace/work/tools}
export JAVA_HOME=$T/jdk PATH=$T/jdk/bin:$PATH
AAPT2=$T/static/build-tools/aapt2
ZIPALIGN=$T/static/build-tools/zipalign
BT=$T/sdk/build-tools/android-14
AJAR=$T/sdk/platforms/android-34/android.jar
M=app/src/main
rm -rf build && mkdir -p build/res build/gen build/classes build/dex
$AAPT2 compile --dir $M/res -o build/res.zip
$AAPT2 link -o build/app.unsigned.apk -I $AJAR --manifest $M/AndroidManifest.xml \
  --java build/gen build/res.zip --min-sdk-version 29 --target-sdk-version 34 --version-code 2 --version-name 0.2.0-internal
javac -source 11 -target 11 -encoding UTF-8 -nowarn -classpath $AJAR -d build/classes \
  $(find build/gen $M/java -name '*.java')
java -cp $BT/lib/d8.jar com.android.tools.r8.D8 --release --min-api 29 --lib $AJAR \
  --output build/dex $(find build/classes -name '*.class')
cd build && cp app.unsigned.apk app.dex.apk && zip -q -j app.dex.apk dex/classes.dex && cd ..
$ZIPALIGN -f -p 4 build/app.dex.apk build/app.aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias s1 -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=S1 Launcher Internal" >/dev/null 2>&1
java -jar $BT/lib/apksigner.jar sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out build/ScheduleI-Launcher-0.2.0-internal.apk build/app.aligned.apk
java -jar $BT/lib/apksigner.jar verify build/ScheduleI-Launcher-0.2.0-internal.apk && echo BUILD OK
