#!/usr/bin/env bash
# VOID — align and sign a release APK with the dedicated key. apksigner asks for the password.
#   Standard (default): cd launcher && ./gradlew assembleStandardRelease && cd .. && scripts/sign-release.sh
#   Music edition:      cd launcher && ./gradlew assembleMusicRelease    && cd .. && scripts/sign-release.sh music
# Output (git-ignored build dir): launcher/app/build/outputs/apk/<flavor>/release/void-<versionName>-release.apk
#   (music versionName already ends in "-music", e.g. void-0.7.0-music-release.apk)
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/env.sh
ks="${VOID_KEYSTORE:-$HOME/.android/void/void-release.jks}"
bt="$ANDROID_HOME/build-tools/35.0.0"
flavor="${1:-standard}"
case "$flavor" in standard|music) ;; *) echo "Usage: $0 [standard|music]"; exit 2 ;; esac
task="assemble$(tr '[:lower:]' '[:upper:]' <<< "${flavor:0:1}")${flavor:1}Release"
rel="launcher/app/build/outputs/apk/$flavor/release"
in="$rel/app-$flavor-release-unsigned.apk"
[ -f "$ks" ] || { echo "No key at $ks — run scripts/make-release-key.sh first."; exit 1; }
[ -f "$in" ] || { echo "No $in — run ./gradlew $task in launcher/ first."; exit 1; }
ver=$("$bt/aapt2" dump badging "$in" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
out="$rel/void-$ver-release.apk"
"$bt/zipalign" -f -p 4 "$in" "$rel/aligned.apk"
echo "Signing VOID $ver — enter the VOID key password:"
"$bt/apksigner" sign --ks "$ks" --ks-key-alias void --out "$out" "$rel/aligned.apk"
rm -f "$rel/aligned.apk"
"$bt/apksigner" verify --print-certs "$out" | grep -E 'Signer #1 certificate (DN|SHA-256)'
ls -l "$out"
echo "Signed: $out"
