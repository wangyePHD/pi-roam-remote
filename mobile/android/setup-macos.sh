#!/bin/bash
# Apple Silicon, macOS. SDK contents are kept inside this checkout.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .tools
cd .tools
if [[ ! -x jdk/bin/java ]]; then
    curl -fsSL --retry 2 -o jdk.tar.gz https://corretto.aws/downloads/latest/amazon-corretto-21-aarch64-macos-jdk.tar.gz
    mkdir -p corretto
    tar -xzf jdk.tar.gz --strip-components=1 -C corretto
    ln -sfn corretto/Contents/Home jdk
fi
if [[ ! -s android.jar ]]; then
    curl -fsSL --retry 2 -o platform.zip https://dl.google.com/android/repository/platform-36_r02.zip
    unzip -joq platform.zip '*/android.jar'
fi
if [[ ! -x build-tools/android-16/aapt2 ]]; then
    curl -fsSL --retry 2 -o tools.zip https://dl.google.com/android/repository/build-tools_r36_macosx.zip
    unzip -qo tools.zip -d build-tools
fi
