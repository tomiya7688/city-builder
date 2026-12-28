"""uiclip_score.slide_windows と make_calibration の振る舞いを確かめるテスト（モデルは読まない）。"""

import os
import tempfile
import unittest

from PIL import Image

import make_calibration
import uiclip_score


# {"責務": {"_size": "画像ファイルの大きさを、ファイルを閉じたうえで返す"},
#  "引数": {"path": "画像ファイルのパス"},
#  "戻り値": {"size": "(幅, 高さ) のタプル"}}
def _size(path):
    with Image.open(path) as image:
        return image.size


class SlideWindowsTest(unittest.TestCase):
    """窓の切り方（正方形・一辺の大きさ・枚数）を確かめる。"""

    def test_wide_image_gives_square_crops(self):
        # 横長の画像から切った窓は、すべて指定の一辺の正方形になる。
        image = Image.new("RGB", (640, 300), (10, 20, 30))
        windows = uiclip_score.slide_windows(image, 224)
        self.assertGreater(len(windows), 1)
        for window in windows:
            self.assertEqual(window.size, (224, 224))

    def test_tall_image_gives_square_crops(self):
        # 縦長の画像から切った窓も、正方形で指定の一辺になる。
        image = Image.new("RGB", (300, 900), (10, 20, 30))
        windows = uiclip_score.slide_windows(image, 224)
        self.assertGreater(len(windows), 1)
        for window in windows:
            self.assertEqual(window.size, (224, 224))

    def test_window_count_covers_the_end(self):
        # 窓は端まで届くように並ぶので、最後の窓が画像の端に合う。
        self.assertEqual(uiclip_score._window_starts(500, 224), [0, 224, 276])
        self.assertEqual(uiclip_score._window_starts(448, 224), [0, 224])

    def test_zero_size_is_rejected(self):
        # 一辺が 0 の窓は作れないので、エラーにする。
        image = Image.new("RGB", (10, 10))
        with self.assertRaises(ValueError):
            uiclip_score.slide_windows(image, 0)


class MakeCalibrationTest(unittest.TestCase):
    """校正画像の生成器が 4 枚のファイルを正しい大きさで作ることを確かめる。"""

    def test_creates_four_files_with_expected_sizes(self):
        baseline = os.path.join(make_calibration.HERE, "baseline", "screen.png")
        expected_size = _size(baseline)
        with tempfile.TemporaryDirectory() as out_dir:
            paths = make_calibration.make_calibration(out_dir, baseline)
            names = sorted(os.path.basename(p) for p in paths)
            self.assertEqual(
                names,
                ["bad_blank.png", "bad_lowcontrast.png", "bad_noise.png", "good_screen.png"],
            )
            for path in paths:
                self.assertTrue(os.path.isfile(path), path)
                self.assertEqual(_size(path), expected_size, path)

    def test_blank_image_is_flat_gray(self):
        # bad_blank.png は一色だけでできている。
        baseline = os.path.join(make_calibration.HERE, "baseline", "screen.png")
        with tempfile.TemporaryDirectory() as out_dir:
            make_calibration.make_calibration(out_dir, baseline)
            with Image.open(os.path.join(out_dir, "bad_blank.png")) as blank:
                self.assertEqual(blank.getextrema(), ((128, 128), (128, 128), (128, 128)))


if __name__ == "__main__":
    unittest.main()
