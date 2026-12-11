"""vlm_judge.py の はい／いいえ の判定・採点・閾値・失敗時の扱いを確かめるテスト（モデルは使わない）。"""

import unittest

import vlm_judge

# 既定の観点（RUBRIC）の 8 問に対する、すべて良い答えの並び。
# visibility・text・information は「はい」「いいえ」、buildings は「はい」「はい」。
ALL_GOOD = ["はい", "いいえ", "はい", "いいえ", "はい", "はい", "はい", "いいえ"]


class ParseYesNoTest(unittest.TestCase):
    """回答文を はい／いいえ に分ける規則を確かめる。"""

    def test_japanese_yes(self):
        self.assertTrue(vlm_judge.parse_yes_no("はい"))

    def test_japanese_no(self):
        self.assertFalse(vlm_judge.parse_yes_no("いいえ"))

    def test_english_yes_is_case_insensitive(self):
        self.assertTrue(vlm_judge.parse_yes_no("Yes."))

    def test_english_no(self):
        self.assertFalse(vlm_judge.parse_yes_no("no"))

    def test_number_is_none(self):
        self.assertIsNone(vlm_judge.parse_yes_no("150."))

    def test_empty_string_is_none(self):
        self.assertIsNone(vlm_judge.parse_yes_no(""))

    def test_yes_in_the_middle_of_a_sentence_is_none(self):
        self.assertIsNone(vlm_judge.parse_yes_no("私ははいと思います"))

    def test_english_word_that_only_starts_with_yes_or_no_is_none(self):
        self.assertIsNone(vlm_judge.parse_yes_no("nothing"))
        self.assertIsNone(vlm_judge.parse_yes_no("yesterday"))


class ScoreTest(unittest.TestCase):
    """反転項目と点数の丸めを、小さい観点で確かめる。"""

    def test_inverted_question_counts_no_as_good(self):
        rubric = [("a", [("q", False)])]
        result = vlm_judge.judge("x.png", vlm_judge.StubBackend(["いいえ"]), 6.0, rubric)
        self.assertEqual(result["scores"]["a"], 10)

    def test_inverted_question_counts_yes_as_bad(self):
        rubric = [("a", [("q", False)])]
        result = vlm_judge.judge("x.png", vlm_judge.StubBackend(["はい"]), 6.0, rubric)
        self.assertEqual(result["scores"]["a"], 0)

    def test_score_is_rounded_from_good_share(self):
        # 3 問のうち良い答えは 2 つ（10 * 2 / 3 = 6.67 → 7）。
        rubric = [("a", [("q1", True), ("q2", False), ("q3", True)])]
        answers = ["いいえ", "いいえ", "はい"]
        result = vlm_judge.judge("x.png", vlm_judge.StubBackend(answers), 6.0, rubric)
        self.assertEqual(result["scores"]["a"], 7)
        self.assertFalse(result["unparsed"])


class JudgeTest(unittest.TestCase):
    """観点ごとの採点、平均点、閾値、失敗時の扱いを確かめる。"""

    def test_passes_when_all_answers_are_good(self):
        result = vlm_judge.judge("x.png", vlm_judge.StubBackend(ALL_GOOD), 6.0)
        self.assertTrue(result["passed"])
        self.assertEqual(result["mean"], 10.0)

    def test_fails_when_all_answers_are_bad(self):
        # すべての問いで悪い答え（buildings の 2 問はどちらも「はい」が良い答え）。
        bad = ["いいえ", "はい", "いいえ", "はい", "いいえ", "いいえ", "いいえ", "はい"]
        result = vlm_judge.judge("x.png", vlm_judge.StubBackend(bad), 6.0)
        self.assertFalse(result["passed"])
        self.assertEqual(result["mean"], 0.0)

    def test_unparsed_answer_fails_and_scores_zero(self):
        answers = ALL_GOOD[:4] + ["たぶん", "はい"] + ALL_GOOD[6:]
        result = vlm_judge.judge("x.png", vlm_judge.StubBackend(answers), 6.0)
        self.assertFalse(result["passed"])
        self.assertEqual(result["unparsed"], ["buildings"])
        self.assertEqual(result["scores"]["buildings"], 0)
        self.assertEqual(result["scores"]["visibility"], 10)

    def test_unparsed_criterion_still_asks_remaining_questions(self):
        backend = vlm_judge.StubBackend(["なし", "はい"] + ALL_GOOD[2:])
        vlm_judge.judge("x.png", backend, 6.0)
        self.assertEqual(backend._index, 8)

    def test_threshold_is_compared_to_mean(self):
        # 観点の点数は visibility 10、text 10、buildings 5、information 5 で、平均は 7.5。
        answers = ["はい", "いいえ", "はい", "いいえ", "はい", "いいえ", "いいえ", "いいえ"]
        self.assertTrue(vlm_judge.judge("x.png", vlm_judge.StubBackend(answers), 7.5)["passed"])
        self.assertFalse(vlm_judge.judge("x.png", vlm_judge.StubBackend(answers), 8.0)["passed"])

    def test_rejects_threshold_out_of_range(self):
        with self.assertRaises(ValueError):
            vlm_judge.judge("x.png", vlm_judge.StubBackend([]), 11)


class MainTest(unittest.TestCase):
    """コマンドラインの終了コードと、画像が無い時の扱いを確かめる。"""

    def test_missing_image_returns_failure(self):
        self.assertEqual(vlm_judge.main(["--image", "/no/such/file.png", "--backend", "stub"]), 1)


if __name__ == "__main__":
    unittest.main()
