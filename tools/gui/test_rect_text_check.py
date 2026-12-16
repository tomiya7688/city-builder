# rect_text_check の判定を、合成した画像で確かめる（画面を使わない）
import unittest
from PIL import Image, ImageDraw
from rect_text_check import bright_ratio


def dark_bar_with_text() -> Image.Image:
    """
    責務: 暗い帯に白い文字の矩形を描いた画像を作る。
    処理: 黒い背景に、(10,10) から (60,20) の白い矩形を描く。
    引数: なし。
    戻り値: RGB の画像（100x40）。
    副作用: なし。
    エラー: なし。
    補足: 文字の代わりに白い矩形を使い、明るい画素の割合を決める。
    """
    image = Image.new("RGB", (100, 40), (0, 0, 0))
    ImageDraw.Draw(image).rectangle((10, 10, 59, 19), fill=(255, 255, 255))
    return image


class RectTextCheckTest(unittest.TestCase):
    def test_text_inside_rect_is_found(self):
        ratio = bright_ratio(dark_bar_with_text(), 5, 5, 60, 20)
        self.assertGreater(ratio, 0.02)

    def test_empty_rect_is_not_text(self):
        ratio = bright_ratio(dark_bar_with_text(), 70, 25, 20, 10)
        self.assertEqual(ratio, 0.0)

    def test_rect_outside_image_is_zero(self):
        self.assertEqual(bright_ratio(dark_bar_with_text(), 200, 200, 10, 10), 0.0)

    def test_zero_size_rect_is_zero(self):
        self.assertEqual(bright_ratio(dark_bar_with_text(), 10, 10, 0, 5), 0.0)


if __name__ == "__main__":
    unittest.main()
