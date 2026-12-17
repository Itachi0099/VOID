#!/usr/bin/env bash
# VOID — create the dedicated release signing key. Run ONCE, by the owner, in a terminal.
# keytool asks for the password; it is never stored anywhere by VOID's scripts.
# The key lives outside the repository. BACK IT UP: without it, updates to an installed VOID need an uninstall.
set -euo pipefail
. "$(dirname "$0")/env.sh"
dir="$HOME/.android/void"
ks="$dir/void-release.jks"
if [ -e "$ks" ]; then echo "Key already exists: $ks — not overwriting."; exit 1; fi
mkdir -p "$dir"; chmod 700 "$dir"
echo "Creating VOID release key at $ks"
echo "Choose a strong password (min 6 chars) and keep it in your password manager."
keytool -genkeypair -keystore "$ks" -storetype PKCS12 -alias void \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=VOID"
chmod 600 "$ks"
echo "Done. Back up $ks (and its password) somewhere safe, e.g. your password manager or an encrypted drive."
