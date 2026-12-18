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

# Measured "home" app. Override to benchmark VOID while it is NOT the HOME app:
#   VOID_TARGET_PKG=app.voidtv.launcher VOID_TARGET_ACTIVITY=app.voidtv.launcher/.ui.home.HomeActivity
LAUNCHER=${VOID_TARGET_PKG:-com.google.android.apps.tv.launcherx}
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

# ---------------- ACTIVE modes: send key events / start and force-stop apps (no persistent changes) -------------
key()  { adb shell input keyevent "$@"; }
home() {
  if [ -n "${VOID_TARGET_ACTIVITY:-}" ]; then adb shell am start -n "$VOID_TARGET_ACTIVITY" >/dev/null
  else key KEYCODE_HOME; fi
}
ts()   { date +%Y%m%d-%H%M%S; }
fg()   { adb shell dumpsys activity activities | awk '/topResumedActivity/{print $3; exit}'; }
comp() { adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
           -c android.intent.category.LEANBACK_LAUNCHER "$1" | tail -1 | tr -d '\r'; }
# am start -W → "TotalTime WaitTime LaunchState"
amstart() { adb shell am start -W "$@" 2>&1 | tr -d '\r' | awk -F': ' '
  /^LaunchState/{s=$2} /^TotalTime/{t=$2} /^WaitTime/{w=$2} END{printf "%s\t%s\t%s", (t?t:"n/a"), (w?w:"n/a"), (s?s:"n/a")}'; }

# Home-screen frame stats while sweeping the D-pad across rows.
jank() {
  local runs=${1:-3} out="reports/raw/bench-jank-$(ts).tsv"; mkdir -p reports/raw
  printf 'run\ttotal_frames\tjanky\tjanky_pct\tp50_ms\tp90_ms\tp95_ms\tp99_ms\n' > "$out"
  for ((r=1;r<=runs;r++)); do
    # VOID keeps its drawer state between visits; start every run from a fresh launch so runs are identical.
    # force-stop also makes Android drop an enabled accessibility service of that package (VOID red button);
    # if it is enabled, close the drawer with BACK instead of force-stopping.
    if [ -n "${VOID_TARGET_ACTIVITY:-}" ]; then
      if [ -n "${VOID_BENCH_NO_STOP:-}" ] || adb shell settings get secure enabled_accessibility_services | grep -q "$LAUNCHER"; then
        key KEYCODE_BACK; sleep 0.6; key KEYCODE_BACK; sleep 0.6
      else adb shell am force-stop "$LAUNCHER"; fi
    fi
    home; sleep 6
    adb shell dumpsys gfxinfo "$LAUNCHER" reset >/dev/null
    for row in 1 2 3; do
      for i in $(seq 1 8); do key KEYCODE_DPAD_RIGHT; sleep 0.35; done
      for i in $(seq 1 8); do key KEYCODE_DPAD_LEFT;  sleep 0.35; done
      key KEYCODE_DPAD_DOWN; sleep 0.6
    done
    for row in 1 2 3; do key KEYCODE_DPAD_UP; sleep 0.6; done
    adb shell dumpsys gfxinfo "$LAUNCHER" | tr -d '\r' | awk -v r=$r '
      /Total frames rendered:/{t=$4} /Janky frames:/{j=$3; p=$4} /50th percentile:/{a=$3} /90th percentile:/{b=$3}
      /95th percentile:/{c=$3} /99th percentile:/{d=$3}
      END{gsub(/[()%ms]/,"",p); gsub(/ms/,"",a); gsub(/ms/,"",b); gsub(/ms/,"",c); gsub(/ms/,"",d);
          printf "%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n", r,t,j,p,a,b,c,d}' | tee -a "$out"
  done
  summarize "$out" 2 3 4 5 6 7 8
}

# Cold (force-stopped) and warm (backgrounded) launches of one package.
launch() {
  local pkg=$1 n=${2:-5} c out; c=$(comp "$pkg")
  out="reports/raw/bench-launch-${pkg##*.}-$(ts).tsv"; mkdir -p reports/raw
  printf 'kind\trun\ttotal_ms\twait_ms\tlaunch_state\n' > "$out"
  echo "== $pkg ($c)"
  for ((i=1;i<=n;i++)); do
    home; sleep 3; adb shell am force-stop "$pkg"; sleep 3
    printf 'cold\t%d\t%s\n' $i "$(amstart -n "$c")" | tee -a "$out"; sleep 8
  done
  for ((i=1;i<=n;i++)); do
    home; sleep 4
    printf 'warm\t%d\t%s\n' $i "$(amstart -n "$c")" | tee -a "$out"; sleep 5
  done
  home; sleep 2
  for k in cold warm; do
    printf '%s median total_ms: %s\n' $k "$(awk -v k=$k '$1==k && $3!="n/a"{print $3}' "$out" | median)"
  done
  echo "raw: $out"
}

# Time to bring the home screen back from a foreground app (am start HOME intent ≈ Home button).
returnhome() {
  local app=${1:-com.google.android.youtube.tv} n=${2:-5} c out
  c=$(comp "$app"); out="reports/raw/bench-returnhome-$(ts).tsv"
  printf 'run\ttotal_ms\twait_ms\tlaunch_state\n' > "$out"
  for ((i=1;i<=n;i++)); do
    adb shell am start -n "$c" >/dev/null; sleep 8
    printf '%d\t%s\n' $i "$(amstart -a android.intent.action.MAIN -c android.intent.category.HOME)" | tee -a "$out"; sleep 4
  done
  printf 'median total_ms: %s\n' "$(tail -n +2 "$out" | cut -f2 | grep -v n/a | median)"
}

# Alternate Spotify ↔ YouTube; record launch state and whether the other app's process survived.
switch() {
  local n=${1:-4} a=com.spotify.tv.android b=com.google.android.youtube.tv ca cb out
  ca=$(comp $a); cb=$(comp $b); out="reports/raw/bench-switch-$(ts).tsv"
  printf 'step\tto\ttotal_ms\twait_ms\tlaunch_state\tother_alive\tmem_avail_mb\n' > "$out"
  for ((i=1;i<=n;i++)); do
    for t in a b; do
      local tc to other; [[ $t == a ]] && { tc=$ca; to=$a; other=$b; } || { tc=$cb; to=$b; other=$a; }
      local r; r=$(amstart -n "$tc"); sleep 8
      local alive; alive=$(adb shell pidof "$other" >/dev/null && echo yes || echo no)
      local mem; mem=$(adb shell cat /proc/meminfo | awk '/MemAvailable/{print int($2/1024)}')
      printf '%d\t%s\t%s\t%s\t%s\n' $i "${to##*.}" "$r" "$alive" "$mem" | tee -a "$out"
    done
  done
  home
  echo "raw: $out"
}

summarize() { # summarize <file> <cols...> — medians of numeric columns
  local f=$1; shift; echo "--- medians"
  for col in "$@"; do printf '%-14s %s\n' "$(head -1 "$f" | cut -f$col)" "$(tail -n +2 "$f" | cut -f$col | grep -E '^[0-9.]+$' | median)"; done
  echo "raw: $f"
}

case "${1:-}" in
  idle)       shift; idle "$@" ;;
  home-idle)  shift; home; sleep 15; idle "$@" ;;
  jank)       shift; jank "$@" ;;
  launch)     shift; launch "$@" ;;
  returnhome) shift; returnhome "$@" ;;
  switch)     shift; switch "$@" ;;
  *) cat <<EOF
usage: $0 <mode>
  idle [n] [s]            passive sampler (no input)
  home-idle [n] [s]       press Home, then passive sampler        (ACTIVE)
  jank [runs]             launcher frame stats during D-pad sweep  (ACTIVE)
  launch <pkg> [n]        n cold + n warm launches                 (ACTIVE: force-stops pkg)
  returnhome [pkg] [n]    app → Home intent timing                 (ACTIVE)
  switch [n]              Spotify <-> YouTube retention            (ACTIVE)
EOF
     exit 2 ;;
esac
