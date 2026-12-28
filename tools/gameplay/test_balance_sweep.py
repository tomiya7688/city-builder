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
    def runner(balance_path, out_path, extra_env=None):
        # 呼ばれた時の設定の値と、追加の環境変数を記録する。
        with open(balance_path, encoding="utf-8") as f:
            text = f.read()
        calls.append({
            "capacity": balance_sweep.read_setting(text, balance_sweep.CAPACITY_KEY),
            "jobs": balance_sweep.read_setting(text, balance_sweep.JOBS_KEY),
            "funds": balance_sweep.read_setting(text, balance_sweep.TREASURY_KEY),
            "out": out_path,
            "extra_env": dict(extra_env or {}),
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

    def test_funds_replaces_only_treasury_row(self):
        """開始資金を指定した時、開始資金の行だけが変わり、定員の行は元の値を保つこと。"""
        original = _example_text()
        # 定員は元の値と同じにして、変わる行を開始資金の行だけにする。
        capacity = int(balance_sweep.read_setting(original, balance_sweep.CAPACITY_KEY))
        replaced = balance_sweep.replace_settings(original, capacity, None, 800)
        self.assertEqual(balance_sweep.read_setting(replaced, balance_sweep.TREASURY_KEY), "800")
        self.assertEqual(balance_sweep.read_setting(replaced, balance_sweep.CAPACITY_KEY), str(capacity))
        changed = [(a, b) for a, b in zip(original.splitlines(), replaced.splitlines()) if a != b]
        self.assertEqual(len(changed), 1)
        self.assertTrue(changed[0][0].startswith(balance_sweep.TREASURY_KEY + "="))

    def test_funds_none_keeps_original_treasury_row(self):
        """開始資金が None なら、開始資金の行は元の値のまま。"""
        original = _example_text()
        replaced = balance_sweep.replace_settings(original, 4, None, None)
        self.assertEqual(replaced, balance_sweep.replace_settings(original, 4, None))
        self.assertEqual(
            balance_sweep.read_setting(replaced, balance_sweep.TREASURY_KEY),
            balance_sweep.read_setting(original, balance_sweep.TREASURY_KEY),
        )

    def test_funds_missing_treasury_row_raises(self):
        """開始資金の行が無い設定は、指定があれば黙って足さず ValueError にすること。"""
        with self.assertRaises(ValueError):
            balance_sweep.replace_settings("city.housing.capacity=4\n", 4, None, 800)

    def test_write_balance_missing_treasury_row_raises(self):
        """write_balance も、開始資金の行が無ければ ValueError にし、ファイルを書かないこと。"""
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaises(ValueError):
                balance_sweep.write_balance(
                    "city.housing.capacity=4\ncity.jobs.perBuilding=12\n",
                    {"capacity": 4, "jobs": None, "funds": 800},
                    folder,
                )
            self.assertEqual(os.listdir(folder), [])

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

    def test_make_combos_with_funds_is_cartesian(self):
        """定員と開始資金の直積になり、定員を外側に並ぶこと（資金は一番内側）。"""
        combos = balance_sweep.make_combos([4, 6], [None], None, None, [500, 800])
        self.assertEqual(
            [(c["capacity"], c["funds"]) for c in combos],
            [(4, 500), (4, 800), (6, 500), (6, 800)],
        )

    def test_make_combos_without_funds_uses_none(self):
        """開始資金の指定が無ければ、組の資金は None（設定の値のまま）になること。"""
        combos = balance_sweep.make_combos([4], [None])
        self.assertIsNone(combos[0]["funds"])

    def test_make_combos_without_jobs_uses_none(self):
        """雇用の指定が無ければ、組の雇用は None（設定の値のまま）になること。"""
        combos = balance_sweep.make_combos([4, 6], [None])
        self.assertEqual(len(combos), 2)
        self.assertTrue(all(c["jobs"] is None for c in combos))


class OpeningHelpersTest(unittest.TestCase):
    """建物の数（住宅・商業）を足す部品の試験。"""

    def test_make_combos_with_opening_is_cartesian(self):
        """定員・雇用・住宅・商業の直積になり、定員を外側に並ぶこと。"""
        combos = balance_sweep.make_combos([4, 6], [10], [1, 2], [1, 3])
        self.assertEqual(
            [(c["capacity"], c["jobs"], c["residential"], c["commercial"]) for c in combos],
            [(4, 10, 1, 1), (4, 10, 1, 3), (4, 10, 2, 1), (4, 10, 2, 3),
             (6, 10, 1, 1), (6, 10, 1, 3), (6, 10, 2, 1), (6, 10, 2, 3)],
        )

    def test_opening_lists_defaults(self):
        """建物の数の指定が無ければ [None]、片方だけなら指定の無い方は既定（住宅 2・商業 1）になること。"""
        self.assertEqual(balance_sweep.opening_lists(None, None), ([None], [None]))
        self.assertEqual(balance_sweep.opening_lists("3", None), ([3], [1]))
        self.assertEqual(balance_sweep.opening_lists(None, "2"), ([2], [2]))

    def test_opening_env_empty_without_opening(self):
        """建物の数の指定が無い組は、環境変数を足さないこと。"""
        self.assertEqual(balance_sweep.opening_env({"residential": None, "commercial": None}), {})

    def test_table_columns_add_opening_after_jobs(self):
        """建物の数を指定した時だけ、雇用の次に住宅・商業の列が入ること。"""
        self.assertEqual(balance_sweep.table_columns(False), balance_sweep.TABLE_COLUMNS)
        self.assertEqual(
            balance_sweep.table_columns(True),
            ["組", "定員", "雇用", "住宅", "商業", "期の数", "止まりの期数", "主な原因", "最後の住民", "design_score"],
        )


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

    def test_omitted_opening_adds_no_env_or_columns(self):
        """建物の数の引数を省いた時、環境変数は足さず、住宅・商業の列も出さないこと。"""
        calls = []
        _, out = self._run_main(["--capacity", "4", "--jobs", "10"], _fake_runner_factory(calls))
        self.assertEqual(calls[0]["extra_env"], {})
        # 見出しの列名で確かめる（主な原因の値「住宅の空き」とは区別する）。
        header = [c.strip() for c in [line for line in out.splitlines() if line.startswith("|")][0].strip("|").split("|")]
        self.assertNotIn("住宅", header)
        self.assertNotIn("商業", header)

    def test_opening_cartesian_and_env_per_combo(self):
        """住宅・商業の直積の各組で、環境変数 CITY_OPENING_* が組の値で渡ること。"""
        calls = []
        code, _ = self._run_main(
            ["--capacity", "4,6", "--jobs", "10", "--residential", "1,2", "--commercial", "1,3"],
            _fake_runner_factory(calls),
        )
        self.assertEqual(code, 0)
        self.assertEqual(
            [(c["capacity"], c["extra_env"][balance_sweep.RESIDENTIAL_ENV], c["extra_env"][balance_sweep.COMMERCIAL_ENV]) for c in calls],
            [("4", "1", "1"), ("4", "1", "3"), ("4", "2", "1"), ("4", "2", "3"),
             ("6", "1", "1"), ("6", "1", "3"), ("6", "2", "1"), ("6", "2", "3")],
        )

    def test_residential_only_uses_default_commercial(self):
        """--residential だけを指定した時、商業は既定の 1 で環境変数に入ること。"""
        calls = []
        self._run_main(["--capacity", "4", "--residential", "3"], _fake_runner_factory(calls))
        self.assertEqual(
            calls[0]["extra_env"],
            {balance_sweep.RESIDENTIAL_ENV: "3", balance_sweep.COMMERCIAL_ENV: "1"},
        )

    def test_opening_table_has_columns_and_values(self):
        """建物の数を指定した表は、雇用の次に住宅・商業の列があり、値が組どおりであること。"""
        calls = []
        _, out = self._run_main(
            ["--capacity", "4", "--jobs", "10", "--residential", "2", "--commercial", "1"],
            _fake_runner_factory(calls),
        )
        table = [line for line in out.splitlines() if line.startswith("|")]
        header = [c.strip() for c in table[0].strip("|").split("|")]
        self.assertEqual(
            header,
            ["組", "定員", "雇用", "住宅", "商業", "期の数", "止まりの期数", "主な原因", "最後の住民", "design_score"],
        )
        cells = [c.strip() for c in table[2].strip("|").split("|")]
        self.assertEqual(cells[3], "2")       # 住宅
        self.assertEqual(cells[4], "1")       # 商業
        self.assertEqual(cells[5], "7")       # 期の数（記録から手で求めた値）
        self.assertEqual(cells[7], "住宅の空き")


class FundsMainTest(unittest.TestCase):
    """開始資金（--funds）を掃引の入口で使う試験（偽の実行関数を使う）。"""

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.scratch = self._tmp.name

    def tearDown(self):
        self._tmp.cleanup()

    def _run_main(self, argv, runner):
        """
        {
          "責務": "main を実行し、終了コードと標準出力を返す",
          "処理": "標準出力を捕まえて main を呼ぶ（--scratch は試験用のフォルダ）",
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

    def test_funds_cartesian_replaces_treasury_per_combo(self):
        """--funds の並びと定員の直積の各組で、開始資金の行が組の値に置き換わること。"""
        calls = []
        code, _ = self._run_main(["--capacity", "4,6", "--jobs", "10", "--funds", "500,800"], _fake_runner_factory(calls))
        self.assertEqual(code, 0)
        self.assertEqual([(c["capacity"], c["funds"]) for c in calls], [("4", "500"), ("4", "800"), ("6", "500"), ("6", "800")])
        # 他の行（定員・雇用）は組どおりのまま。
        self.assertEqual([c["jobs"] for c in calls], ["10"] * 4)

    def test_funds_shown_in_group_cell_not_as_column(self):
        """--funds を指定した時、組の表示に資金の値が出て、表の列は増えないこと。"""
        calls = []
        _, out = self._run_main(["--capacity", "4", "--jobs", "10", "--funds", "500"], _fake_runner_factory(calls))
        table = [line for line in out.splitlines() if line.startswith("|")]
        header = [c.strip() for c in table[0].strip("|").split("|")]
        self.assertEqual(header, balance_sweep.TABLE_COLUMNS)
        first_cell = table[2].strip("|").split("|")[0].strip()
        self.assertEqual(first_cell, "1 資金=500")

    def test_dry_run_shows_funds(self):
        """--dry-run の行に資金の値が出て、実行はされないこと。"""
        def must_not_run(balance_path, out_path, extra_env=None):
            raise AssertionError("dry-run で実行された")
        code, out = self._run_main(["--capacity", "4", "--funds", "500,800", "--dry-run"], must_not_run)
        self.assertEqual(code, 0)
        self.assertIn("試す組: 2 件", out)
        self.assertIn("1: 定員=4 雇用=設定の値 資金=500 →", out)
        self.assertIn("2: 定員=4 雇用=設定の値 資金=800 →", out)
        self.assertEqual(os.listdir(self.scratch), [])

    def test_funds_omitted_keeps_example_value_and_display(self):
        """--funds を省いた時、開始資金は設定ファイルの値のまま、表示に資金は出ないこと。"""
        calls = []
        _, out = self._run_main(["--capacity", "4", "--jobs", "10"], _fake_runner_factory(calls))
        self.assertEqual(calls[0]["funds"], balance_sweep.read_setting(_example_text(), balance_sweep.TREASURY_KEY))
        table = [line for line in out.splitlines() if line.startswith("|")]
        self.assertEqual(table[2].strip("|").split("|")[0].strip(), "1")
        self.assertNotIn("資金", out)

    def test_funds_with_missing_row_returns_one(self):
        """設定に開始資金の行が無い時、--funds 指定は実行せず終了コード 1 を返すこと。"""
        def must_not_run(balance_path, out_path, extra_env=None):
            raise AssertionError("開始資金の行が無いのに実行された")
        original = balance_sweep.EXAMPLE_BALANCE
        with tempfile.TemporaryDirectory() as folder:
            no_treasury = os.path.join(folder, "balance.example")
            with open(original, encoding="utf-8") as f:
                text = "".join(line for line in f if not line.startswith(balance_sweep.TREASURY_KEY + "="))
            with open(no_treasury, "w", encoding="utf-8") as f:
                f.write(text)
            with mock.patch.object(balance_sweep, "EXAMPLE_BALANCE", no_treasury):
                code, _ = self._run_main(["--capacity", "4", "--funds", "500"], must_not_run)
        self.assertEqual(code, 1)


class FailureContinueTest(unittest.TestCase):
    """一組の遊びの実行が失敗しても掃引を続け、失敗行と終了コードを出す試験（偽の実行関数を使う）。"""

    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.scratch = self._tmp.name

    def tearDown(self):
        self._tmp.cleanup()

    def _run_main(self, argv, runner):
        """
        {
          "責務": "main を実行し、終了コードと標準出力・標準エラーを返す",
          "処理": "標準出力と標準エラーを捕まえて main を呼ぶ（--scratch は試験用のフォルダ）",
          "引数": {"argv": "引数のリスト", "runner": "偽の実行関数"},
          "戻り値": "(終了コード, 標準出力の文字列, 標準エラーの文字列) のタプル",
          "フィールド": null,
          "副作用": "なし",
          "エラー": "なし",
          "補足": "試験の中だけで使う"
        }
        """
        out = io.StringIO()
        err = io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = balance_sweep.main(argv + ["--scratch", self.scratch], runner=runner)
        return code, out.getvalue(), err.getvalue()

    def _failing_on_capacity(self, calls, bad_capacity):
        """
        {
          "責務": "指定の定員の組だけ RuntimeError を出す偽の実行関数を作る",
          "処理": "定員が bad_capacity の組では RuntimeError を出し、他の組は _fake_runner_factory と同じ記録を書く",
          "引数": {
            "calls": "呼び出しの記録を追加する一覧（list）",
            "bad_capacity": "失敗させる定員の文字列（str）"
          },
          "戻り値": "runner(balance_path, out_path, extra_env=None) の関数",
          "フィールド": null,
          "副作用": "calls に追加し、成功する組では out_path にファイルを書く",
          "エラー": "bad_capacity の組では RuntimeError を出す（遊びの実行の失敗の模擬）",
          "補足": "失敗の組も calls には記録し、後の組が走ったことを確かめられるようにする"
        }
        """
        ok = _fake_runner_factory(calls)

        def runner(balance_path, out_path, extra_env=None):
            ok(balance_path, out_path, extra_env)
            if calls[-1]["capacity"] == bad_capacity:
                raise RuntimeError("試験の失敗（定員 %s）" % bad_capacity)
        return runner

    def test_remaining_combos_run_after_one_fails(self):
        """一組だけ失敗しても、後の組まで実行されること（3 組とも呼ばれる）。"""
        calls = []
        code, _, _ = self._run_main(["--capacity", "4,6,8"], self._failing_on_capacity(calls, "6"))
        self.assertEqual([c["capacity"] for c in calls], ["4", "6", "8"])
        self.assertEqual(code, 1)

    def test_failed_combo_row_shows_dashes(self):
        """失敗した組は「実行失敗」の行になり、期の数・止まり・原因・住民・点数が「-」であること。"""
        calls = []
        _, out, _ = self._run_main(["--capacity", "4,6,8"], self._failing_on_capacity(calls, "6"))
        table = [line for line in out.splitlines() if line.startswith("|")]
        # 見出し 1 + 区切り 1 + 組 3 = 5 行。
        self.assertEqual(len(table), 2 + 3)
        cells = [c.strip() for c in table[3].strip("|").split("|")]
        self.assertEqual(cells[0], "2 実行失敗")
        self.assertEqual(cells[1], "6")
        self.assertEqual(cells[2], "設定の値(%s)" % balance_sweep.read_setting(_example_text(), balance_sweep.JOBS_KEY))
        self.assertEqual(cells[3:], ["-"] * 5)
        # 前後の組は成功の行のまま（失敗の行にならない）。
        self.assertNotIn("実行失敗", table[2])
        self.assertNotIn("実行失敗", table[4])

    def test_failure_exit_code_and_count_on_stderr(self):
        """一つでも失敗があれば終了コード 1 になり、標準エラーに件数と原因が出ること。"""
        calls = []
        code, _, err = self._run_main(["--capacity", "4,6"], self._failing_on_capacity(calls, "4"))
        self.assertEqual(code, 1)
        self.assertIn("実行失敗の組: 1 件", err)
        self.assertIn("試験の失敗（定員 4）", err)

    def test_all_success_keeps_output_and_exit_zero(self):
        """全組が成功した時は終了コード 0、標準エラーは空、表に「実行失敗」が無いこと。"""
        calls = []
        code, out, err = self._run_main(["--capacity", "4,6"], _fake_runner_factory(calls))
        self.assertEqual(code, 0)
        self.assertEqual(err, "")
        self.assertNotIn("実行失敗", out)
        # 表の最初の組の行（見出し・区切りの次）に「-」の値が無いこと。
        self.assertNotIn("-", [c.strip() for c in out.splitlines()[3].strip("|").split("|")])
        self.assertEqual(out.splitlines()[0], "期の数の表示値: 30")


class RunGradleTest(unittest.TestCase):
    """実際の Gradle 呼び出し（一箇所だけ）の試験。subprocess.run を偽物に置き換える。"""

    def test_command_and_environment(self):
        """コマンドと環境変数が指定どおりであること。"""
        fake = mock.Mock(return_value=subprocess.CompletedProcess([], 0, "", ""))
        with mock.patch.object(balance_sweep.subprocess, "run", fake):
            balance_sweep.run_gradle("/x/balance.properties", "/x/playthrough.json")
        args, kwargs = fake.call_args
        self.assertEqual(args[0], ["./gradlew", ":process:cleanTest", ":process:test", "--tests", "*PlaythroughRecordTest.playthroughRecordIsWrittenWithFundsAndResidents", "-q"])
        self.assertEqual(kwargs["cwd"], balance_sweep.REPO_ROOT)
        self.assertEqual(kwargs["env"]["CITY_BALANCE_FILE"], "/x/balance.properties")
        self.assertEqual(kwargs["env"]["CITY_PLAYTHROUGH_OUT"], "/x/playthrough.json")

    def test_nonzero_exit_raises(self):
        """終了コードが 0 以外なら RuntimeError になること。"""
        fake = mock.Mock(return_value=subprocess.CompletedProcess([], 1, "", "失敗"))
        with mock.patch.object(balance_sweep.subprocess, "run", fake):
            with self.assertRaises(RuntimeError):
                balance_sweep.run_gradle("/x/b.properties", "/x/p.json")

    def test_extra_env_is_added_to_command_environment(self):
        """extra_env の建物の数が、Gradle の環境変数に足されること。"""
        fake = mock.Mock(return_value=subprocess.CompletedProcess([], 0, "", ""))
        extra = {balance_sweep.RESIDENTIAL_ENV: "2", balance_sweep.COMMERCIAL_ENV: "1"}
        with mock.patch.object(balance_sweep.subprocess, "run", fake):
            balance_sweep.run_gradle("/x/b.properties", "/x/p.json", extra_env=extra)
        _, kwargs = fake.call_args
        self.assertEqual(kwargs["env"][balance_sweep.RESIDENTIAL_ENV], "2")
        self.assertEqual(kwargs["env"][balance_sweep.COMMERCIAL_ENV], "1")
        self.assertEqual(kwargs["env"]["CITY_BALANCE_FILE"], "/x/b.properties")

    def test_no_extra_env_leaves_opening_variables_unset(self):
        """extra_env を渡さない時、建物の数の環境変数は足さないこと。"""
        fake = mock.Mock(return_value=subprocess.CompletedProcess([], 0, "", ""))
        with mock.patch.dict(os.environ, {}, clear=False):
            os.environ.pop(balance_sweep.RESIDENTIAL_ENV, None)
            os.environ.pop(balance_sweep.COMMERCIAL_ENV, None)
            with mock.patch.object(balance_sweep.subprocess, "run", fake):
                balance_sweep.run_gradle("/x/b.properties", "/x/p.json")
        _, kwargs = fake.call_args
        self.assertNotIn(balance_sweep.RESIDENTIAL_ENV, kwargs["env"])
        self.assertNotIn(balance_sweep.COMMERCIAL_ENV, kwargs["env"])


if __name__ == "__main__":
    unittest.main()
