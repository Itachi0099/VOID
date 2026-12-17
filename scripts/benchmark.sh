#!/usr/bin/env bash
# VOID — performance baseline.
#
#   scripts/benchmark.sh idle [samples] [interval_s]   PASSIVE: CPU% from /proc/stat deltas, MemAvailable,
#                                                      zram use, launcher PSS. Sends no input to the TV.
#
# Output: reports/raw/bench-<mode>-<timestamp>.tsv (git-ignored); summary (median) printed to stdout.
set -uo pipefail
cd "$(dirname "$0")/.."
. scripts/lib.sh
void_select_device || exit 1

LAUNCHER=com.google.android.apps.tv.launcherx
median() { sort -n | awk '{a[NR]=$1} END{ if(NR==0){print "n/a"} else if(NR%2){print a[(NR+1)/2]} else {print (a[NR/2]+a[NR/2+1])/2} }'; }

idle() {
  local n=${1:-6} iv=${2:-10}
  local out="reports/raw/bench-idle-$(date +%Y%m%d-%H%M%S).tsv"; mkdir -p reports/raw
  printf 'ts\tforeground\tcpu_busy_pct\tmem_avail_mb\tswap_used_mb\tlauncher_pss_mb\tlauncher_core_pss_mb\n' > "$out"
  echo "Foreground: $(adb shell dumpsys activity activities | awk '/topResumedActivity/{print $3; exit}')"
  echo "Sampling $n x ${iv}s (passive)..."
  for ((i=1;i<=n;i++)); do
    # One shell round-trip: two /proc/stat reads iv seconds apart → busy% across all CPUs.
    local cpu
    cpu=$(adb shell "head -1 /proc/stat; sleep $iv; head -1 /proc/stat" | awk '
      {idle=$5+$6; tot=0; for(i=2;i<=NF;i++) tot+=$i; if(NR==1){i0=idle;t0=tot} else {printf "%.1f", 100*(1-(idle-i0)/(tot-t0))}}')
    local mem fg lp lc
    mem=$(adb shell cat /proc/meminfo | awk '/MemAvailable/{a=$2} /SwapTotal/{st=$2} /SwapFree/{sf=$2} END{printf "%d\t%d", a/1024, (st-sf)/1024}')
    fg=$(adb shell dumpsys activity activities | awk '/topResumedActivity/{print $3; exit}')
    lp=$(adb shell dumpsys meminfo --short "$LAUNCHER" 2>/dev/null | awk '/TOTAL PSS:/{printf "%.1f",$3/1024; exit}')
    lc=$(adb shell dumpsys meminfo --short "$LAUNCHER:coreservices" 2>/dev/null | awk '/TOTAL PSS:/{printf "%.1f",$3/1024; exit}')
    printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$(date +%H:%M:%S)" "$fg" "$cpu" "$mem" "${lp:-n/a}" "${lc:-n/a}" | tee -a "$out"
  done
  echo "--- medians (n=$n)"
  for col in 3 4 5 6 7; do
    printf '%-22s %s\n' "$(head -1 "$out" | cut -f$col)" "$(tail -n +2 "$out" | cut -f$col | grep -v n/a | median)"
  done
  echo "raw: $out"
}

case "${1:-}" in
  idle) shift; idle "$@" ;;
  *) echo "usage: $0 idle [samples] [interval_s]"; exit 2 ;;
esac
