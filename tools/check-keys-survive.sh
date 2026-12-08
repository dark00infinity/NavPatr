#!/usr/bin/env sh
# Runs the Keystore tests on a connected phone or emulator, including the one that needs the app process
# to die between writing and reading (WP2: key wrapping survives process death).
# Build first: ./gradlew :core:crypto:assembleAndroidDeviceTest
set -eu

adb="${ANDROID_HOME:?set ANDROID_HOME}/platform-tools/adb"
apk="$(dirname "$0")/../core/crypto/build/outputs/apk/androidTest/crypto-androidTest.apk"
package=com.navpatr.core.crypto.test
runner="$package/androidx.test.runner.AndroidJUnitRunner"
tests=com.navpatr.core.crypto

run() {
    output="$("$adb" shell am instrument -w "$@" "$runner")"
    printf '%s\n' "$output"
    # am instrument exits 0 even when tests fail.
    printf '%s' "$output" | grep -q '^OK (' || { echo "FAILED" >&2; exit 1; }
}

"$adb" install -r -t "$apk" >/dev/null
trap '"$adb" uninstall "$package" >/dev/null' EXIT

run -e class "$tests.KeystoreDeviceTest"
run -e class "$tests.KeysSurviveTest#write"
"$adb" shell am force-stop "$package"
run -e class "$tests.KeysSurviveTest#readInANewProcess"
echo "PASSED: keys and wrapped secrets survived process death"
