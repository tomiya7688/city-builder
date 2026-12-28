#!/usr/bin/env python3
"""tools/work_unit_report.py が、報告の表を正しく作ることを試験する。

試験の対象:
- 並列に起動した数が、申告ではなく記録（.output・計画の更新後に作られたもの）から数えられること。
- 計画の JSON の依存の無い候補の数が、表の「依存の無い候補の数」に出ること。
- サブエージェントの記録から数えた haiku の割合が、表に出ること（記録が無い時は 100%）。
- 変更行数（追加・削除・合計）が、目安に届いた時と届かない時で正しく判定されること。
- 届かず理由が無い時は「届かない」と出て、理由がある時は理由が表に入ること。
- 計画の JSON が読めない時は終了コード 2 になること。
- --parallel は任意で、与えられていて記録と違えば終了コード 2 になること。
- 値の中の「|」は表を崩さないように置き換えられること。
実行: python3 -m unittest tools/tests/test_work_unit_report.py -v
"""
import contextlib
import io
import json
import os
import sys
import tempfile
import time
import unittest
from pathlib import Path
from unittest import mock

TOOLS_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS_DIR))

import work_unit_report  # noqa: E402

# 計画の JSON の更新時刻を、記録より一時間前にそろえるための差（秒）
PLAN_AGE_SECONDS = 3600


def write_plan(folder: str, independent: list) -> str:
    """計画の JSON を一時フォルダに書き、更新時刻を一時間前にそろえて、そのパスを返す。

    引数:
        folder: 書き出し先のフォルダ。
        independent: 依存の無い候補の名前の一覧。
    戻り値:
        書いた JSON のパス。
    副作用:
        ファイルを一つ書き、その更新時刻を変える。
    """
    path = os.path.join(folder, "plan.json")
    with open(path, "w", encoding="utf-8") as fh:
        json.dump({"base": "abc123", "independent": independent, "reason": ""}, fh)
    past = time.time() - PLAN_AGE_SECONDS
    os.utime(path, (past, past))
    return path


def write_record(folder: str, name: str, model: str) -> None:
    """サブエージェントの記録（.output）を一つ書く（今の時刻の記録になる）。

    引数:
        folder: 記録のフォルダ。
        name: ファイル名（拡張子 .output は付けなくてよい）。
        model: 要求された模型の名前。
    戻り値:
        なし。
    副作用:
        ファイルを一つ書く。
    """
    with open(os.path.join(folder, name + ".output"), "w", encoding="utf-8") as fh:
        fh.write(f'{{"requestedModel": "{model}"}}\n')


def run_report(*args: str) -> tuple[int, str]:
    """work_unit_report.main を引数付きで呼び、終了コードと標準出力を返す。

    引数:
        args: コマンドラインの引数（--base などの並び）。
    戻り値:
        (終了コード, 標準出力の文字列)。
    副作用:
        sys.argv を一時的に差し替え、標準エラーを捨てる。
    """
    out = io.StringIO()
    with mock.patch.object(sys, "argv", ["work_unit_report.py", *args]):
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(io.StringIO()):
            code = work_unit_report.main()
    return code, out.getvalue()


class WorkUnitReportTest(unittest.TestCase):
    """報告の表の内容を、手で作った計画と記録で確かめる。"""

    def setUp(self) -> None:
        """一時フォルダを作り、後で消す。"""
        self._tmp = tempfile.TemporaryDirectory()
        self.folder = self._tmp.name
        self.tasks = os.path.join(self.folder, "tasks")
        os.makedirs(self.tasks)

    def tearDown(self) -> None:
        """一時フォルダを消す。"""
        self._tmp.cleanup()

    def test_table_shows_counts_share_and_lines_when_target_reached(self):
        """依存の無い候補 9 件・記録 10 件（haiku 9）・変更 5200 行なら、並列 10 件と目安に届いたことが表に出る。"""
        plan = write_plan(self.folder, [f"c{i}" for i in range(9)])
        for i in range(9):
            write_record(self.tasks, f"h{i}", "claude-haiku-5-5")
        write_record(self.tasks, "s0", "claude-sonnet-5-6")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(4000, 1200, 12)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 10 件（目安 8〜12 件） |", out)
        self.assertIn("| 依存の無い候補の数 | 9 件 |", out)
        self.assertIn("| haiku の割合 | 90.0%（記録 10 件） |", out)
        self.assertIn("| 合計行数（追加＋削除） | 5200 行（目安 5000 行） |", out)
        self.assertIn("| 目安に届いたか | 届いた（超過 200 行） |", out)

    def test_table_says_short_with_reason_when_below_target(self):
        """記録 8 件・変更 1200 行で理由があれば、「届かない」と不足行数と理由が表に入る。"""
        plan = write_plan(self.folder, [f"c{i}" for i in range(8)])
        for i in range(8):
            write_record(self.tasks, f"h{i}", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(1000, 200, 3)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks,
                                   "--reason", "残りは別の人の判断が要る")
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 8 件（目安 8〜12 件） |", out)
        self.assertIn("| 目安に届いたか | 届かない（不足 3800 行）。理由: 残りは別の人の判断が要る |", out)

    def test_table_says_short_without_reason_when_below_target(self):
        """記録が無く理由も無ければ、並列 0 件・届かないことだけが表に出る（理由の欄は付かない）。"""
        plan = write_plan(self.folder, ["c0", "c1"])
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(10, 0, 1)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 0 件（目安 8〜12 件） |", out)
        self.assertIn("| 目安に届いたか | 届かない（不足 4990 行） |", out)
        self.assertIn("| haiku の割合 | 100.0%（記録 0 件） |", out)

    def test_pipe_in_value_is_escaped(self):
        """理由に「|」があっても、表の列が増えないように全角に置き換わる。"""
        plan = write_plan(self.folder, ["c0"])
        write_record(self.tasks, "h0", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            _, out = run_report("--base", "abc123", "--plan", plan,
                                "--tasks-dir", self.tasks, "--reason", "A|B")
        self.assertIn("理由: A｜B", out)
        for line in out.splitlines():
            if line.startswith("| 目安"):
                self.assertEqual(line.count("|"), 3)

    def test_missing_plan_exits_2(self):
        """計画の JSON が無い時は終了コード 2 で止まり、表は出ない。"""
        missing = os.path.join(self.folder, "none.json")
        write_record(self.tasks, "h0", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", missing,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 2)
        self.assertEqual(out, "")

    def test_negative_parallel_exits_2(self):
        """--parallel が負の時は終了コード 2 で止まる。"""
        plan = write_plan(self.folder, ["c0"])
        code, out = run_report("--base", "abc123", "--plan", plan,
                               "--tasks-dir", self.tasks, "--parallel", "-1")
        self.assertEqual(code, 2)
        self.assertEqual(out, "")

    def test_parallel_is_counted_from_records_not_from_argument(self):
        """申告が無くても、記録の .output の件数（3 件）が並列の数として表に出る。"""
        plan = write_plan(self.folder, ["c0", "c1", "c2"])
        for i in range(3):
            write_record(self.tasks, f"h{i}", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 3 件（目安 8〜12 件） |", out)

    def test_records_older_than_plan_are_not_counted(self):
        """計画の更新より前に作られた記録は、並列の数に入らない（前の「次」の残り）。"""
        plan = write_plan(self.folder, ["c0"])
        old = os.path.join(self.tasks, "old.output")
        write_record(self.tasks, "old", "claude-haiku-5-5")
        past = time.time() - 2 * PLAN_AGE_SECONDS
        os.utime(old, (past, past))
        write_record(self.tasks, "new", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 1 件（目安 8〜12 件） |", out)

    def test_given_parallel_matching_records_is_accepted(self):
        """--parallel が記録の数と同じなら、終了コード 0 で表が出る。"""
        plan = write_plan(self.folder, ["c0"])
        for i in range(8):
            write_record(self.tasks, f"h{i}", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks, "--parallel", "8")
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 8 件（目安 8〜12 件） |", out)

    def test_given_parallel_differing_from_records_exits_2(self):
        """--parallel が記録の数と違えば、終了コード 2 で止まり、表は出ない。"""
        plan = write_plan(self.folder, ["c0"])
        for i in range(2):
            write_record(self.tasks, f"h{i}", "claude-haiku-5-5")
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks, "--parallel", "9")
        self.assertEqual(code, 2)
        self.assertEqual(out, "")


if __name__ == "__main__":
    unittest.main()
