#!/usr/bin/env bash
# VOID — passive power/ADB monitor for standby/wake and reboot tests. Sends NO input to the TV.
#   scripts/powerwatch.sh <label> [max_minutes]
# Every ~1 s logs: Mac time, TCP reachability of the saved ADB port, adb state, and (when reachable)
# wakefulness + boot_completed + uptime. Exits when the TV has gone away and come back to
# Awake + boot_completed + launcher resumed and stayed so for 30 s, or after max_minutes.
set -uo pipefail
cd "$(dirname "$0")/.."
. scripts/lib.sh
label=${1:?label}; max=${2:-15}
out="reports/raw/power-$label-$(date +%Y%m%d-%H%M%S).tsv"; mkdir -p reports/raw
printf 'mac_time\tepoch_ms\ttcp\tadb\twakefulness\tboot_completed\tuptime_s\ttop_activity\n' > "$out"
echo "$out"
now_ms() { perl -MTime::HiRes=time -e 'printf "%d", time*1000'; }
seen_down=0; stable_since=0; end=$(( $(date +%s) + max*60 ))
while (( $(date +%s) < end )); do
  t=$(now_ms)
  dev=$(cat .device 2>/dev/null); host=${dev%:*}; port=${dev##*:}
  tcp=$(nc -z -G 1 "$host" "$port" >/dev/null 2>&1 && echo up || echo down)
  # Every adb call is bounded by `timeout`: adb can block indefinitely while the TV suspends or reboots.
  serial=$(timeout 8 bash -c '. scripts/lib.sh; unset ANDROID_SERIAL; void_select_device >/dev/null 2>&1 && echo "$ANDROID_SERIAL"')
  if [[ -n "$serial" ]]; then
    st=device
    info=$(ANDROID_SERIAL=$serial timeout 6 adb shell 'dumpsys power | grep -m1 mWakefulness= | cut -d= -f2; getprop sys.boot_completed; cut -d" " -f1 /proc/uptime; dumpsys activity activities | grep -m1 topResumedActivity | grep -oE "[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+"' 2>/dev/null | tr -d '\r' | paste -sd '\t' -)
  else
    st=none; info=$'\t\t\t'
  fi
  [[ -z "$info" ]] && info=$'\t\t\t'
  printf '%s\t%s\t%s\t%s\t%s\n' "$(date +%H:%M:%S)" "$t" "$tcp" "$st" "$info" >> "$out"
  if [[ $st != device || $info != Awake* ]]; then seen_down=1; stable_since=0
  elif (( seen_down )) && [[ $info == *launcherx* ]]; then
    (( stable_since == 0 )) && stable_since=$(date +%s)
    (( $(date +%s) - stable_since >= 30 )) && { echo "back and stable"; break; }
  fi
  sleep 1
done
echo "done: $out"
