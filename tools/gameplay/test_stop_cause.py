"""stop_cause.py の試験（unittest）。

人工の記録で、入居が 0 の期の止まりを求め、住宅の空き・雇用の空き・到着のどれが原因かを確かめる。
期待値は、作った記録から手で計算した値を書く（実行結果に合わせて書き換えない）。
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
      "補足": "既定は住民 12 人、住宅の空き 5、雇用 20（雇用の空き 20 − 12 = 8）、入居 1（止まりではない期）、資金 100"
    }
    """
    # 既定の期（入居あり、どの空きも残る）に上書きする。
    base = {
        "residents": 12, "households": 2, "vacancies": 5, "unemployed": 0,
        "jobs": 20, "treasury": 100, "admitted": 1,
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


def _stall(count=5, **values):
    """
    {
      "責務": "入居が 0 の期を count 期続けた、試験用の記録の期の列を作る",
      "処理": "入居 0 の _period を count 期並べる",
      "引数": {
        "count": "並べる期数（int、既定 5）",
        "values": "各期に上書きする項目（dict）"
      },
      "戻り値": "期の一覧（list[dict]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "既定の連続期数 5 で止まりとみなされる"
    }
    """
    # 入居 0 の期を count 期並べる。
    return [_period(admitted=0, **values) for _ in range(count)]


class CauseJudgementTest(unittest.TestCase):
    """
    {
      "責務": "止まりの 1 期の原因を決める judge_cause を確かめる",
      "処理": "住宅の空き、雇用の空き、到着の順に 0 を見て原因を決め、未記録や入居ありの時は判定できないとする",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "資金は原因にしないことも確かめる"
    }
    """

    def _judge(self, **values):
        """
        {
          "責務": "期の項目から原因の判定結果を得る",
          "処理": "_period で期を作り、period_values と judge_cause を通した結果を返す",
          "引数": {"values": "期に上書きする項目（dict）"},
          "戻り値": "判定の文字列（str）",
          "フィールド": null,
          "副作用": "なし",
          "エラー": "なし",
          "補足": "試験の各行を短く書くための補助"
        }
        """
        return stop_cause.judge_cause(stop_cause.period_values(_period(**values)))

    def test_housing_zero_is_cause(self):
        """入居 0 で住宅の空きが 0 なら、住宅の空きが原因（雇用の空きは 8）。"""
        self.assertEqual(self._judge(admitted=0, vacancies=0), "住宅の空き")

    def test_jobs_zero_is_cause_when_housing_remains(self):
        """入居 0 で住宅の空きが 5 残り、雇用の空きが 0（jobs 12 − 12）なら、雇用の空きが原因。"""
        self.assertEqual(self._judge(admitted=0, jobs=12), "雇用の空き")

    def test_both_remain_is_arrivals(self):
        """入居 0 で住宅の空き 5 と雇用の空き 8 が残れば、到着（来る人数）が原因。"""
        self.assertEqual(self._judge(admitted=0), "到着")

    def test_housing_has_priority_over_jobs(self):
        """住宅の空きと雇用の空きが両方 0 なら、規則の順により住宅の空きが原因になる。"""
        self.assertEqual(self._judge(admitted=0, vacancies=0, jobs=12), "住宅の空き")

    def test_funds_zero_is_not_cause(self):
        """資金が 0 でも原因にはならず、住宅・雇用が残れば到着になる。"""
        self.assertEqual(self._judge(admitted=0, treasury=0), "到着")

    def test_admitted_positive_is_unknown(self):
        """入居が 1 以上の期は止まりの期ではないため、判定できないとする。"""
        result = self._judge(admitted=2, vacancies=0)
        self.assertTrue(result.startswith("判定できない"))
        self.assertIn("入居が 0 ではありません", result)

    def test_missing_admitted_is_unknown(self):
        """入居の数が無い期は、判定できない（未記録: 入居）。"""
        period = _period(vacancies=0)
        del period["admitted"]
        result = stop_cause.judge_cause(stop_cause.period_values(period))
        self.assertTrue(result.startswith("判定できない"))
        self.assertIn("未記録: 入居", result)

    def test_missing_vacancies_is_unknown(self):
        """住宅の空きの記録が無い時は、判定できない（未記録: 住宅の空き）。"""
        period = _period(admitted=0)
        del period["vacancies"]
        result = stop_cause.judge_cause(stop_cause.period_values(period))
        self.assertIn("未記録: 住宅の空き", result)

    def test_missing_unemployed_is_unknown_for_jobs(self):
        """無職の記録が無い時は雇用の空きを求められず、住宅が残っていれば判定できない（未記録: 雇用の空き）。"""
        period = _period(admitted=0)
        del period["unemployed"]
        values = stop_cause.period_values(period)
        self.assertIsNone(values[stop_cause.CAUSE_JOBS])
        self.assertIn("未記録: 雇用の空き", stop_cause.judge_cause(values))


class BuildStallsTest(unittest.TestCase):
    """
    {
      "責務": "止まりの期の範囲と行を作る build_stalls を確かめる",
      "処理": "入居 0 が連続 n 期以上の区間だけを止まりとし、期の範囲と各期の原因を見る",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "止まりでない期は行に入らないことも確かめる"
    }
    """

    def test_capacity_like_record_gives_housing_stall(self):
        """入居 2 の期が 2 期あり、そのあと入居 0 で住宅の空き 0 が 5 期続くなら、第 3〜第 7 期が止まり（住宅の空き）。"""
        periods = [_period(admitted=2, residents=2, vacancies=10),
                   _period(admitted=2, residents=4, vacancies=8)] + _stall(vacancies=0)
        stalls = stop_cause.build_stalls(periods, 5)
        self.assertEqual(len(stalls), 1)
        self.assertEqual((stalls[0]["開始"], stalls[0]["終了"]), (3, 7))
        rows = stalls[0]["行"]
        self.assertEqual([row["期"] for row in rows], [3, 4, 5, 6, 7])
        # 雇用の空きは 20 − (12 − 0) = 8。住宅の空きは 0 なので住宅が原因。
        self.assertEqual(rows[0]["雇用の空き"], 8)
        self.assertEqual(rows[0]["入居"], 0)
        self.assertEqual(rows[0]["原因"], "住宅の空き")

    def test_short_zero_run_is_not_stall(self):
        """入居 0 が 4 期だけなら、n = 5 では止まりにならない。"""
        periods = [_period()] + _stall(count=4, vacancies=0) + [_period()]
        self.assertEqual(stop_cause.build_stalls(periods, 5), [])

    def test_two_stalls_are_separate(self):
        """入居 0 が 2 期、入居あり 1 期、入居 0 が 3 期なら、n = 2 で二つの止まりになる。"""
        periods = (_stall(count=2, vacancies=0)
                   + [_period()]
                   + _stall(count=3, jobs=12))
        stalls = stop_cause.build_stalls(periods, 2)
        self.assertEqual([(s["開始"], s["終了"]) for s in stalls], [(1, 2), (4, 6)])
        self.assertEqual(stalls[0]["行"][0]["原因"], "住宅の空き")
        self.assertEqual(stalls[1]["行"][0]["原因"], "雇用の空き")


class StallCauseTest(unittest.TestCase):
    """
    {
      "責務": "止まりの期の原因を一つにまとめる stall_cause を確かめる",
      "処理": "全期の原因が同じならその原因、違えば期により異なると返す",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "行が空なら判定できないとする"
    }
    """

    def test_same_causes_give_that_cause(self):
        """全期の原因が到着なら、到着を返す。"""
        rows = [{"原因": "到着"}, {"原因": "到着"}]
        self.assertEqual(stop_cause.stall_cause(rows), "到着")

    def test_mixed_causes_are_not_forced(self):
        """原因が期により違えば、期により異なると返す（推測で絞らない）。"""
        rows = [{"原因": "住宅の空き"}, {"原因": "到着"}]
        self.assertEqual(stop_cause.stall_cause(rows), "期により異なる")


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

    def test_table_printed_with_range_and_cause(self):
        """入居 0 の 5 期の記録では、期の範囲と原因つきの表が出て、終了コードは 0 になる。"""
        path = _write_record(_stall(vacancies=0))
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = stop_cause.main([path])
        text = out.getvalue()
        self.assertEqual(code, 0)
        self.assertIn("第1期〜第5期（5 期）: 原因は 住宅の空き", text)
        self.assertIn("| 期 |", text)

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

    def test_missing_admitted_returns_one(self):
        """admitted（入居の数）が無い期の記録は、止まりを決められないため終了コード 1 を返す。"""
        period = _period()
        del period["admitted"]
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stop_cause.main([_write_record([period])])
        self.assertEqual(code, 1)
        self.assertIn("admitted", err.getvalue())

    def test_invalid_n_returns_one(self):
        """連続期数 N が 0 なら、終了コード 1 を返す。"""
        path = _write_record(_stall())
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stop_cause.main([path, "-n", "0"])
        self.assertEqual(code, 1)

    def test_capacity6_pattern_gives_24_housing_periods(self):
        """定員 6 の記録と同じ形（第 1〜6 期は入居 2、第 7〜30 期は入居 0・住宅の空き 0）では、第 7〜30 期（24 期）が住宅の空きの止まりになる。"""
        periods = [_period(admitted=2, residents=2 * i, vacancies=12 - 2 * i) for i in range(1, 7)]
        periods += [_period(admitted=0, residents=12, vacancies=0, jobs=12) for _ in range(24)]
        path = _write_record(periods)
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = stop_cause.main([path])
        text = out.getvalue()
        self.assertEqual(code, 0)
        self.assertIn("第7期〜第30期（24 期）: 原因は 住宅の空き", text)


if __name__ == "__main__":
    unittest.main()
