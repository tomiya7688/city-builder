#!/usr/bin/env python3
"""高速・省トークンで開発中の検証を実行する補助スクリプト。

使い方:
  python tools/verify.py --fast                # 規約・境界・リンク・高速Pythonテスト
  python tools/verify.py --module process      # 特定モジュールのテスト + 規約・境界
  python tools/verify.py --module ui --test '*Camera*'
  python tools/verify.py --full                # ./gradlew check + Python全テスト（重め）
"""
import argparse
import glob
import os
import subprocess
import sys
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parent.parent


def find_jdk21() -> str | None:
    """JDK 21 のホームディレクトリを探す。見つかればパス、無ければ None を返す。"""
    candidates = []
    if os.environ.get("JAVA_HOME"):
        candidates.append(os.environ["JAVA_HOME"])
    candidates.extend(sorted(glob.glob(r"E:\program_files\soft\IDE\compiler\jdk-21\*")))
    candidates.extend(sorted(glob.glob(str(Path.home() / ".jdks" / "*21*"))))
    for path in candidates:
        p = Path(path)
        java_bin = p / "bin" / ("javac.exe" if os.name == "nt" else "javac")
        if java_bin.is_file():
            return str(p)
    return None


def gradle_cmd(args: list[str]) -> list[str]:
    """OS に応じた Gradle ラッパーのコマンド列を返す。"""
    wrapper = "gradlew.bat" if os.name == "nt" else "./gradlew"
    return [str(ROOT / wrapper), *args, "--no-daemon", "--console=plain"]


def failure_summary(output: str, root: Path = ROOT) -> list[str]:
    """失敗の出力から雑音（JVM の環境の通知・スタックの行）を除き、落ちた試験の名前と理由を足す。"""
    lines = [line for line in output.strip().splitlines()
             if not line.startswith("Picked up ") and not line.lstrip().startswith("at ")]
    failed = []
    for report in sorted(root.glob("*/build/test-results/test/*.xml")):
        for case in ElementTree.parse(report).getroot().iter("testcase"):
            failure = case.find("failure")
            if failure is not None:
                message = (failure.get("message") or "").splitlines()[:1]
                failed.append(f"{case.get('classname')}.{case.get('name')}: {''.join(message)[:200]}")
    return lines[-25:] + failed[:20]


def run_step(label: str, cmd: list[str], env: dict[str, str]) -> bool:
    """コマンドを実行し、成否と失敗時の末尾ログだけを表示する。"""
    print(f"[RUN] {label}: {' '.join(cmd)}", flush=True)
    proc = subprocess.run(cmd, cwd=ROOT, env=env, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if proc.returncode == 0:
        print(f"[OK]  {label}")
        return True
    print(f"[FAIL] {label} (exit={proc.returncode})")
    for line in failure_summary(proc.stdout + "\n" + proc.stderr):
        print("  " + line)
    return False


def main() -> int:
    """引数に応じて高速検証・モジュール検証・全体検証を実行する。"""
    parser = argparse.ArgumentParser(description="City Builder 検証ランナー")
    parser.add_argument("--fast", action="store_true", help="規約・境界・リンク・軽量Pythonテスト")
    parser.add_argument("--full", action="store_true", help="gradlew check + Python全テスト")
    parser.add_argument("--module", default="", help="テスト対象のGradleモジュール（例: process, ui）")
    parser.add_argument("--test", default="", help="--tests フィルタ（--module と併用）")
    parser.add_argument("--python", action="store_true", help="Python テスト群を実行")
    args = parser.parse_args()

    if not any([args.fast, args.full, args.module, args.python]):
        args.fast = True

    env = os.environ.copy()
    env["PYTHONUTF8"] = "1"
    jdk21 = find_jdk21()
    if jdk21:
        env["JAVA_HOME"] = jdk21
        env["PATH"] = str(Path(jdk21) / "bin") + os.pathsep + env.get("PATH", "")

    ok = True
    py = sys.executable

    if args.fast or args.full:
        ok &= run_step("check_rules.py", [py, "tools/check_rules.py"], env)
        ok &= run_step("check_links.py", [py, "tools/check_links.py", "AGENTS.md", "docs/README.md"], env)
        ok &= run_step("tools root tests", [py, "-m", "unittest", "discover", "-s", "tools", "-p", "test_*.py"], env)
        ok &= run_step("tools/tests", [py, "-m", "unittest", "discover", "-s", "tools/tests", "-p", "test_*.py"], env)

    if args.python or args.full:
        ok &= run_step("tools/gameplay", [py, "-m", "unittest", "discover", "-s", "tools/gameplay", "-p", "test_*.py"], env)
        ok &= run_step("tools/gui/design_judge", [py, "-m", "unittest", "discover", "-s", "tools/gui/design_judge", "-p", "test_*.py"], env)

    if args.module:
        tasks = ["verifyModuleBoundaries", "checkCodingRules", f":{args.module}:test"]
        if args.test:
            tasks.extend(["--tests", args.test])
        ok &= run_step(f"gradle :{args.module}:test", gradle_cmd(tasks), env)

    if args.full:
        ok &= run_step("gradle check", gradle_cmd(["check"]), env)

    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
