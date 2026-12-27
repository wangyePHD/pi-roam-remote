#!/bin/bash
# Build a device binary for inspection. Use the Xcode project for installation.
set -euo pipefail
cd "$(dirname "$0")"
out="$PWD/../../output/mobile"
app="$PWD/.build/RoamConnect.app"
mkdir -p "$out" "$app" .build/modules
sdk=$(xcrun --sdk iphoneos --show-sdk-path)
xcrun --sdk iphoneos swiftc -swift-version 5 -parse-as-library -O -whole-module-optimization \
    -module-cache-path .build/modules -sdk "$sdk" -target arm64-apple-ios16.0 \
    -module-name RoamConnect -Xlinker -no_adhoc_codesign RoamConnect/*.swift -o "$app/RoamConnect"
cp RoamConnect/Mark.png RoamConnect/PrivacyInfo.xcprivacy "$app/"
sed -e 's/$(EXECUTABLE_NAME)/RoamConnect/g' -e 's/$(PRODUCT_NAME)/RoamConnect/g' \
    -e 's/$(PRODUCT_BUNDLE_IDENTIFIER)/com.roamconnect.mobile/g' RoamConnect/Info.plist > "$app/Info.plist"
plutil -insert MinimumOSVersion -string 16.0 "$app/Info.plist"
plutil -insert UIDeviceFamily -json '[1,2]' "$app/Info.plist"
plutil -insert CFBundleSupportedPlatforms -json '["iPhoneOS"]' "$app/Info.plist"
plutil -insert CFBundleIcons -json '{"CFBundlePrimaryIcon":{"CFBundleIconFiles":["AppIcon60x60"]}}' "$app/Info.plist"
plutil -insert 'CFBundleIcons~ipad' -json '{"CFBundlePrimaryIcon":{"CFBundleIconFiles":["AppIcon76x76","AppIcon83.5x83.5"]}}' "$app/Info.plist"
icon=RoamConnect/Assets.xcassets/AppIcon.appiconset/Icon.png
for item in 120:60x60@2x 180:60x60@3x 152:76x76@2x 167:83.5x83.5@2x; do
    sips -Z "${item%%:*}" "$icon" --out "$app/AppIcon${item#*:}.png" >/dev/null
done
plutil -convert binary1 "$app/Info.plist"
archive="$out/Pi-remote-iOS-arm64-unsigned.app.zip"
ditto -c -k --norsrc --keepParent "$app" "$archive"
echo "$archive"
