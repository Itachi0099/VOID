# VOID — shared helpers. Source from other scripts: . "$(dirname "$0")/lib.sh"
# Picks the TV's adb serial and exports ANDROID_SERIAL.
#
# Preference order:
#   1. ANDROID_SERIAL already set by the caller
#   2. the mDNS TLS transport adb auto-connects to after pairing (survives port changes)
#   3. the ip:port saved in .device (git-ignored), connected on demand
void_select_device() {
  [[ -n "${ANDROID_SERIAL:-}" ]] && return 0
  local s
  s=$(adb devices | awk '$2=="device" && /_adb-tls-connect/ {print $1; exit}')
  # An ip:port transport already in 'device' state
  [[ -z "$s" ]] && s=$(adb devices | awk '$2=="device" && $1 ~ /:[0-9]+$/ {print $1; exit}')
  if [[ -z "$s" ]]; then
    # The TLS port changes when the TV restarts adbd: rediscover it via mDNS, then fall back to .device.
    local cand
    cand=$(adb mdns services 2>/dev/null | awk '/_adb-tls-connect/ {print $3; exit}')
    [[ -z "$cand" && -f .device ]] && cand=$(cat .device)
    if [[ -n "$cand" ]]; then
      adb devices | awk '$2=="offline"{print $1}' | while read -r o; do adb disconnect "$o" >/dev/null 2>&1; done
      adb connect "$cand" >/dev/null 2>&1; sleep 1
      s=$cand; echo "$cand" > .device
    fi
  fi
  [[ -n "$s" ]] || { echo "No TV found. Run scripts/connect.sh" >&2; return 1; }
  export ANDROID_SERIAL=$s
  [[ "$(adb get-state 2>/dev/null)" == device ]] || { echo "TV not in 'device' state ($s)" >&2; return 1; }
}
