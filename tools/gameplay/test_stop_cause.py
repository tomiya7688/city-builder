"""stop_cause.py の試験（unittest）。

人工の配列で、どの値が 0 のときに原因とされるか、2 つ以上 0 の時や記録の無い時は判定できないことを確かめる。
"""

# 同じフォルダの stop_cause を読めるようにする。
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import stop_cause  # noqa: E402


def _period(**values):
    """
    {
      "責務": "試験用の 1 期分の記録を作る",
      "処理": "既定値の期に、引数で与えた値を上書きした辞書を返す",
      "引数": {"values": "上書きする項目（dict）"},
      "戻り値": "1 期分の辞書（dict）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "既定は住宅・雇用・到着・資金がすべて正の値で、住民 12 人の期"
    }
    """
    # 既定の期（どの候補も 0 でない）に上書きする。
    base = {
        "residents": 12, "households": 2, "vacancies": 5, "unemployed": 0,
        "jobs": 20, "treasury": 100, "arrivals": 3,
    }
    base.update(values)
    return base


def _write_record(periods):
    """
    {
      "責務": "試験用の記録 JSON を一時ファイルに書く",
      "処理": "一時ファイルを作り、periods を JSON で書いてパスを返す",
      "引数": {"periods": "期の一覧（list[dict]）"},
      "戻り値": "一時ファイルのパス（str）",
      "フィールド": null,
      "副作用": "一時ファイルを作る（OS の一時領域に残る）",
      "エラー": "書き込みに失敗すると OSError",
      "補足": "main の試験で使う"
    }
    """
    # 一時ファイルに記録を書き出す。
    handle = tempfile.NamedTemporaryFile(
        "w", suffix=".json", delete=False, encoding="utf-8"
    )
    with handle:
        json.dump({"periods": periods}, handle)
    return handle.name


def _stall(**values):
    """
    {
      "責務": "5 期続けて住民 12 人で止まる、試験用の記録の期の列を作る",
      "処理": "_period で作った期を 5 つ並べる",
      "引数": {"values": "各期に上書きする項目（dict）"},
      "戻り値": "期の一覧（list[dict]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "既定の連続期数 5 で止まりとみなされる"
    }
    """
    # 同じ値の期を 5 つ並べる。
    return [_period(**values) for _ in range(5)]


class CauseJudgementTest(unittest.TestCase):
    """
    {
      "責務": "1 期の候補の値から原因を決める judge_cause を確かめる",
      "処理": "0 が一つだけの時は、その候補を原因とし、それ以外は判定できないとする",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "候補の 0 を一つずつ作り、対応する原因が出るかを見る"
    }
    """

    def test_housing_zero_alone_is_cause(self):
        """住宅の空きだけが 0 なら、住宅の空きが原因になる。"""
        values = stop_cause.period_values(_period(vacancies=0))
        self.assertEqual(stop_cause.judge_cause(values), "住宅の空き")

    def test_jobs_zero_alone_is_cause(self):
        """雇用の空きだけが 0 なら、雇用の空きが原因になる（jobs = 住民 − 無職 で 0）。"""
        values = stop_cause.period_values(_period(jobs=12))
        self.assertEqual(stop_cause.judge_cause(values), "雇用の空き")

    def test_arrivals_zero_alone_is_cause(self):
        """到着だけが 0 なら、到着が原因になる。"""
        values = stop_cause.period_values(_period(arrivals=0))
        self.assertEqual(stop_cause.judge_cause(values), "到着")

    def test_funds_zero_alone_is_cause(self):
        """資金だけが 0 なら、資金が原因になる。"""
        values = stop_cause.period_values(_period(treasury=0))
        self.assertEqual(stop_cause.judge_cause(values), "資金")

    def test_two_zeros_is_unknown(self):
        """住宅の空きと雇用の空きが両方 0 なら、判定できない（0 が複数）。"""
        values = stop_cause.period_values(_period(vacancies=0, jobs=12))
        result = stop_cause.judge_cause(values)
        self.assertTrue(result.startswith("判定できない"))
        self.assertIn("0 が複数", result)

    def test_no_zero_is_unknown(self):
        """0 の候補が無ければ、判定できない（0 の候補が無い）。"""
        values = stop_cause.period_values(_period())
        result = stop_cause.judge_cause(values)
        self.assertTrue(result.startswith("判定できない"))
        self.assertIn("0 の候補が無い", result)

    def test_missing_arrivals_is_unknown(self):
        """到着の記録が無い時は、住宅の空きだけが 0 でも判定できない（未記録）。"""
        period = _period(vacancies=0)
        del period["arrivals"]
        result = stop_cause.judge_cause(stop_cause.period_values(period))
        self.assertTrue(result.startswith("判定できない"))
        self.assertIn("未記録: 到着", result)

    def test_missing_jobs_fields_leave_jobs_unknown(self):
        """jobs か unemployed が無い時は、雇用の空きを求めず未記録とする。"""
        period = _period(vacancies=0)
        del period["unemployed"]
        values = stop_cause.period_values(period)
        self.assertIsNone(values[stop_cause.CAUSE_JOBS])
        self.assertIn("未記録: 雇用の空き", stop_cause.judge_cause(values))


class BuildRowsTest(unittest.TestCase):
    """
    {
      "責務": "止まりの期の行を作る build_rows を確かめる",
      "処理": "止まりの期だけが行になり、各期の原因が判定されることを見る",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "止まりでない期は行に入らないことも確かめる"
    }
    """

    def test_only_stall_periods_become_rows(self):
        """住民が増えてから 5 期止まった記録では、止まった期だけが行になる。"""
        periods = [_period(residents=n, vacancies=0) for n in (2, 4, 6)] + _stall(vacancies=0, jobs=20)
        rows = stop_cause.build_rows(periods, 5)
        self.assertEqual([row["期"] for row in rows], [4, 5, 6, 7, 8])
        # 住宅の空きだけが 0（雇用の空きは 20 − 12 = 8、到着 3、資金 100）なので住宅の空きが原因。
        self.assertEqual(rows[0]["原因"], "住宅の空き")
        self.assertEqual(rows[0]["住宅の空き"], 0)
        self.assertEqual(rows[0]["雇用の空き"], 8)

    def test_no_stall_gives_empty_rows(self):
        """止まりが無い記録は、行が空になる。"""
        periods = [_period(residents=n) for n in range(1, 6)]
        self.assertEqual(stop_cause.build_rows(periods, 5), [])


class MainTest(unittest.TestCase):
    """
    {
      "責務": "コマンドの入口 main の終了コードと表示を確かめる",
      "処理": "一時ファイルの記録で main を呼び、終了コードと標準出力を見る",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "一時ファイルを作る（試験後も残す）",
      "エラー": "なし",
      "補足": "入力の誤りは 1 を返し、止まりの表は 0 を返すことを見る"
    }
    """

    def test_table_printed_for_stall(self):
        """止まりの記録では、表が出て終了コードは 0 になる。"""
        path = _write_record(_stall(vacancies=0, jobs=20))
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = stop_cause.main([path])
        self.assertEqual(code, 0)
        self.assertIn("| 期 |", out.getvalue())
        self.assertIn("住宅の空き", out.getvalue())

    def test_missing_file_returns_one(self):
        """記録が無ければ、終了コード 1 を返す。"""
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stop_cause.main(["/nonexistent/record.json"])
        self.assertEqual(code, 1)

    def test_bad_shape_returns_one(self):
        """periods が無い記録は、終了コード 1 を返す。"""
        handle = tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8")
        with handle:
            json.dump({"other": 1}, handle)
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stop_cause.main([handle.name])
        self.assertEqual(code, 1)

    def test_invalid_n_returns_one(self):
        """連続期数 N が 0 なら、終了コード 1 を返す。"""
        path = _write_record(_stall())
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stop_cause.main([path, "-n", "0"])
        self.assertEqual(code, 1)


if __name__ == "__main__":
    unittest.main()
