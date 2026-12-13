#!/usr/bin/env python3
"""发版后校验（Q1/Q2 的有效测试）。纯 REST API，不依赖 gh CLI 登录态。

两种口径：
  默认（本地发版）：资产 sha256 必须与本地 APK 完全一致
  --ci-built（CI 发版）：CI 构建不可复现，改为校验资产名规范、体积合理、
      apksigner 验签通过，且签名证书 SHA-1 与本地 APK 相同（保证能覆盖升级）

检查项：
  1. 本地 tag 存在，且内容（tree）与 HEAD 一致
  2. 远端 tag 指向的 tree 与本地 HEAD 一致
  3. Release 存在且非 draft
  4. Release 的 tag 名与目标一致
  5. Release 含符合命名规范的 APK 资产
  6. 资产可下载且通过签名/一致性校验

用法：
  set GH_TOKEN=...
  python scripts/verify_release.py --repo Agni10086/Peak --tag v1.0.0 \
      --apk dist/Peak-v1.0.0-release.apk [--ci-built]
"""

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.request
from pathlib import Path

API = "https://api.github.com"
UA = "PeakReleaseBot/1.0"
REPO = ""


def token() -> str:
    t = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if not t:
        sys.exit("缺少 GH_TOKEN 环境变量")
    return t.strip()


def api_get(path: str):
    req = urllib.request.Request(
        API + path,
        headers={
            "Authorization": f"token {token()}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": UA,
        },
    )
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.load(resp)


def git(args, cwd):
    return subprocess.run(["git", *args], cwd=cwd, capture_output=True, text=True,
                          encoding="utf-8", errors="replace")


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def download_asset(asset_id: int, dest: str) -> None:
    req = urllib.request.Request(
        f"{API}/repos/{REPO}/releases/assets/{asset_id}",
        headers={"Authorization": f"token {token()}", "Accept": "application/octet-stream",
                 "User-Agent": UA},
    )
    with urllib.request.urlopen(req, timeout=300) as resp, open(dest, "wb") as out:
        while True:
            chunk = resp.read(256 * 1024)
            if not chunk:
                break
            out.write(chunk)


def find_apksigner() -> str:
    sdk_roots = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"),
                 r"D:\Work\Android\Sdk"]
    best = ""
    for root in [r for r in sdk_roots if r and os.path.isdir(r)]:
        bt = os.path.join(root, "build-tools")
        if not os.path.isdir(bt):
            continue
        for ver in sorted(os.listdir(bt), reverse=True):
            for exe in ("apksigner.bat", "apksigner"):
                p = os.path.join(bt, ver, exe)
                if os.path.exists(p) and p > best:
                    best = p
    return best


def cert_sha1(apk: str, apksigner: str) -> str:
    out = subprocess.run([apksigner, "verify", "--print-certs", apk],
                         capture_output=True, text=True, encoding="utf-8", errors="replace")
    if out.returncode != 0:
        return ""
    m = re.search(r"certificate SHA-1 digest:\s*([0-9a-fA-F]{40})", out.stdout)
    return m.group(1).lower() if m else ""


def main() -> int:
    global REPO
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True, help="owner/name")
    ap.add_argument("--tag", required=True, help="例如 v1.0.0")
    ap.add_argument("--apk", default="", help="本地留档的 APK（可选，用于比对/取证书）")
    ap.add_argument("--project", default=".", help="本地 Git 仓库目录")
    ap.add_argument("--ci-built", action="store_true", help="资产由 CI 构建：不比对 sha256，改为验签比对证书")
    args = ap.parse_args()
    REPO = args.repo

    checks = []

    def record(name: str, ok: bool, detail: str = ""):
        checks.append((name, ok, detail))
        print(("PASS  " if ok else "FAIL  ") + name + ((" — " + detail) if detail else ""))

    # 1. 本地 tag 存在且内容与 HEAD 一致
    head_tree = git(["rev-parse", "HEAD^{tree}"], args.project).stdout.strip()
    tag_rev = git(["rev-parse", f"refs/tags/{args.tag}"], args.project)
    tag_sha = tag_rev.stdout.strip()
    tag_tree = git(["rev-parse", f"refs/tags/{args.tag}^{{tree}}"], args.project).stdout.strip()
    record("本地 tag 存在且内容与 HEAD 一致",
           tag_rev.returncode == 0 and tag_tree == head_tree,
           f"tag={tag_sha[:8] or '缺失'} tree={tag_tree[:8]} head_tree={head_tree[:8]}")

    # 2. 远端 tag 内容与本地一致
    try:
        obj = api_get(f"/repos/{args.repo}/git/ref/tags/{args.tag}").get("object", {})
        sha = obj.get("sha", "")
        if obj.get("type") == "tag":
            sha = api_get(f"/repos/{args.repo}/git/tags/{sha}").get("object", {}).get("sha", "")
        remote_tree = api_get(f"/repos/{args.repo}/git/commits/{sha}").get("tree", {}).get("sha", "")
        record("远端 tag 内容与本地 HEAD 一致", remote_tree == head_tree,
               f"remote_tree={remote_tree[:8]} head_tree={head_tree[:8]}")
    except Exception as e:  # noqa: BLE001
        record("远端 tag 内容与本地 HEAD 一致", False, f"{type(e).__name__}: {e}")

    # 3-6. Release 与资产
    try:
        rel = api_get(f"/repos/{args.repo}/releases/tags/{args.tag}")
        record("GitHub Release 存在且非 draft", not rel.get("draft", True), rel.get("html_url", ""))
        record("Release tag 与目标一致", rel.get("tag_name") == args.tag, f"remote={rel.get('tag_name')}")

        want = f"Peak-{args.tag}-release.apk"
        assets = [a for a in rel.get("assets", []) if a.get("name", "").lower().endswith(".apk")]
        record("Release 含符合命名规范的 APK 资产", any(a["name"] == want for a in assets),
               ", ".join(a["name"] for a in assets) or "无")

        asset = next((a for a in assets if a["name"] == want), assets[0] if assets else None)
        if not asset:
            raise RuntimeError("没有可下载的资产")
        if asset.get("size", 0) < 1024 * 1024:
            record("资产体积合理", False, f"size={asset.get('size')}")
        else:
            record("资产体积合理", True, f"{asset['size']} bytes")

        tmp = os.path.join(os.environ.get("TEMP", "."), f"peak-verify-{asset['id']}.apk")
        try:
            download_asset(asset["id"], tmp)
            record("发布资产可下载", True, want)
            if args.ci_built:
                apksigner = find_apksigner()
                if not apksigner:
                    record("CI 资产签名校验", False, "找不到 apksigner")
                else:
                    got = cert_sha1(tmp, apksigner)
                    want_cert = cert_sha1(args.apk, apksigner) if args.apk and os.path.exists(args.apk) else ""
                    record("CI 资产签名有效且与本地证书一致",
                           bool(got) and (not want_cert or got == want_cert),
                           f"cert={got[:16] or '无效'} expect={want_cert[:16] or '未提供'}")
            else:
                local_hash = sha256_file(args.apk)
                remote_hash = sha256_file(tmp)
                record("发布 APK 与本地一致 (sha256)", local_hash == remote_hash,
                       f"local={local_hash[:12]} remote={remote_hash[:12]}")
        except Exception as e:  # noqa: BLE001
            record("发布资产可下载", False, f"{type(e).__name__}: {e}")
        finally:
            if os.path.exists(tmp):
                os.remove(tmp)
    except Exception as e:  # noqa: BLE001
        record("GitHub Release 存在且非 draft", False, f"{type(e).__name__}: {e}")

    failed = [c for c in checks if not c[1]]
    print()
    print(f"共 {len(checks)} 项检查，通过 {len(checks) - len(failed)} 项，失败 {len(failed)} 项")
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())