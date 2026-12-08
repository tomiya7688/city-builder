"""work_unit_merge.py の検査。実行: python3 -m unittest discover -s tools -p 'test_*.py'"""
import unittest

import work_unit_merge as wum


def run(status: str, conclusion: str | None) -> dict:
    """検査用のチェック結果を一つ作る。

    引数:
      status: 状態（completed・in_progress など）。
      conclusion: 結論（success・failure など。未完了なら None）。
    戻り値:
      status と conclusion を持つ辞書。
    """
    return {"status": status, "conclusion": conclusion, "name": "check"}


class CiVerdictTest(unittest.TestCase):
    """CI の判定（none・pending・failure・success）を確かめる。"""

    def test_no_checks_is_none(self):
        """チェックが無ければ none になり、マージしないことを確かめる。"""
        self.assertEqual("none", wum.ci_verdict([]))

    def test_running_check_is_pending(self):
        """未完了のチェックがあり、失敗が無ければ pending になることを確かめる。"""
        runs = [run("completed", "success"), run("in_progress", None)]
        self.assertEqual("pending", wum.ci_verdict(runs))

    def test_failure_wins_over_pending(self):
        """完了した失敗があれば、未完了が残っていても failure になることを確かめる。"""
        runs = [run("completed", "failure"), run("in_progress", None)]
        self.assertEqual("failure", wum.ci_verdict(runs))

    def test_all_success_is_success(self):
        """全て success なら success になることを確かめる。"""
        runs = [run("completed", "success"), run("completed", "success")]
        self.assertEqual("success", wum.ci_verdict(runs))

    def test_skipped_optional_check_does_not_block(self):
        """必須でないスキップ（外部の bot など）はマージを止めないことを確かめる。"""
        runs = [run("completed", "success"), run("completed", "skipped")]
        self.assertEqual("success", wum.ci_verdict(runs))

    def test_skipped_required_check_is_pending(self):
        """必須のチェックがスキップされた時は成功扱いしないことを確かめる。"""
        runs = [{"status": "completed", "conclusion": "skipped", "name": "test"}]
        self.assertEqual("pending", wum.ci_verdict(runs, ("test",)))

    def test_missing_required_check_is_pending(self):
        """必須のチェックがまだ登録されていなければ pending になることを確かめる。"""
        runs = [{"status": "completed", "conclusion": "success", "name": "lint"}]
        self.assertEqual("pending", wum.ci_verdict(runs, ("lint", "test")))
        runs.append({"status": "completed", "conclusion": "success", "name": "test"})
        self.assertEqual("success", wum.ci_verdict(runs, ("lint", "test")))

    def test_cancelled_is_failure(self):
        """キャンセルや時間切れは成功扱いにしないことを確かめる。"""
        self.assertEqual("failure", wum.ci_verdict([run("completed", "cancelled")]))
        self.assertEqual("failure", wum.ci_verdict([run("completed", "timed_out")]))


class ValidateShaTest(unittest.TestCase):
    """SHA の検査（完全な 40 文字だけを通す）を確かめる。"""

    def test_full_sha_is_accepted(self):
        """40 文字の小文字の 16 進数は通ることを確かめる。"""
        wum.validate_sha("8a6b48d" + "0" * 33)

    def test_short_sha_is_rejected(self):
        """7 文字の短い SHA は ValueError になることを確かめる（422 の原因だった）。"""
        with self.assertRaises(ValueError):
            wum.validate_sha("8a6b48d")

    def test_uppercase_sha_is_rejected(self):
        """大文字を含む SHA は拒否することを確かめる。"""
        with self.assertRaises(ValueError):
            wum.validate_sha("8A6B48D" + "0" * 33)


if __name__ == "__main__":
    unittest.main()
