"""stall_check.py の境界の試験（unittest）。

test_stall_check.py の 15 件と重ならない境界だけを確かめる。
止まりが一期も無い記録、止まりが記録の最後まで続く場合、入居の欄が途中から欠ける場合、
N=1 や空の列などの端の値、入力の誤りの扱いを含む。
期待値はすべて stall_check の規則から手で求めた。実行結果に合わせて書き換えてはならない。
"""

# 標準ライブラリのみ使う。
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest

# 同じフォルダの stall_check を読めるようにする。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import stall_check  # noqa: E402


class FindStallsEdgeTest(unittest.TestCase):
    """
    {
      "責務": "find_stalls の端の値（空の列・N=1・記録の最後まで続く止まり）を確かめる",
      "処理": "既存の試験に無い列と N の組で find_stalls を呼び、期待の区間と比べる",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "判定が規則と違えば試験が失敗する",
      "補足": "期待値は各列を手で区切って求めた"
    }
    """

    def test_empty_record_has_no_stall(self):
        """
        {
          "責務": "期が一つも無い列では止まりが出ないことを確かめる",
          "処理": "空の列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "止まりが出れば失敗する",
          "補足": "N の検査は通ること"
        }
        """
        self.assertEqual(stall_check.find_stalls([], 5), [])

    def test_single_period_is_stall_when_n_is_one(self):
        """
        {
          "責務": "期が 1 つだけで N=1 の時、その期が止まりになることを確かめる",
          "処理": "列 [7] を N=1 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "区間が違えば失敗する",
          "補足": "N の下限 1 の境界"
        }
        """
        self.assertEqual(stall_check.find_stalls([7], 1), [(1, 1, 7)])

    def test_n_one_treats_every_run_as_stall(self):
        """
        {
          "責務": "N=1 では、長さ 1 以上の全ての同値区間が止まりになることを確かめる",
          "処理": "列 [1,1,2] を N=1 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "区間が一つでも欠ければ失敗する",
          "補足": "区間は [1,1]（第1〜2期）と [2]（第3期）"
        }
        """
        self.assertEqual(
            stall_check.find_stalls([1, 1, 2], 1), [(1, 2, 1), (3, 3, 2)]
        )

    def test_stall_running_to_last_period_is_reported(self):
        """
        {
          "責務": "止まりが記録の最後の期まで続く時も、終了期を正しく返すことを確かめる",
          "処理": "第4期〜第8期が 7 の列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "終了期が 7 や 9 になれば失敗する",
          "補足": "末尾の区切りは i == len の分岐で判定される"
        }
        """
        self.assertEqual(
            stall_check.find_stalls([1, 2, 3, 7, 7, 7, 7, 7], 5), [(4, 8, 7)]
        )

    def test_whole_record_is_one_stall(self):
        """
        {
          "責務": "記録の全期が同じ値で、それが止まりになることを確かめる",
          "処理": "全期 3 の列 5 期を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "区間が (1,5,3) でなければ失敗する",
          "補足": "先頭と末尾の両方で区切りが働く"
        }
        """
        self.assertEqual(stall_check.find_stalls([3, 3, 3, 3, 3], 5), [(1, 5, 3)])

    def test_n_longer_than_record_gives_no_stall(self):
        """
        {
          "責務": "記録が N より短い時は止まりが出ないことを確かめる",
          "処理": "3 期の同値の列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "止まりが出れば失敗する",
          "補足": "列全体が同値でも長さが足りなければ対象外"
        }
        """
        self.assertEqual(stall_check.find_stalls([4, 4, 4], 5), [])

    def test_runs_all_shorter_than_n_give_no_stall(self):
        """
        {
          "責務": "同値の区間が全て N 未満なら、止まりが一期も出ないことを確かめる",
          "処理": "長さ 4 の区間が 3 つ続く列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "止まりが出れば失敗する",
          "補足": "区間の境界は値が変わる位置だけで決まる"
        }
        """
        residents = [1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3]
        self.assertEqual(stall_check.find_stalls(residents, 5), [])

    def test_short_run_before_exact_run_only_exact_run_counts(self):
        """
        {
          "責務": "N 未満の区間を飛ばし、後のちょうど N 期の区間だけが止まりになることを確かめる",
          "処理": "長さ 4 の区間の後に長さ 5 の区間が続く列を N=5 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "前の区間が混ざれば失敗する",
          "補足": "期待値は第5期〜第9期の値 2"
        }
        """
        residents = [1, 1, 1, 1, 2, 2, 2, 2, 2]
        self.assertEqual(stall_check.find_stalls(residents, 5), [(5, 9, 2)])


class FormatStallsEdgeTest(unittest.TestCase):
    """
    {
      "責務": "format_stalls の複数行・空の一覧・一期だけの入居数の表示を確かめる",
      "処理": "既存の試験に無い入力で format_stalls と admitted_text を呼び、期待の文字列と比べる",
      "引数": null,
      "戻り値": null,
      "フィールド": null,
      "副作用": "なし",
      "エラー": "文字列が違えば失敗する",
      "補足": "期待の文字列は書式規則から手で組んだ"
    }
    """

    def test_two_stalls_give_two_lines(self):
        """
        {
          "責務": "止まりが二つある時、一行ずつ改行で並ぶことを確かめる",
          "処理": "(1,5,1) と (7,11,5) を、入居数なし（None）で整形する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "改行や行の内容が違えば失敗する",
          "補足": "入居数が無い記録は全期「-」になる"
        }
        """
        text = stall_check.format_stalls([(1, 5, 1), (7, 11, 5)], 5)
        self.assertEqual(
            text,
            "止まり: 第1期〜第5期（5期連続） 住民 1人 入居 -/-/-/-/-\n"
            "止まり: 第7期〜第11期（5期連続） 住民 5人 入居 -/-/-/-/-",
        )

    def test_empty_stalls_give_none_message_with_n(self):
        """
        {
          "責務": "止まりが空の時、使った N を含む「検出されませんでした」の文を返すことを確かめる",
          "処理": "空の一覧を N=3 で整形する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "文が違えば失敗する",
          "補足": "N の値が文に出ること"
        }
        """
        self.assertEqual(
            stall_check.format_stalls([], 3),
            "止まりは検出されませんでした（連続 3 期の基準）",
        )

    def test_admitted_text_single_period_range(self):
        """
        {
          "責務": "開始期と終了期が同じ一期だけの時、その期の入居数だけが出ることを確かめる",
          "処理": "第2期だけの範囲を、値ありの一覧と値が None の一覧で作る",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "文字列が違えば失敗する",
          "補足": "値ありは 6、None は「-」"
        }
        """
        self.assertEqual(stall_check.admitted_text([5, 6, 7], 2, 2), "6")
        self.assertEqual(stall_check.admitted_text([5, None, 7], 2, 2), "-")

    def test_admitted_text_range_ending_at_last_period(self):
        """
        {
          "責務": "止まりが記録の最後まで続く時、末尾の期の入居数まで並ぶことを確かめる",
          "処理": "第3期〜第7期の範囲で、入居数の一覧 1,0,2,3,0,0,5 を渡す",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "末尾が欠ければ失敗する",
          "補足": "第3期〜第7期の値は 2,3,0,0,5"
        }
        """
        self.assertEqual(
            stall_check.admitted_text([1, 0, 2, 3, 0, 0, 5], 3, 7), "2/3/0/0/5"
        )


class MainEdgeTest(unittest.TestCase):
    """
    {
      "責務": "main の境界（止まりが無い記録・空の記録・末尾までの止まり・欄の途中欠け・入力の誤り）を確かめる",
      "処理": "一時ファイルの記録で main を呼び、標準出力・標準エラーと終了コードを確かめる",
      "引数": null,
      "戻り値": null,
      "フィールド": "self.paths: 作った一時ファイルのパス一覧",
      "副作用": "一時ファイルを作り、終了時に削除する",
      "エラー": "出力や終了コードが違えば失敗する",
      "補足": "標準出力と標準エラーは io.StringIO で受ける"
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
          "処理": "self.paths の各ファイルを存在する時だけ削除する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "一時ファイルを削除する",
          "エラー": "なし",
          "補足": "存在しないファイルは無視する"
        }
        """
        for path in self.paths:
            if os.path.exists(path):
                os.remove(path)

    def _write_text(self, text):
        """
        {
          "責務": "与えた文字列をそのまま一時ファイルに書き、後始末の対象に入れる",
          "処理": "一時ファイルを作って text を書き、パスを self.paths に追加する",
          "引数": {"text": "書き込む文字列（str）"},
          "戻り値": "一時ファイルのパス（str）",
          "フィールド": null,
          "副作用": "一時ファイルを作る",
          "エラー": "書き込みに失敗すると OSError",
          "補足": "JSON として壊れた入力や形の違う入力を作るのに使う"
        }
        """
        handle = tempfile.NamedTemporaryFile(
            "w", suffix=".json", delete=False, encoding="utf-8"
        )
        with handle:
            handle.write(text)
        self.paths.append(handle.name)
        return handle.name

    def _write_periods(self, periods):
        """
        {
          "責務": "期の一覧を記録の形で一時ファイルに書く",
          "処理": "{\"periods\": 期の一覧} を JSON にして _write_text で書く",
          "引数": {"periods": "期の一覧（list、欄の無い期は dict に含めない）"},
          "戻り値": "一時ファイルのパス（str）",
          "フィールド": null,
          "副作用": "一時ファイルを作る",
          "エラー": "書き込みに失敗すると OSError",
          "補足": "欄の欠けた期を作るため、期の dict をそのまま使う"
        }
        """
        return self._write_text(json.dumps({"periods": periods}))

    def _run(self, argv):
        """
        {
          "責務": "main を実行し、終了コードと標準出力・標準エラーを受け取る",
          "処理": "標準出力と標準エラーを StringIO で受けて main を呼ぶ",
          "引数": {"argv": "main に渡す引数のリスト（list[str]）"},
          "戻り値": "(終了コード, 標準出力, 標準エラー) の組（tuple）",
          "フィールド": null,
          "副作用": "なし",
          "エラー": "なし",
          "補足": "出力の末尾の改行は取り除いて返す"
        }
        """
        out = io.StringIO()
        err = io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = stall_check.main(argv)
        return code, out.getvalue().strip(), err.getvalue()

    def test_record_without_any_stall_prints_none_message(self):
        """
        {
          "責務": "止まりが一期も無い記録で、検出されなかった旨を表示し 0 を返すことを確かめる",
          "処理": "住民数が 1 から 7 まで増える記録を既定の N で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "表示や終了コードが違えば失敗する",
          "補足": "どの期も同値が 5 期続かない"
        }
        """
        path = self._write_periods([{"residents": n} for n in range(1, 8)])
        code, text, _ = self._run([path])
        self.assertEqual(code, 0)
        self.assertEqual(text, "止まりは検出されませんでした（連続 5 期の基準）")

    def test_empty_periods_prints_none_message(self):
        """
        {
          "責務": "期が空の記録では、止まりが無いものとして 0 を返すことを確かめる",
          "処理": "periods を空の配列にして main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "表示や終了コードが違えば失敗する",
          "補足": "空の列は形の誤りではない"
        }
        """
        path = self._write_periods([])
        code, text, err = self._run([path])
        self.assertEqual(code, 0)
        self.assertEqual(text, "止まりは検出されませんでした（連続 5 期の基準）")
        self.assertEqual(err, "")

    def test_stall_running_to_end_of_record_shows_admitted_to_last_period(self):
        """
        {
          "責務": "止まりが記録の最後まで続く時、入居の一列が最後の期まで出ることを確かめる",
          "処理": "住民数 2,4,6,6,6,6,6 と入居数 1,0,2,3,0,0,5 の記録で main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "表示が違えば失敗する",
          "補足": "止まりは第3期〜第7期の 5 期連続で値は 6。入居は 2/3/0/0/5"
        }
        """
        residents = [2, 4, 6, 6, 6, 6, 6]
        admitted = [1, 0, 2, 3, 0, 0, 5]
        path = self._write_periods(
            [{"residents": r, "admitted": a} for r, a in zip(residents, admitted)]
        )
        code, text, _ = self._run([path])
        self.assertEqual(code, 0)
        self.assertEqual(
            text,
            "止まり: 第3期〜第7期（5期連続） 住民 6人 入居 2/3/0/0/5",
        )

    def test_admitted_missing_from_middle_period_onward(self):
        """
        {
          "責務": "入居の欄が第3期から欠けた記録で、欠けた期だけ「-」になることを確かめる",
          "処理": "第1期・第2期にだけ admitted がある記録を N=3 で検査する",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "表示が違えば失敗する",
          "補足": "止まりは住民数 2,4,4,4,4 の第2期〜第5期（4期連続、値 4）。入居は第2期〜第5期で 1/-/-/-"
        }
        """
        path = self._write_periods(
            [
                {"residents": 2, "admitted": 0},
                {"residents": 4, "admitted": 1},
                {"residents": 4},
                {"residents": 4},
                {"residents": 4},
            ]
        )
        code, text, _ = self._run([path, "-n", "3"])
        self.assertEqual(code, 0)
        self.assertEqual(
            text,
            "止まり: 第2期〜第5期（4期連続） 住民 4人 入居 1/-/-/-",
        )

    def test_periods_not_a_list_returns_error_code(self):
        """
        {
          "責務": "periods が配列でない記録は、説明を出して 1 を返すことを確かめる",
          "処理": "periods に数値 5 を入れた記録で main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "標準エラーに periods の旨が出なければ失敗する",
          "補足": "load_residents の形の検査の境界"
        }
        """
        path = self._write_text(json.dumps({"periods": 5}))
        code, text, err = self._run([path])
        self.assertEqual(code, 1)
        self.assertEqual(text, "")
        self.assertIn("periods", err)

    def test_broken_json_returns_error_code(self):
        """
        {
          "責務": "JSON として読めない記録は、エラーを表示して 1 を返すことを確かめる",
          "処理": "閉じていない JSON の文字列を書いて main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "例外が外へ出たり、標準エラーが空なら失敗する",
          "補足": "json.JSONDecodeError は ValueError の下位なので main で捕まる"
        }
        """
        path = self._write_text("{not json")
        code, text, err = self._run([path])
        self.assertEqual(code, 1)
        self.assertEqual(text, "")
        self.assertIn("エラー", err)

    def test_zero_n_from_command_line_returns_error_code(self):
        """
        {
          "責務": "-n 0 を指定した時は、N の誤りとして 1 を返すことを確かめる",
          "処理": "正しい記録に -n 0 を付けて main を呼ぶ",
          "引数": null,
          "戻り値": null,
          "フィールド": null,
          "副作用": "なし",
          "エラー": "終了コードが 0 なら失敗する",
          "補足": "find_stalls の ValueError を main が捕まえて表示する"
        }
        """
        path = self._write_periods([{"residents": 1}, {"residents": 1}])
        code, text, err = self._run([path, "-n", "0"])
        self.assertEqual(code, 1)
        self.assertEqual(text, "")
        self.assertIn("1 以上", err)


if __name__ == "__main__":
    unittest.main()
