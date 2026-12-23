#!/usr/bin/env python3
"""tools/work_unit_check.py の並列の検査（--parallel / --reason-parallel）を試験する。

試験の対象: 並列の数が未指定・8 未満（理由なし）の時に終了コード 2 で止まること、
8 件なら並列の検査では止まらないこと。
実行: python3 tools/tests/test_work_unit_check.py
"""
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

# 検査するスクリプトの場所（この試験ファイルから見た相対位置）
SCRIPT_PATH = Path(__file__).resolve().parents[1] / "work_unit_check.py"
# git の差分を数えるため、リポジトリの直下（tools の親）で実行する
REPO_ROOT = Path(__file__).resolve().parents[2]


def run_check(*extra_args: str) -> subprocess.CompletedProcess:
    """work_unit_check.py を子プロセスで実行し、結果を返す。

    引数:
        extra_args: スクリプトに渡す追加の引数（--parallel など）。
    戻り値:
        subprocess.CompletedProcess（returncode・stdout・stderr を含む）。
    副作用:
        一時フォルダを作って --tasks-dir に渡す（試験の終了時に削除する）。
    """
    with tempfile.TemporaryDirectory() as tasks_dir:
        cmd = [
            sys.executable,
            str(SCRIPT_PATH),
            "--base", "HEAD",
            "--tasks-dir", tasks_dir,
            *extra_args,
        ]
        return subprocess.run(
            cmd,
            cwd=str(REPO_ROOT),
            capture_output=True,
            text=True,
            encoding="utf-8",
            env={**os.environ, "PYTHONIOENCODING": "utf-8"},
        )


class ParallelGateTest(unittest.TestCase):
    """{"責務": "並列の検査（--parallel）が 8 件の目安を守らせることを確かめる"}"""

    def test_parallel_3_without_reason_exits_2(self):
        """{"処理": "8 未満（3）で --reason-parallel を付けないと終了コード 2 になることを確かめる"}"""
        result = run_check("--parallel", "3")
        self.assertEqual(result.returncode, 2, msg=result.stdout + result.stderr)
        self.assertIn("並列が 8 未満", result.stdout)

    def test_parallel_8_does_not_fail_parallel_gate(self):
        """{"処理": "8 件なら並列の検査で止まらず、終了コードが 2 にならないことを確かめる。行数の不足で 1 になるのは許す"}"""
        result = run_check("--parallel", "8")
        # 並列の検査で止まった時は終了コード 2 と「並列が 8 未満」が出る
        self.assertNotIn("並列が 8 未満", result.stdout)
        self.assertNotIn("並列が 8 未満", result.stderr)
        if "並列" not in result.stderr:
            self.assertNotEqual(result.returncode, 2, msg=result.stdout + result.stderr)

    def test_parallel_missing_exits_2(self):
        """{"処理": "--parallel を付けない時に終了コード 2 で止まり、未指定の表示が出ることを確かめる"}"""
        result = run_check()
        self.assertEqual(result.returncode, 2, msg=result.stdout + result.stderr)
        self.assertIn("並列の数が未指定", result.stdout)


if __name__ == "__main__":
    unittest.main()
