# Hardware audit — TCL 43S5K

Source: `scripts/audit.sh` run 2026-12-17 (raw dump `reports/raw/20261217-131121/`, git-ignored).
All values **measured** via read-only ADB unless marked otherwise. Identifiers redacted.

## Identity

| Item | Value | Evidence |
|---|---|---|
| Manufacturer / brand | TCL | `ro.product.manufacturer` |
| Model | 43" S5K (generic `ro.product.model` = "Smart TV") | `ro.oem.key1` / `ro.vendor.mtk.oem.key` = `ATV00104325S5K` |
| Product / device codename | `G13_2K_GB` / `G13` | `ro.build.fingerprint` |
| Interface | **Google TV** | `ro.tcl.product_type=GTV`, launcher `com.google.android.apps.tv.launcherx` |

## SoC / CPU

| Item | Value | Evidence |
|---|---|---|
| SoC | **MediaTek MT9221-Lite** (platform `mt5867`, MediaTek "t56", MStar lineage) | `ro.hardware.version_id`, `ro.board.platform`, `ro.soc.model` |
| Cores | 4 × ARM **Cortex-A55** (implementer 0x41, part 0xd05) | `/proc/cpuinfo` |
| Frequency | 750 MHz – **1.5 GHz**; steps 750/1100/1350/1450/1500 MHz; governor `ondemand`; all cores share one policy | `/sys/devices/system/cpu/cpu*/cpufreq` |
| Kernel | Linux 5.15.192-android14-11, **32-bit (armv7l)** | `uname -a` |
| Userspace ABIs | **`armeabi-v7a`, `armeabi` only — no arm64** (`zygote32`) | `ro.product.cpu.abilist*`, `ro.zygote` |

The A55 cores are 64-bit capable, but TCL ships a 32-bit OS. Any APK with only `arm64-v8a` native
libraries will not install. VOID must ship 32-bit (or no) native code.

## GPU

| Item | Value | Evidence |
|---|---|---|
| GPU | **ARM Mali-G31**, OpenGL ES 3.2 (driver r44p1) | SurfaceFlinger `GLES:` line, `ro.hardware.egl=mali` |
| Vulkan for HWUI | not enabled (`ro.hwui.use_vulkan` empty) | getprop |
| GPU frequency | not readable as shell (no devfreq node exposed) | `/sys/class/devfreq` absent |

## Memory

| Item | Value | Evidence |
|---|---|---|
| MemTotal (kernel-visible) | **932 MiB** (954,736 kB) — consistent with 1 GB physical minus carve-outs | `/proc/meminfo` |
| CMA reserved | 36 MiB (nearly all in use, likely video/GPU) | `CmaTotal/CmaFree` |
| ZRAM | 700 MiB disk; algorithm **`mzc_hybrid_async`** (MediaTek hardware-assisted); 4 streams | `/sys/block/zram0/*` |
| Swap in use at audit | ~280 MiB of data stored in ~38 MiB of RAM (~7–10:1 compression) | `dumpsys meminfo`, `mm_stat` |
| Low-RAM device | **`ro.config.low_ram=true`** + `com.android.tv.overlay.lowram` | getprop, package list |
| App heap | `heapgrowthlimit=128m`, `heapsize=224m` (largeHeap) | `dalvik.vm.*` |
| Not readable as shell | `/proc/swaps`, `/proc/sys/vm/*`, `/proc/pressure/*` (PSI) | permission denied |

## Storage

| Item | Value | Evidence |
|---|---|---|
| User data partition `/data` | **4.0 GiB total, 1.3 GiB free (34%)** | `df -h`, `dumpsys diskstats` |
| Installed apps (code + data) | ~1.53 GB; app caches ~218 MB | `dumpsys diskstats` |
| System partitions | `/product` 852 MB, `/system_ext` 193 MB, `/vendor` 92 MB — read-only, 100% (normal for dm-verity images) | `df -h` |
| Write speed | ~8.9 MB/s (diskstats' small-write probe; not a real throughput test) | `dumpsys diskstats` |

The "8 GB" eMMC claim is plausible but **unverified**: `/proc/partitions` and the block device size are not
readable as shell. Disabling system apps will **not** free space on `/product` (read-only); only their
updates/data/caches on `/data` can be reclaimed.

## Display

| Item | Value | Evidence |
|---|---|---|
| Panel / output mode | 1920 × 1080 @ **60 Hz only** (single mode) | `dumpsys display`, SurfaceFlinger |
| **UI (graphics plane) resolution** | **1280 × 720** (`wm size` override; `ro.surface_flinger.max_graphics_{width,height}`=1280/720) | `wm size`, getprop |
| Density | 213 dpi (tvdpi) → UI is **960 × 540 dp** | `wm density` |
| HDR | HDR10 and HLG (types 2, 3); max 500 nits reported | `dumpsys display` |

Video is decoded on a separate 1080p plane; the Android UI is rendered at 720p and scaled. For VOID this
means: design at 960×540 dp, size icon bitmaps for 720p, and never allocate 1080p UI bitmaps.

## Other hardware

- Wi-Fi chip: Realtek `rtl8733bu` (USB-attached Wi-Fi/BT combo). Supports Bluetooth audio (seen in media sessions).
- Dolby audio service present (`com.dolby.android.audio.service`).
- MediaTek TV audio DSP host `/mnt/vendor/tvservice/bin/cpu_audio` runs continuously.
