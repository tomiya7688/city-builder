#!/usr/bin/env python3
"""tools/work_unit_start.py と、work_unit_check.py の --plan の検査を試験する。

試験の対象:
- 依存の無い候補が 8 件未満で理由が無い時は計画を作らない（終了コード 2）。
- 依存のある候補と、同じファイルを書く候補は、依存の無い候補に数えない。
- 計画の候補が 8 件以上なら必要な並列は 8、未満なら候補の数になる。
- 記録（tasks-dir に計画より後にできた .output）の数が計画に届かなければ、work_unit_check.py は止まる（終了コード 2）。
実行: python3 -m unittest tools/tests/test_work_unit_start.py -v
"""
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS_DIR))

import work_unit_start  # noqa: E402
import work_unit_check  # noqa: E402

# 作業の種類のキー（七つ、順序付き）。候補はこの七つに順に割り当てる。
CATS = list(work_unit_start.CATEGORY_KEYS)


def candidate(name, files=(), depends_on=(), category="implementation"):
    """候補の辞書を作る。

    引数:
        name: 作業名。
        files: 変えるファイルの一覧。
        depends_on: 依存する作業名の一覧。
        category: 作業の種類のキー。既定は implementation。
    戻り値:
        候補の辞書。
    """
    return {"name": name, "category": category, "files": list(files), "depends_on": list(depends_on)}


class ValidateCandidatesTest(unittest.TestCase):
    """validate_candidates の振る舞いを試験する。"""

    def test_dependent_candidates_are_not_counted(self):
        """依存のある候補は依存の無い候補に数えない。"""
        items = [candidate("a"), candidate("b", depends_on=["a"])]
        self.assertEqual([i["name"] for i in work_unit_start.validate_candidates(items)], ["a"])

    def test_same_file_candidates_are_not_both_counted(self):
        """同じファイルを書く候補は、先の一件だけを数える。"""
        items = [candidate("a", files=["x.kt"]), candidate("b", files=["x.kt"]), candidate("c", files=["y.kt"])]
        names = [i["name"] for i in work_unit_start.validate_candidates(items)]
        self.assertEqual(names, ["a", "c"])

    def test_duplicate_name_is_an_error(self):
        """同じ name の候補があれば ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.validate_candidates([candidate("a"), candidate("a")])

    def test_missing_name_is_an_error(self):
        """name が無い候補は ValueError になる。"""
        with self.assertRaises(ValueError):
            work_unit_start.validate_candidates([{"category": "learning", "files": [], "depends_on": []}])


class PlanCliTest(unittest.TestCase):
    """work_unit_start.py を子プロセスで動かし、終了コードを試験する。"""

    def run_plan(self, items, *extra):
        """候補の JSON を一時ファイルに書き、計画の作成を実行する。

        引数:
            items: 候補の一覧。
            extra: 追加の引数（--reason など）。
        戻り値:
            (終了コード, 計画のパス) の組。
        副作用:
            一時フォルダを作り、終了時に削除する（呼び出し元の with で管理）。
        """
        with tempfile.TemporaryDirectory() as folder:
            cand = os.path.join(folder, "c.json")
            out = os.path.join(folder, "plan.json")
            with open(cand, "w", encoding="utf-8") as fh:
                json.dump(items, fh, ensure_ascii=False)
            proc = subprocess.run(
                [sys.executable, str(TOOLS_DIR / "work_unit_start.py"), "--candidates", cand, "--out", out, *extra],
                capture_output=True, text=True,
            )
            return proc.returncode, (json.load(open(out, encoding="utf-8")) if os.path.exists(out) else None)

    def test_fewer_than_eight_without_reason_is_refused(self):
        """依存の無い候補が 7 件で理由が無ければ、計画は作られない。"""
        items = [candidate(f"c{i}", category=CATS[i]) for i in range(7)]
        code, plan = self.run_plan(items)
        self.assertEqual(code, 2)
        self.assertIsNone(plan)

    def test_eight_independent_candidates_make_a_plan(self):
        """依存の無い候補が 8 件あれば、計画が作られる。"""
        items = [candidate(f"c{i}", files=[f"f{i}.kt"], category=CATS[i % len(CATS)]) for i in range(8)]
        code, plan = self.run_plan(items)
        self.assertEqual(code, 0)
        self.assertEqual(len(plan["independent"]), 8)

    def test_fewer_than_eight_with_reason_is_allowed(self):
        """依存の無い候補が 7 件でも、理由があれば計画は作られる。"""
        items = [candidate(f"c{i}", files=[f"f{i}.kt"], category=CATS[i]) for i in range(7)]
        code, plan = self.run_plan(items, "--reason", "残りは同じファイルを書く")
        self.assertEqual(code, 0)
        self.assertEqual(plan["reason"], "残りは同じファイルを書く")


class PlanGateTest(unittest.TestCase):
    """計画の必要な並列数と、報告の検査の止まり方を試験する。"""

    def write_plan(self, folder, independent):
        """計画の JSON を一時フォルダに書き、そのパスを返す。

        引数:
            folder: 書き出すフォルダ。
            independent: 依存の無い候補の名前の一覧。
        戻り値:
            計画の JSON のパス。
        """
        path = os.path.join(folder, "plan.json")
        with open(path, "w", encoding="utf-8") as fh:
            json.dump({"base": "x", "independent": independent, "reason": ""}, fh)
        return path

    def test_required_is_capped_at_eight(self):
        """依存の無い候補が 10 件なら、必要な並列は 8 件。"""
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual(work_unit_check.required_parallel(self.write_plan(folder, [str(i) for i in range(10)])), 8)

    def test_required_follows_small_plan(self):
        """依存の無い候補が 3 件なら、必要な並列は 3 件。"""
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual(work_unit_check.required_parallel(self.write_plan(folder, ["a", "b", "c"])), 3)

    def test_missing_plan_is_none(self):
        """計画の JSON が無ければ None を返す。"""
        self.assertIsNone(work_unit_check.required_parallel("/nonexistent/plan.json"))

    def test_check_refuses_when_records_are_below_plan(self):
        """計画の依存の無い候補が 3 件なのに、記録の .output が 2 件しか無ければ、理由があっても終了コード 2 で止まる。

        記録は計画を作った後に tasks-dir へ作る（work_unit_check.py の契約: 計画より後にできた .output の数を数える）。
        """
        with tempfile.TemporaryDirectory() as folder:
            plan = self.write_plan(folder, ["a", "b", "c"])
            tasks = os.path.join(folder, "tasks")
            os.mkdir(tasks)
            for name in ("a.output", "b.output"):
                with open(os.path.join(tasks, name), "w", encoding="utf-8") as fh:
                    fh.write("")
            proc = subprocess.run(
                [sys.executable, str(TOOLS_DIR / "work_unit_check.py"), "--base", "HEAD",
                 "--tasks-dir", tasks, "--parallel", "3", "--reason-parallel", "試験",
                 "--plan", plan],
                capture_output=True, text=True, cwd=str(TOOLS_DIR.parent),
            )
            self.assertEqual(proc.returncode, 2, proc.stdout + proc.stderr)


if __name__ == "__main__":
    unittest.main()
