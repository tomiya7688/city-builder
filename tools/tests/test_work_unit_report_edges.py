#!/usr/bin/env python3
"""tools/work_unit_report.py の境界を試験する（既存の test_work_unit_report.py と重ならない分だけ）。

試験の対象:
- 合計行数がちょうど目安に届いた時は「届いた（超過 0 行）」になり、理由は表に出ない。
- 理由が空白だけの時は、理由の欄が付かず「届かない」だけになる。
- 目安を --target で変えた時に、不足・超過の行数が新しい目安で計算される。
- 記録の .output の件数が 0・13 の時も、そのまま表に出る（上限で丸めない）。
- 理由の中の「|」が複数あっても、全角に置き換わり表の列数は 3 のまま。
- 記録に requestedModel が無いファイルは haiku の割合に数えないが、並列の数には入る。
- haiku が 3 件中 1 件の時の割合（33.3%）。
- 依存の無い候補が 0 件の時は「0 件」と出る。
- 計画の independent が数で無い時は終了コード 2 になる。
実行: python3 -m unittest tools/tests/test_work_unit_report_edges.py -v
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


def write_plan(folder: str, plan: object) -> str:
    """計画の JSON を一時フォルダに書き、更新時刻を一時間前にそろえて、そのパスを返す。

    引数:
        folder: 書き出し先のフォルダ。
        plan: JSON にして書く中身（辞書など）。
    戻り値:
        書いた JSON のパス。
    副作用:
        ファイルを一つ書き、その更新時刻を変える。
    """
    path = os.path.join(folder, "plan.json")
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(plan, fh)
    past = time.time() - PLAN_AGE_SECONDS
    os.utime(path, (past, past))
    return path


def write_output(folder: str, name: str, body: str) -> None:
    """サブエージェントの記録（.output）を一つ、そのままの中身で書く（今の時刻の記録になる）。

    引数:
        folder: 記録のフォルダ。
        name: ファイル名（拡張子 .output は付けなくてよい）。
        body: ファイルに書く文字列。
    戻り値:
        なし。
    副作用:
        ファイルを一つ書く。
    """
    with open(os.path.join(folder, name + ".output"), "w", encoding="utf-8") as fh:
        fh.write(body)


def write_launches(folder: str, count: int) -> None:
    """haiku の記録（.output）を count 件書き、並列に起動した数を作る。

    引数:
        folder: 記録のフォルダ。
        count: 作る件数。
    戻り値:
        なし。
    副作用:
        ファイルを count 件書く。
    """
    for i in range(count):
        write_output(folder, f"h{i}", '{"requestedModel": "claude-haiku-5-5"}')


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


class WorkUnitReportEdgeTest(unittest.TestCase):
    """報告の表の境界を、手で作った計画・記録・変更行数で確かめる。"""

    def setUp(self) -> None:
        """一時フォルダと記録のフォルダを作る。"""
        self._tmp = tempfile.TemporaryDirectory()
        self.folder = self._tmp.name
        self.tasks = os.path.join(self.folder, "tasks")
        os.makedirs(self.tasks)
        self.plan = write_plan(self.folder, {"independent": ["c0", "c1"]})

    def tearDown(self) -> None:
        """一時フォルダを消す。"""
        self._tmp.cleanup()

    def test_exact_target_is_reached_with_zero_excess(self):
        """追加 2500 と削除 2500 で合計がちょうど 5000 なら、「届いた（超過 0 行）」になる。理由は付けても表に出ない。"""
        write_launches(self.tasks, 8)
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(2500, 2500, 6)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks,
                                   "--reason", "使われない理由")
        self.assertEqual(code, 0)
        self.assertIn("| 合計行数（追加＋削除） | 5000 行（目安 5000 行） |", out)
        self.assertIn("| 目安に届いたか | 届いた（超過 0 行） |", out)
        self.assertNotIn("使われない理由", out)

    def test_one_line_short_of_target_reports_shortfall_of_one(self):
        """合計 4999 行なら、「届かない（不足 1 行）」と理由が表に入る。"""
        write_launches(self.tasks, 8)
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(4000, 999, 5)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks,
                                   "--reason", "残りは別の判断")
        self.assertEqual(code, 0)
        self.assertIn("| 目安に届いたか | 届かない（不足 1 行）。理由: 残りは別の判断 |", out)

    def test_whitespace_only_reason_is_treated_as_no_reason(self):
        """理由が空白だけなら、理由の欄は付かず「届かない（不足 …）」だけになる。"""
        write_launches(self.tasks, 1)
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(100, 0, 1)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks, "--reason", "   ")
        self.assertEqual(code, 0)
        self.assertIn("| 目安に届いたか | 届かない（不足 4900 行） |", out)
        self.assertNotIn("理由:", out)

    def test_custom_target_changes_shortfall_and_excess(self):
        """--target 100 で合計 150 行なら、「届いた（超過 50 行）」で目安は 100 行と表に出る。"""
        write_launches(self.tasks, 1)
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(120, 30, 2)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks, "--target", "100")
        self.assertEqual(code, 0)
        self.assertIn("| 合計行数（追加＋削除） | 150 行（目安 100 行） |", out)
        self.assertIn("| 目安に届いたか | 届いた（超過 50 行） |", out)

    def test_zero_records_is_accepted_and_shown_as_zero(self):
        """記録が 0 件でも終了コード 0 で、「0 件（目安 8〜12 件）」と表に出る。"""
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks, "--parallel", "0")
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 0 件（目安 8〜12 件） |", out)

    def test_thirteen_records_are_shown_as_given(self):
        """記録が 13 件の時、上限で丸めず「13 件（目安 8〜12 件）」と表に出る（超過を隠さない）。"""
        write_launches(self.tasks, 13)
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 13 件（目安 8〜12 件） |", out)

    def test_multiple_pipes_in_reason_are_all_escaped(self):
        """理由に「|」が三つあっても、全部全角になり、目安の行の列数は 3 のままになる。"""
        write_launches(self.tasks, 1)
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            _, out = run_report("--base", "abc123", "--plan", self.plan,
                                "--tasks-dir", self.tasks, "--reason", "A|B|C|D")
        self.assertIn("理由: A｜B｜C｜D", out)
        verdict_lines = [line for line in out.splitlines() if line.startswith("| 目安に届いたか")]
        self.assertEqual(len(verdict_lines), 1)
        self.assertEqual(verdict_lines[0].count("|"), 3)

    def test_record_without_requested_model_counts_as_launch_but_not_as_haiku(self):
        """requestedModel が無い記録は並列の数には入るが、haiku の割合には数えず記録 0 件・100.0% になる。"""
        write_output(self.tasks, "empty", '{"something": "else"}\n')
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| 並列に起動した数 | 1 件（目安 8〜12 件） |", out)
        self.assertIn("| haiku の割合 | 100.0%（記録 0 件） |", out)

    def test_one_haiku_in_three_records_is_33_point_3_percent(self):
        """haiku 1 件・sonnet 2 件なら、割合は 33.3%（記録 3 件）、並列は 3 件と表に出る。"""
        write_output(self.tasks, "h0", '{"requestedModel": "claude-haiku-5-5"}')
        write_output(self.tasks, "s0", '{"requestedModel": "claude-sonnet-5-6"}')
        write_output(self.tasks, "s1", '{"requestedModel": "claude-sonnet-5-6"}')
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", self.plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 0)
        self.assertIn("| haiku の割合 | 33.3%（記録 3 件） |", out)
        self.assertIn("| 並列に起動した数 | 3 件（目安 8〜12 件） |", out)

    def test_empty_independent_list_shows_zero_candidates(self):
        """依存の無い候補が空の計画なら、「依存の無い候補の数」は「0 件」と出る。"""
        plan = write_plan(self.folder, {"independent": []})
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks, "--parallel", "0")
        self.assertEqual(code, 0)
        self.assertIn("| 依存の無い候補の数 | 0 件 |", out)

    def test_non_countable_independent_exits_2(self):
        """independent が数（整数）の時は、件数が数えられないので終了コード 2 で止まる。"""
        plan = write_plan(self.folder, {"independent": 5})
        with mock.patch.object(work_unit_report.work_unit_check, "changed_lines",
                               return_value=(0, 0, 0)):
            code, out = run_report("--base", "abc123", "--plan", plan,
                                   "--tasks-dir", self.tasks)
        self.assertEqual(code, 2)
        self.assertEqual(out, "")


if __name__ == "__main__":
    unittest.main()
