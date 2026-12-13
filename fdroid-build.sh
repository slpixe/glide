#!/bin/sh
# Run from a clean checkout with JDK 17 and the Android SDK tools on PATH.
# GLIDE_R8 points to the Google Maven com.android.tools:r8:8.7.18 JAR.
set -eu
export TZ=UTC
: "${GLIDE_SDK:=$ANDROID_HOME/platforms/android-37/android.jar}"
: "${GLIDE_R8:?Set GLIDE_R8 to the R8 8.7.18 JAR}"
export GLIDE_SDK GLIDE_R8
echo "58366f77067207c39a17d469de7b05701d2877212a9c55201bcb0af43e59e903  $GLIDE_R8" | sha256sum -c -
aapt2 compile --dir res -o resources.zip
aapt2 link -I "$GLIDE_SDK" --manifest AndroidManifest.xml -o app.apk resources.zip
export GLIDE_KOTLIN="$PWD/build/kotlin"
sh kotlin-tools.sh "$GLIDE_KOTLIN"
sh compile.sh
