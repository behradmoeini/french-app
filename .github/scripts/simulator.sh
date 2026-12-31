#!/usr/bin/env bash
# Run in code/iosApp: starts the app in a simulator, takes two screenshots, fails if it crashed.
set -euo pipefail
S="$GITHUB_WORKSPACE/ios-screens"; mkdir -p "$S"
DEVICE=$(xcrun simctl list devices available -j | python3 -c "import sys,json; d=json.load(sys.stdin)['devices']; print(next(x['udid'] for k in sorted(d, reverse=True) if 'iOS' in k for x in d[k] if x['name'].startswith('iPhone')))")
trap 'xcrun simctl spawn "$DEVICE" log show --last 2m --predicate "process == \"CapTef\"" --style compact || true' ERR
xcrun simctl boot "$DEVICE"
xcrun simctl bootstatus "$DEVICE" -b
xcrun simctl install "$DEVICE" build/sim/Build/Products/Debug-iphonesimulator/CapTef.app
xcrun simctl launch "$DEVICE" app.captef
sleep 20
xcrun simctl io "$DEVICE" screenshot "$S/1-onboarding.png"
xcrun simctl terminate "$DEVICE" app.captef || true
xcrun simctl launch "$DEVICE" app.captef -demo
sleep 15
xcrun simctl io "$DEVICE" screenshot "$S/2-home.png"
# The app must still be running: a crash at start-up fails the job.
xcrun simctl spawn "$DEVICE" launchctl list > "$RUNNER_TEMP/running"
grep -q app.captef "$RUNNER_TEMP/running"
