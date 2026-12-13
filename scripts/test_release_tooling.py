#!/usr/bin/env python3
"""Q2 的自动化测试：版本规则 + 工作流结构 + 一键发版脚本的 dry-run 安全性。

跑法：
  python scripts/test_release_tooling.py
"""

import hashlib
import os
import re
import subprocess
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
sys.path.insert(0, str(HERE))

import version_utils as vu  # noqa: E402

GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
WORKFLOW = ROOT / ".github" / "workflows" / "release.yml"


class VersionRulesTest(unittest.TestCase):
    def test_parse_and_format(self):
        self.assertEqual((1, 2, 3), vu.parse_version("1.2.3"))
        self.assertEqual("1.2.3", vu.format_version((1, 2, 3)))

    def test_invalid_version_rejected(self):
        for bad in ["1.2", "v1.2.3", "1.2.3.4", "", "1.2.x"]:
            with self.assertRaises(vu.VersionError):
                vu.parse_version(bad)

    def test_bump_patch_minor_major(self):
        self.assertEqual("1.0.1", vu.bump("1.0.0", "patch"))
        self.assertEqual("1.1.0", vu.bump("1.0.9", "minor"))
        self.assertEqual("2.0.0", vu.bump("1.9.9", "major"))
        self.assertEqual("1.0.10", vu.bump("1.0.9", "patch"))

    def test_bump_rejects_unknown_part(self):
        with self.assertRaises(vu.VersionError):
            vu.bump("1.0.0", "hotfix")

    def test_tag_and_version_code(self):
        self.assertEqual("v1.0.1", vu.tag_for("1.0.1"))
        self.assertEqual(2, vu.next_version_code(1))
        self.assertEqual(43, vu.next_version_code(42))
        with self.assertRaises(vu.VersionError):
            vu.next_version_code(0)

    def test_read_real_gradle(self):
        code, name = vu.read_gradle_version(GRADLE_FILE.read_text(encoding="utf-8"))
        self.assertGreaterEqual(code, 1)
        vu.parse_version(name)

    def test_rewrite_touches_only_version_lines(self):
        src = '''android {
    defaultConfig {
        versionCode = 7
        versionName = "1.4.2"
        applicationId = "com.x"
    }
}
'''
        out = vu.rewrite_gradle_version(src, 8, "1.4.3")
        self.assertIn("versionCode = 8", out)
        self.assertIn('versionName = "1.4.3"', out)
        self.assertIn('applicationId = "com.x"', out)
        self.assertEqual(1, out.count("versionCode ="))
        self.assertEqual(1, out.count("versionName ="))


class WorkflowStructureTest(unittest.TestCase):
    def setUp(self):
        self.text = WORKFLOW.read_text(encoding="utf-8")

    def test_triggers_on_version_tag_and_manual(self):
        self.assertRegex(self.text, r"tags:\s*\n\s*-\s*[\"']v\\?\*[\"']")
        self.assertIn("workflow_dispatch", self.text)

    def test_has_write_permission_and_release_step(self):
        self.assertIn("contents: write", self.text)
        self.assertIn("softprops/action-gh-release", self.text)
        self.assertIn("files:", self.text)

    def test_builds_signed_apk_with_secrets_only(self):
        self.assertIn("assembleRelease", self.text)
        self.assertIn("secrets.ANDROID_KEYSTORE_BASE64", self.text)
        self.assertIn("peak-release.jks", self.text)
        # 密钥文件必须在 always 步骤里清理
        self.assertRegex(self.text, r"if:\s*always\(\)[\s\S]{0,200}rm -f peak-release\.jks")
        # 不允许把 keystore 内容硬编码进工作流
        self.assertNotRegex(self.text, r"BEGIN (RSA )?PRIVATE KEY")

    def test_uses_compatible_java_and_sdk(self):
        self.assertIn("java-version: \"21\"", self.text)
        # 用官方镜像预装的 Android SDK；setup-android 会重装 cmdline-tools 并失败
        self.assertIn("ANDROID_HOME", self.text)
        self.assertIn("ANDROID_SDK_ROOT", self.text)
        # gradlew 可能没有可执行位，统一用 bash 调用
        self.assertNotIn("./gradlew", self.text.replace("bash ./gradlew", ""))

    def test_yaml_parses_when_pyyaml_available(self):
        try:
            import yaml  # type: ignore
        except ImportError:
            self.skipTest("未安装 PyYAML，跳过结构解析")
        data = yaml.safe_load(self.text)
        # PyYAML 按 YAML 1.1 把裸 on 解析成布尔 True，两种键都要认
        self.assertTrue("on" in data or True in data, "缺少 on 触发段")
        self.assertTrue(data.get("on") or data.get(True), "on 触发段为空")
        jobs = data.get("jobs") or {}
        self.assertTrue(jobs, "workflow 里没有 jobs")
        steps = next(iter(jobs.values())).get("steps") or []
        names = " ".join(str(s.get("name", "")) for s in steps)
        self.assertIn("Build release APK", names)
        self.assertIn("Publish GitHub Release", names)


class GradleLocatorTest(unittest.TestCase):
    def test_find_gradle_is_directly_executable(self):
        """回归：Windows 上不能返回无扩展名的 bin/gradle，subprocess 会 WinError 193。"""
        import release  # noqa: PLC0415

        path = release.find_gradle()
        self.assertTrue(path == "gradle" or Path(path).exists(), f"gradle 路径不存在：{path}")
        if os.name == "nt" and path != "gradle":
            self.assertTrue(path.lower().endswith((".bat", ".exe")),
                            f"Windows 上无法直接执行：{path}")


class ReleaseScriptDryRunTest(unittest.TestCase):
    def _hash(self, path: Path) -> str:
        return hashlib.sha256(path.read_bytes()).hexdigest()

    def test_dry_run_changes_nothing(self):
        before_gradle = self._hash(GRADLE_FILE)
        before_tags = subprocess.run(["git", "tag"], cwd=str(ROOT),
                                     capture_output=True, text=True).stdout.split()
        before_head = subprocess.run(["git", "rev-parse", "HEAD"], cwd=str(ROOT),
                                     capture_output=True, text=True).stdout.strip()

        result = subprocess.run(
            [sys.executable, str(HERE / "release.py"), "--part", "patch",
             "--repo", "someone/Peak", "--dry-run"],
            cwd=str(ROOT), capture_output=True, text=True, encoding="utf-8", errors="replace")

        self.assertEqual(0, result.returncode, result.stderr)
        out = result.stdout
        self.assertIn("[dry-run]", out)
        # 期望值按当前版本动态算，避免版本前进后测试自身失效
        cur_code, cur_name = vu.read_gradle_version(GRADLE_FILE.read_text(encoding="utf-8"))
        self.assertIn("v" + vu.bump(cur_name, "patch"), out)
        self.assertIn(f"versionCode={vu.next_version_code(cur_code)}", out.replace(" ", ""))
        self.assertIn("未修改任何文件", out)

        # 文件、tag、HEAD 都不能变
        self.assertEqual(before_gradle, self._hash(GRADLE_FILE), "dry-run 改动了 build.gradle.kts")
        after_tags = subprocess.run(["git", "tag"], cwd=str(ROOT),
                                    capture_output=True, text=True).stdout.split()
        self.assertEqual(before_tags, after_tags, "dry-run 创建了 tag")
        after_head = subprocess.run(["git", "rev-parse", "HEAD"], cwd=str(ROOT),
                                    capture_output=True, text=True).stdout.strip()
        self.assertEqual(before_head, after_head, "dry-run 产生了提交")

    def test_dry_run_default_goes_through_ci(self):
        result = subprocess.run(
            [sys.executable, str(HERE / "release.py"), "--part", "patch",
             "--repo", "someone/Peak", "--dry-run"],
            cwd=str(ROOT), capture_output=True, text=True, encoding="utf-8", errors="replace",
            env={**os.environ, "GH_TOKEN": "dummy-token-for-dry-run"})
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("由 Actions 构建并发布", result.stdout)
        self.assertIn("等 CI 并校验", result.stdout)

    def test_dry_run_local_publish_keeps_offline_path(self):
        result = subprocess.run(
            [sys.executable, str(HERE / "release.py"), "--part", "patch",
             "--repo", "someone/Peak", "--local-publish", "--dry-run"],
            cwd=str(ROOT), capture_output=True, text=True, encoding="utf-8", errors="replace",
            env={**os.environ, "GH_TOKEN": "dummy-token-for-dry-run"})
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("由本机构建并上传资产", result.stdout)

    def test_publish_script_supports_no_release(self):
        text = (HERE / "publish_release.py").read_text(encoding="utf-8")
        self.assertIn('"--no-release"', text)
        self.assertIn("if args.no_release:", text)

    def test_version_must_increase(self):
        result = subprocess.run(
            [sys.executable, str(HERE / "release.py"), "--version", "0.9.0", "--dry-run"],
            cwd=str(ROOT), capture_output=True, text=True, encoding="utf-8", errors="replace")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("必须大于当前", result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main(verbosity=2)