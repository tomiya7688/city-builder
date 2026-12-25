"""stop_cause.py の境界の試験（unittest）。

test_stop_cause.py と重ならない境界だけを確かめる。
期待値は、作った記録から関数の規則に沿って手で計算した値を書く（実行結果に合わせて書き換えない）。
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
      "処理": "既定値の期に、引数で与えた値を上書きした辞書を返す。キーを消す時は値に None を渡さず、呼び出し側で del する",
      "引数": {"values": "上書きする項目（dict）"},
      "戻り値": "1 期分の辞書（dict）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "既定は住民 12 人、住宅の空き 5、雇用 20（雇用の空き 8）、入居 1（止まりではない期）、資金 100"
    }
    """
    # 既定の期に上書きする。
    base = {
        "residents": 12, "households": 2, "vacancies": 5, "unemployed": 0,
        "jobs": 20, "treasury": 100, "admitted": 1,
    }
    base.update(values)
    return base


def _write_periods(periods):
    """
    {
      "責務": "試験用の記録 JSON を一時ファイルに書く",
      "処理": "一時ファイルに periods を JSON で書き、パスを返す",
      "引数": {"periods": "期の一覧（list）。期でない値も書けるようにする"},
      "戻り値": "一時ファイルのパス（str）",
      "フィールド": null,
      "副作用": "一時ファイルを作る（OS の一時領域に残る）",
      "エラー": "書き込みに失敗すると OSError",
      "補足": "非整数の admitted など、不正な記録を作るためにも使う"
    }
    """
    # 一時ファイルに記録を書き出す。
    handle = tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8")
    with handle:
        json.dump({"periods": periods}, handle)
    return handle.name


class BuildStallsEdgeTest(unittest.TestCase):
    """
    {
      "責務": "build_stalls の期の数・連続期数の境界を確かめる",
      "処理": "一期だけの記録、全期が入居ありの記録、全期が止まりの記録、末尾の止まり、n=1 の区切りを見る",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "n が 0 の時の ValueError も確かめる"
    }
    """

    def test_single_zero_period_is_stall_when_n_is_one(self):
        """期が一つだけで入居 0・住宅の空き 0 の時、n = 1 なら第 1 期だけの止まり（住宅の空き）になる。"""
        stalls = stop_cause.build_stalls([_period(admitted=0, vacancies=0)], 1)
        self.assertEqual([(s["開始"], s["終了"]) for s in stalls], [(1, 1)])
        self.assertEqual(stalls[0]["行"][0]["原因"], "住宅の空き")

    def test_single_zero_period_is_not_stall_when_shorter_than_n(self):
        """期が一つだけで入居 0 でも、n = 5 に届かないので止まりにならない。"""
        self.assertEqual(stop_cause.build_stalls([_period(admitted=0, vacancies=0)], 5), [])

    def test_all_admitted_periods_give_no_stall(self):
        """全期の入居が 1 以上なら止まりは無く、表示は「検出されませんでした」になる。"""
        periods = [_period(admitted=1) for _ in range(6)]
        stalls = stop_cause.build_stalls(periods, 5)
        self.assertEqual(stalls, [])
        self.assertEqual(
            stop_cause.format_stalls(stalls, 5),
            "止まりは検出されませんでした（入居 0 が連続 5 期の基準）",
        )

    def test_whole_record_zero_is_one_stall_covering_all_periods(self):
        """全 7 期が入居 0 なら、第 1〜第 7 期（7 期）が一つの止まりになり、表示の見出しもそう書く。"""
        periods = [_period(admitted=0, vacancies=0) for _ in range(7)]
        stalls = stop_cause.build_stalls(periods, 5)
        self.assertEqual([(s["開始"], s["終了"]) for s in stalls], [(1, 7)])
        self.assertEqual(len(stalls[0]["行"]), 7)
        self.assertIn("第1期〜第7期（7 期）: 原因は 住宅の空き", stop_cause.format_stalls(stalls, 5))

    def test_stall_at_end_of_record_is_found(self):
        """記録の末尾まで入居 0 が続く止まりも、区間が閉じて見つかる（第 3〜第 7 期）。"""
        periods = [_period(), _period()] + [_period(admitted=0, jobs=12) for _ in range(5)]
        stalls = stop_cause.build_stalls(periods, 5)
        self.assertEqual([(s["開始"], s["終了"]) for s in stalls], [(3, 7)])
        # 雇用の空きは 12 − 12 = 0、住宅の空きは 5 残るので雇用の空きが原因。
        self.assertEqual(stalls[0]["行"][-1]["原因"], "雇用の空き")

    def test_n_one_splits_every_zero_run(self):
        """入居の列が 0, 1, 0, 0, 1 なら、n = 1 で入居 0 の区間は第 1 期と第 3〜第 4 期の二つになる。"""
        periods = [_period(admitted=a) for a in (0, 1, 0, 0, 1)]
        stalls = stop_cause.build_stalls(periods, 1)
        self.assertEqual([(s["開始"], s["終了"]) for s in stalls], [(1, 1), (3, 4)])

    def test_zero_periods_is_rejected_by_n_check(self):
        """連続期数 n が 0 なら、build_stalls は ValueError を出す。"""
        with self.assertRaises(ValueError):
            stop_cause.build_stalls([_period(admitted=0)], 0)


class JudgeEdgeTest(unittest.TestCase):
    """
    {
      "責務": "judge_cause の境界（負の値・未記録の順序）を確かめる",
      "処理": "雇用の空きが負の時、住宅の空きが負の時、住宅が 0 なら雇用の未記録より住宅が優先されることを見る",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "負の空きは 0 以下として扱う規則を確かめる"
    }
    """

    def test_negative_jobs_vacancy_counts_as_no_jobs(self):
        """求人 5 に対し就業者が 12 なら雇用の空きは 5 − 12 = −7。0 以下なので、住宅が残っていても雇用の空きが原因。"""
        values = stop_cause.period_values(_period(admitted=0, jobs=5))
        self.assertEqual(values[stop_cause.CAUSE_JOBS], -7)
        self.assertEqual(stop_cause.judge_cause(values), "雇用の空き")

    def test_negative_housing_vacancy_counts_as_no_housing(self):
        """住宅の空きが −1 なら 0 以下として扱い、住宅の空きが原因になる。"""
        values = stop_cause.period_values(_period(admitted=0, vacancies=-1))
        self.assertEqual(stop_cause.judge_cause(values), "住宅の空き")

    def test_housing_zero_wins_even_when_unemployed_is_unrecorded(self):
        """住宅の空きが 0 なら、無職の記録が無くても住宅の空きが原因（住宅の判定が先）。"""
        period = _period(admitted=0, vacancies=0)
        del period["unemployed"]
        values = stop_cause.period_values(period)
        self.assertIsNone(values[stop_cause.CAUSE_JOBS])
        self.assertEqual(stop_cause.judge_cause(values), "住宅の空き")


class FormatEdgeTest(unittest.TestCase):
    """
    {
      "責務": "format_stalls の未記録の表示と、stall_cause の空の行を確かめる",
      "処理": "資金が無い期の表の行を見て、未記録と表示されることを確かめる。空の行の原因は判定できないとする",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "資金の未記録は原因にしない"
    }
    """

    def test_missing_treasury_is_shown_as_unrecorded_row(self):
        """資金が無い入居 0・住宅の空き 0 の一期は、表の行が「| 1 | 0 | 0 | 0 | 未記録 | 住宅の空き |」になる。雇用の空きは 12 − 12 = 0。"""
        period = _period(admitted=0, vacancies=0, jobs=12)
        del period["treasury"]
        text = stop_cause.format_stalls(stop_cause.build_stalls([period], 1), 1)
        self.assertIn("| 1 | 0 | 0 | 0 | 未記録 | 住宅の空き |", text)

    def test_empty_rows_give_unknown_cause(self):
        """行が空の止まりは、原因を判定できないとする。"""
        self.assertEqual(stop_cause.stall_cause([]), stop_cause.UNKNOWN)


class LoadEdgeTest(unittest.TestCase):
    """
    {
      "責務": "load_periods の admitted の型の境界と、空の期の一覧を確かめる",
      "処理": "小数・文字列・真偽値の admitted は ValueError にし、期が空の記録は空の一覧を返すことを見る",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "一時ファイルを作る（試験後も残す）",
      "エラー": "なし",
      "補足": "整数の判定は int かつ bool でないこと。1.0 のような小数も整数ではないとする"
    }
    """

    def test_non_integer_admitted_raises_with_period_number(self):
        """admitted が小数・文字列・真偽値の期は、その期の番号を示して ValueError にする。"""
        bad_values = [1.5, 1.0, "0", True]
        for bad in bad_values:
            with self.subTest(admitted=bad):
                path = _write_periods([_period(admitted=0), _period(admitted=bad)])
                with self.assertRaises(ValueError) as cm:
                    stop_cause.load_periods(path)
                self.assertIn("第2期", str(cm.exception))

    def test_empty_periods_loads_and_gives_no_stall(self):
        """期が 0 件の記録は、エラーにならず空の一覧を返し、止まりは無い。"""
        path = _write_periods([])
        periods = stop_cause.load_periods(path)
        self.assertEqual(periods, [])
        self.assertEqual(stop_cause.build_stalls(periods, 5), [])

    def test_main_rejects_float_admitted_with_return_one(self):
        """main は、小数の admitted を含む記録に対して終了コード 1 を返し、標準エラーに理由を出す。"""
        path = _write_periods([_period(admitted=0.0, vacancies=0)])
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stop_cause.main([path])
        self.assertEqual(code, 1)
        self.assertIn("整数ではありません", err.getvalue())


if __name__ == "__main__":
    unittest.main()
