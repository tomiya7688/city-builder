"""design_score.py の試験（unittest）。

各項目の合格例と不合格例、閾値の判定、入力の欠けた項目の無視を確かめる。
"""

# 同じフォルダの design_score を読めるようにする。
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import design_score  # noqa: E402


def _write_json(data):
    """
    {
      "責務": "試験用の入力 JSON を一時ファイルに書く",
      "処理": "一時ファイルを作り、データを JSON で書いてパスを返す",
      "引数": {"data": "書き出す辞書"},
      "戻り値": "一時ファイルのパス（str）",
      "フィールド": null,
      "副作用": "一時ファイルを作る（試験後も残るが OS の一時領域）",
      "エラー": "書き込みに失敗すると OSError",
      "補足": "main の試験で --input に渡すために使う"
    }
    """
    fd, path = tempfile.mkstemp(suffix=".json")
    with os.fdopen(fd, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False)
    return path


class TreasuryTest(unittest.TestCase):
    """
    {
      "責務": "資金の安定の評価を確かめる",
      "処理": "負の資金が無い合格例と、負の資金がある不合格例を比べる",
      "フィールド": null,
      "副作用": "なし",
      "補足": "資金の項目は treasury"
    }
    """

    def test_pass_when_never_negative(self):
        """
        {
          "責務": "資金が負にならない時に 100 点になることを確かめる",
          "処理": "全ての期で資金が正の入力を評価し、100 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "合格例"
        }
        """
        periods = [{"treasury": 500}, {"treasury": 0}, {"treasury": 120}]
        self.assertEqual(design_score.score_treasury(periods), 100.0)

    def test_fail_when_negative_once(self):
        """
        {
          "責務": "資金が一度でも負になると 0 点になることを確かめる",
          "処理": "一期だけ資金が負の入力を評価し、0 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "不合格例"
        }
        """
        periods = [{"treasury": 500}, {"treasury": -1}, {"treasury": 300}]
        self.assertEqual(design_score.score_treasury(periods), 0.0)


class GrowthTest(unittest.TestCase):
    """
    {
      "責務": "成長の評価を確かめる",
      "処理": "最後の住民が増えた合格例と、増えなかった不合格例を比べる",
      "フィールド": null,
      "副作用": "なし",
      "補足": "成長の項目は residents"
    }
    """

    def test_pass_when_residents_increase(self):
        """
        {
          "責務": "住民が増えた時に 100 点になることを確かめる",
          "処理": "最初の期より最後の期の住民が多い入力を評価する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "合格例"
        }
        """
        periods = [{"residents": 4}, {"residents": 6}, {"residents": 9}]
        self.assertEqual(design_score.score_growth(periods), 100.0)

    def test_fail_when_residents_do_not_increase(self):
        """
        {
          "責務": "住民が増えなかった時に 0 点になることを確かめる",
          "処理": "最後の期が最初と同じ、または少ない入力を評価する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "不合格例"
        }
        """
        periods = [{"residents": 4}, {"residents": 8}, {"residents": 3}]
        self.assertEqual(design_score.score_growth(periods), 0.0)


class VacancyTest(unittest.TestCase):
    """
    {
      "責務": "空室の少なさの評価を確かめる",
      "処理": "空室ゼロの合格例、空室が多い不合格例、点が 0 で止まることを確かめる",
      "フィールド": null,
      "副作用": "なし",
      "補足": "住宅の期は households か vacancies を持つ期"
    }
    """

    def test_pass_when_no_vacancy(self):
        """
        {
          "責務": "空室が無い時に 100 点になることを確かめる",
          "処理": "住民がいて空室が全て 0 の入力を評価し、100 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "合格例"
        }
        """
        periods = [
            {"households": 2, "residents": 4, "vacancies": 0},
            {"households": 3, "residents": 9, "vacancies": 0},
        ]
        self.assertEqual(design_score.score_vacancy(periods), 100.0)

    def test_half_of_seats_vacant_gives_fifty(self):
        """
        {
          "責務": "住宅の席の半分が空室なら 50 点になることを確かめる",
          "処理": "住民 4、空室 4 の入力を評価し、割合 4 / 8 = 0.5 から 50 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "割合の式 100 - 割合 * 100 の確認"
        }
        """
        periods = [{"households": 2, "residents": 4, "vacancies": 4}]
        self.assertAlmostEqual(design_score.score_vacancy(periods), 50.0)

    def test_small_ratio_does_not_floor_at_zero(self):
        """
        {
          "責務": "空室の平均が 1 件でも割合が小さければ 0 点に張り付かないことを確かめる",
          "処理": "期あたり空室 1（住民 10）の 2 期を評価し、割合 2 / 22 から 100 - 2/22 * 100 の点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "旧式（個数の平均を 100 倍して減点）では 0 点になっていた入力。単位の回帰を防ぐ"
        }
        """
        periods = [
            {"households": 2, "residents": 10, "vacancies": 1},
            {"households": 2, "residents": 10, "vacancies": 1},
        ]
        expected = 100.0 - (2 / 22) * 100.0
        self.assertAlmostEqual(design_score.score_vacancy(periods), expected)
        self.assertGreater(design_score.score_vacancy(periods), 0.0)

    def test_fail_when_all_seats_vacant_floor_at_zero(self):
        """
        {
          "責務": "住民がおらず空室だけの時に点が 0 で止まることを確かめる",
          "処理": "住民 0、空室 2 の 2 期を評価し、割合 1 から 100 - 100 = 0 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "不合格例。max(0, ...) の確認を兼ねる"
        }
        """
        periods = [
            {"households": 2, "residents": 0, "vacancies": 2},
            {"households": 2, "residents": 0, "vacancies": 2},
        ]
        self.assertEqual(design_score.score_vacancy(periods), 0.0)

    def test_zero_residents_and_vacancies_gives_full_score(self):
        """
        {
          "責務": "住民も空室も 0 の時に 100 点になることを確かめる",
          "処理": "住宅の期はあるが住民と空室が 0 の入力を評価し、100 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "既存の挙動を保つ。割り算を避けるための分岐の確認"
        }
        """
        periods = [{"households": 0, "residents": 0, "vacancies": 0}]
        self.assertEqual(design_score.score_vacancy(periods), 100.0)

    def test_none_when_no_housing_periods(self):
        """
        {
          "責務": "住宅の期が無い時に None を返すことを確かめる",
          "処理": "住宅の項目を持たない入力を評価し、None を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "項目が無い時の仕様の確認"
        }
        """
        periods = [{"treasury": 100, "residents": 5}]
        self.assertIsNone(design_score.score_vacancy(periods))


class EmploymentTest(unittest.TestCase):
    """
    {
      "責務": "雇用の充足の評価を確かめる",
      "処理": "失業が雇用より少ない合格例と、多い不合格例を比べる",
      "フィールド": null,
      "副作用": "なし",
      "補足": "失業は unemployed、雇用は jobs"
    }
    """

    def test_pass_when_unemployed_below_jobs(self):
        """
        {
          "責務": "失業が雇用より少ない時に 100 点になることを確かめる",
          "処理": "失業の合計が雇用の合計より小さい入力を評価する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "合格例"
        }
        """
        periods = [{"unemployed": 1, "jobs": 10}, {"unemployed": 2, "jobs": 10}]
        self.assertEqual(design_score.score_employment(periods), 100.0)

    def test_fail_when_unemployed_not_below_jobs(self):
        """
        {
          "責務": "失業が雇用以上の時に 0 点になることを確かめる",
          "処理": "失業の合計が雇用の合計と同じ入力を評価する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "不合格例。境界値の確認"
        }
        """
        periods = [{"unemployed": 5, "jobs": 5}]
        self.assertEqual(design_score.score_employment(periods), 0.0)


class ConstructionTest(unittest.TestCase):
    """
    {
      "責務": "建設の増え方の評価を確かめる",
      "処理": "建物が増え続ける合格例と、直近 6 期が横ばいの不合格例を比べる",
      "フィールド": null,
      "副作用": "なし",
      "補足": "建物の項目は houses"
    }
    """

    def test_pass_when_houses_keep_growing(self):
        """
        {
          "責務": "建物が増えている時に 100 点になることを確かめる",
          "処理": "期ごとに建物が増える入力を評価し、100 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "合格例"
        }
        """
        periods = [{"houses": 1}, {"houses": 2}, {"houses": 3}, {"houses": 4}]
        self.assertEqual(design_score.score_construction(periods), 100.0)

    def test_fail_when_last_six_periods_flat(self):
        """
        {
          "責務": "直近 6 期で建物が増えなければ 40 点になることを確かめる",
          "処理": "前半だけ増えて直近 6 期が横ばいの入力を評価し、40 点を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "不合格例。直近の窓の外の増加は数えないことの確認を兼ねる"
        }
        """
        periods = [{"houses": 1}, {"houses": 2}, {"houses": 3}] + [{"houses": 3}] * 6
        self.assertEqual(design_score.score_construction(periods), 40.0)


class MissingItemTest(unittest.TestCase):
    """
    {
      "責務": "入力の欠けた項目が無視されることを確かめる",
      "処理": "項目が無い入力で None を返すこと、総合が評価できた項目だけの平均になることを確かめる",
      "フィールド": null,
      "副作用": "なし",
      "補足": "項目が無い期は無視する仕様の確認"
    }
    """

    def test_missing_items_are_ignored(self):
        """
        {
          "責務": "欠けた項目が None になり、総合から外れることを確かめる",
          "処理": "資金だけを持つ入力を evaluate し、資金の点だけで総合が決まることを期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "他の 3 項目は None で除外される"
        }
        """
        data = {"periods": [{"treasury": 100}, {"treasury": 200}]}
        scores, total = design_score.evaluate(data)
        self.assertEqual(scores, {"資金の安定": 100.0})
        self.assertEqual(total, 100.0)
        self.assertIsNone(design_score.score_growth(data["periods"]))
        self.assertIsNone(design_score.score_employment(data["periods"]))

    def test_no_items_raises(self):
        """
        {
          "責務": "評価できる項目が無い時にエラーになることを確かめる",
          "処理": "項目の無い期だけの入力で ValueError を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "エラー系の確認"
        }
        """
        with self.assertRaises(ValueError):
            design_score.evaluate({"periods": [{"other": 1}]})


class ThresholdTest(unittest.TestCase):
    """
    {
      "責務": "閾値による終了コードの判定を確かめる",
      "処理": "総合点が閾値以上なら 0、未満なら 1 になることを main で確かめる",
      "フィールド": null,
      "副作用": "一時ファイルを作る",
      "補足": "標準出力は抑止して終了コードだけを比べる"
    }
    """

    def _run(self, data, extra):
        """
        {
          "責務": "main を一時ファイルの入力で実行し、終了コードを返す",
          "処理": "入力を書き出し、main を呼び、標準出力を捨てて終了コードを返す",
          "引数": {"data": "入力の辞書", "extra": "追加の引数リスト"},
          "戻り値": "終了コード（int）",
          "フィールド": null,
          "副作用": "一時ファイルを作り、標準出力を一時的に捨てる",
          "エラー": "なし",
          "補足": "終了後に一時ファイルを消す"
        }
        """
        path = _write_json(data)
        try:
            devnull = open(os.devnull, "w", encoding="utf-8")
            stdout, sys.stdout = sys.stdout, devnull
            try:
                return design_score.main(["--input", path] + extra)
            finally:
                sys.stdout = stdout
                devnull.close()
        finally:
            os.remove(path)

    def test_exit_zero_when_total_meets_threshold(self):
        """
        {
          "責務": "総合点が閾値以上なら終了コード 0 になることを確かめる",
          "処理": "全項目 100 点の入力を既定の閾値で実行し、0 を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "合格例"
        }
        """
        data = {"periods": [{"treasury": 100, "residents": 1}, {"treasury": 100, "residents": 2}]}
        self.assertEqual(self._run(data, []), 0)

    def test_exit_one_when_total_below_threshold(self):
        """
        {
          "責務": "総合点が閾値未満なら終了コード 1 になることを確かめる",
          "処理": "資金と成長が 0 点の入力を既定の閾値で実行し、1 を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "不合格例"
        }
        """
        data = {"periods": [{"treasury": -5, "residents": 5}, {"treasury": 10, "residents": 2}]}
        self.assertEqual(self._run(data, []), 1)

    def test_custom_threshold_changes_result(self):
        """
        {
          "責務": "--threshold の指定で判定が変わることを確かめる",
          "処理": "総合 50 点の入力を閾値 40 で実行すると 0、閾値 60 で実行すると 1 を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "資金 100 点、成長 0 点、空室 100 点、雇用 0 点で総合 50"
        }
        """
        data = {
            "periods": [
                {"treasury": 100, "residents": 5, "vacancies": 0, "unemployed": 9, "jobs": 1},
                {"treasury": 100, "residents": 4, "vacancies": 0, "unemployed": 9, "jobs": 1},
            ]
        }
        self.assertEqual(self._run(data, ["--threshold", "40"]), 0)
        self.assertEqual(self._run(data, ["--threshold", "60"]), 1)


class PlaythroughExampleTest(unittest.TestCase):
    """
    {
      "責務": "例の入力 JSON が design_score で評価できることを確かめる",
      "処理": "examples の例を読み、項目ごとの点と総合点、終了コード 0 を期待する",
      "フィールド": null,
      "副作用": "なし（標準出力は試験の中で捨てる）",
      "補足": "例の値は架空。記録の形式の見本として、docs/GAMEPLAY_BALANCE_REVIEW.md と揃える"
    }
    """

    EXAMPLE = os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "examples", "sample_playthrough.json"
    )

    def test_example_scores_and_exits_zero(self):
        """
        {
          "責務": "例の入力の点数と終了コードを確かめる",
          "処理": "例を読んで evaluate の結果を見て、main を --input で実行して終了コード 0 を期待する",
          "フィールド": null,
          "副作用": "なし",
          "補足": "資金 100、成長 100、空室 93.75（空室 2 / 席 32 = 住民 30 + 空室 2）、雇用 100、総合 98.4375"
        }
        """
        with open(self.EXAMPLE, encoding="utf-8") as f:
            data = json.load(f)
        scores, total = design_score.evaluate(data)
        self.assertEqual(scores["資金の安定"], 100.0)
        self.assertEqual(scores["成長"], 100.0)
        self.assertAlmostEqual(scores["空室の少なさ"], 93.75)
        self.assertEqual(scores["雇用の充足"], 100.0)
        self.assertAlmostEqual(total, 98.4375)
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(design_score.main(["--input", self.EXAMPLE]), 0)


if __name__ == "__main__":
    unittest.main()
