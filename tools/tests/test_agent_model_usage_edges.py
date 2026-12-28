#!/usr/bin/env python3
"""tools/agent_model_usage.py の境界（既存の test_agent_model_usage.py と重ならない部分）を試験する。

試験の対象:
- haiku が一件も無い時は割合 0 となり、終了コード 1 になること。
- 模型名の表記の揺れ（大文字、接尾辞、requestedModel の欠落や null）の数え方。
- 記録のフォルダが無い時の扱い、--min-haiku-share の境界値、文字コードが壊れた記録の扱い。
一時データは tempfile の一時フォルダに作り、試験の終了時に削除する（リポジトリの中には作らない）。
実行: python3 tools/tests/test_agent_model_usage_edges.py
"""
import contextlib
import io
import os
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


def write_output(tasks_dir: str, name: str, body: str) -> None:
    """{"責務": "一時フォルダに、指定の本文で記録ファイルを 1 件書く"}

    引数:
        tasks_dir: 記録を書くフォルダのパス。
        name: 記録ファイルの名前（例: task_0.output）。
        body: 記録ファイルの本文。
    戻り値:
        なし。
    副作用:
        tasks_dir の中に name のファイルを作る。
    """
    with open(os.path.join(tasks_dir, name), "w", encoding="utf-8") as handle:
        handle.write(body)


def run_main(tasks_dir: str, *extra: str):
    """{"責務": "main を引数付きで呼び、終了コードと標準出力を返す"}

    引数:
        tasks_dir: --tasks-dir に渡すフォルダのパス。
        extra: 追加の引数（例: "--min-haiku-share", "1.0"）。
    戻り値:
        (終了コード, 標準出力の文字列) の組。
    副作用:
        標準出力を取り込むため、一時的に差し替える（終了時に元へ戻す）。
    """
    argv = ["agent_model_usage.py", "--tasks-dir", tasks_dir, *extra]
    with mock.patch.object(sys, "argv", argv):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            exit_code = agent_model_usage.main()
    return exit_code, out.getvalue()


class NoHaikuTest(unittest.TestCase):
    """{"責務": "haiku が一件も無い時の割合と判定（既定の 90% で不合格）を確かめる"}"""

    def test_only_sonnet_gives_zero_share_and_fails(self):
        """{"処理": "sonnet だけの記録 2 件では割合が 0.0 になり、main が 1 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_output(tasks_dir, "task_0.output", '{"requestedModel": "claude-sonnet-5-6"}\n')
            write_output(tasks_dir, "task_1.output", '{"requestedModel": "claude-sonnet-5-6"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"claude-sonnet-5-6": 2}))
            self.assertEqual(agent_model_usage.haiku_share(counts), 0.0)

            exit_code, out = run_main(tasks_dir)
            self.assertEqual(exit_code, 1, msg=out)
            self.assertIn("0.0%", out)

    def test_zero_share_passes_when_threshold_is_zero(self):
        """{"処理": "--min-haiku-share 0 の時は haiku が 0 件でも割合 0.0 が目安 0 以上なので main が 0 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_output(tasks_dir, "task_0.output", '{"requestedModel": "claude-opus-5-6"}\n')
            exit_code, out = run_main(tasks_dir, "--min-haiku-share", "0")
            self.assertEqual(exit_code, 0, msg=out)


class ModelNameVariantTest(unittest.TestCase):
    """{"責務": "模型名の表記の揺れが haiku として数えられるかを確かめる"}"""

    def test_haiku_match_is_case_sensitive(self):
        """{"処理": "大文字の Haiku を含む名前は 'haiku' の部分一致に当たらず、割合の分子に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_output(tasks_dir, "task_0.output", '{"requestedModel": "Claude-Haiku-5-5"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"Claude-Haiku-5-5": 1}))
            self.assertEqual(agent_model_usage.haiku_share(counts), 0.0)

    def test_suffixed_haiku_name_counts_as_haiku(self):
        """{"処理": "[1m] などの接尾辞が付いた haiku の名前も部分一致で haiku として数えられることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_output(tasks_dir, "task_0.output", '{"requestedModel": "claude-haiku-5-5[1m]"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(agent_model_usage.haiku_share(counts), 1.0)

    def test_missing_or_null_requested_model_is_not_counted(self):
        """{"処理": "requestedModel が無い記録と null の記録は数えず、他の記録だけで割合を求めることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_output(tasks_dir, "task_0.output", '{"type": "agent"}\n')
            write_output(tasks_dir, "task_1.output", '{"requestedModel": null}\n')
            write_output(tasks_dir, "task_2.output", '{"requestedModel": "claude-haiku-5-5"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"claude-haiku-5-5": 1}))
            self.assertEqual(agent_model_usage.haiku_share(counts), 1.0)

    def test_spacing_variants_inside_json_are_counted(self):
        """{"処理": "コロンの前後に空白が無い記録と、空白が多い記録も requestedModel として数えられることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            write_output(tasks_dir, "task_0.output", '{"requestedModel":"claude-haiku-5-5"}\n')
            write_output(tasks_dir, "task_1.output", '{"requestedModel"   :   "claude-haiku-5-5"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"claude-haiku-5-5": 2}))

    def test_multiple_records_in_one_file_are_all_counted(self):
        """{"処理": "一つの .output に requestedModel が 3 件あれば、3 件とも数えることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            body = (
                '{"requestedModel": "claude-haiku-5-5"}\n'
                '{"requestedModel": "claude-haiku-5-5"}\n'
                '{"requestedModel": "claude-sonnet-5-6"}\n'
            )
            write_output(tasks_dir, "task_0.output", body)
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(sum(counts.values()), 3)
            self.assertAlmostEqual(agent_model_usage.haiku_share(counts), 2 / 3)


class FolderAndInputEdgeTest(unittest.TestCase):
    """{"責務": "記録のフォルダの状態と、入力の文字コード・階層の扱いを確かめる"}"""

    def test_missing_tasks_dir_is_not_judged(self):
        """{"処理": "存在しないフォルダを渡すと glob が空を返し、割合 1.0 として main が 0 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as parent:
            missing = os.path.join(parent, "does-not-exist")
            counts = agent_model_usage.count_models(missing)
            self.assertEqual(counts, Counter())
            exit_code, out = run_main(missing)
            self.assertEqual(exit_code, 0, msg=out)
            self.assertIn("100.0%", out)

    def test_subdirectory_outputs_are_not_counted(self):
        """{"処理": "tasks-dir の下の子フォルダにある .output は数えない（直下だけを見る）ことを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            nested = os.path.join(tasks_dir, "nested")
            os.mkdir(nested)
            write_output(nested, "task_0.output", '{"requestedModel": "claude-opus-5-6"}\n')
            write_output(tasks_dir, "task_1.output", '{"requestedModel": "claude-haiku-5-5"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"claude-haiku-5-5": 1}))

    def test_invalid_utf8_bytes_do_not_stop_counting(self):
        """{"処理": "文字コードが壊れたバイトを含む記録があっても、errors=replace で読み、requestedModel を数えることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            path = os.path.join(tasks_dir, "task_0.output")
            with open(path, "wb") as handle:
                handle.write(b'\xff\xfe broken \x80\n{"requestedModel": "claude-haiku-5-5"}\n')
            counts = agent_model_usage.count_models(tasks_dir)
            self.assertEqual(counts, Counter({"claude-haiku-5-5": 1}))
            self.assertEqual(agent_model_usage.haiku_share(counts), 1.0)


class ThresholdBoundaryTest(unittest.TestCase):
    """{"責務": "--min-haiku-share の境界値で合否が変わることを確かめる"}"""

    def test_nine_of_ten_fails_when_threshold_is_100_percent(self):
        """{"処理": "haiku 9 件と sonnet 1 件（90%）は、--min-haiku-share 1.0 では不合格（終了コード 1）になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            body = ''.join('{"requestedModel": "claude-haiku-5-5"}\n' for _ in range(9))
            write_output(tasks_dir, "task_0.output", body + '{"requestedModel": "claude-sonnet-5-6"}\n')
            exit_code, out = run_main(tasks_dir, "--min-haiku-share", "1.0")
            self.assertEqual(exit_code, 1, msg=out)
            self.assertIn("目安 100% 以上", out)

    def test_threshold_is_inclusive_for_exact_share(self):
        """{"処理": "haiku 2 件と sonnet 2 件（50%）は、--min-haiku-share 0.5 ちょうどで合格（終了コード 0）になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            body = (
                '{"requestedModel": "claude-haiku-5-5"}\n'
                '{"requestedModel": "claude-haiku-5-5"}\n'
                '{"requestedModel": "claude-sonnet-5-6"}\n'
                '{"requestedModel": "claude-sonnet-5-6"}\n'
            )
            write_output(tasks_dir, "task_0.output", body)
            exit_code, out = run_main(tasks_dir, "--min-haiku-share", "0.5")
            self.assertEqual(exit_code, 0, msg=out)
            self.assertIn("50.0%", out)


if __name__ == "__main__":
    unittest.main()
