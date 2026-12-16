#!/bin/sh
# Preserve the original repository-level build entry point and APK path.
set -eu
cd "$(dirname "$0")"
./android/build.sh
mkdir -p build
cp android/build/Glide.apk build/Glide.apk
