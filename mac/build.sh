#!/bin/zsh
# Builds "Prayer Times.app" for both Intel and Apple silicon with Apple's Command Line Tools. No Xcode needed.
set -e
cd "$(dirname "$0")"
VER=$(sed -n 's/^let VERSION = "\(.*\)"/\1/p' Times.swift)
APP="build/Prayer Times.app"
rm -rf build; mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
P=()
for A in arm64 x86_64; do
  swiftc -O -parse-as-library -swift-version 5 -target $A-apple-macos13.0 -o build/$A Times.swift App.swift & P+=($!)
done
for p in $P; do wait $p; done
lipo -create build/arm64 build/x86_64 -output "$APP/Contents/MacOS/PrayerTimes"; strip -x "$APP/Contents/MacOS/PrayerTimes"
iconutil -c icns icon.iconset -o "$APP/Contents/Resources/AppIcon.icns"
cp -r ../data/cities.txt ../data/lang.txt ../data/alarm.wav ../data/names "$APP/Contents/Resources/"
cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>CFBundleIdentifier</key><string>io.github.dazfasta.PrayerTimes</string>
  <key>CFBundleName</key><string>Prayer Times</string>
  <key>CFBundleExecutable</key><string>PrayerTimes</string>
  <key>CFBundleIconFile</key><string>AppIcon</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>$VER</string>
  <key>CFBundleVersion</key><string>$VER</string>
  <key>LSMinimumSystemVersion</key><string>13.0</string>
  <key>LSApplicationCategoryType</key><string>public.app-category.lifestyle</string>
  <key>LSUIElement</key><true/>
  <key>NSHighResolutionCapable</key><true/>
  <key>NSHumanReadableCopyright</key><string>GPL-3.0-or-later</string>
</dict></plist>
PLIST
codesign --force --sign - "$APP"
# what people download: open it and drag Prayer Times to Applications
mkdir build/dmg; ditto "$APP" "build/dmg/Prayer Times.app"; ln -s /Applications build/dmg/Applications
hdiutil create -quiet -volname "Prayer Times" -srcfolder build/dmg -fs HFS+ -format UDZO -ov build/PrayerTimes.dmg; rm -rf build/dmg
lipo -info "$APP/Contents/MacOS/PrayerTimes"; du -sh "$APP"
