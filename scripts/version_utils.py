"""版本号读写与递增规则（纯函数，便于单测）。

规则：
  - versionName 采用 major.minor.patch 三段
  - versionCode 单调递增，每次发版 +1
  - tag 一律 vX.Y.Z
"""

import re

_VERSION_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")
_CODE_RE = re.compile(r"versionCode\s*=\s*(\d+)")
_NAME_RE = re.compile(r'versionName\s*=\s*"([^"]+)"')


class VersionError(ValueError):
    pass


def parse_version(text: str) -> tuple[int, int, int]:
    """'1.2.3' -> (1, 2, 3)；格式不对直接报错，不做静默修补。"""
    m = _VERSION_RE.match(text.strip())
    if not m:
        raise VersionError(f"版本号必须是 X.Y.Z 三段：{text!r}")
    return int(m.group(1)), int(m.group(2)), int(m.group(3))


def format_version(parts: tuple[int, int, int]) -> str:
    return ".".join(str(p) for p in parts)


def bump(text: str, part: str = "patch") -> str:
    """按 patch / minor / major 递增，返回新版本号。"""
    major, minor, patch = parse_version(text)
    if part == "patch":
        patch += 1
    elif part == "minor":
        minor += 1
        patch = 0
    elif part == "major":
        major += 1
        minor = 0
        patch = 0
    else:
        raise VersionError(f"未知的递增类型：{part}")
    return format_version((major, minor, patch))


def tag_for(version: str) -> str:
    parse_version(version)  # 校验
    return f"v{version}"


def next_version_code(current: int) -> int:
    if current < 1:
        raise VersionError("versionCode 必须 >= 1")
    return current + 1


def read_gradle_version(text: str) -> tuple[int, str]:
    """从 build.gradle.kts 文本里读出 (versionCode, versionName)。"""
    code = _CODE_RE.search(text)
    name = _NAME_RE.search(text)
    if not code or not name:
        raise VersionError("build.gradle.kts 里找不到 versionCode / versionName")
    parse_version(name.group(1))
    return int(code.group(1)), name.group(1)


def rewrite_gradle_version(text: str, version_code: int, version_name: str) -> str:
    """只替换 versionCode 与 versionName 两行，其余内容保持原样。"""
    parse_version(version_name)
    new_text, code_hits = _CODE_RE.subn(f"versionCode = {version_code}", text, count=1)
    if code_hits != 1:
        raise VersionError("versionCode 替换失败")
    new_text, name_hits = _NAME_RE.subn(f'versionName = "{version_name}"', new_text, count=1)
    if name_hits != 1:
        raise VersionError("versionName 替换失败")
    return new_text