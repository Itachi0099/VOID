#!/usr/bin/env bash
# VOID — Atmosphere / Now Playing benchmark (v0.8.0). EMULATOR by default; ANDROID_SERIAL is REQUIRED (never auto-picked).
#
#   ANDROID_SERIAL=emulator-5554 scripts/bench-atmosphere.sh <scenario> [N]
#
# Scenarios
#   home-idle     VOID Home, nothing else: frames, per-thread CPU ticks, PSS over DUR seconds
#   scene         The Now Playing activity (ACT_NP) with EXTRAS, measured over DUR seconds. Use it for:
#                   animating : media session PLAYING and scene animating      (LABEL=now-playing-animating)
#                   paused    : media session PAUSED / static                  (LABEL=now-playing-paused)
#                 Put the synthetic media session in the wanted state first (instrumented harness or PRE_CMD).
#   enter-exit [N]  Enter and leave the scene N times (default 10) in ONE process: PSS / Activities / Views before and after,
#                   plus the FLAG_KEEP_SCREEN_ON line of the VOID window after each exit (must be absent).
#   background    Scene -> another app: VOID CPU ticks over DUR must be ~0 (rendering stopped)
#   all           home-idle, scene, enter-exit, background
#
# Metrics: dumpsys gfxinfo (frames, janky %, percentiles), /proc/<pid>/task/*/stat ticks (1 tick = 10 ms) total and top-4 threads,
# dumpsys meminfo TOTAL PSS plus Java/Native/Graphics. Output: reports/raw/bench-atmosphere-<scenario>-<ts>.tsv (git-ignored).
# Every number is "measured on <device>"; emulator = software GPU, so compare scenarios, do not quote absolutes as TV numbers.
#
# Env: ACT_HOME=.ui.home.HomeActivity  ACT_NP=.ui.atmosphere.NowPlayingActivity  EXTRAS="" (am start extras, e.g. "--ez x true")
#      DUR=30  SETTLE=6  LABEL=<text>  PRE_CMD="<adb args run before each scenario>"  STREAM_PKG=com.google.android.youtube.tv
#      BENCH_ALLOW_PHYSICAL=1 required if the serial is not an emulator (the script force-stops VOID and sends input). Only with
#      the owner's approval; it does not install, grant or change settings.
set -uo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${ANDROID_SERIAL:-}" ]]; then
  echo "ANDROID_SERIAL is not set. Refusing to run: this script force-stops apps and sends input." >&2; exit 2
fi
export ANDROID_SERIAL
if [[ "$ANDROID_SERIAL" != emulator-* && "${BENCH_ALLOW_PHYSICAL:-}" != 1 ]]; then
  echo "$ANDROID_SERIAL is not an emulator. Set BENCH_ALLOW_PHYSICAL=1 only with the owner's approval." >&2; exit 2
fi
[[ "$(adb get-state 2>/dev/null)" == device ]] || { echo "device $ANDROID_SERIAL not in 'device' state" >&2; exit 2; }

PKG=app.voidtv.launcher
HOME_C=$PKG/${ACT_HOME:-.ui.home.HomeActivity}
NP_C=$PKG/${ACT_NP:-.ui.atmosphere.NowPlayingActivity}
DUR=${DUR:-30}; SETTLE=${SETTLE:-6}; LABEL=${LABEL:-scene}
STREAM=${STREAM_PKG:-com.google.android.youtube.tv}
TS=$(date +%Y%m%d-%H%M%S); mkdir -p reports/raw

pid()    { adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' | awk '{print $1}'; }
ticks()  { adb shell cat "/proc/$1/stat" 2>/dev/null | tr -d '\r' | sed 's/.*) //' | awk '{print $12+$13}'; }
mem()    { adb shell dumpsys meminfo "$PKG" 2>/dev/null | tr -d '\r'; }
pss_kb() { mem | awk '/TOTAL PSS:/{print $3; exit}'; }
mem_parts() { mem | awk '/Java Heap:/{j=$3} /Native Heap:/{n=$3} /Graphics:/{g=$2} END{printf "%s\t%s\t%s",(j==""?"n/a":j),(n==""?"n/a":n),(g==""?"n/a":g)}'; }
objs()   { mem | awk '/Activities:/{a=$NF} /^ *Views: /{v=$2} END{print (a==""?"n/a":a) "\t" (v==""?"n/a":v)}'; }
gfx_reset() { adb shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1; }
gfx() {
  adb shell dumpsys gfxinfo "$PKG" 2>/dev/null | tr -d '\r' | awk '
    /Total frames rendered:/{t=$4} /Janky frames:/{p=$4} /^50th percentile:/{a=$3} /^90th percentile:/{b=$3} /^99th percentile:/{d=$3}
    END{gsub(/[()%]/,"",p); gsub(/ms/,"",a); gsub(/ms/,"",b); gsub(/ms/,"",d);
        printf "%s\t%s\t%s\t%s\t%s",(t==""?"n/a":t),(p==""?"n/a":p),(a==""?"n/a":a),(b==""?"n/a":b),(d==""?"n/a":d)}'; }
top_act() { adb shell dumpsys activity activities 2>/dev/null | awk '/topResumedActivity/{print $3; exit}' | tr -d '\r'; }
threads_ticks() {
  adb shell 'for t in /proc/'"$1"'/task/*; do echo "$(cat $t/comm | tr " " _) $(sed "s/.*) //" $t/stat | cut -d" " -f12,13)"; done' 2>/dev/null | tr -d '\r' |
    awk '{print $1" "($2+$3)}' | sort -k2 -n -r | head -4 | awk '{print $1":"$2}' | paste -sd, -; }
keep_on_flag() { # FLAG_KEEP_SCREEN_ON of VOID's current window: "on" / "off" (read-only dumpsys)
  adb shell dumpsys window windows 2>/dev/null | tr -d '\r' | awk -v p="$PKG" '
    /^ *Window #/{w=($0 ~ p)} w && /(fl=|flags=).*KEEP_SCREEN_ON/{f=1} END{print f?"on":"off"}'; }
run_pre() { [[ -n "${PRE_CMD:-}" ]] && adb $PRE_CMD >/dev/null 2>&1; true; }
start_act() { adb shell am start -W -n "$1" ${EXTRAS:-} >/dev/null 2>&1; }

HDR='scenario\ttop_activity\tpss_kb_start\tpss_kb_end\tjava_kb\tnative_kb\tgfx_kb\tcpu_ticks\twindow_s\tpid_before\tpid_after\tframes\tjanky_pct\tp50_ms\tp90_ms\tp99_ms\ttop_threads\tkeep_screen_on'
measure() { # measure <label>
  local label=$1 p0 p1 t0 t1 pss0 pss1; p0=$(pid)
  [[ -n "$p0" ]] || { echo "$label: VOID not running" >&2; return 1; }
  pss0=$(pss_kb); gfx_reset; t0=$(ticks "$p0"); local th0; th0=$(threads_ticks "$p0")
  sleep "$DUR"
  t1=$(ticks "$p0"); p1=$(pid); pss1=$(pss_kb)
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$label" "$(top_act)" "$pss0" "$pss1" "$(mem_parts)" "$((${t1:-0}-${t0:-0}))" \
    "$DUR" "$p0" "${p1:-gone}" "$(gfx)" "$(threads_ticks "${p1:-$p0}")" "$(keep_on_flag)"
}
fresh() { adb shell am force-stop "$PKG"; sleep 1; "$@"; sleep "$SETTLE"; }

sc_home() { local o="reports/raw/bench-atmosphere-home-idle-$TS.tsv"; printf "$HDR\n" > "$o"
  run_pre; fresh start_act "$HOME_C"; measure home-idle | tee -a "$o"; echo "raw: $o"; }
sc_scene() { local o="reports/raw/bench-atmosphere-scene-$TS.tsv"; printf "$HDR\n" > "$o"
  run_pre; adb shell am force-stop "$PKG"; sleep 1; start_act "$HOME_C"; sleep 3; start_act "$NP_C"; sleep "$SETTLE"
  measure "$LABEL" | tee -a "$o"; echo "raw: $o"; }
sc_enter_exit() {
  local n=${1:-10} o="reports/raw/bench-atmosphere-enter-exit-$TS.tsv"
  printf 'iter\tpid\tpss_kb\tactivities\tviews\tkeep_screen_on_after_exit\n' > "$o"
  run_pre; fresh start_act "$HOME_C"
  printf 'base\t%s\t%s\t%s\t%s\t%s\n' "$(pid)" "$(pss_kb)" "$(objs)" "$(keep_on_flag)" | tee -a "$o"
  for ((i=1;i<=n;i++)); do
    start_act "$NP_C"; sleep 3
    adb shell input keyevent KEYCODE_BACK; sleep 2        # BACK returns to VOID Home
    printf '%d\t%s\t%s\t%s\t%s\n' "$i" "$(pid)" "$(pss_kb)" "$(objs)" "$(keep_on_flag)" | tee -a "$o"
  done
  tail -n +2 "$o" | awk -F'\t' '$1=="base"{b=$3} $1!="base"{l=$3; if($4>mx)mx=$4; if($6=="on")bad++} END{printf "PSS base=%d KB last=%d KB drift=%+d KB; max Activities=%d; exits with KEEP_SCREEN_ON still set=%d (expect 0)\n", b,l,l-b,mx,bad}'
  echo "raw: $o"
}
sc_background() { local o="reports/raw/bench-atmosphere-background-$TS.tsv"; printf "$HDR\n" > "$o"
  local other; other=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER "$STREAM" | tail -1 | tr -d '\r')
  [[ "$other" == */* ]] || other=com.android.settings/.Settings
  run_pre; adb shell am force-stop "$PKG"; sleep 1; start_act "$NP_C"; sleep "$SETTLE"
  adb shell am start -n "$other" >/dev/null 2>&1; sleep "$SETTLE"
  [[ "$(top_act)" == *"$PKG"* ]] && echo "WARN: VOID still in front; not a background measurement" >&2
  measure "$LABEL-background" | tee -a "$o"; echo "raw: $o (cpu_ticks should be ~0)"; }

case "${1:-}" in
  home-idle)  sc_home ;;
  scene)      sc_scene ;;
  enter-exit) shift; sc_enter_exit "$@" ;;
  background) sc_background ;;
  all)        sc_home; sc_scene; sc_enter_exit 10; sc_background ;;
  *) sed -n '2,24p' "$0"; exit 1 ;;
esac
