#!/usr/bin/env python3
"""发版后校验（Q1 的有效测试）。纯 REST API，不依赖 gh CLI 登录态。

5 项检查，任何一项失败即非 0 退出：
  1. 本地存在目标 tag，且 tag 的 tree 与 HEAD 的 tree 一致（内容等价，
     因为经 Git Data API 建立的远端 commit 与本地 commit 的 sha 必然不同）
  2. GitHub 上存在同名 Release，且不是 draft
  3. Release 的 tag 名与目标一致
  4. Release 资产里存在 .apk
  5. 下载该资产，sha256 与本地签名 APK 完全一致

用法：
  set GH_TOKEN=...
  python scripts/verify_release.py --repo Agni10086/Peak --tag v1.0.0 \
      --apk dist/Peak-v1.0.0-release.apk
"""

import argparse
import hashlib
import json
import os
import subprocess
import sys
import urllib.request

API = "https://api.github.com"
UA = "PeakReleaseBot/1.0"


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
        headers={
            "Authorization": f"token {token()}",
            "Accept": "application/octet-stream",
            "User-Agent": UA,
        },
    )
    with urllib.request.urlopen(req, timeout=180) as resp, open(dest, "wb") as out:
        while True:
            chunk = resp.read(256 * 1024)
            if not chunk:
                break
            out.write(chunk)


REPO = ""


def main() -> int:
    global REPO
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True, help="owner/name")
    ap.add_argument("--tag", required=True, help="例如 v1.0.0")
    ap.add_argument("--apk", required=True, help="本地要发布的签名 APK")
    ap.add_argument("--project", default=".", help="本地 Git 仓库目录")
    args = ap.parse_args()
    REPO = args.repo

    checks = []

    def record(name: str, ok: bool, detail: str = ""):
        checks.append((name, ok, detail))
        print(("PASS  " if ok else "FAIL  ") + name + ((" — " + detail) if detail else ""))

    # 1. 本地 tag 存在，且内容（tree）与 HEAD 一致
    head = git(["rev-parse", "HEAD"], args.project).stdout.strip()
    head_tree = git(["rev-parse", "HEAD^{tree}"], args.project).stdout.strip()
    tag_rev = git(["rev-parse", f"refs/tags/{args.tag}"], args.project)
    tag_sha = tag_rev.stdout.strip()
    tag_tree = git(["rev-parse", f"refs/tags/{args.tag}^{{tree}}"], args.project).stdout.strip()
    record(
        "本地 tag 存在且内容与 HEAD 一致",
        tag_rev.returncode == 0 and tag_tree == head_tree,
        f"tag={tag_sha[:8] or '缺失'} tree={tag_tree[:8]} head_tree={head_tree[:8]}",
    )

    # 1b. 远端 tag 指向的 commit 的 tree 与本地 HEAD 的 tree 一致
    try:
        remote_ref = api_get(f"/repos/{args.repo}/git/ref/tags/{args.tag}")
        obj = remote_ref.get("object", {})
        sha = obj.get("sha", "")
        if obj.get("type") == "tag":  # annotated tag 需要解引用
            sha = api_get(f"/repos/{args.repo}/git/tags/{sha}").get("object", {}).get("sha", "")
        remote_tree = api_get(f"/repos/{args.repo}/git/commits/{sha}").get("tree", {}).get("sha", "")
        record("远端 tag 内容与本地 HEAD 一致", remote_tree == head_tree,
               f"remote_tree={remote_tree[:8]} head_tree={head_tree[:8]}")
    except Exception as e:  # noqa: BLE001
        record("远端 tag 内容与本地 HEAD 一致", False, f"{type(e).__name__}: {e}")

    # 2-4. Release
    try:
        rel = api_get(f"/repos/{args.repo}/releases/tags/{args.tag}")
        record("GitHub Release 存在且非 draft", not rel.get("draft", True), rel.get("html_url", ""))
        record("Release tag 与目标一致", rel.get("tag_name") == args.tag, f"remote={rel.get('tag_name')}")
        assets = [a for a in rel.get("assets", []) if a.get("name", "").lower().endswith(".apk")]
        record("Release 含 APK 资产", bool(assets), ", ".join(a["name"] for a in assets) or "无")

        # 5. 下载资产比对 sha256
        if assets:
            asset = assets[0]
            local_path = args.apk
            local_hash = sha256_file(local_path)
            if asset.get("size") != os.path.getsize(local_path):
                record("发布 APK 与本地签名包一致 (sha256)", False,
                       f"size remote={asset.get('size')} local={os.path.getsize(local_path)}")
            else:
                tmp = os.path.join(os.environ.get("TEMP", "."), f"peak-verify-{asset['id']}.apk")
                try:
                    download_asset(asset["id"], tmp)
                    remote_hash = sha256_file(tmp)
                    record("发布 APK 可下载且与本地一致 (sha256)", local_hash == remote_hash,
                           f"local={local_hash[:12]} remote={remote_hash[:12]}")
                except Exception as e:  # noqa: BLE001
                    record("发布 APK 可下载且与本地一致 (sha256)", False, f"{type(e).__name__}: {e}")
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