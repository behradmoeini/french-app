#!/bin/bash
# Makes sure the Android SDK pieces this project needs (platform 36, build-tools 36.0.0) are in
# $ANDROID_HOME (default /opt/android-sdk) and writes local.properties. Works on Linux and macOS
# and does nothing when the platform is already installed.
SDK="${ANDROID_HOME:-/opt/android-sdk}"
HERE="$(cd "$(dirname "$0")/.." && pwd)"
if [ ! -d "$SDK/platforms/android-36" ]; then
  MANAGER="$SDK/cmdline-tools/latest/bin/sdkmanager"
  if [ ! -x "$MANAGER" ]; then
    case "$(uname)" in Darwin) OS=mac ;; *) OS=linux ;; esac
    mkdir -p "$SDK/cmdline-tools" && TMP="$(mktemp -d)" &&
    curl -fsSL -o "$TMP/tools.zip" "https://dl.google.com/android/repository/commandlinetools-$OS-13114758_latest.zip" &&
    unzip -q "$TMP/tools.zip" -d "$TMP" && rm -rf "$SDK/cmdline-tools/latest" &&
    mv "$TMP/cmdline-tools" "$SDK/cmdline-tools/latest" && rm -rf "$TMP"
  fi
  yes | "$MANAGER" --sdk_root="$SDK" --licenses > /dev/null 2>&1
  "$MANAGER" --sdk_root="$SDK" "platform-tools" "platforms;android-36" "build-tools;36.0.0" > /dev/null 2>&1
fi
echo "sdk.dir=$SDK" > "$HERE/local.properties"
[ -d "$SDK/platforms/android-36" ] && echo "Android SDK ready in $SDK" || echo "Android SDK install failed"
