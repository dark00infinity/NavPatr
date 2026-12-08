#!/usr/bin/env bash
# Fails if an APK is not ready for 16 KB memory pages (Build Spec §15.4).
# Usage: tools/check-16kb.sh path/to/app.apk
set -euo pipefail

apk="$1"
sdk="${ANDROID_HOME:?set ANDROID_HOME to the Android SDK folder}"
zipalign="$(ls "$sdk"/build-tools/*/zipalign* | sort -V | tail -1)"
objdump="$(ls "$sdk"/ndk/*/toolchains/llvm/prebuilt/*/bin/llvm-objdump* 2>/dev/null | sort -V | tail -1 || true)"
[ -n "$objdump" ] || objdump="$(command -v llvm-objdump || command -v objdump)"

"$zipalign" -c -P 16 4 "$apk"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
unzip -qo "$apk" -d "$work"

failed=0
while IFS= read -r -d '' library; do
  case "$library" in
    */arm64-v8a/* | */x86_64/*) ;;
    *) continue ;; # 16 KB pages exist only on 64-bit devices
  esac
  headers="$("$objdump" -p "$library")"
  if ! grep -q LOAD <<<"$headers"; then
    echo "no LOAD segment read: ${library#"$work"/}"
    failed=1
  elif grep LOAD <<<"$headers" | grep -qE 'align 2\*\*([0-9]|1[0-3])([^0-9]|$)'; then
    echo "not 16 KB aligned: ${library#"$work"/}"
    failed=1
  fi
done < <(find "$work" -name '*.so' -print0)

[ "$failed" -eq 0 ] && echo "16 KB check passed: $apk"
exit "$failed"
