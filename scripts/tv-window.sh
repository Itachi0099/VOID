#!/usr/bin/env bash
# VOID — read-only 60 s measurement window on a device (default: first non-emulator device). Nothing is changed.
#   scripts/tv-window.sh <label> [seconds]
# Times are seconds since the window started (approximate: measured back from the gfxinfo dump).
# Prints: top activity, VOID CPU ticks (per thread), frames + inter-frame gaps (framestats), PSS / private dirty,
# system CPU, and VOID-related log lines (counts only). Raw output → reports/raw/tv-window-<label>-<ts>.txt (git-ignored).
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/env.sh
label="${1:?label}"; secs="${2:-60}"
export ANDROID_SERIAL="${ANDROID_SERIAL:-$(adb devices | awk 'NR>1 && $2=="device" && $1!~/^emulator/{print $1; exit}')}"
P=app.voidtv.launcher
out="reports/raw/tv-window-$label-$(date +%Y%m%d-%H%M%S).txt"; mkdir -p reports/raw
pid=$(adb shell pidof $P | tr -d '\r')
[ -n "$pid" ] || { echo "VOID not running"; exit 1; }
top=$(adb shell dumpsys activity activities | awk '/topResumedActivity/{print $3; exit}' | tr -d '\r')
snap() { adb shell "cat /proc/$pid/task/*/stat" | tr -d '\r' | awk '{n=$2; for(i=3;i<=NF && n !~ /\)$/;i++) n=n"_"$i; print n, $(i+11)+$(i+12)}' | sort; }
cpu() { adb shell head -1 /proc/stat | awk '{t=0; for(i=2;i<=NF;i++) t+=$i; print t, $5+$6}'; }
adb logcat -c || true
adb shell dumpsys gfxinfo $P reset >/dev/null
t0=$(snap); c0=$(cpu)
sleep "$secs"
t1=$(snap); c1=$(cpu)
fs=$(adb shell dumpsys gfxinfo $P framestats | tr -d '\r')
mem=$(adb shell dumpsys meminfo $P | tr -d '\r')
log=$(adb logcat -d -v monotonic | tr -d '\r')
{
  echo "label=$label secs=$secs top=$top"
  echo "frames: $(grep -m1 'Total frames rendered' <<<"$fs" | awk '{print $4}')"
  echo -n "frame_times_s (since start): "
  up=$(awk '/^Uptime:/{print $2/1000; exit}' <<<"$fs")
  awk -F, -v e="$up" -v n="$secs" '/^Flags,/{for(i=1;i<=NF;i++) if($i=="IntendedVsync") c=i; f=1; next} /PROFILEDATA/{f=0} f&&NF>10&&$1==0{printf "%.2f ", n-(e-$c/1e9)}' <<<"$fs"; echo
  echo -n "void_pid_log_times_s: "
  awk -v e="$up" -v n="$secs" -v pid="$pid" '$3==pid{printf "%.1f ", n-(e-$1)}' <<<"$log"; echo
  echo -n "other_events_s: "
  awk -v e="$up" -v n="$secs" '/ProcessChecker|ActivityManager|WindowManager|InputDispatcher/{printf "%.1f(%s) ", n-(e-$1), $6}' <<<"$log" | cut -c1-600; echo
  echo "ticks_total: $(join <(echo "$t0") <(echo "$t1") | awk '{s+=$3-$2} END{print s}')"
  echo "ticks_by_thread: $(join <(echo "$t0") <(echo "$t1") | awk '$3-$2>0{printf "%s=%d ", $1, $3-$2}')"
  paste <(echo "$c0") <(echo "$c1") | awk '{dt=$3-$1; di=$4-$2; printf "system_cpu: %.2f%%\n", 100*(dt-di)/dt}'
  echo "pss_kb: $(awk '/TOTAL PSS:/{print $3; exit}' <<<"$mem")  private_dirty_kb: $(awk '$1=="TOTAL" && NF>=8{print $3; exit}' <<<"$mem")"
  echo "log_lines_void: $(grep -ci 'voidtv\|VOID' <<<"$log" || true)  package_broadcasts: $(grep -cE 'PACKAGE_(ADDED|CHANGED|REPLACED|REMOVED)' <<<"$log" || true)"
} | tee "$out"
