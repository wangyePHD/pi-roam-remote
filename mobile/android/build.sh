#!/bin/bash
# Local test APK, using the official Android SDK command-line tools and a reusable debug signing key.
set -euo pipefail
cd "$(dirname "$0")"
root=$(cd .. && pwd)
cache="$root/.tools"
src="$PWD/app/src/main"
build="$PWD/.build"
out="$root/../output/mobile"
flavor=""
manifest="$src/AndroidManifest.xml"
if [[ ${PI_PAD_BUILD:-0} == 1 ]]; then
    manifest="$PWD/app/src/tablet/AndroidManifest.xml"
    build="$PWD/.build-pad"
    flavor=Pad
elif [[ ${PI_PHONE_BUILD:-0} == 1 ]]; then
    manifest="$PWD/app/src/phone/AndroidManifest.xml"
    build="$PWD/.build-phone"
    flavor=Mobile
fi
mkdir -p "$out" "$cache"
if [[ -x "$cache/jdk/bin/java" ]]; then export JAVA_HOME="$cache/jdk"; fi
: "${JAVA_HOME:?Set JAVA_HOME to JDK 21 or run setup-macos.sh}"
export PATH="$JAVA_HOME/bin:$PATH"
if [[ -f "$cache/android.jar" ]]; then
    platform="$cache/android.jar"
    tools="$cache/build-tools/android-16"
else
    : "${ANDROID_HOME:?Set ANDROID_HOME to an SDK with Platform 36 and Build Tools 36.0.0}"
    platform="$ANDROID_HOME/platforms/android-36/android.jar"
    tools="$ANDROID_HOME/build-tools/36.0.0"
fi
zxing="$cache/core.jar"
if [[ ! -s "$zxing" ]]; then
    curl -fsSL --retry 2 -o "$zxing.tmp" https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar
    mv "$zxing.tmp" "$zxing"
fi
rm -rf "$build"
mkdir -p "$build"/{classes,generated,dex}
"$tools/aapt2" compile --dir "$src/res" -o "$build/res.zip"
"$tools/aapt2" link -I "$platform" -A "$src/assets" --manifest "$manifest" --custom-package dev.gcy.roamconnect --java "$build/generated" \
    --min-sdk-version 26 --target-sdk-version 36 \
    -o "$build/unsigned.apk" "$build/res.zip"
find "$build/generated" "$src/java" -name '*.java' -print0 | xargs -0 javac -encoding UTF-8 -source 8 -target 8 \
    -Xlint:-options -bootclasspath "$platform:$tools/core-lambda-stubs.jar" -cp "$zxing" -d "$build/classes"
jar --create --file "$build/client.jar" -C "$build/classes" .
"$tools/d8" --min-api 26 --lib "$platform" --output "$build/dex" "$build/client.jar" "$zxing"
(cd "$build/dex" && zip -q -0 ../unsigned.apk classes*.dex)
"$tools/zipalign" -f 4 "$build/unsigned.apk" "$build/aligned.apk"
if [[ -n ${flavor:-} ]]; then
    identity=pi-remote-pad
    if [[ $flavor == Mobile ]]; then identity=pi-remote-mobile; fi
    key="$cache/$identity.jks"
    passfile="$cache/$identity.pass"
    if [[ ! -f "$key" ]]; then
        (umask 077
         if [[ ! -f "$passfile" ]]; then openssl rand -base64 36 > "$passfile"; fi
         keytool -genkeypair -keystore "$key" -storepass:file "$passfile" -keypass:file "$passfile" \
          -alias piremote -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Pi Remote $flavor" </dev/null)
    fi
    apk="$out/Pi-Remote-$flavor-1.2.0.apk"
    "$tools/apksigner" sign --ks "$key" --ks-key-alias piremote --ks-pass "file:$passfile" --v4-signing-enabled false --out "$apk" "$build/aligned.apk"
else
key="$cache/roam-debug.keystore"
if [[ ! -e "$key" ]]; then
    (umask 077; keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias androiddebugkey \
        -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US')
fi
apk="$out/Pi-remote-Android.apk"
"$tools/apksigner" sign --ks "$key" --ks-key-alias androiddebugkey --ks-pass pass:android --v4-signing-enabled false --out "$apk" "$build/aligned.apk"
fi
"$tools/apksigner" verify --verbose "$apk"
"$tools/aapt2" dump badging "$apk" | grep -E '^(package:|sdkVersion|targetSdkVersion|launchable-activity:)'
echo "$apk"
