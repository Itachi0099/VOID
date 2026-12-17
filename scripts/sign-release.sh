#!/usr/bin/env bash
# VOID — align and sign the release APK with the dedicated key. apksigner asks for the password.
#   cd launcher && ./gradlew assembleRelease && cd .. && scripts/sign-release.sh
# Output (git-ignored build dir): launcher/app/build/outputs/apk/release/void-<version>-release.apk
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/env.sh
ks="${VOID_KEYSTORE:-$HOME/.android/void/void-release.jks}"
bt="$ANDROID_HOME/build-tools/35.0.0"
rel=launcher/app/build/outputs/apk/release
in="$rel/app-release-unsigned.apk"
[ -f "$ks" ] || { echo "No key at $ks — run scripts/make-release-key.sh first."; exit 1; }
[ -f "$in" ] || { echo "No $in — run ./gradlew assembleRelease in launcher/ first."; exit 1; }
ver=$("$bt/aapt2" dump badging "$in" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
out="$rel/void-$ver-release.apk"
"$bt/zipalign" -f -p 4 "$in" "$rel/aligned.apk"
echo "Signing VOID $ver — enter the VOID key password:"
"$bt/apksigner" sign --ks "$ks" --ks-key-alias void --out "$out" "$rel/aligned.apk"
rm -f "$rel/aligned.apk"
"$bt/apksigner" verify --print-certs "$out" | grep -E 'Signer #1 certificate (DN|SHA-256)'
ls -l "$out"
echo "Signed: $out"
