#!/usr/bin/env python3
"""VOID Phase 3A — build a per-package evidence table from raw read-only dumps.

Input : a directory written by the Phase 3A collection step (reports/raw/pkg-*/):
        dumpsys_package_all.txt, diskstats.txt, meminfo.txt, services.txt, boot.txt, leanback.txt
Output: <dir>/evidence.tsv  (git-ignored, like all of reports/raw)

Runs on the Mac only; it never talks to the TV. No classification is made here — only evidence.
"""
import json, re, sys, collections, pathlib

NOTABLE = {
    "android.permission.INTERNET": "net",
    "android.permission.RECEIVE_BOOT_COMPLETED": "boot",
    "android.permission.RECORD_AUDIO": "mic",
    "android.permission.ACCESS_FINE_LOCATION": "loc",
    "android.permission.ACCESS_COARSE_LOCATION": "loc",
    "android.permission.PACKAGE_USAGE_STATS": "usage",
    "android.permission.QUERY_ALL_PACKAGES": "allpkgs",
    "android.permission.INSTALL_PACKAGES": "install",
    "android.permission.DELETE_PACKAGES": "uninstall",
    "android.permission.SYSTEM_ALERT_WINDOW": "overlay",
    "com.google.android.gms.permission.AD_ID": "adid",
    "android.permission.READ_LOGS": "logs",
    "android.permission.REBOOT": "reboot",
    "android.permission.RECOVERY": "recovery",
    "android.permission.WRITE_SECURE_SETTINGS": "securesettings",
    "android.permission.BIND_ACCESSIBILITY_SERVICE": "a11y",
    "android.permission.FOREGROUND_SERVICE": "fgs",
}


def parse_packages(text):
    pkgs = {}
    for block in re.split(r"^######## ", text, flags=re.M)[1:]:
        name, _, body = block.partition("\n")
        name = name.strip()
        g = lambda pat: (m.group(1).strip() if (m := re.search(pat, body, re.M)) else "")
        flags = g(r"^\s+pkgFlags=\[(.*)\]")
        priv = g(r"^\s+privatePkgFlags=\[(.*)\]")
        code = g(r"^\s+codePath=(\S+)")
        # requested permissions: lines under "requested permissions:" until next non-indented-6 header
        req = []
        m = re.search(r"^    requested permissions:\n((?:      .*\n)+)", body, re.M)
        if m:
            req = [l.strip().split(":")[0] for l in m.group(1).splitlines()]
        decl = []
        m = re.search(r"^    declared permissions:\n((?:      .*\n)+)", body, re.M)
        if m:
            decl = [l.strip().split(":")[0] for l in m.group(1).splitlines()]
        enabled = g(r"^\s+User 0:.*?enabled=(\d+)")
        partition = ("data(updated)" if code.startswith("/data/") else code.split("/")[1] if code else "?")
        pkgs[name] = dict(
            package=name,
            version=g(r"^\s+versionName=(.*)$")[:40],
            target_sdk=g(r"targetSdk=(\d+)"),
            partition=partition,
            system="SYSTEM" in flags.split(),
            updated_system="UPDATED_SYSTEM_APP" in flags,
            privileged="PRIVILEGED" in priv,
            persistent="PERSISTENT" in flags.split(),
            shared_uid=g(r"^\s+sharedUser=SharedUserSetting\{\S+ (\S+)/"),
            installer=g(r"^\s+installerPackageName=(\S+)"),
            enabled_state=enabled,  # 0 default, 1 enabled, 2 disabled, 3 disabled-user, 4 disabled-until-used
            notable_perms=",".join(sorted({NOTABLE[p] for p in req if p in NOTABLE})),
            n_req_perms=len(req),
            declared_perms=";".join(decl)[:300],
            queries=g(r"^\s+queriesPackages=\[(.*)\]")[:200],
        )
    return pkgs


def parse_diskstats(text):
    arr = lambda key: json.loads(m.group(1)) if (m := re.search(rf"^{key}: (\[.*\])", text, re.M)) else []
    names = arr("Package Names")
    return {n: dict(app_b=a, data_b=d, cache_b=c) for n, a, d, c in
            zip(names, arr("App Sizes"), arr("App Data Sizes"), arr("Cache Sizes"))}


def parse_pss(text):
    sect = text.split("Total PSS by process:")[1].split("Total PSS by OOM")[0]
    pss = collections.defaultdict(int)
    for kb, proc in re.findall(r"^\s+([\d,]+)K: (\S+) \(pid", sect, re.M):
        pss[proc.split(":")[0]] += int(kb.replace(",", ""))
    return pss


def count_by_pkg(text, pat):
    c = collections.Counter()
    for m in re.finditer(pat, text, re.M):
        c[m.group(1)] += 1
    return c


def main(d):
    d = pathlib.Path(d)
    rd = lambda f: (d / f).read_text(errors="replace")
    pkgs = parse_packages(rd("dumpsys_package_all.txt"))
    disk = parse_diskstats(rd("diskstats.txt"))
    pss = parse_pss(rd("meminfo.txt"))
    boot = count_by_pkg(rd("boot.txt"), r"^\s+([a-zA-Z0-9_.]+)/")
    svc = count_by_pkg(rd("services.txt"), r"^\s+\* ServiceRecord\{\S+ u\d+ ([a-zA-Z0-9_.]+)/")
    lean = set(count_by_pkg(rd("leanback.txt"), r"^\s+([a-zA-Z0-9_.]+)/"))
    cols = ["package", "version", "target_sdk", "partition", "system", "updated_system", "privileged",
            "persistent", "shared_uid", "installer", "enabled_state", "user_visible", "running_pss_kb",
            "running_services", "boot_receivers", "app_mb", "data_mb", "cache_mb", "notable_perms",
            "n_req_perms", "queries", "declared_perms"]
    mb = lambda b: f"{b/1048576:.1f}" if b is not None else ""
    rows = []
    for n, p in sorted(pkgs.items()):
        ds = disk.get(n, {})
        p.update(user_visible=n in lean, running_pss_kb=pss.get(n, 0), running_services=svc.get(n, 0),
                 boot_receivers=boot.get(n, 0), app_mb=mb(ds.get("app_b")), data_mb=mb(ds.get("data_b")),
                 cache_mb=mb(ds.get("cache_b")))
        rows.append("\t".join(str(p.get(c, "")) for c in cols))
    out = d / "evidence.tsv"
    out.write_text("\t".join(cols) + "\n" + "\n".join(rows) + "\n")
    print(f"{len(rows)} packages -> {out}")


if __name__ == "__main__":
    main(sys.argv[1])
