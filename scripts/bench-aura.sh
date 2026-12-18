#!/usr/bin/env bash
# VOID — Aura / lifecycle benchmark (v0.7.0). Device-agnostic; uses ANDROID_SERIAL (REQUIRED, never auto-picked).
#
#   ANDROID_SERIAL=emulator-5554 scripts/bench-aura.sh <scenario> [args]
#
# Scenarios
#   aura-off                 Aura disabled (baseline; works on any build)
#   aura-static              Aura on + reduced motion (needs an Aura build)
#   aura-animated            Aura on, animated, forced via the debug preview extra (needs an Aura build)
#   backgrounded             VOID behind another app: VOID CPU ticks must be ~0 (AURA_BG=on to run it with Aura active first)
#   return-after-streaming   VOID -> streaming app (default YouTube) -> VOID; time + pid before/after (TRIM=none|BACKGROUND|RUNNING_LOW,
#                            or KILL=1 to simulate an LMK kill of the cached VOID process)
#   toggle-loop [N]          N recreate/preview on-off cycles in ONE process; PSS + Activities/Views drift (leak check)
#   fps-compare              Wave/60% preview at FPS_LIST (default "15 20") x REPS (default 2), interleaved: CPU ticks, frames, PSS, top threads
#   all                      aura-off, backgrounded, return-after-streaming, toggle-loop (+ Aura scenarios when supported)
#
# Metrics: PSS (dumpsys meminfo), gfxinfo percentiles, VOID own CPU ticks (/proc/<pid>/stat utime+stime, 1 tick = 10 ms)
# over DUR seconds, pid before/after. Output: reports/raw/bench-aura-<scenario>-<ts>.tsv (git-ignored).
#
# Env: DUR=60 (CPU window, s)  SETTLE=8  PKG=app.voidtv.launcher  STREAM_PKG=com.google.android.youtube.tv
#      N=5 (repeats for return-*)  SWEEP=1 (D-pad sweep while measuring frames)  PALETTE=<PaletteName> (preview)
#      BENCH_ALLOW_PHYSICAL=1 (required if the serial is not an emulator: scenarios send input, force-stop and write prefs).
# Aura prefs (debug builds only, via run-as): aura.v1 aura_mode.v1 aura_intensity.v1 aura_speed.v1 aura_reduced_motion.v1
set -uo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${ANDROID_SERIAL:-}" ]]; then
  echo "ANDROID_SERIAL is not set. Refusing to run: this script sends input and force-stops apps." >&2
  echo "Example: ANDROID_SERIAL=emulator-5554 $0 aura-off" >&2
  exit 2
fi
export ANDROID_SERIAL
if [[ "$ANDROID_SERIAL" != emulator-* && "${BENCH_ALLOW_PHYSICAL:-}" != 1 ]]; then
  echo "$ANDROID_SERIAL is not an emulator. Set BENCH_ALLOW_PHYSICAL=1 only with the owner's approval." >&2
  exit 2
fi
[[ "$(adb get-state 2>/dev/null)" == device ]] || { echo "device $ANDROID_SERIAL not in 'device' state" >&2; exit 2; }

PKG=${PKG:-app.voidtv.launcher}
ACT=$PKG/.ui.home.HomeActivity
STREAM=${STREAM_PKG:-com.google.android.youtube.tv}
DUR=${DUR:-60}; SETTLE=${SETTLE:-8}; N=${N:-5}; PALETTE=${PALETTE:-Sunset}
TMPDIR=${TMPDIR:-/tmp}
TS=$(date +%Y%m%d-%H%M%S); mkdir -p reports/raw

median() { sort -n | awk '{a[NR]=$1} END{ if(NR==0){print "n/a"} else if(NR%2){print a[(NR+1)/2]} else {print (a[NR/2]+a[NR/2+1])/2} }'; }
pid()    { adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' | awk '{print $1}'; }
ticks()  { # utime+stime of $1 (pid); comm may contain spaces, so cut after the last ')'
  adb shell cat "/proc/$1/stat" 2>/dev/null | tr -d '\r' | sed 's/.*) //' | awk '{print $12+$13}'; }
pss_kb() { adb shell dumpsys meminfo "$PKG" 2>/dev/null | tr -d '\r' | awk '/TOTAL PSS:/{print $3; exit}'; }
objs()   { adb shell dumpsys meminfo "$PKG" 2>/dev/null | tr -d '\r' | awk '/^ *AppContexts:.*Activities:/{a=$NF} /^ *Views: /{v=$2} END{print (a==""?"n/a":a) "\t" (v==""?"n/a":v)}'; }
gfx_reset() { adb shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1; }
gfx() { # total janky% p50 p90 p95 p99
  adb shell dumpsys gfxinfo "$PKG" 2>/dev/null | tr -d '\r' | awk '
    /Total frames rendered:/{t=$4} /Janky frames:/{p=$4} /^50th percentile:/{a=$3} /^90th percentile:/{b=$3}
    /^95th percentile:/{c=$3} /^99th percentile:/{d=$3}
    END{gsub(/[()%]/,"",p); gsub(/ms/,"",a); gsub(/ms/,"",b); gsub(/ms/,"",c); gsub(/ms/,"",d);
        printf "%s\t%s\t%s\t%s\t%s\t%s", (t==""?"n/a":t),(p==""?"n/a":p),(a==""?"n/a":a),(b==""?"n/a":b),(c==""?"n/a":c),(d==""?"n/a":d)}'; }
top_act() { adb shell dumpsys activity activities 2>/dev/null | awk '/topResumedActivity/{print $3; exit}'; }
comp()  { adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
            -c android.intent.category.LEANBACK_LAUNCHER "$1" | tail -1 | tr -d '\r'; }
amstart() { adb shell am start -W "$@" 2>&1 | tr -d '\r' | awk -F': ' '
  /^TotalTime/{t=$2} /^WaitTime/{w=$2} /^LaunchState/{s=$2} END{printf "%s\t%s\t%s", (t?t:"n/a"),(w?w:"n/a"),(s?s:"n/a")}'; }
key() { adb shell input keyevent "$@"; }

# ---------------------------------------------------------------- Aura capability + prefs
debuggable() { adb shell run-as "$PKG" true >/dev/null 2>&1; }
has_aura() { # does the installed build know the Aura prefs? (string constant is present in classes*.dex)
  local apk; apk=$(adb shell pm path "$PKG" | head -1 | sed 's/package://' | tr -d '\r')
  local tmp="$TMPDIR/void-bench-$$.apk"
  adb pull "$apk" "$tmp" >/dev/null 2>&1 || return 1
  local n; n=$(unzip -p "$tmp" 'classes*.dex' 2>/dev/null | grep -ac 'aura_mode.v1')   # no -q: avoids SIGPIPE under pipefail
  rm -f "$tmp"; [[ "${n:-0}" -gt 0 ]]
}
# set_prefs key=value ... : read-modify-write void_prefs.xml (app must be stopped; debug build). Keeps other entries.
set_prefs() {
  local f="$TMPDIR/void_prefs-$$.xml"
  adb exec-out run-as "$PKG" cat shared_prefs/void_prefs.xml 2>/dev/null > "$f.in" || true
  python3 -I - "$f.in" "$f" "$@" <<'PY'
import sys, xml.etree.ElementTree as ET
src, dst, *kv = sys.argv[1:]
try: root = ET.parse(src).getroot()
except Exception: root = ET.Element("map")
cur = {e.get("name"): e for e in root if e.tag == "string"}
for item in kv:
    k, v = item.split("=", 1)
    if v == "": # delete
        if k in cur: root.remove(cur.pop(k))
        continue
    e = cur.get(k)
    if e is None: e = ET.SubElement(root, "string", name=k); cur[k] = e
    e.text = v
open(dst, "w", encoding="utf-8").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n" + ET.tostring(root, encoding="unicode") + "\n")
PY
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/void_prefs.xml'" < "$f"
  rm -f "$f" "$f.in"
}
aura_prefs() { # aura_prefs on|off [reduced]
  local on=false red=false; [[ $1 == on ]] && on=true; [[ ${2:-} == reduced ]] && red=true
  set_prefs "aura.v1=$on" "aura_reduced_motion.v1=$red" "aura_mode.v1=AURA" "aura_intensity.v1=60" "aura_speed.v1=100"
}
need_debug() { debuggable || { echo "SKIP $1: build is not debuggable (run-as unavailable); install the debug APK" >&2; return 1; }; }
need_aura()  { need_debug "$1" || return 1; has_aura || { echo "SKIP $1: installed build has no Aura prefs" >&2; return 1; }; }

launch_fresh() { # launch_fresh [extra am args...] — cold start from a stopped process
  adb shell am force-stop "$PKG"; sleep 1
  amstart -n "$ACT" "$@" >/dev/null; sleep "$SETTLE"
}
sweep() { for i in 1 2 3 4 5 6; do key KEYCODE_DPAD_RIGHT; sleep 0.35; done; for i in 1 2 3 4 5 6; do key KEYCODE_DPAD_LEFT; sleep 0.35; done; }

# measure_window <label> : PSS, gfx and CPU ticks over DUR for the current foreground state
measure_window() {
  local label=$1 p0 p1 t0 t1 pss0 pss1; p0=$(pid)
  [[ -n "$p0" ]] || { echo "$label: VOID not running" >&2; return 1; }
  pss0=$(pss_kb); gfx_reset; t0=$(ticks "$p0")
  if [[ "${SWEEP:-}" == 1 ]]; then local end=$((SECONDS+DUR)); while ((SECONDS<end)); do sweep; done
  else sleep "$DUR"; fi
  t1=$(ticks "$p0"); p1=$(pid); pss1=$(pss_kb)
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$label" "$(top_act)" "$pss0" "$pss1" "$((${t1:-0}-${t0:-0}))" "$DUR" "$p0" "${p1:-gone}" "$(gfx)"
}
HDR_WINDOW='scenario\ttop_activity\tpss_kb_start\tpss_kb_end\tcpu_ticks\twindow_s\tpid_before\tpid_after\tframes\tjanky_pct\tp50_ms\tp90_ms\tp95_ms\tp99_ms'

run_window_scenario() { # name  prep-function
  local name=$1 out="reports/raw/bench-aura-$1-$TS.tsv"
  printf "$HDR_WINDOW\n" > "$out"
  eval "$2" && measure_window "$name" | tee -a "$out"
  echo "raw: $out"
}

sc_aura_off() {
  if debuggable && has_aura; then adb shell am force-stop "$PKG"; aura_prefs off; fi
  run_window_scenario aura-off 'launch_fresh'
}
sc_aura_static() {
  need_aura aura-static || return 0
  adb shell am force-stop "$PKG"; aura_prefs on reduced
  run_window_scenario aura-static 'launch_fresh --es void.aura.preview '"$PALETTE"
}
sc_aura_animated() {
  need_aura aura-animated || return 0
  adb shell am force-stop "$PKG"; aura_prefs on
  run_window_scenario aura-animated 'launch_fresh --es void.aura.preview '"$PALETTE"
}
sc_backgrounded() {
  local out="reports/raw/bench-aura-backgrounded-$TS.tsv" sc=$(comp "$STREAM")
  printf "$HDR_WINDOW\n" > "$out"
  local variants=(off); [[ "${AURA_BG:-}" == on ]] && need_aura backgrounded-aura && variants=(on)
  for v in "${variants[@]}"; do
    if [[ $v == on ]]; then adb shell am force-stop "$PKG"; aura_prefs on; launch_fresh --es void.aura.preview "$PALETTE"
    else launch_fresh; fi
    adb shell am start -n "$sc" >/dev/null; sleep "$SETTLE"
    local fg; fg=$(top_act)
    [[ "$fg" == *"$PKG"* ]] && echo "WARN: VOID is still in front; result is not a background measurement" >&2
    measure_window "backgrounded-aura-$v" | tee -a "$out"
  done
  adb shell am start -n "$ACT" >/dev/null
  echo "raw: $out"
}
sc_return() {
  local out="reports/raw/bench-aura-return-$TS.tsv" sc=$(comp "$STREAM") trim=${TRIM:-none}
  printf 'run\ttotal_ms\twait_ms\tlaunch_state\tpid_before\tpid_after\trecreated\ttrim\tkill\tpss_kb_after\n' > "$out"
  launch_fresh
  for ((i=1;i<=N;i++)); do
    local before after r
    before=$(pid); adb shell am start -n "$sc" >/dev/null; sleep "$SETTLE"
    [[ "$trim" != none ]] && { adb shell am send-trim-memory "$PKG" "$trim" >/dev/null 2>&1; sleep 2; }
    [[ "${KILL:-}" == 1 ]] && { adb shell am kill "$PKG" >/dev/null 2>&1; sleep 1; }
    r=$(amstart -n "$ACT"); sleep 3; after=$(pid)
    local rec=no; [[ "$before" != "$after" ]] && rec=yes
    printf '%d\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' $i "$r" "${before:-none}" "${after:-none}" "$rec" "$trim" "${KILL:-0}" "$(pss_kb)" | tee -a "$out"
  done
  printf 'median total_ms: %s  (recreated runs: %s/%s)\n' "$(tail -n +2 "$out" | cut -f2 | grep -E '^[0-9]+$' | median)" \
    "$(tail -n +2 "$out" | awk -F'\t' '$7=="yes"' | wc -l | tr -d ' ')" "$N"
  echo "raw: $out"
}
sc_toggle() {
  local n=${1:-20} out="reports/raw/bench-aura-toggle-$TS.tsv" aura=0 sc=$(comp "$STREAM")
  printf 'iter\tmode\tpid\tpss_kb\tactivities\tviews\n' > "$out"
  if debuggable && has_aura; then aura=1; adb shell am force-stop "$PKG"; aura_prefs on; fi
  launch_fresh $([[ $aura == 1 ]] && echo --es void.aura.preview "$PALETTE")
  for ((i=1;i<=n;i++)); do
    # Every cycle: VOID to the background (Aura must stop), then back. Odd cycles deliver a preview via onNewIntent
    # (singleTask); every 4th cycle also finishes the activity (BACK) and starts a new instance in the SAME process.
    adb shell am start -n "$sc" >/dev/null; sleep 2
    local m=plain; [[ $aura == 1 && $((i%2)) == 1 ]] && m=preview
    adb shell am start -n "$ACT" $([[ $m == preview ]] && echo --es void.aura.preview "$PALETTE") >/dev/null; sleep 3
    if (( i % 4 == 0 )); then key KEYCODE_BACK; sleep 2; adb shell am start -n "$ACT" >/dev/null; sleep 3; m="$m+recreate"; fi
    printf '%d\t%s\t%s\t%s\t%s\n' $i "$m" "$(pid)" "$(pss_kb)" "$(objs)" | tee -a "$out"
  done
  tail -n +2 "$out" | awk -F'\t' -v n=$n '
    NR==1{f=$4} {l=$4; if($5>mx)mx=$5} END{printf "PSS first=%d KB last=%d KB drift=%+d KB over %d cycles; max Activities=%d (expect 1)\n", f,l,l-f,n,mx}'
  echo "raw: $out"
}

# threads_ticks <pid> : "comm:ticks" for the 4 busiest threads (utime+stime from /proc/<pid>/task/*/stat)
threads_ticks() {
  adb shell 'for t in /proc/'"$1"'/task/*; do echo "$(cat $t/comm | tr " " _) $(sed "s/.*) //" $t/stat | cut -d" " -f12,13)"; done' 2>/dev/null | tr -d '\r' |
    awk '{print $1" "($2+$3)}' | sort -k2 -n -r | head -4 | awk '{print $1":"$2}' | paste -sd, -
}
# fps-compare: Wave, 60% intensity, preview forced; interleaved FPS_LIST (default "15 20") x REPS (default 2). Debug build + Aura build.
sc_fps_compare() {
  need_aura fps-compare || return 0
  local out="reports/raw/bench-aura-fps-compare-$TS.tsv" reps=${REPS:-2} list=${FPS_LIST:-15 20}
  printf 'fps\trep\tcpu_ticks\twindow_s\tframes\tframes_per_s\tpss_kb_start\tpss_kb_end\tpid\ttop_threads\n' > "$out"
  for ((r=1;r<=reps;r++)); do
    for f in $list; do
      adb shell am force-stop "$PKG"; set_prefs aura.v1=true aura_mode.v1=WAVE aura_intensity.v1=60 aura_speed.v1=100 \
        aura_reduced_motion.v1=false "aura_fps.v1=$f"
      launch_fresh --es void.aura.preview "$PALETTE"
      local p=$(pid) t0 t1 pss0 pss1 th0 fr
      [[ -n "$p" ]] || { echo "fps $f: VOID not running" >&2; continue; }
      pss0=$(pss_kb); gfx_reset; t0=$(ticks "$p"); sleep "$DUR"; t1=$(ticks "$p"); pss1=$(pss_kb)
      fr=$(gfx | cut -f1); th0=$(threads_ticks "$p")
      printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$f" "$r" "$((${t1:-0}-${t0:-0}))" "$DUR" "$fr" \
        "$(awk -v n="$fr" -v d="$DUR" 'BEGIN{printf "%.2f", n/d}')" "$pss0" "$pss1" "$p" "$th0" | tee -a "$out"
    done
  done
  echo "medians by fps (cpu_ticks / frames):"
  for f in $list; do
    printf '  %s fps: ticks=%s frames=%s\n' "$f" "$(awk -F'\t' -v f=$f 'NR>1&&$1==f{print $3}' "$out" | median)" \
      "$(awk -F'\t' -v f=$f 'NR>1&&$1==f{print $5}' "$out" | median)"
  done
  adb shell am force-stop "$PKG"
  echo "raw: $out  (label results: measured on <device>; emulator = software GPU)"
}

case "${1:-}" in
  aura-off)               sc_aura_off ;;
  aura-static)            sc_aura_static ;;
  aura-animated)          sc_aura_animated ;;
  backgrounded)           sc_backgrounded ;;
  return-after-streaming) sc_return ;;
  toggle-loop)            shift; sc_toggle "$@" ;;
  fps-compare)            sc_fps_compare ;;
  all)  sc_aura_off; sc_backgrounded; sc_return; sc_toggle 20
        if debuggable && has_aura; then sc_aura_static; sc_aura_animated; AURA_BG=on sc_backgrounded; fi ;;
  *) sed -n '2,26p' "$0"; exit 1 ;;
esac
