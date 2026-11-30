#!/bin/bash
# Installs the Android SDK pieces this project needs (command-line tools, platform 36,
# build-tools 36.0.0) into $ANDROID_HOME (default /opt/android-sdk) and writes local.properties.
# Safe to run again: it does nothing when the platform is already there.
SDK="${ANDROID_HOME:-/opt/android-sdk}"
HERE="$(cd "$(dirname "$0")/.." && pwd)"
if [ ! -d "$SDK/platforms/android-36" ]; then
  mkdir -p "$SDK/cmdline-tools" && TMP="$(mktemp -d)" &&
  curl -fsSL -o "$TMP/tools.zip" https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip &&
  unzip -q "$TMP/tools.zip" -d "$TMP" && rm -rf "$SDK/cmdline-tools/latest" &&
  mv "$TMP/cmdline-tools" "$SDK/cmdline-tools/latest" && rm -rf "$TMP"
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null 2>&1
  "$SDK/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-36" "build-tools;36.0.0" > /dev/null 2>&1
fi
echo "sdk.dir=$SDK" > "$HERE/local.properties"
[ -d "$SDK/platforms/android-36" ] && echo "Android SDK ready in $SDK" || echo "Android SDK install failed"
