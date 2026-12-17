#!/usr/bin/env bash
# VOID — Phase 1 read-only audit. Every command here only READS device state.
# Output: reports/raw/<timestamp>/  (git-ignored: contains serials/MACs/accounts — redact before sharing)
set -uo pipefail
cd "$(dirname "$0")/.."
target=$(cat .device 2>/dev/null || true)
export ANDROID_SERIAL=${ANDROID_SERIAL:-$target}
[[ "$(adb get-state 2>/dev/null)" == device ]] || { echo "TV not connected (run scripts/connect.sh)"; exit 1; }

out="reports/raw/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$out"
run() { # run <file> <shell command...>
  local f=$1; shift
  { echo "# adb shell $*"; adb shell "$@" 2>&1; } > "$out/$f.txt"
  printf '  %-28s %6s lines\n' "$f" "$(wc -l < "$out/$f.txt" | tr -d ' ')"
}
echo "Writing to $out"

# Identity / OS
run getprop               getprop
run uname                 uname -a
run kernel_version        cat /proc/version
# CPU / SoC
run cpuinfo               cat /proc/cpuinfo
run cpu_online            cat /sys/devices/system/cpu/online
run cpufreq               'for c in /sys/devices/system/cpu/cpu[0-9]*; do echo "$c"; for f in cpuinfo_min_freq cpuinfo_max_freq scaling_cur_freq scaling_governor scaling_available_frequencies; do printf "  %s=" $f; cat $c/cpufreq/$f 2>/dev/null || echo n/a; done; done'
# GPU
run gpu_surfaceflinger    'dumpsys SurfaceFlinger | grep -iE "GLES|Vulkan|refresh|vsync|DisplayMode|activeMode|fps" | head -60'
run gpu_sysfs             'ls /sys/class/misc/mali0 /sys/devices/platform/*gpu* /sys/class/devfreq 2>&1; cat /sys/class/devfreq/*/cur_freq /sys/class/devfreq/*/available_frequencies 2>&1'
# Memory
run meminfo               cat /proc/meminfo
run swaps                 cat /proc/swaps
run zram                  'for f in disksize comp_algorithm mm_stat max_comp_streams; do printf "%s: " $f; cat /sys/block/zram0/$f 2>&1; done'
run vm_tunables           'for f in swappiness watermark_scale_factor min_free_kbytes extra_free_kbytes; do printf "%s: " $f; cat /proc/sys/vm/$f 2>&1; done'
run dumpsys_meminfo       dumpsys meminfo
run activity_lmk          'dumpsys activity lmk 2>&1; getprop | grep -iE "lmk|low_ram|dalvik.vm.heap"'
run psi                   'cat /proc/pressure/memory /proc/pressure/cpu /proc/pressure/io 2>&1'
# Storage
run df                    df -h
run diskstats             dumpsys diskstats
# Display
run wm_size               wm size
run wm_density            wm density
run dumpsys_display       dumpsys display
# Processes / services / CPU
run cpuinfo_dumpsys       dumpsys cpuinfo
run top                   top -b -n 1 -m 40
run ps                    ps -A -o PID,PPID,USER,RSS,VSZ,NAME
run activity_processes    dumpsys activity processes
run activity_services     dumpsys activity services
run activity_recents      dumpsys activity recents
run jobscheduler          dumpsys jobscheduler
# Packages
run pkg_all               pm list packages -f -U
run pkg_system            pm list packages -s
run pkg_third_party       pm list packages -3
run pkg_disabled          pm list packages -d
run pkg_enabled           pm list packages -e
run pkg_features          pm list features
run pkg_users             pm list users
run home_activities       cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
run home_resolved         cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
run leanback_launchers    cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER
run boot_receivers        cmd package query-receivers --brief -a android.intent.action.BOOT_COMPLETED
run role_home             cmd role get-role-holders android.app.role.HOME
run device_config_ram     'getprop ro.config.low_ram; getprop ro.lmk.use_minfree_levels; getprop ro.lmk.use_psi; getprop ro.boot.hardware; getprop ro.hardware'
# Power
run power                 'dumpsys power | head -80'

echo "Done. Raw output (may contain private identifiers): $out"
