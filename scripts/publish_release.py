#!/usr/bin/env python3
"""只用 GitHub API 完成发版（沙箱里 github.com 主站不可达，但 api.github.com 通）。

做四件事：
  1. 把本地 Git 已跟踪的全部文件，用 Git Data API 建成一个 commit（无需 git push）
  2. 把 main 分支指向该 commit（不存在则创建，存在则快进）
  3. 创建 tag ref（vX.Y.Z）
  4. 创建 Release 并上传签名 APK

用法：
  set GH_TOKEN=...            # 不要写在命令行里，避免留在历史记录
  python scripts/publish_release.py --repo owner/Peak --tag v1.0.0 \
      --apk dist/Peak-v1.0.0.apk --notes-file docs/release-notes-v1.0.0.md
"""

import argparse
import base64
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

API = "https://api.github.com"
UPLOADS = "https://uploads.github.com"
UA = "PeakReleaseBot/1.0"


def token() -> str:
    t = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if not t:
        sys.exit("缺少 GH_TOKEN 环境变量（不要把 token 写进命令行参数）")
    return t.strip()


class Api:
    def __init__(self, tok: str):
        self.tok = tok

    def _req(self, method: str, url: str, body=None, raw: bytes | None = None,
             content_type: str = "application/json", retries: int = 2):
        data = raw if raw is not None else (json.dumps(body).encode("utf-8") if body is not None else None)
        headers = {
            "Authorization": f"token {self.tok}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": UA,
        }
        if data is not None:
            headers["Content-Type"] = content_type
        last_err = None
        for attempt in range(retries + 1):
            req = urllib.request.Request(url, data=data, headers=headers, method=method)
            try:
                with urllib.request.urlopen(req, timeout=120) as resp:
                    payload = resp.read()
                    # 上传资产时请求体是二进制，但响应仍是 JSON，统一按内容嗅探解析
                    if payload[:1] in (b"{", b"["):
                        return json.loads(payload)
                    return payload
            except urllib.error.HTTPError as e:
                detail = e.read().decode("utf-8", "replace")[:500]
                # 422/404 这类业务错误不重试
                if e.code < 500 and e.code != 429:
                    raise SystemExit(f"{method} {url} -> HTTP {e.code}: {detail}")
                last_err = f"HTTP {e.code}: {detail}"
            except Exception as e:  # 网络抖动
                last_err = f"{type(e).__name__}: {e}"
            time.sleep(1.5 * (attempt + 1))
        raise SystemExit(f"{method} {url} 失败：{last_err}")

    def get(self, path: str):
        return self._req("GET", API + path)

    def post(self, path: str, body):
        return self._req("POST", API + path, body=body)

    def patch(self, path: str, body):
        return self._req("PATCH", API + path, body=body)

    def put_raw(self, url: str, raw: bytes, content_type: str):
        return self._req("POST", url, raw=raw, content_type=content_type)


def tracked_entries(project: str) -> list[tuple[str, str, str]]:
    """返回 (mode, blob_sha, path)，内容以 git 索引为准。

    不能直接读工作区文件：Windows 上 core.autocrlf 会把工作区换成 CRLF，
    而索引里存的是 LF，直接读文件会导致远端 tree 与本地 tree 不一致。
    """
    out = subprocess.run(["git", "ls-files", "-s", "-z"], cwd=project, capture_output=True)
    if out.returncode != 0:
        sys.exit("git ls-files 失败：请确认在仓库目录内")
    entries = []
    for rec in out.stdout.decode("utf-8").split("\0"):
        if not rec:
            continue
        meta, path = rec.split("\t", 1)
        mode, sha, _stage = meta.split()
        entries.append((mode, sha, path))
    return entries


def blob_bytes(project: str, sha: str) -> bytes:
    out = subprocess.run(["git", "cat-file", "blob", sha], cwd=project, capture_output=True)
    if out.returncode != 0:
        sys.exit(f"读取 git 对象 {sha} 失败：{out.stderr.decode('utf-8', 'replace')[:200]}")
    return out.stdout


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True, help="owner/name")
    ap.add_argument("--tag", required=True, help="例如 v1.0.0")
    ap.add_argument("--apk", required=True)
    ap.add_argument("--notes-file", default="")
    ap.add_argument("--message", default="")
    ap.add_argument("--project", default=".")
    ap.add_argument("--branch", default="main")
    ap.add_argument("--no-release", action="store_true",
                    help="只同步代码与 tag 到远端，不建 Release、不上传资产（交给 CI 构建发布）")
    args = ap.parse_args()

    api = Api(token())
    me = api.get("/user")
    owner_repo = args.repo
    print(f"身份：{me.get('login')}  目标仓库：{owner_repo}")

    message = args.message or f"{args.tag}"

    files = tracked_entries(args.project)
    print(f"待提交文件：{len(files)} 个")

    # 1) 逐个上传 blob（内容取自 git 索引，保证远端 tree 与本地 tree 完全一致）
    entries = []
    mismatch = 0
    for i, (mode, sha, path) in enumerate(files, 1):
        content = base64.b64encode(blob_bytes(args.project, sha)).decode("ascii")
        blob = api.post(f"/repos/{owner_repo}/git/blobs", {"content": content, "encoding": "base64"})
        if blob["sha"] != sha:
            mismatch += 1
        entries.append({"path": path, "mode": mode,
                        "type": "blob", "sha": blob["sha"]})
        if i % 20 == 0 or i == len(files):
            print(f"  已上传 {i}/{len(files)}")
    if mismatch:
        print(f"  警告：{mismatch} 个文件上传后的 blob sha 与本地不同")

    tree = api.post(f"/repos/{owner_repo}/git/trees", {"tree": entries})
    print(f"tree: {tree['sha']}")

    # 2) 已有 main 则以其为父，否则新建根提交
    parents = []
    try:
        ref = api.get(f"/repos/{owner_repo}/git/ref/heads/{args.branch}")
        parents = [ref["object"]["sha"]]
        print(f"已有 {args.branch}：{ref['object']['sha'][:8]}（以其为父提交）")
    except SystemExit:
        print(f"{args.branch} 不存在，创建首个提交")

    commit_body = {"message": message, "tree": tree["sha"]}
    if parents:
        commit_body["parents"] = parents
    commit = api.post(f"/repos/{owner_repo}/git/commits", commit_body)
    print(f"commit: {commit['sha']}")

    # 3) 更新/创建分支
    if parents:
        api.patch(f"/repos/{owner_repo}/git/refs/heads/{args.branch}", {"sha": commit["sha"], "force": False})
    else:
        api.post(f"/repos/{owner_repo}/git/refs", {"ref": f"refs/heads/{args.branch}", "sha": commit["sha"]})
    print(f"{args.branch} -> {commit['sha'][:8]}")

    # 4) tag（已存在则跳过，便于重跑）
    try:
        api.get(f"/repos/{owner_repo}/git/ref/tags/{args.tag}")
        print(f"tag {args.tag} 已存在，跳过创建")
    except SystemExit:
        api.post(f"/repos/{owner_repo}/git/refs", {"ref": f"refs/tags/{args.tag}", "sha": commit["sha"]})
        print(f"tag {args.tag} 已创建")

    # 4.5) --no-release：只同步代码与 tag，Release 交给 Actions 构建发布
    if args.no_release:
        print(f"--no-release：已同步 {args.branch} 与 tag {args.tag}，Release 交给 CI")
        print(f"  commit: {commit['sha']}")
        return 0

    # 5) Release（已存在则返回原有）
    notes = ""
    if args.notes_file and os.path.exists(args.notes_file):
        notes = open(args.notes_file, encoding="utf-8").read()
    try:
        release = api.get(f"/repos/{owner_repo}/releases/tags/{args.tag}")
        print(f"Release 已存在：{release['html_url']}")
    except SystemExit:
        release = api.post(f"/repos/{owner_repo}/releases", {
            "tag_name": args.tag,
            "name": args.tag,
            "body": notes,
            "draft": False,
            "prerelease": False,
        })
        print(f"Release 已创建：{release['html_url']}")

    # 6) 上传 APK
    name = os.path.basename(args.apk)
    existing = {a["name"]: a for a in release.get("assets", [])}
    if name in existing:
        api._req("DELETE", API + f"/repos/{owner_repo}/releases/assets/{existing[name]['id']}")
        print(f"已有同名资产，已删除后重传")
    raw = open(args.apk, "rb").read()
    asset = api.put_raw(
        f"{UPLOADS}/repos/{owner_repo}/releases/{release['id']}/assets?name={urllib.parse.quote(name)}",
        raw, "application/vnd.android.package-archive")
    print(f"资产已上传：{asset['name']} ({asset['size']} bytes)")

    print("\n发布完成：")
    print(f"  commit : {commit['sha']}")
    print(f"  release: {release['html_url']}")
    print(f"  asset  : {asset['browser_download_url']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())