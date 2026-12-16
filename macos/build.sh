#!/bin/sh
# Apple silicon, Apple Command Line Tools. No package manager or network required.
set -eu
cd "$(dirname "$0")"
app='dist/Glide Receiver.app'
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources" .build/Glide.iconset
compile() {
    xcrun swiftc -swift-version 5 -target arm64-apple-macosx15.0 \
        -module-cache-path .build/cache "$@"
}
compile Sources/Mark.swift Tools/Icon.swift -o .build/icon
.build/icon .build/Glide.iconset
iconutil -c icns .build/Glide.iconset -o "$app/Contents/Resources/Glide.icns"
plutil -lint Info.plist
cp Info.plist "$app/Contents/"
compile -Osize -whole-module-optimization -Xlinker -dead_strip Sources/*.swift -o "$app/Contents/MacOS/GlideReceiver"
codesign --force --sign - --timestamp=none "$app"
codesign --verify --deep --strict --verbose=2 "$app"
ditto -c -k --keepParent --norsrc "$app" dist/Glide-Receiver-arm64.zip
echo "Built $app and dist/Glide-Receiver-arm64.zip"
