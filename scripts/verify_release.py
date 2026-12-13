#!/usr/bin/env python3
"""发版后校验（Q1 的有效测试）。

校验 5 件事，任何一项不通过就以非 0 退出：
  1. 本地存在目标 tag，且指向当前 HEAD
  2. GitHub 上存在同名 Release，不是 draft
  3. Release 的 tag 与目标一致
  4. Release 资产里有一个 .apk
  5. 下载该资产，sha256 与本地签名 APK 完全一致

用法：
  python scripts/verify_release.py --repo <owner>/Peak --tag v1.0.0 \
      --apk "/path/to/Peak-v1.0.0-release.apk"
"""

import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile

GH_FALLBACK = r"C:\Program Files\GitHub CLI\gh.exe"


def gh_bin() -> str:
    return shutil.which("gh") or (GH_FALLBACK if os.path.exists(GH_FALLBACK) else "gh")


def run(cmd, cwd=None):
    return subprocess.run(cmd, capture_output=True, text=True, cwd=cwd, encoding="utf-8", errors="replace")


def sha256(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True, help="owner/name")
    ap.add_argument("--tag", required=True, help="例如 v1.0.0")
    ap.add_argument("--apk", required=True, help="本地要发布的签名 APK")
    ap.add_argument("--project", default=".", help="本地 Git 仓库目录")
    args = ap.parse_args()

    checks = []

    def record(name: str, ok: bool, detail: str = ""):
        checks.append((name, ok, detail))
        print(("PASS  " if ok else "FAIL  ") + name + ((" — " + detail) if detail else ""))

    # 1. 本地 tag 指向 HEAD
    head = run(["git", "rev-parse", "HEAD"], cwd=args.project).stdout.strip()
    tag_rev = run(["git", "rev-parse", f"refs/tags/{args.tag}"], cwd=args.project)
    tag_sha = tag_rev.stdout.strip()
    record(
        "本地 tag 存在且指向 HEAD",
        tag_rev.returncode == 0 and tag_sha == head,
        f"tag={tag_sha[:8] or '缺失'} head={head[:8]}",
    )

    # 2-4. 远端 Release
    res = run([gh_bin(), "release", "view", args.tag, "--repo", args.repo,
               "--json", "tagName,isDraft,url,assets"])
    if res.returncode != 0:
        record("GitHub Release 存在", False, (res.stderr or res.stdout).strip()[:200])
    else:
        data = json.loads(res.stdout)
        record("GitHub Release 存在且非 draft", not data.get("isDraft", True), data.get("url", ""))
        record("Release tag 与目标一致", data.get("tagName") == args.tag, f"remote={data.get('tagName')}")

        apk_assets = [a for a in data.get("assets", []) if a.get("name", "").lower().endswith(".apk")]
        record("Release 含 APK 资产", bool(apk_assets),
               ", ".join(a.get("name", "") for a in apk_assets) or "无")

        if apk_assets:
            # 5. 下载资产比对 sha256
            tmp = tempfile.mkdtemp(prefix="peak-release-check-")
            try:
                dl = run([gh_bin(), "release", "download", args.tag, "--repo", args.repo,
                          "--pattern", "*.apk", "--dir", tmp, "--clobber"])
                got = [os.path.join(tmp, f) for f in os.listdir(tmp) if f.lower().endswith(".apk")]
                if dl.returncode != 0 or not got:
                    record("发布资产可下载", False, (dl.stderr or "").strip()[:200])
                else:
                    local_hash = sha256(args.apk)
                    remote_hash = sha256(got[0])
                    record("发布 APK 可下载", True, os.path.basename(got[0]))
                    record("发布 APK 与本地签名包一致 (sha256)", local_hash == remote_hash,
                           f"local={local_hash[:12]} remote={remote_hash[:12]}")
            finally:
                shutil.rmtree(tmp, ignore_errors=True)

    failed = [c for c in checks if not c[1]]
    print()
    print(f"共 {len(checks)} 项检查，通过 {len(checks) - len(failed)} 项，失败 {len(failed)} 项")
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())