#!/usr/bin/env python3
"""Run the local Project Zest foundation validation suite.

This is a repeatable pre-release check. It deliberately reports unavailable
optional tooling instead of pretending that it ran. Production deployment
and live smoke tests remain separate, credentialed operations.
"""
from __future__ import annotations

import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WARNINGS: list[str] = []


def run(label: str, command: list[str], *, cwd: Path = ROOT) -> bool:
    print(f"\n== {label} ==", flush=True)
    result = subprocess.run(command, cwd=cwd)
    if result.returncode:
        print(f"FAILED: {label} (exit {result.returncode})", flush=True)
        return False
    print(f"PASS: {label}", flush=True)
    return True


def main() -> int:
    failures = 0
    required = [
        "index.html", "app.js", "sw.js", "_headers", "config.js",
        "package.json", "tools/check.py", "tools/build.py",
        ".github/workflows/ci.yml", "SECURITY_AUDIT.md",
        "tests/security-headers.test.mjs", "tests/backup.test.mjs",
    ]
    print("Project Zest Foundation — local validation")
    for name in required:
        exists = (ROOT / name).is_file()
        print(f"{'PASS' if exists else 'FAIL'}: required file {name}")
        failures += 0 if exists else 1

    if sys.version_info < (3, 10):
        print("FAIL: Python 3.10+ is required")
        failures += 1
    else:
        print(f"PASS: Python {sys.version_info.major}.{sys.version_info.minor}")

    node = shutil.which("node")
    if not node:
        print("FAIL: Node.js is required")
        failures += 1
    else:
        version = subprocess.run([node, "--version"], capture_output=True, text=True).stdout.strip()
        print(f"INFO: Node.js {version} (project requires >=22.12)")
        try:
            parts = tuple(int(x) for x in version.lstrip("v").split(".")[:2])
        except ValueError:
            parts = (0, 0)
        if parts < (22, 12):
            print("FAIL: Node.js >=22.12 is required")
            failures += 1

    package = (ROOT / "package.json").read_text(encoding="utf-8")
    if '"foundation"' not in package:
        print("FAIL: package.json is missing the foundation script")
        failures += 1
    else:
        print("PASS: foundation command is registered")

    if not (ROOT / "package-lock.json").exists():
        WARNINGS.append("package-lock.json is absent; CI currently resolves dependencies with npm install, not npm ci")

    eslint = shutil.which("eslint")
    if eslint:
        if not run("Strict ESLint", [eslint, ".", "--max-warnings", "0"]):
            failures += 1
    else:
        WARNINGS.append("ESLint is declared in devDependencies but is not installed; strict lint was not run")

    if not run("Build, version, syntax, links, headers and translation checks", [sys.executable, "tools/check.py"]):
        failures += 1
    if not run("Automated regression tests", [node, "--test"]):
        failures += 1

    print("\n== Foundation result ==")
    if failures:
        print(f"FAILED: {failures} required check(s) failed")
        return 1
    print("PASS: all available required checks completed")
    for warning in WARNINGS:
        print(f"WARNING: {warning}")
    if WARNINGS:
        print("NOTE: warnings are not represented as completed checks; resolve them before production release.")
    print("NOTE: no live deployment or external-service smoke test was performed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
