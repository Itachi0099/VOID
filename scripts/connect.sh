#!/usr/bin/env bash
# VOID — connect to the TV over Wi-Fi ADB. Changes nothing on the TV.
#
#   scripts/connect.sh pair <ip>:<pair-port> <6-digit-code>   # Android 11+ "Wireless debugging" pairing
#   scripts/connect.sh connect <ip>:<port>                    # connect (saves target to .device)
#   scripts/connect.sh                                        # reconnect to saved target
#   scripts/connect.sh discover                               # list mDNS-advertised ADB services
#   scripts/connect.sh check                                  # identity + read-only shell test
set -euo pipefail
cd "$(dirname "$0")/.."
DEVICE_FILE=.device   # git-ignored

cmd=${1:-reconnect}
case "$cmd" in
  pair)
    [[ $# -eq 3 ]] || { echo "usage: $0 pair <ip:pairport> <code>"; exit 2; }
    adb pair "$2" "$3"
    ;;
  connect)
    [[ $# -eq 2 ]] || { echo "usage: $0 connect <ip:port>"; exit 2; }
    adb connect "$2"
    echo "$2" > "$DEVICE_FILE"
    ;;
  reconnect)
    [[ -f $DEVICE_FILE ]] || { echo "No saved target. Use: $0 connect <ip:port>"; exit 1; }
    adb connect "$(cat "$DEVICE_FILE")"
    ;;
  discover)
    adb mdns check
    adb mdns services
    ;;
  check)
    target=$(cat "$DEVICE_FILE" 2>/dev/null || true)
    export ANDROID_SERIAL=${ANDROID_SERIAL:-$target}
    echo "state:   $(adb get-state 2>&1)"
    for p in ro.product.manufacturer ro.product.brand ro.product.model ro.product.device \
             ro.build.version.release ro.build.version.sdk ro.build.characteristics; do
      printf '%-28s %s\n' "$p" "$(adb shell getprop "$p" | tr -d '\r')"
    done
    echo "shell:   $(adb shell 'id -u; echo ok' | tr '\n' ' ')"
    ;;
  *) echo "unknown command: $cmd"; exit 2 ;;
esac
