#!/usr/bin/env python3
"""本地一键发版：升版本 → 构建签名包 → 本地提交与打 tag → （可选）通过 API 发到 GitHub。

为什么不用 `git push`：这台机器上 github.com 主站不可达，远端写入统一走 api.github.com，
由 publish_release.py 用 Git Data API 完成。

例子：
  python scripts/release.py --part patch --dry-run                 # 只演练，不改任何文件
  python scripts/release.py --part patch --repo owner/Peak         # 真发：构建+提交+tag+发版
  python scripts/release.py --version 2.0.0 --skip-build --dry-run
"""

import argparse
import os
import shutil
import subprocess
import sys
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


def find_gradle() -> str:
    env = os.environ.get("GRADLE")
    if env and Path(env).exists():
        return env
    which = shutil.which("gradle")
    if which:
        return which
    cached = sorted(Path.home().glob(".gradle/wrapper/dists/gradle-8.14.3-all/*/gradle-8.14.3/bin/gradle"))
    if cached:
        return str(cached[0])
    return "gradle"


def run(cmd: list[str], check: bool = True) -> int:
    printable = " ".join(str(c) for c in cmd)
    print("+ " + printable, flush=True)
    result = subprocess.run([str(c) for c in cmd], cwd=str(ROOT))
    if check and result.returncode != 0:
        sys.exit(f"命令失败（{result.returncode}）：{printable}")
    return result.returncode


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--part", choices=["patch", "minor", "major"], default="patch")
    ap.add_argument("--version", default="", help="直接指定新版本号，例如 1.2.0")
    ap.add_argument("--repo", default="", help="owner/Peak；给了才发远端")
    ap.add_argument("--dry-run", action="store_true", help="只打印计划，不改文件、不提交、不发布")
    ap.add_argument("--skip-build", action="store_true", help="跳过 gradle 构建（已有 APK 时用）")
    ap.add_argument("--skip-publish", action="store_true", help="只做本地提交与打 tag")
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
    apk_out = ROOT / "dist" / f"Peak-{tag}.apk"

    print(f"当前版本：{name} (code {code})")
    print(f"目标版本：{new_name} (code {new_code})   tag: {tag}")
    print(f"发布产物：{apk_out}")

    if args.dry_run:
        print("\n[dry-run] 将执行：")
        print(f"  1. 改写 {GRADLE_FILE.relative_to(ROOT)}：versionCode={new_code}, versionName=\"{new_name}\"")
        print(f"  2. {'跳过' if args.skip_build else '构建'} :app:assembleRelease")
        print(f"  3. 复制 APK → {apk_out.relative_to(ROOT)}")
        print("  4. git add -A 并提交「发布 {0}」，再 git tag {0}".format(tag))
        if args.repo and not args.skip_publish:
            print(f"  5. 通过 API 发布到 {args.repo} 并跑发布校验")
        else:
            print("  5. 跳过远端发布（未给 --repo 或 --skip-publish）")
        print("\n[dry-run] 未修改任何文件。")
        return 0

    # 1) 版本号
    GRADLE_FILE.write_text(rewrite_gradle_version(original, new_code, new_name), encoding="utf-8")
    print(f"已更新版本号：{new_name} / {new_code}")

    # 2) 构建
    if not args.skip_build:
        run([find_gradle(), ":app:assembleRelease", "--console=plain"])
    if not APK_RELEASE.exists():
        sys.exit(f"没有构建出 APK：{APK_RELEASE}")

    # 3) 归档产物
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

    # 5) 远端发布
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if args.skip_publish or not args.repo:
        print("跳过远端发布（未提供 --repo 或 --skip-publish）")
        return 0
    if not token:
        print("跳过远端发布：缺少 GH_TOKEN 环境变量（本地提交与 tag 已完成）")
        return 0

    notes = ROOT / "docs" / f"release-notes-{tag}.md"
    publish = [sys.executable, str(HERE / "publish_release.py"), "--repo", args.repo,
               "--tag", tag, "--apk", str(apk_out), "--message", message]
    if notes.exists():
        publish += ["--notes-file", str(notes)]
    run(publish)
    run([sys.executable, str(HERE / "verify_release.py"), "--repo", args.repo,
         "--tag", tag, "--apk", str(apk_out)])
    print("\n发布完成并已通过校验。")
    return 0


if __name__ == "__main__":
    sys.exit(main())