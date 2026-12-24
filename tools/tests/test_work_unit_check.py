#!/usr/bin/env python3
"""tools/work_unit_check.py の検査（並列・使用割合・作業量の不足）を試験する。

試験の対象:
- 並列の数が未指定・8 未満（理由なし）の時に終了コード 2 で止まること、8 件なら並列の検査では止まらないこと。
- haiku の割合が 90% 未満の時に終了コード 1 で止まり、90% ちょうどは通ること。
- 目安 5000 行に届かない時に不足の行数を表示し、理由が無ければ 1、理由があれば 0 を返すこと。
実行: python3 -m unittest tools/tests/test_work_unit_check.py -v
"""
import contextlib
import io
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

# 検査するスクリプトの場所（この試験ファイルから見た相対位置）
SCRIPT_PATH = Path(__file__).resolve().parents[1] / "work_unit_check.py"
# git の差分を数えるため、リポジトリの直下（tools の親）で実行する
REPO_ROOT = Path(__file__).resolve().parents[2]
# tools ディレクトリを import 経路に入れて、スクリプトの関数を直接呼ぶ
sys.path.insert(0, str(SCRIPT_PATH.parent))

import work_unit_check  # noqa: E402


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
        self.assertIn("並列が 8〜12 の外", result.stdout)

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


def write_models(tasks_dir: str, models: list) -> None:
    """{"責務": "一時フォルダに、模型ごとに 1 件ずつ記録（.output）を書く"}

    引数:
        tasks_dir: 記録を書くフォルダのパス。
        models: 各記録の requestedModel の値のリスト（例: ["claude-haiku-5-5"]）。
    戻り値:
        なし。
    副作用:
        tasks_dir の中に task_<番号>.output を作る。
    """
    for index, model in enumerate(models):
        path = os.path.join(tasks_dir, f"task_{index}.output")
        with open(path, "w", encoding="utf-8") as handle:
            handle.write('{"type": "agent", "requestedModel": "%s"}\n' % model)


def run_main(models: list, changed: tuple, *args: str):
    """{"責務": "work_unit_check.main を同じプロセスで実行し、終了コード・表示・行数の取得の呼び出しを返す"}

    引数:
        models: 記録フォルダに書く模型のリスト（空なら記録は無い）。
        changed: changed_lines が返す (追加, 削除, ファイル数) の固定値。
        args: スクリプトに渡す追加の引数（--parallel など）。
    戻り値:
        (終了コード, 標準出力の文字列, changed_lines のモック) の組。
    副作用:
        一時フォルダを作って --tasks-dir に渡す（終了時に削除する）。git は実行しない（changed_lines を差し替える）。
    """
    with tempfile.TemporaryDirectory() as tasks_dir:
        write_models(tasks_dir, models)
        argv = ["work_unit_check.py", "--base", "HEAD", "--tasks-dir", tasks_dir, *args]
        with mock.patch.object(sys, "argv", argv), \
                mock.patch.object(work_unit_check, "changed_lines", return_value=changed) as fake:
            with contextlib.redirect_stdout(io.StringIO()) as out:
                exit_code = work_unit_check.main()
    return exit_code, out.getvalue(), fake


class ShortfallTest(unittest.TestCase):
    """{"責務": "作業量が目安 5000 行に届かない時の不足の表示と終了コードを確かめる"}"""

    def test_shortfall_without_reason_exits_1(self):
        """{"処理": "合計 3500 行（不足 1500 行）で理由が無い時、終了コード 1 と不足の行数が表示されることを確かめる"}"""
        code, out, _ = run_main([], (3000, 500, 4), "--parallel", "8")
        self.assertEqual(code, 1, msg=out)
        self.assertIn("不足 1500 行", out)
        self.assertIn("--reason", out)

    def test_shortfall_with_reason_exits_0(self):
        """{"処理": "不足の時に --reason を付けると終了コード 0 になり、不足の行数と理由が表示されることを確かめる"}"""
        code, out, _ = run_main([], (3000, 500, 4), "--parallel", "8", "--reason", "依存の先頭待ち")
        self.assertEqual(code, 0, msg=out)
        self.assertIn("不足 1500 行", out)
        self.assertIn("理由: 依存の先頭待ち", out)

    def test_blank_reason_does_not_count(self):
        """{"処理": "空白だけの --reason は理由として扱わず、不足の時に終了コード 1 になることを確かめる"}"""
        code, out, _ = run_main([], (3000, 500, 4), "--parallel", "8", "--reason", "   ")
        self.assertEqual(code, 1, msg=out)

    def test_reaching_target_exits_0(self):
        """{"処理": "合計がちょうど 5000 行なら目安に届いたとして終了コード 0 になり、不足の表示が出ないことを確かめる"}"""
        code, out, _ = run_main([], (4000, 1000, 5), "--parallel", "8")
        self.assertEqual(code, 0, msg=out)
        self.assertIn("目安に届いています", out)
        self.assertNotIn("不足", out)

    def test_changed_lines_sums_numstat_and_skips_binary(self):
        """{"処理": "git の numstat の出力から追加・削除・ファイル数を合計し、バイナリ（-）の行を数えないことを確かめる"}"""
        fake_stdout = "10\t2\ta.py\n-\t-\tb.png\n3\t0\tc.md\n"
        with mock.patch.object(work_unit_check.subprocess, "run") as fake_run:
            fake_run.return_value = mock.Mock(stdout=fake_stdout)
            result = work_unit_check.changed_lines("BASE123")
        self.assertEqual(result, (13, 2, 2))
        self.assertIn("BASE123", fake_run.call_args.args[0])


class HaikuGateTest(unittest.TestCase):
    """{"責務": "haiku の割合が 90% 未満の時に失敗し、90% ちょうどは通ることを確かめる"}"""

    def test_sonnet_majority_exits_1_before_counting_lines(self):
        """{"処理": "haiku が 5 件・sonnet が 5 件（50%）の時、終了コード 1 になり、行数の集計に進まないことを確かめる"}"""
        models = ["claude-haiku-5-5"] * 5 + ["claude-sonnet-5-6"] * 5
        code, out, fake = run_main(models, (9999, 0, 1), "--parallel", "8")
        self.assertEqual(code, 1, msg=out)
        self.assertIn("使用割合の目安を下回っています", out)
        fake.assert_not_called()

    def test_share_exactly_90_percent_passes(self):
        """{"処理": "haiku が 9 件・sonnet が 1 件（90%）の時、使用割合の検査を通り、行数の目安で終了コード 0 になることを確かめる"}"""
        models = ["claude-haiku-5-5"] * 9 + ["claude-sonnet-5-6"]
        code, out, fake = run_main(models, (5000, 0, 1), "--parallel", "8")
        self.assertEqual(code, 0, msg=out)
        self.assertIn("90.0%", out)
        fake.assert_called_once()

    def test_no_records_passes_gate(self):
        """{"処理": "記録が 1 件も無い時は使用割合の検査を判定せず、行数の目安で終了コード 0 になることを確かめる"}"""
        code, out, _ = run_main([], (5000, 0, 1), "--parallel", "8")
        self.assertEqual(code, 0, msg=out)


class ParallelReasonTest(unittest.TestCase):
    """{"責務": "並列が 8 未満でも --reason-parallel に理由があれば通ることを確かめる"}"""

    def test_parallel_3_with_reason_passes_parallel_gate(self):
        """{"処理": "並列 3 でも理由を付ければ並列の検査を通り、理由が表示されて終了コード 0 になることを確かめる"}"""
        code, out, _ = run_main([], (5000, 0, 1), "--parallel", "3", "--reason-parallel", "依存が 3 件だけ")
        self.assertEqual(code, 0, msg=out)
        self.assertIn("並列の理由: 依存が 3 件だけ", out)

    def test_parallel_3_blank_reason_exits_2(self):
        """{"処理": "並列 3 で空白だけの --reason-parallel は理由と認めず、終了コード 2 になることを確かめる"}"""
        code, out, _ = run_main([], (5000, 0, 1), "--parallel", "3", "--reason-parallel", "  ")
        self.assertEqual(code, 2, msg=out)


if __name__ == "__main__":
    unittest.main()
