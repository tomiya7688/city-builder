#!/usr/bin/env python3
"""tools/work_unit_check.py の検査（起動数・並列・使用割合・作業量の不足）と、起動数の数え方を試験する。

試験の対象:
- 起動数は計画（--plan）の更新時刻以降に作られた記録（*.output）の件数で決まること。申告（--parallel）は照合にだけ使う。
- 計画が無い・読めない時は終了コード 2 で止まること。
- 起動数が必要数（計画の依存の無い候補、最大 8）未満なら終了コード 2 で止まること。
- 申告と起動数が違えば終了コード 2 で止まること。
- 起動数が 8 未満（または 12 超）で --reason-parallel が無い（空白だけを含む）時は終了コード 2 で止まること。
- haiku の割合が 90% 未満の時に終了コード 1 で止まり、90% ちょうどは通ること。
- 目安 5000 行に届かない時に不足の行数を表示し、理由が無ければ 1、理由があれば 0 を返すこと。
- count_launches が時刻で正しく絞り、フォルダが無ければ 0 を返すこと。measured_parallel が計画の読めなさだけで None を返すこと。
実行: python3 -m unittest tools/tests/test_work_unit_check.py -v
"""
import contextlib
import io
import json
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

import agent_model_usage  # noqa: E402
import work_unit_check  # noqa: E402

# 計画の更新時刻（起動数を数える基準）。記録はこれより後の時刻にする
PLAN_TIME = 1_700_000_000.0
# 計画より後に作られた記録の時刻
AFTER_PLAN = PLAN_TIME + 60


def make_plan(root: str, size: int = 8, text: str = None) -> str:
    """{"責務": "一時フォルダに計画の JSON を書き、更新時刻を PLAN_TIME にそろえる"}

    引数:
        root: 計画を書くフォルダのパス。
        size: 依存の無い候補の件数（independent に入れる件数）。
        text: 計画の中身をそのまま書く文字列。None なら候補の JSON を書く。
    戻り値:
        計画の JSON のパス。
    副作用:
        root に plan.json を作り、更新時刻を PLAN_TIME にする。
    """
    path = os.path.join(root, "plan.json")
    with open(path, "w", encoding="utf-8") as handle:
        if text is not None:
            handle.write(text)
        else:
            candidates = [{"name": f"候補{i}", "files": [f"f{i}.py"], "depends_on": []} for i in range(size)]
            json.dump({"base": "HEAD", "independent": candidates}, handle, ensure_ascii=False)
    os.utime(path, (PLAN_TIME, PLAN_TIME))
    return path


def write_models(tasks_dir: str, models: list, mtime: float = AFTER_PLAN) -> None:
    """{"責務": "一時フォルダに、模型ごとに 1 件ずつ記録（.output）を書き、更新時刻を揃える"}

    引数:
        tasks_dir: 記録を書くフォルダのパス。
        models: 各記録の requestedModel の値のリスト（例: ["claude-haiku-5-5"]）。
        mtime: 各記録の更新時刻（エポック秒）。既定は計画より後。
    戻り値:
        なし。
    副作用:
        tasks_dir の中に task_<番号>.output を作り、更新時刻を mtime にする。
    """
    for index, model in enumerate(models):
        path = os.path.join(tasks_dir, f"task_{index}.output")
        with open(path, "w", encoding="utf-8") as handle:
            handle.write('{"type": "agent", "requestedModel": "%s"}\n' % model)
        os.utime(path, (mtime, mtime))


def run_check(models: list, *extra_args: str, plan_size: int = 8, with_plan: bool = True):
    """{"責務": "work_unit_check.py を子プロセスで実行し、結果を返す（git に触れない手前で止まる検査用）"}

    引数:
        models: 記録フォルダに書く模型のリスト（記録の件数が起動数になる）。
        extra_args: スクリプトに渡す追加の引数（--parallel など）。
        plan_size: 計画の依存の無い候補の件数。
        with_plan: False なら --plan を渡さない。
    戻り値:
        subprocess.CompletedProcess（returncode・stdout・stderr を含む）。
    副作用:
        一時フォルダを作り、計画と記録を置く（試験の終了時に削除する）。
    """
    with tempfile.TemporaryDirectory() as root:
        tasks_dir = os.path.join(root, "tasks")
        os.mkdir(tasks_dir)
        write_models(tasks_dir, models)
        plan = make_plan(root, plan_size)
        cmd = [sys.executable, str(SCRIPT_PATH), "--base", "HEAD", "--tasks-dir", tasks_dir]
        if with_plan:
            cmd += ["--plan", plan]
        cmd += list(extra_args)
        return subprocess.run(
            cmd,
            cwd=str(REPO_ROOT),
            capture_output=True,
            text=True,
            encoding="utf-8",
            env={**os.environ, "PYTHONIOENCODING": "utf-8"},
        )


def run_main(models: list, changed: tuple, *args: str, plan_size: int = 8, plan_text: str = None, with_plan: bool = True):
    """{"責務": "work_unit_check.main を同じプロセスで実行し、終了コード・表示・行数の取得の呼び出しを返す"}

    引数:
        models: 記録フォルダに書く模型のリスト（記録の件数が起動数になる）。
        changed: changed_lines が返す (追加, 削除, ファイル数) の固定値。
        args: スクリプトに渡す追加の引数（--parallel など）。
        plan_size: 計画の依存の無い候補の件数。
        plan_text: 計画の中身を文字列のまま書く時に使う（形が違う計画の試験用）。
        with_plan: False なら --plan を渡さない。
    戻り値:
        (終了コード, 標準出力の文字列, changed_lines のモック) の組。
    副作用:
        一時フォルダを作って記録と計画を置く（終了時に削除する）。git は実行しない（changed_lines を差し替える）。
    """
    with tempfile.TemporaryDirectory() as root:
        tasks_dir = os.path.join(root, "tasks")
        os.mkdir(tasks_dir)
        write_models(tasks_dir, models)
        plan = make_plan(root, plan_size, plan_text)
        argv = ["work_unit_check.py", "--base", "HEAD", "--tasks-dir", tasks_dir]
        if with_plan:
            argv += ["--plan", plan]
        argv += list(args)
        with mock.patch.object(sys, "argv", argv), \
                mock.patch.object(work_unit_check, "changed_lines", return_value=changed) as fake:
            with contextlib.redirect_stdout(io.StringIO()) as out:
                exit_code = work_unit_check.main()
    return exit_code, out.getvalue(), fake


HAIKU = "claude-haiku-5-5"
SONNET = "claude-sonnet-5-6"


class LaunchGateTest(unittest.TestCase):
    """{"責務": "起動数（記録から数えた件数）が計画の必要数を満たすかを確かめる"}"""

    def test_launches_meet_needed_exits_0(self):
        """{"処理": "計画の候補 8 件に対して記録が 8 件なら起動数の検査を通り、終了コード 0 になり、起動数の行が出ることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 8, (5000, 0, 1))
        self.assertEqual(code, 0, msg=out)
        self.assertIn("起動したサブエージェントの数（記録から数えた）: 8", out)

    def test_launches_below_needed_exits_2(self):
        """{"処理": "計画の候補 8 件に対して記録が 6 件（理由ありで並列の検査は通す）なら、終了コード 2 になり、起動数の不足が出ることを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 6, (5000, 0, 1), "--reason-parallel", "6 件だけ起動した")
        self.assertEqual(code, 2, msg=out)
        self.assertIn("依存の無い候補は 8 件以上", out)
        fake.assert_not_called()

    def test_declared_mismatch_exits_2(self):
        """{"処理": "申告 9 と記録の起動数 8 が違う時、終了コード 2 になり、違いが表示されることを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 8, (5000, 0, 1), "--parallel", "9")
        self.assertEqual(code, 2, msg=out)
        self.assertIn("申告 9 と記録の起動数 8 が違います", out)
        fake.assert_not_called()

    def test_declared_match_passes(self):
        """{"処理": "申告 8 と記録の起動数 8 が一致する時は照合を通り、終了コード 0 になることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 8, (5000, 0, 1), "--parallel", "8")
        self.assertEqual(code, 0, msg=out)

    def test_plan_missing_exits_2(self):
        """{"処理": "--plan を付けない時は終了コード 2 になり、計画が要る旨が表示されることを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 8, (5000, 0, 1), with_plan=False)
        self.assertEqual(code, 2, msg=out)
        self.assertIn("計画（tools/work_unit_start.py の出力）が要ります", out)
        fake.assert_not_called()

    def test_plan_not_json_exits_2(self):
        """{"処理": "計画の中身が JSON でない時は、起動数は数えられても必要数が読めず、終了コード 2 になることを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 8, (5000, 0, 1), plan_text="これは JSON ではない")
        self.assertEqual(code, 2, msg=out)
        self.assertIn("計画の JSON を読めません", out)
        fake.assert_not_called()

    def test_parallel_12_passes_range(self):
        """{"処理": "起動数が 12 件（目安の上限）なら、理由なしで並列の検査を通り、終了コード 0 になることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 12, (5000, 0, 1))
        self.assertEqual(code, 0, msg=out)

    def test_over_12_without_reason_exits_2(self):
        """{"処理": "起動数が 13 件（12 超）で --reason-parallel が無い時、終了コード 2 になることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 13, (5000, 0, 1))
        self.assertEqual(code, 2, msg=out)
        self.assertIn("並列が 8〜12 の外", out)

    def test_plan_missing_subprocess_exits_2(self):
        """{"処理": "子プロセスで --plan を付けずに実行すると終了コード 2 になり、計画が要る旨が出ることを確かめる"}"""
        result = run_check([HAIKU] * 8, with_plan=False)
        self.assertEqual(result.returncode, 2, msg=result.stdout + result.stderr)
        self.assertIn("計画（tools/work_unit_start.py の出力）が要ります", result.stdout)

    def test_declared_mismatch_subprocess_exits_2(self):
        """{"処理": "子プロセスで申告 9 と記録 8 が違うと終了コード 2 になることを確かめる（git の差分の前に止まる）"}"""
        result = run_check([HAIKU] * 8, "--parallel", "9")
        self.assertEqual(result.returncode, 2, msg=result.stdout + result.stderr)
        self.assertIn("申告 9 と記録の起動数 8 が違います", result.stdout)


class ParallelReasonTest(unittest.TestCase):
    """{"責務": "起動数が 8 未満の時の --reason-parallel の扱いを確かめる"}"""

    def test_under_8_without_reason_exits_2(self):
        """{"処理": "起動数 3 で --reason-parallel が無い（計画も 3 件）時、終了コード 2 になることを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 3, (5000, 0, 1), plan_size=3)
        self.assertEqual(code, 2, msg=out)
        self.assertIn("並列が 8〜12 の外", out)
        fake.assert_not_called()

    def test_under_8_with_reason_passes_parallel_gate(self):
        """{"処理": "起動数 3（計画も 3 件）でも理由を付ければ並列の検査を通り、理由が表示されて終了コード 0 になることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 3, (5000, 0, 1), "--reason-parallel", "依存が 3 件だけ", plan_size=3)
        self.assertEqual(code, 0, msg=out)
        self.assertIn("並列の理由: 依存が 3 件だけ", out)

    def test_under_8_blank_reason_exits_2(self):
        """{"処理": "起動数 3 で空白だけの --reason-parallel は理由と認めず、終了コード 2 になることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 3, (5000, 0, 1), "--reason-parallel", "  ", plan_size=3)
        self.assertEqual(code, 2, msg=out)


class ShortfallTest(unittest.TestCase):
    """{"責務": "作業量が目安 5000 行に届かない時の不足の表示と終了コードを確かめる"}"""

    def test_shortfall_without_reason_exits_1(self):
        """{"処理": "合計 3500 行（不足 1500 行）で理由が無い時、終了コード 1 と不足の行数が表示されることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 8, (3000, 500, 4))
        self.assertEqual(code, 1, msg=out)
        self.assertIn("不足 1500 行", out)
        self.assertIn("--reason", out)

    def test_shortfall_with_reason_exits_0(self):
        """{"処理": "不足の時に --reason を付けると終了コード 0 になり、不足の行数と理由が表示されることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 8, (3000, 500, 4), "--reason", "依存の先頭待ち")
        self.assertEqual(code, 0, msg=out)
        self.assertIn("不足 1500 行", out)
        self.assertIn("理由: 依存の先頭待ち", out)

    def test_blank_reason_does_not_count(self):
        """{"処理": "空白だけの --reason は理由として扱わず、不足の時に終了コード 1 になることを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 8, (3000, 500, 4), "--reason", "   ")
        self.assertEqual(code, 1, msg=out)

    def test_reaching_target_exits_0(self):
        """{"処理": "合計がちょうど 5000 行なら目安に届いたとして終了コード 0 になり、不足の表示が出ないことを確かめる"}"""
        code, out, _ = run_main([HAIKU] * 8, (4000, 1000, 5))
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
        """{"処理": "記録 10 件のうち haiku が 5 件（50%）の時、終了コード 1 になり、行数の集計に進まないことを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 5 + [SONNET] * 5, (9999, 0, 1))
        self.assertEqual(code, 1, msg=out)
        self.assertIn("使用割合の目安を下回っています", out)
        fake.assert_not_called()

    def test_share_exactly_90_percent_passes(self):
        """{"処理": "記録 10 件のうち haiku が 9 件（90%）の時、使用割合の検査を通り、行数の目安で終了コード 0 になることを確かめる"}"""
        code, out, fake = run_main([HAIKU] * 9 + [SONNET], (5000, 0, 1))
        self.assertEqual(code, 0, msg=out)
        self.assertIn("90.0%", out)
        fake.assert_called_once()

    def test_no_records_exits_2_at_launch_gate(self):
        """{"処理": "記録が 1 件も無い時は起動数の検査で止まり（必要数 8 に届かない）、終了コード 2 になることを確かめる。使用割合は判定しない"}"""
        code, out, fake = run_main([], (5000, 0, 1))
        self.assertEqual(code, 2, msg=out)
        self.assertIn("起動したサブエージェントの数（記録から数えた）: 0", out)
        self.assertNotIn("haiku の割合", out)
        fake.assert_not_called()


class CountLaunchesTest(unittest.TestCase):
    """{"責務": "agent_model_usage.count_launches と work_unit_check.measured_parallel が時刻で正しく絞ることを確かめる"}"""

    def test_count_launches_filters_by_mtime(self):
        """{"処理": "since より前の記録は数えず、since と同じ時刻・後の記録と .output でないファイルは数えることを確かめる"}"""
        with tempfile.TemporaryDirectory() as tasks_dir:
            since = 1_000.0
            for name, mtime in [("old.output", since - 100), ("edge.output", since),
                                ("new.output", since + 50), ("note.txt", since + 50)]:
                path = os.path.join(tasks_dir, name)
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write("{}\n")
                os.utime(path, (mtime, mtime))
            self.assertEqual(agent_model_usage.count_launches(tasks_dir, since), 2)

    def test_count_launches_missing_folder_is_zero(self):
        """{"処理": "記録のフォルダが無い時は例外にせず 0 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as root:
            missing = os.path.join(root, "no-such-tasks")
            self.assertEqual(agent_model_usage.count_launches(missing, 0.0), 0)

    def test_measured_parallel_counts_only_after_plan(self):
        """{"処理": "計画より前の記録は起動数に入れず、計画より後の記録だけを数えることを確かめる"}"""
        with tempfile.TemporaryDirectory() as root:
            tasks_dir = os.path.join(root, "tasks")
            os.mkdir(tasks_dir)
            write_models(tasks_dir, [HAIKU] * 3, mtime=PLAN_TIME - 500)
            write_models(tasks_dir, [HAIKU] * 8, mtime=AFTER_PLAN)
            plan = make_plan(root, 8)
            self.assertEqual(work_unit_check.measured_parallel(tasks_dir, plan), 8)

    def test_measured_parallel_none_when_plan_missing_or_not_file(self):
        """{"処理": "計画が無い時と、計画がフォルダの時は None を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as root:
            tasks_dir = os.path.join(root, "tasks")
            os.mkdir(tasks_dir)
            self.assertIsNone(work_unit_check.measured_parallel(tasks_dir, os.path.join(root, "none.json")))
            self.assertIsNone(work_unit_check.measured_parallel(tasks_dir, root))

    def test_measured_parallel_ignores_plan_shape(self):
        """{"処理": "計画の中身が形の違う JSON でも、読めれば起動数を返す（形は見ない）ことを確かめる"}"""
        with tempfile.TemporaryDirectory() as root:
            tasks_dir = os.path.join(root, "tasks")
            os.mkdir(tasks_dir)
            write_models(tasks_dir, [HAIKU] * 2)
            plan = make_plan(root, text="{}")
            self.assertEqual(work_unit_check.measured_parallel(tasks_dir, plan), 2)

    def test_measured_parallel_missing_folder_is_zero(self):
        """{"処理": "計画は読めるが記録のフォルダが無い時、起動数は 0 を返すことを確かめる"}"""
        with tempfile.TemporaryDirectory() as root:
            plan = make_plan(root, 8)
            self.assertEqual(work_unit_check.measured_parallel(os.path.join(root, "none"), plan), 0)


if __name__ == "__main__":
    unittest.main()
