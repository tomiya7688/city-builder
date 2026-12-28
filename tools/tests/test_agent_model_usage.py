#!/usr/bin/env python3
"""tools/agent_model_usage.py の集計（count_models・haiku_share・main の判定）を試験する。

試験の対象: haiku の割合が 90% 以上なら終了コード 0、90% 未満なら 1、
記録が無い時は割合を 1 として判定しないこと（終了コード 0）。
一時データは tempfile の一時フォルダに作り、試験の終了時に削除する（リポジトリの中には作らない）。
実行: python3 tools/tests/test_agent_model_usage.py
"""
import contextlib
import io
import os
import subprocess
import sys
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from unittest import mock

# 検査するスクリプトの場所（この試験ファイルから見た相対位置）
SCRIPT_PATH = Path(__file__).resolve().parents[1] / "agent_model_usage.py"
# tools ディレクトリを import 経路に入れて、スクリプトの関数を直接呼ぶ
sys.path.insert(0, str(SCRIPT_PATH.parent))

import agent_model_usage  # noqa: E402


def write_records(tasks_dir: str, models: list) -> None:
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


class HaikuShareTest(unittest.TestCase):
    """{"責務": "haiku の割合の計算（haiku_share）と、記録の数え方（count_models）を確かめる"}"""

    def test_share_exactly_90_percent_passes_gate(self):
        """{"処理": "haiku が 9 件、sonnet が 1 件（90%）の時、割合が 0.9 になり main が 0 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_records(tasks_dir, ["claude-haiku-5-5"] * 9 + ["claude-sonnet-5-6"])
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(sum(counts.values()), 10)
            self.assertAlmostEqual(agent_model_usage.haiku_share(counts), 0.9)

            with mock.patch.object(sys, "argv", ["agent_model_usage.py", "--tasks-dir", tasks_dir]):
                with contextlib.redirect_stdout(io.StringIO()) as out:
                    exit_code = agent_model_usage.main()
            self.assertEqual(exit_code, 0, msg=out.getvalue())
            self.assertIn("90.0%", out.getvalue())

    def test_share_below_90_percent_fails_gate(self):
        """{"処理": "haiku が 8 件、sonnet が 2 件（80%）の時、main が 1 を返し、下回りの表示が出ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_records(tasks_dir, ["claude-haiku-5-5"] * 8 + ["claude-sonnet-5-6"] * 2)
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertAlmostEqual(agent_model_usage.haiku_share(counts), 0.8)

            with mock.patch.object(sys, "argv", ["agent_model_usage.py", "--tasks-dir", tasks_dir]):
                with contextlib.redirect_stdout(io.StringIO()) as out:
                    exit_code = agent_model_usage.main()
            self.assertEqual(exit_code, 1, msg=out.getvalue())
            self.assertIn("目安を下回っています", out.getvalue())

    def test_no_records_is_not_judged(self):
        """{"処理": "記録が 1 件も無い時、割合は 1.0 として扱われ（判定しない）、main が 0 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter())
            self.assertEqual(agent_model_usage.haiku_share(counts), 1.0)

            with mock.patch.object(sys, "argv", ["agent_model_usage.py", "--tasks-dir", tasks_dir]):
                with contextlib.redirect_stdout(io.StringIO()) as out:
                    exit_code = agent_model_usage.main()
            self.assertEqual(exit_code, 0, msg=out.getvalue())

    def test_only_output_files_are_counted(self):
        """{"処理": "拡張子が .output 以外のファイルは数えず、.output の記録だけを数えることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_records(tasks_dir, ["claude-haiku-5-5"])
            with open(os.path.join(tasks_dir, "note.txt"), "w", encoding="utf-8") as handle:
                handle.write('"requestedModel": "claude-opus-5-6"\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"claude-haiku-5-5": 1}))
            self.assertEqual(agent_model_usage.haiku_share(counts), 1.0)


class HelpTest(unittest.TestCase):
    """{"責務": "スクリプトの --help が正しく動き、使い方を表示することを確かめる"}"""

    def test_help_runs(self):
        """{"処理": "--help を子プロセスで実行し、終了コード 0 と --tasks-dir の説明が出ることを確かめる"}"""
        result = subprocess.run(
            [sys.executable, str(SCRIPT_PATH), "--help"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            env={**os.environ, "PYTHONIOENCODING": "utf-8"},
        )
        self.assertEqual(result.returncode, 0, msg=result.stdout + result.stderr)
        self.assertIn("--tasks-dir", result.stdout)


if __name__ == "__main__":
    unittest.main()
