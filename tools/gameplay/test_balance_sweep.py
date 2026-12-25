"""balance_sweep.py の試験（unittest）。

偽の実行関数（runner）で遊びの実行を置き換え、Gradle は起動しない。
設定の置き換え・表の列と行数・--dry-run の非実行・実行コマンドの形を確かめる。
期待値は、作った記録から手で計算した値を書く（実行結果に合わせて書き換えない）。
"""

# 同じフォルダの balance_sweep を読めるようにする。
import contextlib
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import balance_sweep  # noqa: E402
import design_score  # noqa: E402


def _sample_periods():
    """
    {
      "責務": "試験用の記録の期の一覧を作る（7 期、入居は 3 期目から 0）",
      "処理": "入居 [2,1,0,0,0,0,0]、住宅の空き [1,0,0,0,0,0,0] の期を並べる。3〜7 期は連続 5 期の止まりで、住宅の空きが 0 なので原因は住宅",
      "引数": null,
      "戻り値": "期の辞書の一覧（list[dict]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "雇用の空きは jobs 20 − (residents 3 − unemployed 0) で正の値になる"
    }
    """
    admitted = [2, 1, 0, 0, 0, 0, 0]
    vacancies = [1, 0, 0, 0, 0, 0, 0]
    return [
        {
            "treasury": 1000, "residents": 2 if i == 0 else 3, "unemployed": 0, "jobs": 20,
            "vacancies": vacancies[i], "admitted": admitted[i],
        }
        for i in range(7)
    ]


def _fake_runner_factory(calls):
    """
    {
      "責務": "遊びの実行の偽物を作る",
      "処理": "呼ばれた時の設定の定員と雇用を calls に記録し、出力先に試験用の記録 JSON を書く",
      "引数": {"calls": "呼び出しの記録を追加する一覧（list）"},
      "戻り値": "runner(balance_path, out_path) の関数",
      "フィールド": null,
      "副作用": "calls に追加し、out_path にファイルを書く",
      "エラー": "なし",
      "補足": "設定の読み直しで書き換えの値を確かめる"
    }
    """
    def runner(balance_path, out_path):
        # 呼ばれた時の設定の値を記録する。
        with open(balance_path, encoding="utf-8") as f:
            text = f.read()
        calls.append({
            "capacity": balance_sweep.read_setting(text, balance_sweep.CAPACITY_KEY),
            "jobs": balance_sweep.read_setting(text, balance_sweep.JOBS_KEY),
            "out": out_path,
        })
        # 記録を書く。
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump({"periods": _sample_periods()}, f)
    return runner


def _example_text():
    """
    {
      "責務": "試験で使う元の設定の全文を読む",
      "処理": "config/city-builder.balance.example を読む",
      "引数": null,
      "戻り値": "設定の全文（str）",
      "フィールド": null,
      "副作用": "ファイルを読む",
      "エラー": "なし",
      "補足": "書き換えの前後を比べるため、実物の設定を使う"
    }
    """
    with open(balance_sweep.EXAMPLE_BALANCE, encoding="utf-8") as f:
        return f.read()


class ReplaceSettingsTest(unittest.TestCase):
    """設定の置き換えの試験。"""

    def test_replaces_only_capacity_and_jobs_rows(self):
        """定員と雇用の行だけが変わり、他の行は元のまま残ること。"""
        original = _example_text()
        replaced = balance_sweep.replace_settings(original, 6, 9)
        self.assertEqual(balance_sweep.read_setting(replaced, balance_sweep.CAPACITY_KEY), "6")
        self.assertEqual(balance_sweep.read_setting(replaced, balance_sweep.JOBS_KEY), "9")
        # 行の数は変わらず、定員と雇用の行以外は同じ。
        before = original.splitlines()
        after = replaced.splitlines()
        self.assertEqual(len(before), len(after))
        changed = [(a, b) for a, b in zip(before, after) if a != b]
        self.assertEqual(len(changed), 2)
        for a, b in changed:
            self.assertTrue(a.startswith(balance_sweep.CAPACITY_KEY + "=") or a.startswith(balance_sweep.JOBS_KEY + "="))

    def test_jobs_none_keeps_original_jobs_row(self):
        """雇用が None なら、雇用の行は元の値のまま。"""
        original = _example_text()
        replaced = balance_sweep.replace_settings(original, 4, None)
        self.assertEqual(
            balance_sweep.read_setting(replaced, balance_sweep.JOBS_KEY),
            balance_sweep.read_setting(original, balance_sweep.JOBS_KEY),
        )
        self.assertEqual(balance_sweep.read_setting(replaced, balance_sweep.CAPACITY_KEY), "4")

    def test_missing_capacity_row_raises(self):
        """定員の行が無い設定は、黙って足さず ValueError にすること。"""
        with self.assertRaises(ValueError):
            balance_sweep.replace_settings("city.jobs.perBuilding=12\n", 4, 10)

    def test_read_setting_ignores_comment_lines(self):
        """コメント行の中のキーは読まないこと。"""
        text = "# city.housing.capacity=99\ncity.housing.capacity=4\n"
        self.assertEqual(balance_sweep.read_setting(text, balance_sweep.CAPACITY_KEY), "4")


class ParseAndCombosTest(unittest.TestCase):
    """引数の解析と組の作成の試験。"""

    def test_parse_int_list_reads_values(self):
        """カンマ区切りの整数を読むこと。"""
        self.assertEqual(balance_sweep.parse_int_list("4, 6"), [4, 6])

    def test_parse_int_list_rejects_bad_input(self):
        """空・整数でない・0 以下は ValueError になること。"""
        for bad in ["", "a", "0", "4,,6"]:
            with self.subTest(bad=bad):
                with self.assertRaises(ValueError):
                    balance_sweep.parse_int_list(bad)

    def test_make_combos_is_cartesian_product(self):
        """定員と雇用の直積になり、定員を外側に並ぶこと。"""
        combos = balance_sweep.make_combos([4, 6], [10, 12])
        self.assertEqual(
            [(c["capacity"], c["jobs"]) for c in combos],
            [(4, 10), (4, 12), (6, 10), (6, 12)],
        )

    def test_make_combos_without_jobs_uses_none(self):
        """雇用の指定が無ければ、組の雇用は None（設定の値のまま）になること。"""
        combos = balance_sweep.make_combos([4, 6], [None])
        self.assertEqual(len(combos), 2)
        self.assertTrue(all(c["jobs"] is None for c in combos))


class MainTest(unittest.TestCase):
    """掃引の入口（偽の実行関数を使う）の試験。"""

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.scratch = self._tmp.name

    def tearDown(self):
        self._tmp.cleanup()

    def _run_main(self, argv, runner):
        """
        {
          "責務": "main を実行し、終了コードと標準出力を返す",
          "処理": "標準出力を捕まえて main を呼ぶ",
          "引数": {"argv": "引数のリスト", "runner": "偽の実行関数"},
          "戻り値": "(終了コード, 標準出力の文字列) のタプル",
          "フィールド": null,
          "副作用": "なし",
          "エラー": "なし",
          "補足": "試験の中だけで使う"
        }
        """
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = balance_sweep.main(argv + ["--scratch", self.scratch], runner=runner)
        return code, out.getvalue()

    def test_runs_each_combo_with_replaced_settings(self):
        """各組で偽の実行が呼ばれ、定員と雇用の値が組どおりになること。"""
        calls = []
        code, _ = self._run_main(["--capacity", "4,6", "--jobs", "10"], _fake_runner_factory(calls))
        self.assertEqual(code, 0)
        self.assertEqual([c["capacity"] for c in calls], ["4", "6"])
        self.assertEqual([c["jobs"] for c in calls], ["10", "10"])

    def test_jobs_unspecified_keeps_example_value(self):
        """--jobs を省略した時、雇用は設定ファイルの値（12）のままであること。"""
        calls = []
        self._run_main(["--capacity", "4"], _fake_runner_factory(calls))
        self.assertEqual(calls[0]["jobs"], balance_sweep.read_setting(_example_text(), balance_sweep.JOBS_KEY))

    def test_table_has_columns_and_one_row_per_combo(self):
        """表に列名が並び、組の数だけ行があること（見出し・区切り・行）。"""
        calls = []
        code, out = self._run_main(["--capacity", "4,6", "--jobs", "10,12"], _fake_runner_factory(calls))
        self.assertEqual(code, 0)
        table = [line for line in out.splitlines() if line.startswith("|")]
        # 見出し 1 + 区切り 1 + 組 4 = 6 行。
        self.assertEqual(len(table), 2 + 4)
        for column in balance_sweep.TABLE_COLUMNS:
            self.assertIn(column, table[0])
        self.assertEqual(len(calls), 4)

    def test_row_values_match_hand_computed(self):
        """表の値が、記録から手で求めた値と一致すること。"""
        calls = []
        _, out = self._run_main(["--capacity", "4", "--jobs", "10"], _fake_runner_factory(calls))
        row = [line for line in out.splitlines() if line.startswith("|")][2]
        cells = [c.strip() for c in row.strip("|").split("|")]
        _, total = design_score.evaluate({"periods": _sample_periods()})
        self.assertEqual(cells[0], "1")
        self.assertEqual(cells[1], "4")
        self.assertEqual(cells[2], "10")
        self.assertEqual(cells[3], "7")            # 期の数
        self.assertEqual(cells[4], "5")            # 止まりの期数（3〜7 期）
        self.assertEqual(cells[5], "住宅の空き")    # 主な原因
        self.assertEqual(cells[6], "3")            # 最後の住民
        self.assertEqual(cells[7], "%.1f" % total)  # design_score

    def test_dry_run_does_not_run_or_write(self):
        """--dry-run は実行関数を呼ばず、ファイルも書かず、試す組を表示すること。"""
        def must_not_run(balance_path, out_path):
            raise AssertionError("dry-run で実行された")
        code, out = self._run_main(["--capacity", "4,6", "--jobs", "10,12", "--dry-run"], must_not_run)
        self.assertEqual(code, 0)
        self.assertIn("試す組: 4 件", out)
        self.assertEqual(os.listdir(self.scratch), [])

    def test_runner_failure_returns_one(self):
        """遊びの実行が失敗したら、終了コード 1 を返すこと。"""
        def failing(balance_path, out_path):
            raise RuntimeError("試験の失敗")
        code, _ = self._run_main(["--capacity", "4"], failing)
        self.assertEqual(code, 1)

    def test_bad_capacity_returns_one(self):
        """定員の指定が不正なら、実行せず終了コード 1 を返すこと。"""
        def must_not_run(balance_path, out_path):
            raise AssertionError("不正な指定で実行された")
        code, _ = self._run_main(["--capacity", "x"], must_not_run)
        self.assertEqual(code, 1)

    def test_periods_option_is_display_only(self):
        """--periods は表示の一行にだけ出て、記録の期の数（7）は変わらないこと。"""
        calls = []
        _, out = self._run_main(["--capacity", "4", "--periods", "99"], _fake_runner_factory(calls))
        self.assertIn("期の数の表示値: 99", out)
        row = [line for line in out.splitlines() if line.startswith("|")][2]
        self.assertIn(" 7 ", row)


class RunGradleTest(unittest.TestCase):
    """実際の Gradle 呼び出し（一箇所だけ）の試験。subprocess.run を偽物に置き換える。"""

    def test_command_and_environment(self):
        """コマンドと環境変数が指定どおりであること。"""
        fake = mock.Mock(return_value=subprocess.CompletedProcess([], 0, "", ""))
        with mock.patch.object(balance_sweep.subprocess, "run", fake):
            balance_sweep.run_gradle("/x/balance.properties", "/x/playthrough.json")
        args, kwargs = fake.call_args
        self.assertEqual(args[0], ["./gradlew", ":process:cleanTest", ":process:test", "--tests", "*PlaythroughRecordTest*", "-q"])
        self.assertEqual(kwargs["cwd"], balance_sweep.REPO_ROOT)
        self.assertEqual(kwargs["env"]["CITY_BALANCE_FILE"], "/x/balance.properties")
        self.assertEqual(kwargs["env"]["CITY_PLAYTHROUGH_OUT"], "/x/playthrough.json")

    def test_nonzero_exit_raises(self):
        """終了コードが 0 以外なら RuntimeError になること。"""
        fake = mock.Mock(return_value=subprocess.CompletedProcess([], 1, "", "失敗"))
        with mock.patch.object(balance_sweep.subprocess, "run", fake):
            with self.assertRaises(RuntimeError):
                balance_sweep.run_gradle("/x/b.properties", "/x/p.json")


if __name__ == "__main__":
    unittest.main()
