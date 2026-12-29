#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Укажи ANDROID_HOME — путь к Android SDK}"
: "${JAVA_HOME:?Укажи JAVA_HOME — путь к JDK 17}"
bt="$ANDROID_HOME/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p out/classes out/dex out/generated out/opencv out/ort
unzip -q -o app/libs/opencv-4.12.0-arm64.aar -d out/opencv
unzip -q -o app/libs/onnxruntime-1.23.2-arm64.aar -d out/ort
"$bt/aapt2" compile --dir app/src/main/res -o out/resources.zip
"$bt/aapt2" compile --dir out/opencv/res -o out/opencv-resources.zip
sed 's/<manifest xmlns:/<manifest package="com.gl.scanner" xmlns:/' app/src/main/AndroidManifest.xml > out/AndroidManifest.xml
"$bt/aapt2" link -o out/resources.apk -I "$platform" --manifest out/AndroidManifest.xml -A app/src/main/assets --java out/generated --extra-packages org.opencv --min-sdk-version 26 --target-sdk-version 35 --version-code 11 --version-name 'S011 1.10' out/resources.zip out/opencv-resources.zip
find app/src/main/java out/generated -name '*.java' > out/sources.txt
javac -encoding UTF-8 -source 17 -target 17 -classpath "$platform:out/opencv/classes.jar:out/ort/classes.jar" -d out/classes @out/sources.txt
jar cf out/classes.jar -C out/classes .
"$bt/d8" --lib "$platform" --min-api 26 --output out/dex out/classes.jar out/opencv/classes.jar out/ort/classes.jar
cp out/resources.apk out/unsigned.apk
(cd out/dex && zip -q -u ../unsigned.apk classes*.dex)
mkdir -p out/native/lib/arm64-v8a
cp out/opencv/jni/arm64-v8a/*.so out/native/lib/arm64-v8a/
cp out/ort/jni/arm64-v8a/*.so out/native/lib/arm64-v8a/
(cd out/native && zip -q -r ../unsigned.apk lib)
"$bt/zipalign" -f -P 16 4 out/unsigned.apk out/aligned.apk
"$bt/apksigner" sign --ks signing/gl-scanner.jks --ks-key-alias glscanner --ks-pass env:GL_SIGN_STORE_PASSWORD --key-pass env:GL_SIGN_KEY_PASSWORD --out out/GLScanner_S011.apk out/aligned.apk
"$bt/apksigner" verify --verbose out/GLScanner_S011.apk
"$bt/zipalign" -c -P 16 -v 4 out/GLScanner_S011.apk | tail -1
