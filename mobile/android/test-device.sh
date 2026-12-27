#!/bin/bash
# Run after build.sh on an explicitly selected emulator.
set -euo pipefail
cd "$(dirname "$0")"
case "${ANDROID_SERIAL:-}" in emulator-*) ;; *) echo 'Set ANDROID_SERIAL to an emulator serial' >&2; exit 1;; esac
cache="$PWD/../.tools"
if [[ -x "$cache/jdk/bin/java" ]]; then export JAVA_HOME="$cache/jdk"; fi
if [[ -f "$cache/android.jar" ]]; then
    platform="$cache/android.jar"; tools="$cache/build-tools/android-16"
else
    platform="$ANDROID_HOME/platforms/android-36/android.jar"; tools="$ANDROID_HOME/build-tools/36.0.0"
fi
export PATH="$JAVA_HOME/bin:$tools:$PATH"
build=.build/device-tests
src=app/src/androidTest
mkdir -p "$build"/{classes,dex}
aapt2 link -I "$platform" --manifest "$src/AndroidManifest.xml" -o "$build/plain.apk"
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$platform" -cp .build/client.jar -d "$build/classes" "$src"/java/dev/gcy/roamconnect/*.java
jar --create --file "$build/test.jar" -C "$build/classes" .
d8 --min-api 26 --lib "$platform" --classpath .build/client.jar --output "$build/dex" "$build/test.jar"
(cd "$build/dex" && zip -q -0 ../plain.apk classes.dex)
zipalign -f 4 "$build/plain.apk" "$build/aligned.apk"
apksigner sign --ks "$cache/roam-debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --out "$build/test.apk" "$build/aligned.apk"
adb install -r ../../output/mobile/Pi-remote-Android.apk
adb install -r "$build/test.apk"
adb shell am instrument -w dev.gcy.roamconnect.test/dev.gcy.roamconnect.DeviceStoreTest | tee "$build/result.txt"
grep -q 'DeviceStore tests passed' "$build/result.txt"
