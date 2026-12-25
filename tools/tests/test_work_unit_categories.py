#!/usr/bin/env python3
"""tools/work_unit_start.py の作業の種類（七つ）の検査を試験する。

試験の対象:
- 七つ全部に候補があれば終了コード 0。
- 一つでも欠ければ終了コード 2 で、欠けた表示名がすべて出る。
- 未知の category は終了コード 2。
- --empty の形が違う・未知のキー・空白の理由は終了コード 2。
- --empty で埋めたカテゴリは通る。
- 計画の JSON に categories が入る。
実行: python3 -m unittest tools/tests/test_work_unit_categories.py -v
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

# 作業の種類のキー（七つ、順序付き）
KEYS = list(work_unit_start.CATEGORY_KEYS)
LABELS = work_unit_start.CATEGORY_KEYS


def cand(name, category, depends_on=None):
    """候補の辞書を作る。files は name ごとに別のファイルにして、並列の検査に掛からないようにする。

    引数:
        name: 作業名。
        category: 作業の種類のキー。
        depends_on: 依存する作業名の一覧。None なら空。
    戻り値:
        候補の辞書。
    """
    return {"name": name, "category": category, "files": [f"{name}.kt"], "depends_on": list(depends_on or [])}


def full_set():
    """七つの作業の種類を全部含む、依存の無い候補の八件を返す（implementation を二件にする）。

    戻り値:
        候補の辞書の一覧。
    """
    items = [cand(f"c{i}", key) for i, key in enumerate(KEYS)]
    items.append(cand("c7", "implementation"))
    return items


def without(*keys):
    """full_set から、指定したキーの候補を外し、implementation の候補で八件に戻す。

    引数:
        keys: 外す作業の種類のキー。
    戻り値:
        候補の辞書の一覧（八件）。
    """
    items = [item for item in full_set() if item["category"] not in keys]
    while len(items) < 8:
        items.append(cand(f"extra{len(items)}", "implementation"))
    return items


def run_cli(items, *extra):
    """候補の JSON を一時ファイルに書き、work_unit_start.py を子プロセスで実行する。

    引数:
        items: 候補の一覧（JSON にできる値）。
        extra: 追加の引数（--empty や --reason など）。
    戻り値:
        (終了コード, 標準出力, 計画の辞書または None) の組。
    副作用:
        一時フォルダを作り、終了時に削除する。git rev-parse のためリポジトリ直下で動かす。
    """
    with tempfile.TemporaryDirectory() as folder:
        cand_path = os.path.join(folder, "c.json")
        out = os.path.join(folder, "plan.json")
        with open(cand_path, "w", encoding="utf-8") as fh:
            json.dump(items, fh, ensure_ascii=False)
        proc = subprocess.run(
            [sys.executable, str(TOOLS_DIR / "work_unit_start.py"), "--candidates", cand_path, "--out", out, *extra],
            capture_output=True, text=True, cwd=str(REPO_DIR),
        )
        plan = None
        if os.path.exists(out):
            with open(out, encoding="utf-8") as fh:
                plan = json.load(fh)
        return proc.returncode, proc.stdout, plan


class AllCategoriesCliTest(unittest.TestCase):
    """七つの作業の種類の検査を、CLI の終了コードで試験する。"""

    def test_all_seven_present_passes(self):
        """七つ全部に候補があれば、終了コード 0 で計画が書かれる。"""
        code, out, plan = run_cli(full_set())
        self.assertEqual(code, 0, out)
        self.assertIsNotNone(plan)

    def test_plan_contains_categories_in_fixed_order(self):
        """計画の JSON に categories が入り、キーは CATEGORY_KEYS の順で、件数と empty が入る。"""
        code, out, plan = run_cli(full_set())
        self.assertEqual(code, 0, out)
        self.assertEqual(list(plan["categories"]), KEYS)
        self.assertEqual(plan["categories"]["implementation"], {"candidates": 2, "empty": ""})
        self.assertEqual(plan["categories"]["learning"], {"candidates": 1, "empty": ""})
        self.assertIn("base", plan)
        self.assertEqual(len(plan["independent"]), 8)

    def test_one_missing_is_refused_and_named(self):
        """学習の候補が無ければ終了コード 2 で、表示名「学習」が出て計画は作られない。"""
        code, out, plan = run_cli(without("learning"))
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        self.assertIn(LABELS["learning"], out)

    def test_all_missing_names_are_shown(self):
        """implementation 以外の六つが欠けたら、欠けた表示名を全部出す。"""
        items = [cand(f"c{i}", "implementation") for i in range(8)]
        code, out, plan = run_cli(items)
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        for key in KEYS:
            if key != "implementation":
                self.assertIn(LABELS[key], out)

    def test_unknown_category_is_refused(self):
        """未知の category があれば終了コード 2 で、候補名が出る。"""
        items = full_set()
        items[0]["category"] = "unknown_kind"
        code, out, plan = run_cli(items)
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        self.assertIn("c0", out)

    def test_missing_category_key_is_refused(self):
        """category の無い候補があれば終了コード 2 で、計画は作られない。"""
        items = full_set()
        del items[1]["category"]
        code, out, plan = run_cli(items)
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)


class EmptyArgumentCliTest(unittest.TestCase):
    """--empty の形と、理由で埋める動きを CLI で試験する。"""

    def test_empty_without_equals_is_refused(self):
        """--empty に = が無ければ終了コード 2 で、値が表示される。"""
        code, out, plan = run_cli(full_set(), "--empty", "学習の理由")
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        self.assertIn("学習の理由", out)

    def test_empty_with_unknown_key_is_refused(self):
        """--empty のキーが未知なら終了コード 2 で、そのキーが表示される。"""
        code, out, plan = run_cli(full_set(), "--empty", "unknown_kind=理由")
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        self.assertIn("unknown_kind", out)

    def test_empty_with_blank_reason_is_refused(self):
        """--empty の理由が空白だけなら終了コード 2（学習は候補がある時にも止まる）。"""
        code, out, plan = run_cli(full_set(), "--empty", "learning=   ")
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        self.assertIn("learning", out)

    def test_empty_fills_the_missing_category(self):
        """学習の候補が無くても、--empty で理由を付ければ通り、計画の empty に理由が入る。"""
        code, out, plan = run_cli(without("learning"), "--empty", "learning=今回は学習の予定が無い")
        self.assertEqual(code, 0, out)
        self.assertEqual(plan["categories"]["learning"], {"candidates": 0, "empty": "今回は学習の予定が無い"})

    def test_empty_must_cover_every_missing_category(self):
        """欠けた二つのうち一つだけ埋めれば終了コード 2 で、埋めていない方の表示名が出る。"""
        items = without("learning", "issue_review")
        code, out, plan = run_cli(items, "--empty", "learning=今回は無い")
        self.assertEqual(code, 2, out)
        self.assertIsNone(plan)
        self.assertIn(LABELS["issue_review"], out)


class CheckCategoriesTest(unittest.TestCase):
    """check_categories と parse_empties の戻り値を、関数として試験する。"""

    def test_missing_keys_are_returned_in_fixed_order(self):
        """候補の無い pr_handling と learning を、CATEGORY_KEYS の順で返す。"""
        items = [cand(f"c{i}", key) for i, key in enumerate(KEYS) if key not in ("pr_handling", "learning")]
        self.assertEqual(work_unit_start.check_categories(items, {}), ["pr_handling", "learning"])

    def test_reason_removes_a_missing_key(self):
        """理由があるキーは、欠けていても返さない。"""
        items = [cand(f"c{i}", key) for i, key in enumerate(KEYS) if key != "learning"]
        self.assertEqual(work_unit_start.check_categories(items, {"learning": "無い"}), [])

    def test_unknown_key_in_empties_is_an_error(self):
        """empties に未知のキーがあれば ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.check_categories(full_set(), {"nope": "理由"})

    def test_blank_reason_in_empties_is_an_error(self):
        """empties の理由が空白だけなら ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.check_categories(full_set(), {"learning": "  "})

    def test_parse_splits_at_first_equals(self):
        """--empty は最初の = で分け、理由の中の = はそのまま残す。"""
        self.assertEqual(work_unit_start.parse_empties(["learning=a=b"]), {"learning": "a=b"})

    def test_dependent_candidate_still_counts_for_its_category(self):
        """依存のある候補でも、そのカテゴリの候補として数えるので、欠けた扱いにならない。"""
        items = [cand(f"c{i}", key) for i, key in enumerate(KEYS) if key != "learning"]
        items.append(cand("dep", "learning", depends_on=["c0"]))
        self.assertEqual(work_unit_start.check_categories(items, {}), [])


if __name__ == "__main__":
    unittest.main()
