"""判定器（judge.py）の校正試験。

既知の良い画像 4 枚と、欠陥を 1 つずつ入れた悪い画像 4 枚を PIL で作り、
点数が「良い ≥ 90、悪い < 90」になることを確かめる。
期待値は判定器の結果を見て書き換えない。外れた画像は試験の失敗として報告する。
"""

import os
import sys
import tempfile
import unittest

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import judge  # noqa: E402

# 色数の下限（MIN_COLOURS）を満たすため、背景と十分に離れた暗い色の見本を並べる。
SWATCHES = [(150, 20, 20), (20, 110, 40), (60, 50, 140), (110, 30, 120), (10, 90, 110), (140, 80, 10)]


# {"責務": {"make_layout": "背景・見出し帯・本文・カード・ボタン・見本を持つ単純な画面を作る"},
#  "処理": ["背景色で塗る", "上部の帯に白い見出しを描く", "カードを描き、カードの上に本文を二行描く", "ボタンを描き、ラベルを入れる", "下段に色の見本を並べる", "脚注を描く"],
#  "引数": {"bg": "背景色", "header": "見出し帯の色", "card": "カードの色", "text": "本文の色", "body_x": "本文の左端 x（px）", "button_size": "ボタンの幅と高さ（px）のタプル", "footer_x": "脚注の左端 x（px）"},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "良い画像は既定値を変えて作り、悪い画像は既定値から一つだけ変えて作る"}
def make_layout(bg=(245, 245, 245), header=(30, 60, 120), card=(200, 220, 240), text=(20, 20, 20),
                body_x=30, button_size=(90, 24), footer_x=30):
    img = Image.new("RGB", (320, 200), bg)
    draw = ImageDraw.Draw(img)
    draw.rectangle([0, 0, 319, 39], fill=header)
    draw.text((20, 14), "Title", fill=(255, 255, 255))
    draw.rectangle([20, 55, 300, 125], fill=card)
    draw.text((body_x, 70), "Population 1234", fill=text)
    draw.text((body_x, 90), "Gold 500 Wood 80", fill=text)
    bw, bh = button_size
    draw.rectangle([20, 130, 20 + bw, 130 + bh], fill=(30, 60, 120))
    draw.text((26, 135), "OK", fill=(255, 255, 255))
    for i, colour in enumerate(SWATCHES):
        draw.rectangle([20 + i * 45, 175, 20 + i * 45 + 35, 190], fill=colour)
    draw.text((footer_x, 160), "Footer text", fill=text)
    return img


# {"責務": {"score_of_image": "画像を一時ファイルに保存し、判定器の点数を返す"},
#  "処理": ["一時フォルダに PNG として保存する", "judge.judge_image で点数を求める", "点数の整数を返す"],
#  "引数": {"img": "判定する PIL 画像", "folder": "一時ファイルを置くフォルダのパス", "name": "ファイル名（拡張子を除く）"},
#  "戻り値": {"score": "0〜100 の点数"},
#  "副作用": {"一時ファイル": "folder に PNG を一つ書く（呼び出し元の TemporaryDirectory で消える）"}}
def score_of_image(img, folder, name):
    path = os.path.join(folder, name + ".png")
    img.save(path)
    return judge.judge_image(path)["score"]


# 良い画像は、背景・見出し・カード・本文の色と位置を変えて 4 枚作る（欠陥は入れない）。
GOOD_CASES = {
    "good_01": dict(),
    "good_02": dict(bg=(235, 240, 230), header=(40, 90, 60), card=(250, 250, 240), text=(30, 30, 30)),
    "good_03": dict(bg=(20, 24, 40), header=(60, 70, 130), card=(240, 240, 250), text=(10, 10, 30)),
    "good_04": dict(bg=(250, 246, 240), header=(120, 50, 40), card=(225, 235, 245), text=(15, 15, 15), body_x=40),
}

# 悪い画像は、良い画像の既定値から欠陥を一つだけ入れて 4 枚作る。
#   bad_01: 文字の色を背景のカードの色に近づける（文字のコントラスト不足）
#   bad_02: 本文を画面の右端から外へはみ出させる（画面端の余白不足）
#   bad_03: ボタンを小さくする（判定器はボタンの大きさを見ていない）
#   bad_04: カードの色を背景の色に近づける（色差の小さい区画）
BAD_CASES = {
    "bad_01_low_contrast": dict(text=(190, 210, 235)),
    "bad_02_off_screen": dict(body_x=300),
    "bad_03_small_button": dict(button_size=(14, 8)),
    "bad_04_card_close_to_bg": dict(card=(246, 246, 246)),
}


class CalibrationTest(unittest.TestCase):
    """既知の良い・悪い画像の点数が、閾値の両側に入ることを確かめる。"""

    # {"責務": {"setUpClass": "全画像の点数を一度だけ求めて保存する"},
    #  "処理": ["tempfile で一時フォルダを作る", "良い画像と悪い画像の点数を辞書に入れる"],
    #  "引数": {"cls": "試験クラス"},
    #  "戻り値": [],
    #  "副作用": {"一時フォルダ": "作って、tearDownClass で消す"}}
    @classmethod
    def setUpClass(cls):
        cls._tmp = tempfile.TemporaryDirectory()
        cls.scores = {}
        for name, args in GOOD_CASES.items():
            cls.scores[name] = score_of_image(make_layout(**args), cls._tmp.name, name)
        for name, args in BAD_CASES.items():
            cls.scores[name] = score_of_image(make_layout(**args), cls._tmp.name, name)

    # {"責務": {"tearDownClass": "一時フォルダを消す"},
    #  "処理": ["TemporaryDirectory の後始末を呼ぶ"],
    #  "引数": {"cls": "試験クラス"},
    #  "戻り値": []}
    @classmethod
    def tearDownClass(cls):
        cls._tmp.cleanup()

    # {"責務": {"_assert_good": "良い画像の点数が閾値以上であることを確かめる"},
    #  "処理": ["保存済みの点数を名前で引く", "PASS_THRESHOLD 以上であることを確かめる"],
    #  "引数": {"name": "画像の名前"},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "点数が閾値未満だった（点数を表示する）"}}
    def _assert_good(self, name):
        score = self.scores[name]
        self.assertGreaterEqual(score, judge.PASS_THRESHOLD, f"{name} の点数 {score} は良い画像の閾値 {judge.PASS_THRESHOLD} 未満")

    # {"責務": {"_assert_bad": "悪い画像の点数が閾値未満であることを確かめる"},
    #  "処理": ["保存済みの点数を名前で引く", "PASS_THRESHOLD 未満であることを確かめる"],
    #  "引数": {"name": "画像の名前"},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "点数が閾値以上だった（点数を表示する）"}}
    def _assert_bad(self, name):
        score = self.scores[name]
        self.assertLess(score, judge.PASS_THRESHOLD, f"{name} の点数 {score} は悪い画像の閾値 {judge.PASS_THRESHOLD} 以上")

    # {"責務": {"test_good_01": "良い画像 1 が閾値以上になることを確かめる"},
    #  "処理": ["_assert_good を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_good_01(self):
        self._assert_good("good_01")

    # {"責務": {"test_good_02": "良い画像 2 が閾値以上になることを確かめる"},
    #  "処理": ["_assert_good を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_good_02(self):
        self._assert_good("good_02")

    # {"責務": {"test_good_03": "良い画像 3 が閾値以上になることを確かめる"},
    #  "処理": ["_assert_good を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_good_03(self):
        self._assert_good("good_03")

    # {"責務": {"test_good_04": "良い画像 4 が閾値以上になることを確かめる"},
    #  "処理": ["_assert_good を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_good_04(self):
        self._assert_good("good_04")

    # {"責務": {"test_bad_01_low_contrast": "文字のコントラスト不足の画像が閾値未満になることを確かめる"},
    #  "処理": ["_assert_bad を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_bad_01_low_contrast(self):
        self._assert_bad("bad_01_low_contrast")

    # {"責務": {"test_bad_02_off_screen": "画面端からはみ出す文字の画像が閾値未満になることを確かめる"},
    #  "処理": ["_assert_bad を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_bad_02_off_screen(self):
        self._assert_bad("bad_02_off_screen")

    # {"責務": {"test_bad_03_small_button": "小さいボタンの画像が閾値未満になることを確かめる"},
    #  "処理": ["_assert_bad を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_bad_03_small_button(self):
        self._assert_bad("bad_03_small_button")

    # {"責務": {"test_bad_04_card_close_to_bg": "カードと背景の色が近い画像が閾値未満になることを確かめる"},
    #  "処理": ["_assert_bad を呼ぶ"],
    #  "引数": {},
    #  "戻り値": []}
    def test_bad_04_card_close_to_bg(self):
        self._assert_bad("bad_04_card_close_to_bg")


if __name__ == "__main__":
    unittest.main()
