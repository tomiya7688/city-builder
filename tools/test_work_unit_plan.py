"""work_unit_plan.py の検査。実行: python3 -m unittest discover -s tools -p 'test_*.py'"""
import json
import tempfile
import unittest
from pathlib import Path

import work_unit_plan as wup


def item(item_id: str, est: int, deps: list[str] | None = None, done: bool = False) -> dict:
    """検査用の作業候補を一つ作る。

    引数:
      item_id: 候補の id。
      est: 見積もり行数。
      deps: 依存する id の一覧。
      done: 完了済みかどうか。
    戻り値:
      候補の辞書。
    """
    return {"id": item_id, "題名": item_id, "est_lines": est, "deps": deps or [], "done": done}


class PlanTest(unittest.TestCase):
    """計画の選び方（目安への近さ・依存・完了済み・大きすぎる項目）を確かめる。"""

    def test_target_is_approached_within_tolerance(self):
        """目安 5000 に対して合計が 4500〜5500 に入ることを確かめる。"""
        items = [item("a", 1500), item("b", 1100), item("c", 900), item("d", 900), item("e", 800)]
        result = wup.plan(items, 5000, 0.1)
        self.assertTrue(result["within"])
        self.assertTrue(4500 <= result["total"] <= 5500)
        self.assertEqual(0, result["shortfall"])

    def test_dependencies_are_selected_before_dependents(self):
        """依存先を選んでから依存元を選び、依存元だけが先に選ばれないことを確かめる。"""
        items = [item("child", 2600, deps=["base"]), item("base", 2500)]
        result = wup.plan(items, 5000, 0.1)
        self.assertEqual(["base", "child"], result["selected"])
        self.assertEqual(5100, result["total"])

    def test_unmet_dependency_blocks_dependent(self):
        """依存先が完了も選択もされなければ、依存元は選ばれないことを確かめる。"""
        items = [item("child", 2000, deps=["base"]), item("base", 9000)]
        result = wup.plan(items, 5000, 0.1)
        self.assertNotIn("child", result["selected"])
        self.assertEqual(0, result["total"])

    def test_done_items_are_skipped(self):
        """完了済みの項目は選ばれず、合計にも入らないことを確かめる。"""
        items = [item("a", 5000, done=True), item("b", 2000)]
        result = wup.plan(items, 5000, 0.1)
        self.assertEqual(["b"], result["selected"])
        self.assertEqual(2000, result["total"])
        self.assertEqual(3000, result["shortfall"])
        self.assertFalse(result["within"])

    def test_oversized_item_is_reported_and_not_selected(self):
        """上限を単独で超える項目は選ばず、分割が必要として報告されることを確かめる。"""
        items = [item("huge", 9000), item("ok", 5000)]
        result = wup.plan(items, 5000, 0.1)
        self.assertEqual(["huge"], result["oversized"])
        self.assertEqual(["ok"], result["selected"])


class ValidateTest(unittest.TestCase):
    """候補の検査（重複・存在しない依存・循環・見積もり）を確かめる。"""

    def test_duplicate_id_is_rejected(self):
        """id の重複は ValueError になることを確かめる。"""
        with self.assertRaisesRegex(ValueError, "重複"):
            wup.validate([item("a", 1), item("a", 2)])

    def test_unknown_dependency_is_rejected(self):
        """存在しない依存は ValueError になり、どの依存かが含まれることを確かめる。"""
        with self.assertRaisesRegex(ValueError, "missing"):
            wup.validate([item("a", 1, deps=["missing"])])

    def test_cycle_is_detected(self):
        """循環する依存は ValueError になることを確かめる。"""
        items = [item("a", 1, deps=["b"]), item("b", 1, deps=["a"])]
        with self.assertRaisesRegex(ValueError, "循環"):
            wup.validate(items)

    def test_non_positive_estimate_is_rejected(self):
        """見積もりが 0 以下の項目は ValueError になることを確かめる。"""
        with self.assertRaisesRegex(ValueError, "est_lines"):
            wup.validate([item("a", 0)])

    def test_seeded_backlog_is_valid(self):
        """同梱の作業候補が検査を通ることを確かめる。"""
        path = Path(__file__).resolve().parent.parent / ".claude/cloud-rules/WORK_BACKLOG.json"
        if not path.exists():
            self.skipTest("作業候補が無い")
        wup.validate(wup.load_items(path))

    def test_load_items_reads_the_item_list(self):
        """候補ファイルから項目の一覧を読めることを確かめる。"""
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "backlog.json"
            path.write_text(json.dumps({"項目": [item("a", 10)]}, ensure_ascii=False), encoding="utf-8")
            self.assertEqual(["a"], [i["id"] for i in wup.load_items(path)])


if __name__ == "__main__":
    unittest.main()
