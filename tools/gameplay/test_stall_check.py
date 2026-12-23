"""stall_check.py の試験（unittest）。

止まりが無い列、止まりが有る列、境界の長さ、ファイル無し、形の誤り、N の不正を確かめる。
"""

# 同じフォルダの stall_check を読めるようにする。
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import stall_check  # noqa: E402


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
      "補足": "load_residents と main の試験で使う"
    }
    """
    # 一時ファイルに記録を書き出す。
    handle = tempfile.NamedTemporaryFile(
        "w", suffix=".json", delete=False, encoding="utf-8"
    )
    with handle:
        json.dump({"periods": periods}, handle)
    return handle.name


def _periods(residents):
    """
    {
      "責務": "住民数の列から記録の期の一覧を作る",
      "処理": "各期に residents だけを入れた辞書の一覧を作る",
      "引数": {"residents": "住民数の列（list[int]）"},
      "戻り値": "期の一覧（list[dict]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "試験の入力を短く書くための補助"
    }
    """
    return [{"residents": value} for value in residents]


class FindStallsTest(unittest.TestCase):
    """
    {
      "責務": "find_stalls の判定を確かめる",
      "処理": "止まりが無い列・有る列・境界の長さを試験する",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "判定が違えば試験が失敗する",
      "補足": "期は 1 始まりで返ることも確かめる"
    }
    """

    def test_no_stall_when_values_keep_changing(self):
        """
        {
          "責務": "増え続ける列では止まりが出ないことを確かめる",
          "処理": "同じ値が続かない列で find_stalls を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "止まりが出れば失敗する",
          "補足": "既定の N=5 で確かめる"
        }
        """
        residents = [2, 4, 6, 8, 10, 12, 14]
        self.assertEqual(stall_check.find_stalls(residents, 5), [])

    def test_stall_is_found_with_period_range_and_value(self):
        """
        {
          "責務": "同じ値が N 期続く止まりを、期間と値付きで見つけることを確かめる",
          "処理": "前半に増加、後半に 10 が 6 期続く列を検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "期間や値が違えば失敗する",
          "補足": "止まりは第3期〜第8期の 6 期連続で、値は 10"
        }
        """
        residents = [2, 4, 6, 10, 10, 10, 10, 10, 10]
        self.assertEqual(stall_check.find_stalls(residents, 5), [(4, 9, 10)])

    def test_run_shorter_than_n_is_not_a_stall(self):
        """
        {
          "責務": "N より短い同値の区間は止まりにしないことを確かめる",
          "処理": "同じ値が 4 期だけ続く列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "止まりが出れば失敗する",
          "補足": "境界の手前（N-1 期）"
        }
        """
        residents = [2, 4, 6, 6, 6, 6, 8]
        self.assertEqual(stall_check.find_stalls(residents, 5), [])

    def test_run_exactly_n_is_a_stall(self):
        """
        {
          "責務": "ちょうど N 期続いた区間は止まりになることを確かめる",
          "処理": "同じ値が 5 期続く列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "止まりが出なければ失敗する",
          "補足": "境界の値（N 期）"
        }
        """
        residents = [2, 4, 6, 6, 6, 6, 6]
        self.assertEqual(stall_check.find_stalls(residents, 5), [(3, 7, 6)])

    def test_two_stalls_are_both_reported(self):
        """
        {
          "責務": "離れた二つの止まりを両方返すことを確かめる",
          "処理": "同値の区間が二か所ある列を検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "片方でも欠ければ失敗する",
          "補足": "区間の順は期の順"
        }
        """
        residents = [1, 1, 1, 1, 1, 3, 5, 5, 5, 5, 5, 7]
        self.assertEqual(
            stall_check.find_stalls(residents, 5), [(1, 5, 1), (7, 11, 5)]
        )

    def test_invalid_n_raises(self):
        """
        {
          "責務": "N が 1 未満の時は ValueError になることを確かめる",
          "処理": "N=0 で find_stalls を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "例外が出なければ失敗する",
          "補足": "空の列でも N の検査を行う"
        }
        """
        with self.assertRaises(ValueError):
            stall_check.find_stalls([1, 1], 0)


class MainTest(unittest.TestCase):
    """
    {
      "責務": "main の入口（記録の読込・表示・誤りの扱い）を確かめる",
      "処理": "一時ファイルの記録を使い、出力と終了コードを確かめる",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "一時ファイルを作り、終了時に削除する",
      "エラー": "出力や終了コードが違えば失敗する",
      "補足": "標準出力は io.StringIO で受ける"
    }
    """

    def setUp(self):
        """
        {
          "責務": "試験ごとに一時ファイルの後始末を準備する",
          "処理": "削除すべきファイルの一覧を空で作る",
          "引数": null,
          "戻り値": null,
          "フィールド": "self.paths: 作った一時ファイルのパス一覧",
          "副作用": "なし",
          "エラー": "なし",
          "補足": "tearDown で一覧を消す"
        }
        """
        self.paths = []

    def tearDown(self):
        """
        {
          "責務": "試験で作った一時ファイルを消す",
          "処理": "self.paths の各ファイルを削除する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "一時ファイルを削除する",
          "エラー": "削除に失敗しても試験の結果には影響させない",
          "補足": "存在しないファイルは無視する"
        }
        """
        for path in self.paths:
            if os.path.exists(path):
                os.remove(path)

    def _record(self, residents):
        """
        {
          "責務": "住民数の列から一時の記録ファイルを作り、後始末の対象に入れる",
          "処理": "_write_record でファイルを作り、self.paths に追加する",
          "引数": {"residents": "住民数の列（list[int]）"},
          "戻り値": "一時ファイルのパス（str）",
          "フィールド": null,
          "副作用": "一時ファイルを作る",
          "エラー": "書き込みに失敗すると OSError",
          "補足": "試験の中で何度でも使える"
        }
        """
        path = _write_record(_periods(residents))
        self.paths.append(path)
        return path

    def test_main_prints_stall_when_present(self):
        """
        {
          "責務": "止まりがある記録で、期間と値を表示し 0 を返すことを確かめる",
          "処理": "止まりのある記録で main を呼び、標準出力を確かめる",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "表示や終了コードが違えば失敗する",
          "補足": "止まりは第2期〜第6期の 5 期連続で値は 4"
        }
        """
        path = self._record([2, 4, 4, 4, 4, 4, 8])
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = stall_check.main([path])
        self.assertEqual(code, 0)
        self.assertIn("止まり: 第2期〜第6期（5期連続） 住民 4人", out.getvalue())

    def test_main_prints_none_when_no_stall(self):
        """
        {
          "責務": "止まりが無い記録では、その旨を表示することを確かめる",
          "処理": "増える記録で main を呼び、表示を確かめる",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "表示が違えば失敗する",
          "補足": "N を 3 にして、指定の反映も確かめる"
        }
        """
        path = self._record([2, 4, 6])
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = stall_check.main([path, "-n", "3"])
        self.assertEqual(code, 0)
        self.assertIn("止まりは検出されませんでした", out.getvalue())

    def test_missing_file_returns_error_code(self):
        """
        {
          "責務": "記録が無い時は分かりやすいエラーを出して 1 を返すことを確かめる",
          "処理": "存在しないパスで main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "標準エラーに記録が無い旨が出なければ失敗する",
          "補足": "例外は外へ出さない"
        }
        """
        missing = os.path.join(tempfile.gettempdir(), "no_such_stall_record.json")
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stall_check.main([missing])
        self.assertEqual(code, 1)
        self.assertIn("見つかりません", err.getvalue())

    def test_missing_residents_key_returns_error_code(self):
        """
        {
          "責務": "期に residents が無い記録は、どの期かを示して 1 を返すことを確かめる",
          "処理": "第1期に residents が無い記録で main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "標準エラーに期の番号が出なければ失敗する",
          "補足": "形の誤りの扱いを確かめる"
        }
        """
        handle = tempfile.NamedTemporaryFile(
            "w", suffix=".json", delete=False, encoding="utf-8"
        )
        with handle:
            json.dump({"periods": [{"treasury": 5}]}, handle)
        self.paths.append(handle.name)
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = stall_check.main([handle.name])
        self.assertEqual(code, 1)
        self.assertIn("第1期", err.getvalue())


if __name__ == "__main__":
    unittest.main()
