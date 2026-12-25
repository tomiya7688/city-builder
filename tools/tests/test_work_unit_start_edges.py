#!/usr/bin/env python3
"""tools/work_unit_start.py の境界を試験する（tools/tests/test_work_unit_start.py と重ならない分）。

試験の対象:
- 空の配列・配列でない JSON・形の違う候補は、計画を作らないか ValueError になる。
- files が無い候補は、ファイルを書かない候補として数える。
- depends_on に存在しない名前があっても、この道具は依存先を見ない。依存がある候補は数えない。
- 同じファイルを書く候補は、採用された候補だけがファイルを予約する。
- 重複した name は、依存の有無より先に ValueError になる。
- 空白だけの理由は理由が無いのと同じに扱う。

期待値は validate_candidates の規則（依存 → 重複名 → 同じファイル の順）から手で計算した。
実行: python3 -m unittest tools/tests/test_work_unit_start_edges.py -v
"""
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parents[1]
REPO_DIR = TOOLS_DIR.parent
sys.path.insert(0, str(TOOLS_DIR))

import work_unit_start  # noqa: E402

# 作業の種類のキー（七つ、順序付き）。候補はこの七つに順に割り当てる。
CATS = list(work_unit_start.CATEGORY_KEYS)
# 七つすべてに理由を付ける --empty の引数（候補の数の検査だけを試すために使う）
EMPTY_ALL = []
for _key in CATS:
    EMPTY_ALL += ["--empty", f"{_key}=試験のため"]


def names_of(items):
    """候補の一覧から name だけを取り出す。

    引数:
        items: validate_candidates が返した候補の辞書の一覧。
    戻り値:
        name の一覧（順序を保つ）。
    """
    return [i["name"] for i in items]


def run_cli(raw_text, *extra):
    """候補の JSON 文字列を一時ファイルに書き、work_unit_start.py を子プロセスで実行する。

    引数:
        raw_text: 候補ファイルに書く文字列（JSON として正しくなくても良い）。
        extra: 追加の引数（--reason など）。
    戻り値:
        (終了コード, 標準出力, 計画の辞書または None) の組。
    副作用:
        一時フォルダを作り、終了時に削除する。git rev-parse のためリポジトリ直下で動かす。
    """
    with tempfile.TemporaryDirectory() as folder:
        cand = os.path.join(folder, "c.json")
        out = os.path.join(folder, "plan.json")
        with open(cand, "w", encoding="utf-8") as fh:
            fh.write(raw_text)
        proc = subprocess.run(
            [sys.executable, str(TOOLS_DIR / "work_unit_start.py"), "--candidates", cand, "--out", out, *extra],
            capture_output=True, text=True, cwd=str(REPO_DIR),
        )
        plan = None
        if os.path.exists(out):
            with open(out, encoding="utf-8") as fh:
                plan = json.load(fh)
        return proc.returncode, proc.stdout, plan


def cand(name, files=None, depends_on=None, category="implementation"):
    """候補の辞書を作る。None の項目は、そのキーを省いた辞書にする。

    引数:
        name: 作業名。
        files: 変えるファイルの一覧。None なら files キーを省く。
        depends_on: 依存する作業名の一覧。None なら depends_on キーを省く。
        category: 作業の種類のキー。既定は implementation。
    戻り値:
        候補の辞書。
    """
    item = {"name": name, "category": category}
    if files is not None:
        item["files"] = list(files)
    if depends_on is not None:
        item["depends_on"] = list(depends_on)
    return item


class EmptyAndShapeTest(unittest.TestCase):
    """空の配列と、形の違う入力の境界を試験する。"""

    def test_empty_list_gives_no_independent_candidates(self):
        """空の配列を渡すと、依存の無い候補は 0 件になる。"""
        self.assertEqual(work_unit_start.validate_candidates([]), [])

    def test_empty_list_without_reason_is_refused_by_cli(self):
        """空の配列では作業の種類が一つも無いので、終了コード 2 で計画は作られない（カテゴリの検査で止まる）。"""
        code, out, plan = run_cli("[]")
        self.assertEqual(code, 2)
        self.assertIsNone(plan)
        self.assertIn("実装", out)

    def test_empty_list_without_all_categories_or_reason_is_refused(self):
        """カテゴリを全部 --empty で埋めても、理由が無く依存の無い候補が 0 件なら、終了コード 2。"""
        code, out, plan = run_cli("[]", *EMPTY_ALL)
        self.assertEqual(code, 2)
        self.assertIsNone(plan)
        self.assertIn("依存の無い候補が 0 件", out)

    def test_empty_list_with_reason_writes_empty_plan(self):
        """空の配列でも、七つのカテゴリを理由で埋め、理由があれば independent が空の計画が書かれる。"""
        code, _, plan = run_cli("[]", "--reason", "候補が無い", *EMPTY_ALL)
        self.assertEqual(code, 0)
        self.assertEqual(plan["independent"], [])
        self.assertEqual(plan["reason"], "候補が無い")

    def test_object_instead_of_list_is_a_value_error(self):
        """配列ではなくオブジェクトを渡すと ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.validate_candidates({"name": "a"})

    def test_object_instead_of_list_is_refused_by_cli(self):
        """配列でない JSON は、CLI で終了コード 2 と形の違いの表示になる。"""
        code, out, plan = run_cli('{"name": "a"}', "--reason", "理由")
        self.assertEqual(code, 2)
        self.assertIsNone(plan)
        self.assertIn("候補の形が違います", out)

    def test_string_item_is_a_value_error(self):
        """候補の要素が文字列なら ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.validate_candidates(["a"])

    def test_whitespace_only_name_is_a_value_error(self):
        """空白だけの name は、name が無いのと同じく ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.validate_candidates([cand("   ", files=[], depends_on=[])])


class MissingKeysTest(unittest.TestCase):
    """files と depends_on が無い候補の扱いを試験する。"""

    def test_missing_files_key_counts_as_independent(self):
        """files が無い候補は、ファイルを書かないものとして依存の無い候補に数える。"""
        items = [cand("a"), cand("b")]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["a", "b"])

    def test_missing_depends_on_key_counts_as_independent(self):
        """depends_on が無い候補は、依存が無いものとして数える。"""
        items = [cand("a", files=["x.kt"])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["a"])

    def test_empty_files_do_not_conflict(self):
        """files が空の候補どうしは、同じファイルを書かないので両方数える。"""
        items = [cand("a", files=[], depends_on=[]), cand("b", files=[], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["a", "b"])


class DependencyTest(unittest.TestCase):
    """depends_on の境界を試験する。"""

    def test_dependency_on_missing_name_is_not_checked(self):
        """存在しない名前に依存する候補は、依存の有無を見ないので数えない（依存先は確かめない）。"""
        items = [cand("a", files=["x.kt"], depends_on=["ghost"])]
        self.assertEqual(work_unit_start.validate_candidates(items), [])

    def test_dependency_on_missing_name_does_not_block_others(self):
        """存在しない名前に依存する候補は外れるが、他の独立した候補は数える。"""
        items = [cand("a", files=["x.kt"], depends_on=["ghost"]), cand("b", files=["y.kt"], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["b"])

    def test_self_dependency_is_not_counted(self):
        """自分自身に依存する候補は、依存のある候補として数えない。"""
        items = [cand("a", files=["x.kt"], depends_on=["a"])]
        self.assertEqual(work_unit_start.validate_candidates(items), [])

    def test_dependent_candidate_does_not_claim_its_files(self):
        """依存のある候補が書くファイルは予約されないので、後の候補は同じファイルでも数える。"""
        items = [cand("a", files=["x.kt"], depends_on=["ghost"]), cand("b", files=["x.kt"], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["b"])


class SharedFileTest(unittest.TestCase):
    """同じファイルを書く候補の境界を試験する。"""

    def test_three_candidates_on_one_file_keep_only_the_first(self):
        """同じファイルを書く三件のうち、先の一件だけを数える。"""
        items = [cand("a", files=["x.kt"], depends_on=[]),
                 cand("b", files=["x.kt"], depends_on=[]),
                 cand("c", files=["x.kt"], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["a"])

    def test_skipped_candidate_does_not_claim_its_files(self):
        """同じファイルで外れた候補（b）は、そのファイル z を予約しない。c は z を数える。"""
        # a が x,y を予約 → b は y が重なるので外れる → b の z は予約されない → c は z で数える
        items = [cand("a", files=["x.kt", "y.kt"], depends_on=[]),
                 cand("b", files=["y.kt", "z.kt"], depends_on=[]),
                 cand("c", files=["z.kt"], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["a", "c"])

    def test_eight_candidates_on_one_file_refused_by_cli(self):
        """八件とも同じファイルなら独立は一件だけになり、理由が無ければ終了コード 2。"""
        items = [cand(f"c{i}", files=["same.kt"], depends_on=[], category=CATS[i % 7]) for i in range(8)]
        code, out, plan = run_cli(json.dumps(items, ensure_ascii=False))
        self.assertEqual(code, 2)
        self.assertIsNone(plan)
        self.assertIn("依存の無い候補が 1 件", out)


class NameTest(unittest.TestCase):
    """name の比較の境界を試験する。"""

    def test_duplicate_name_is_an_error_even_if_second_depends(self):
        """依存のある候補でも、同じ name が二度あれば ValueError になる（重複は依存より先に判定）。"""
        items = [cand("a", files=["x.kt"], depends_on=[]),
                 cand("a", files=["y.kt"], depends_on=["b"])]
        with self.assertRaises(ValueError):
            work_unit_start.validate_candidates(items)

    def test_names_differing_by_case_are_distinct(self):
        """大文字と小文字だけが違う name は別の候補として数える。"""
        items = [cand("A", files=["x.kt"], depends_on=[]), cand("a", files=["y.kt"], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["A", "a"])

    def test_order_of_independent_candidates_is_kept(self):
        """依存の無い候補は、入力と同じ順序で返す。"""
        items = [cand("c", files=["f3.kt"], depends_on=[]),
                 cand("a", files=["f1.kt"], depends_on=[]),
                 cand("b", files=["f2.kt"], depends_on=[])]
        self.assertEqual(names_of(work_unit_start.validate_candidates(items)), ["c", "a", "b"])


class CliGateTest(unittest.TestCase):
    """CLI の 8 件の目安の境界を試験する。"""

    def test_dependent_candidates_do_not_count_toward_eight(self):
        """候補が 8 件あっても、依存のある二件を除くと 6 件なら、理由が無ければ終了コード 2。"""
        items = [cand(f"c{i}", files=[f"f{i}.kt"], depends_on=[], category=CATS[i]) for i in range(6)]
        items += [cand("d1", files=["g1.kt"], depends_on=["c0"], category=CATS[6]),
                  cand("d2", files=["g2.kt"], depends_on=["c1"], category=CATS[0])]
        code, out, plan = run_cli(json.dumps(items, ensure_ascii=False))
        self.assertEqual(code, 2)
        self.assertIsNone(plan)
        self.assertIn("依存の無い候補が 6 件", out)

    def test_plan_lists_only_independent_names_when_over_eight(self):
        """候補が九件（うち一件は依存あり）なら、計画の independent は八件だけになる。"""
        items = [cand(f"c{i}", files=[f"f{i}.kt"], depends_on=[], category=CATS[i % 7]) for i in range(8)]
        items += [cand("d", files=["g.kt"], depends_on=["c0"], category="learning")]
        code, _, plan = run_cli(json.dumps(items, ensure_ascii=False))
        self.assertEqual(code, 0)
        self.assertEqual(plan["independent"], [f"c{i}" for i in range(8)])

    def test_whitespace_only_reason_counts_as_no_reason(self):
        """理由が空白だけなら、理由が無いのと同じに扱い、七件では終了コード 2 になる。"""
        items = [cand(f"c{i}", files=[f"f{i}.kt"], depends_on=[], category=CATS[i]) for i in range(7)]
        code, out, plan = run_cli(json.dumps(items, ensure_ascii=False), "--reason", "   ")
        self.assertEqual(code, 2)
        self.assertIsNone(plan)
        self.assertIn("依存の無い候補が 7 件", out)


if __name__ == "__main__":
    unittest.main()
