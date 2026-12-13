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


def tracked_files(project: str) -> list[str]:
    out = subprocess.run(["git", "ls-files", "-z"], cwd=project, capture_output=True)
    if out.returncode != 0:
        sys.exit("git ls-files 失败：请确认在仓库目录内")
    return [p for p in out.stdout.decode("utf-8").split("\0") if p]


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True, help="owner/name")
    ap.add_argument("--tag", required=True, help="例如 v1.0.0")
    ap.add_argument("--apk", required=True)
    ap.add_argument("--notes-file", default="")
    ap.add_argument("--message", default="")
    ap.add_argument("--project", default=".")
    ap.add_argument("--branch", default="main")
    args = ap.parse_args()

    api = Api(token())
    me = api.get("/user")
    owner_repo = args.repo
    print(f"身份：{me.get('login')}  目标仓库：{owner_repo}")

    message = args.message or f"{args.tag}"

    files = tracked_files(args.project)
    print(f"待提交文件：{len(files)} 个")

    # 1) 逐个上传 blob
    entries = []
    for i, path in enumerate(files, 1):
        full = os.path.join(args.project, path)
        with open(full, "rb") as f:
            content = base64.b64encode(f.read()).decode("ascii")
        blob = api.post(f"/repos/{owner_repo}/git/blobs", {"content": content, "encoding": "base64"})
        executable = os.access(full, os.X_OK) and not path.endswith((".md", ".txt", ".json", ".yml", ".yaml", ".kts", ".kt", ".xml", ".py", ".sh"))
        entries.append({"path": path, "mode": "100755" if executable else "100644",
                        "type": "blob", "sha": blob["sha"]})
        if i % 20 == 0 or i == len(files):
            print(f"  已上传 {i}/{len(files)}")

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