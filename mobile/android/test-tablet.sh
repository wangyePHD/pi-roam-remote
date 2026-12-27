#!/bin/bash
# Run on an isolated, disposable emulator only. Both APKs are signed with the local debug key.
set -euo pipefail
cd "$(dirname "$0")"
case "${ANDROID_SERIAL:-}" in emulator-*) ;; *) echo 'Select a disposable emulator' >&2; exit 1;; esac
cache="$PWD/../.tools"
export JAVA_HOME="$cache/jdk"
export PATH="$JAVA_HOME/bin:$cache/build-tools/android-16:$cache/sdk/platform-tools:$PATH"
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
build=.build-pad/tests
src=app/src/tabletTest
platform="$cache/android.jar"
mkdir -p "$build"/{classes,dex}
aapt2 link -I "$platform" --manifest "$src/AndroidManifest.xml" -o "$build/plain.apk"
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$platform:$(dirname "$(which d8)")/core-lambda-stubs.jar" -cp .build-pad/client.jar -d "$build/classes" "$src"/java/dev/gcy/roamconnect/*.java
jar --create --file "$build/test.jar" -C "$build/classes" .
d8 --min-api 26 --lib "$platform" --classpath .build-pad/client.jar --output "$build/dex" "$build/test.jar"
(cd "$build/dex" && zip -q -0 ../plain.apk classes.dex)
zipalign -f 4 "$build/plain.apk" "$build/aligned.apk"
for name in app tests; do
    source=.build-pad/aligned.apk
    if [[ $name == tests ]]; then source="$build/aligned.apk"; fi
    apksigner sign --ks "$cache/roam-debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --v4-signing-enabled false --out "$build/$name.apk" "$source"
    adb install -r "$build/$name.apk"
done
adb shell wm user-rotation lock 0
adb shell am instrument -w dev.wangye.piremote.pad.test/dev.gcy.roamconnect.TabletTest | tee "$build/result.txt"
grep -q 'Tablet tests passed' "$build/result.txt"
