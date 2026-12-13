#!/usr/bin/env python3
"""本地一键发版：升版本 → 本地构建留档 → 提交与打 tag → 同步远端并触发 CI 发版 → 等 CI → 校验。

默认链路（推荐，单一真源在 CI）：
  1. 改写 versionCode / versionName
  2. 本地 assembleRelease，归档到 dist/ 仅作留档（不入库）
  3. git commit「发布 vX.Y.Z」+ git tag
  4. 经 GitHub API 同步 main 与 tag（不 push，本机无法 git push）
  5. tag 推送触发 Actions：CI 跑单测 → 构建签名 APK → 发 Release
  6. 轮询 CI 结果，成功后跑 verify_release.py --ci-built

离线应急：加 --local-publish 则由本机构建并直接上传资产，不走 CI。

例子：
  python scripts/release.py --part patch --dry-run
  python scripts/release.py --part patch --repo Agni10086/Peak
  python scripts/release.py --version 2.0.0 --local-publish --repo Agni10086/Peak
"""

import argparse
import json
import os
import shutil
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
sys.path.insert(0, str(HERE))

from version_utils import (  # noqa: E402
    bump,
    next_version_code,
    parse_version,
    read_gradle_version,
    rewrite_gradle_version,
    tag_for,
)

GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
APK_RELEASE = ROOT / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
API = "https://api.github.com"


def token() -> str:
    return (os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or "").strip()


def api_get(path: str):
    req = urllib.request.Request(
        API + path,
        headers={
            "Authorization": f"token {token()}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "PeakReleaseBot/1.0",
        },
    )
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.load(resp)


def find_gradle() -> str:
    """返回可直接 CreateProcess 的可执行文件：Windows 上必须是 gradle.bat。

    无扩展名的 bin/gradle 是 shell 脚本，subprocess 直接调用会 WinError 193。
    """
    env = os.environ.get("GRADLE")
    if env and Path(env).exists():
        return env
    which = shutil.which("gradle")
    if which:
        return which
    base = Path.home() / ".gradle" / "wrapper" / "dists"
    candidates = sorted(base.glob("gradle-8.14.3-all/*/gradle-8.14.3/bin/gradle*"))
    if os.name == "nt":
        for p in candidates:
            if p.name.lower() in ("gradle.bat", "gradle.exe"):
                return str(p)
    if candidates:
        return str(candidates[0])
    return "gradle"


def run(cmd: list[str], check: bool = True) -> int:
    printable = " ".join(str(c) for c in cmd)
    print("+ " + printable, flush=True)
    result = subprocess.run([str(c) for c in cmd], cwd=str(ROOT))
    if check and result.returncode != 0:
        sys.exit(f"命令失败（{result.returncode}）：{printable}")
    return result.returncode


def wait_for_ci(repo: str, tag: str, timeout_s: int = 1800) -> bool:
    """等这次 tag 触发的 Actions 跑完；返回是否成功。"""
    print(f"等待 CI 构建 {tag} …（超时 {timeout_s // 60} 分钟）", flush=True)
    deadline = time.time() + timeout_s
    run_id = None
    while time.time() < deadline:
        try:
            runs = api_get(f"/repos/{repo}/actions/runs?per_page=30").get("workflow_runs", [])
        except Exception as e:  # noqa: BLE001
            print(f"  查询 CI 状态失败，稍后重试：{type(e).__name__}", flush=True)
            time.sleep(10)
            continue

        mine = [r for r in runs if r.get("head_branch") == tag]
        if not mine:
            print("  还没有出现对应运行，等待中…", flush=True)
            time.sleep(10)
            continue

        latest = max(mine, key=lambda r: r.get("id", 0))
        run_id = latest.get("id")
        status = latest.get("status")
        if status != "completed":
            print(f"  run {run_id} 状态：{status}", flush=True)
            time.sleep(15)
            continue

        conclusion = latest.get("conclusion")
        print(f"  run {run_id} 结束：{conclusion}  {latest.get('html_url')}", flush=True)
        if conclusion == "success":
            return True

        # 失敗时把失败步骤打出来，便于定位
        try:
            jobs = api_get(f"/repos/{repo}/actions/runs/{run_id}/jobs").get("jobs", [])
            for job in jobs:
                for step in job.get("steps", []):
                    if step.get("conclusion") not in (None, "success", "skipped"):
                        print(f"  失败步骤：{job.get('name')} / {step.get('name')} -> {step.get('conclusion')}",
                              flush=True)
        except Exception:  # noqa: BLE001
            pass
        return False

    print("CI 等待超时", flush=True)
    return False


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--part", choices=["patch", "minor", "major"], default="patch")
    ap.add_argument("--version", default="", help="直接指定新版本号，例如 1.2.0")
    ap.add_argument("--repo", default="", help="owner/Peak；给了才发远端")
    ap.add_argument("--dry-run", action="store_true", help="只打印计划，不改文件、不提交、不发布")
    ap.add_argument("--skip-build", action="store_true", help="跳过本地 gradle 构建")
    ap.add_argument("--skip-publish", action="store_true", help="只做本地提交与打 tag")
    ap.add_argument("--local-publish", action="store_true", help="本机构建并上传资产，不走 CI")
    ap.add_argument("--ci-timeout", type=int, default=1800, help="等 CI 的超时秒数")
    ap.add_argument("--author-name", default="Peak Release Bot")
    ap.add_argument("--author-email", default="release@peak.local")
    args = ap.parse_args()

    original = GRADLE_FILE.read_text(encoding="utf-8")
    code, name = read_gradle_version(original)
    new_name = args.version or bump(name, args.part)
    parse_version(new_name)
    if parse_version(new_name) <= parse_version(name):
        sys.exit(f"新版本 {new_name} 必须大于当前 {name}")
    new_code = next_version_code(code)
    tag = tag_for(new_name)
    apk_out = ROOT / "dist" / f"Peak-{tag}-release.apk"
    remote = args.repo and not args.skip_publish and token()

    print(f"当前版本：{name} (code {code})")
    print(f"目标版本：{new_name} (code {new_code})   tag: {tag}")
    print(f"本地留档：{apk_out}")

    if args.dry_run:
        print("\n[dry-run] 将执行：")
        print(f"  1. 改写 {GRADLE_FILE.relative_to(ROOT)}：versionCode={new_code}, versionName=\"{new_name}\"")
        print(f"  2. {'跳过' if args.skip_build else '构建'} :app:assembleRelease")
        print(f"  3. 复制 APK → {apk_out.relative_to(ROOT)}（不入库）")
        print(f"  4. git add -A 并提交「发布 {tag}」，再 git tag {tag}")
        if remote:
            if args.local_publish:
                print(f"  5. 由本机构建并上传资产到 {args.repo}，再跑发布校验")
            else:
                print(f"  5. 同步 main 与 tag 到 {args.repo}，由 Actions 构建并发布，再等 CI 并校验")
        else:
            print("  5. 跳过远端发布（未给 --repo / 缺 token / --skip-publish）")
        print("\n[dry-run] 未修改任何文件。")
        return 0

    # 1) 版本号
    GRADLE_FILE.write_text(rewrite_gradle_version(original, new_code, new_name), encoding="utf-8")
    print(f"已更新版本号：{new_name} / {new_code}")

    # 2) 本地构建（留档）
    if not args.skip_build:
        run([find_gradle(), ":app:assembleRelease", "--console=plain"])
    if not APK_RELEASE.exists():
        sys.exit(f"没有构建出 APK：{APK_RELEASE}")

    # 3) 归档产物（dist/ 已在 .gitignore 中）
    apk_out.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(APK_RELEASE, apk_out)
    print(f"APK 已归档：{apk_out}")

    # 4) 本地提交与 tag
    message = f"发布 {tag}"
    run(["git", "add", "-A"])
    run(["git", "-c", f"user.name={args.author_name}", "-c", f"user.email={args.author_email}",
         "commit", "-m", message])
    exists = subprocess.run(["git", "rev-parse", "-q", "--verify", f"refs/tags/{tag}"],
                            cwd=str(ROOT), capture_output=True).returncode == 0
    if exists:
        sys.exit(f"本地 tag {tag} 已存在，拒绝覆盖")
    run(["git", "tag", tag])
    print(f"已提交并打 tag：{tag}")

    # 5) 远端
    if not remote:
        if args.repo and not token():
            print("跳过远端发布：缺少 GH_TOKEN 环境变量（本地提交与 tag 已完成）")
        else:
            print("跳过远端发布（未提供 --repo 或 --skip-publish）")
        return 0

    notes = ROOT / "docs" / f"release-notes-{tag}.md"
    if args.local_publish:
        publish = [sys.executable, str(HERE / "publish_release.py"), "--repo", args.repo,
                   "--tag", tag, "--apk", str(apk_out), "--message", message]
        if notes.exists():
            publish += ["--notes-file", str(notes)]
        run(publish)
        run([sys.executable, str(HERE / "verify_release.py"), "--repo", args.repo,
             "--tag", tag, "--apk", str(apk_out)])
        print("\n发布完成并已通过校验。")
        return 0

    # 默认：同步代码与 tag，交给 CI
    sync = [sys.executable, str(HERE / "publish_release.py"), "--repo", args.repo,
            "--tag", tag, "--apk", str(apk_out), "--message", message, "--no-release"]
    run(sync, check=True)
    if not wait_for_ci(args.repo, tag, args.ci_timeout):
        sys.exit(f"CI 未成功完成，{tag} 的 Release 需要人工处理：检查 Actions 日志后重跑 workflow")
    run([sys.executable, str(HERE / "verify_release.py"), "--repo", args.repo,
         "--tag", tag, "--apk", str(apk_out), "--ci-built"])
    print(f"\n{tag} 已由 CI 构建并发版，且通过校验。")
    return 0


if __name__ == "__main__":
    sys.exit(main())