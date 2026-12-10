"""vlm_judge.py の採点・閾値・失敗時の扱いを確かめるテスト（モデルは使わない）。"""

import unittest

import vlm_judge


class ParseScoreTest(unittest.TestCase):
    """回答文から点数を取り出す規則を確かめる。"""

    def test_takes_first_integer(self):
        self.assertEqual(vlm_judge.parse_score("7 です"), 7)

    def test_accepts_ten(self):
        self.assertEqual(vlm_judge.parse_score("10"), 10)

    def test_returns_none_without_digits(self):
        self.assertIsNone(vlm_judge.parse_score("わかりません"))

    def test_ignores_digits_inside_larger_numbers(self):
        self.assertIsNone(vlm_judge.parse_score("123"))


class JudgeTest(unittest.TestCase):
    """観点ごとの採点、平均点、閾値、失敗時の扱いを確かめる。"""

    def test_passes_when_mean_reaches_threshold(self):
        backend = vlm_judge.StubBackend(["8", "7", "6", "7"])
        result = vlm_judge.judge("x.png", backend, 6.0)
        self.assertTrue(result["passed"])
        self.assertEqual(result["mean"], 7.0)

    def test_fails_below_threshold(self):
        backend = vlm_judge.StubBackend(["3", "4", "5", "4"])
        result = vlm_judge.judge("x.png", backend, 6.0)
        self.assertFalse(result["passed"])

    def test_unparsed_answer_fails_and_scores_zero(self):
        backend = vlm_judge.StubBackend(["9", "9", "なし", "9"])
        result = vlm_judge.judge("x.png", backend, 6.0)
        self.assertFalse(result["passed"])
        self.assertEqual(result["unparsed"], ["buildings"])
        self.assertEqual(result["scores"]["buildings"], 0)

    def test_rejects_threshold_out_of_range(self):
        with self.assertRaises(ValueError):
            vlm_judge.judge("x.png", vlm_judge.StubBackend([]), 11)


class MainTest(unittest.TestCase):
    """コマンドラインの終了コードと、画像が無い時の扱いを確かめる。"""

    def test_missing_image_returns_failure(self):
        self.assertEqual(vlm_judge.main(["--image", "/no/such/file.png", "--backend", "stub"]), 1)


if __name__ == "__main__":
    unittest.main()
