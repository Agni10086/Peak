#!/usr/bin/env python3
"""把本地签名材料写成 GitHub Actions Secrets（一次性配置，可重复执行以轮换）。

密钥本身不会进入仓库：本脚本只读仓库外的 peak-release.jks 与 keystore.properties，
用仓库公钥做 sealed box 加密后 PUT 到 Actions Secrets API。

用法：
  set GH_TOKEN=...
  python scripts/set_actions_secrets.py --repo Agni10086/Peak
"""

import argparse
import base64
import json
import os
import sys
from pathlib import Path

import urllib.request

ROOT = Path(__file__).resolve().parent.parent
JKS = ROOT / "peak-release.jks"
PROPS = ROOT / "keystore.properties"
API = "https://api.github.com"


def token() -> str:
    t = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if not t:
        sys.exit("缺少 GH_TOKEN 环境变量")
    return t.strip()


def api(method: str, path: str, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(
        API + path, data=data, method=method,
        headers={
            "Authorization": f"token {token()}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "Content-Type": "application/json",
            "User-Agent": "PeakReleaseBot/1.0",
        },
    )
    with urllib.request.urlopen(req, timeout=60) as resp:
        payload = resp.read()
        return json.loads(payload) if payload else {}


def read_props() -> dict:
    if not PROPS.exists():
        sys.exit("缺少 keystore.properties（不入库，只在本地）")
    props = {}
    for line in PROPS.read_text(encoding="utf-8").splitlines():
        if "=" in line and not line.strip().startswith("#"):
            k, v = line.split("=", 1)
            props[k.strip()] = v.strip()
    return props


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True)
    args = ap.parse_args()

    try:
        from nacl.public import PublicKey, SealedBox
    except ImportError:
        sys.exit("需要 PyNaCl：python -m pip install pynacl")

    if not JKS.exists():
        sys.exit("缺少 peak-release.jks")
    props = read_props()
    for key in ("storePassword", "keyAlias", "keyPassword"):
        if not props.get(key):
            sys.exit(f"keystore.properties 缺少 {key}")

    payload = {
        "ANDROID_KEYSTORE_BASE64": base64.b64encode(JKS.read_bytes()).decode("ascii"),
        "ANDROID_KEYSTORE_PASSWORD": props["storePassword"],
        "ANDROID_KEY_ALIAS": props["keyAlias"],
        "ANDROID_KEY_PASSWORD": props["keyPassword"],
    }

    pk = api("GET", f"/repos/{args.repo}/actions/secrets/public-key")
    sealed = SealedBox(PublicKey(base64.b64decode(pk["key"])))
    for name, value in payload.items():
        enc = base64.b64encode(sealed.encrypt(value.encode("utf-8"))).decode("ascii")
        api("PUT", f"/repos/{args.repo}/actions/secrets/{name}",
            {"encrypted_value": enc, "key_id": pk["key_id"]})
        print(f"已写入 secret：{name}（{len(value)} 字符）")

    existing = api("GET", f"/repos/{args.repo}/actions/secrets")["secrets"]
    print("仓库现有 secrets：" + ", ".join(s["name"] for s in existing))
    return 0


if __name__ == "__main__":
    sys.exit(main())