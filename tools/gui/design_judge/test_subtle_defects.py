"""わずかな欠陥を、判定器（judge.py）が正常な画像より低く採点できるかを確かめる試験。

PIL で作った正常な画像（合格）に、欠陥を一つだけ入れた画像を作り、点数が正常より低いことを確かめる。
欠陥は、文字のコントラスト不足、画面端への文字のはみ出し、色差の小さい区画の三種類。
"""

import os
import sys
import tempfile
import unittest

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import judge  # noqa: E402

# 色数の下限を満たすため、暗い色の見本を並べる（判定の文字候補にならないよう、背景とのコントラストを 4.5 以上に保つ）。
SWATCHES = [(150, 20, 20), (20, 110, 40), (60, 50, 140), (110, 30, 120), (10, 90, 110), (140, 80, 10)]


# {"責務": {"make_screen": "判定器の試験用に、帯・カード・文字・見本を並べた画面の画像を作る"},
#  "処理": ["背景色で画面を塗る", "上部の帯に白い文字を描く", "カードの上に二行の文字を描く", "下段に色の見本を並べる", "下段に脚注の文字を描く"],
#  "引数": {"footer_x": "脚注の左端の x 座標（px）", "text_col": "カードの文字の色", "card": "カードの色", "body": "画面の背景色"},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "既定値は合格する正常な画像になるよう選んだ。欠陥は引数を一つだけ変えて作る"}
def make_screen(body=(245, 245, 245), card=(200, 220, 240), text_col=(20, 20, 20), footer_x=30):
    img = Image.new("RGB", (320, 200), body)
    draw = ImageDraw.Draw(img)
    draw.rectangle([0, 0, 319, 39], fill=(30, 60, 120))
    draw.text((20, 14), "Save Load", fill=(255, 255, 255))
    draw.rectangle([20, 60, 300, 120], fill=card)
    draw.text((30, 70), "Population 1234", fill=text_col)
    draw.text((30, 90), "Gold 500 Wood 80", fill=text_col)
    for i, colour in enumerate(SWATCHES):
        draw.rectangle([20 + i * 45, 170, 20 + i * 45 + 35, 185], fill=colour)
    draw.text((footer_x, 130), "Footer text", fill=text_col)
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


class SubtleDefectTest(unittest.TestCase):
    """わずかな欠陥の画像が、正常な画像より低い点数になることを確かめる。"""

    # {"責務": {"setUpClass": "試験の全体で使う一時フォルダと、正常な画像の点数を用意する"},
    #  "処理": ["tempfile で一時フォルダを作る", "正常な画像の点数を求めて保存する"],
    #  "引数": {"cls": "試験クラス"},
    #  "戻り値": [],
    #  "副作用": {"一時フォルダ": "作って、tearDownClass で消す"}}
    @classmethod
    def setUpClass(cls):
        cls._tmp = tempfile.TemporaryDirectory()
        cls.folder = cls._tmp.name
        cls.good_score = score_of_image(make_screen(), cls.folder, "good")

    # {"責務": {"tearDownClass": "一時フォルダを消す"},
    #  "処理": ["TemporaryDirectory の後始末を呼ぶ"],
    #  "引数": {"cls": "試験クラス"},
    #  "戻り値": []}
    @classmethod
    def tearDownClass(cls):
        cls._tmp.cleanup()

    # {"責務": {"test_good_image_passes": "欠陥の無い基準の画像が合格することを確かめる"},
    #  "処理": ["基準の画像の点数が閾値以上であることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "基準の画像が閾値未満になった"}}
    def test_good_image_passes(self):
        self.assertGreaterEqual(self.good_score, judge.PASS_THRESHOLD, self.good_score)

    # {"責務": {"test_low_contrast_text_scores_lower": "文字の色を背景に近づけた（コントラスト不足）画像が、正常より低い点数になることを確かめる"},
    #  "処理": ["カードの文字の色を灰色の (140, 140, 140) にする", "点数を求める", "正常な点数より低いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "欠陥の画像の点数が正常以上だった"}}
    def test_low_contrast_text_scores_lower(self):
        img = make_screen(text_col=(140, 140, 140))
        score = score_of_image(img, self.folder, "low_contrast")
        self.assertLess(score, self.good_score, f"欠陥 {score} / 正常 {self.good_score}")

    # {"責務": {"test_text_outside_margin_scores_lower": "文字が画面の左端に寄った（はみ出し）画像が、正常より低い点数になることを確かめる"},
    #  "処理": ["脚注の左端を x=1 に動かす", "点数を求める", "正常な点数より低いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "欠陥の画像の点数が正常以上だった"}}
    def test_text_outside_margin_scores_lower(self):
        img = make_screen(footer_x=1)
        score = score_of_image(img, self.folder, "margin")
        self.assertLess(score, self.good_score, f"欠陥 {score} / 正常 {self.good_score}")

    # {"責務": {"test_flat_card_edge_scores_lower": "カードの色を背景の色にほぼ等しくした（色差が小さい）画像が、正常より低い点数になることを確かめる"},
    #  "処理": ["カードの色を (246, 246, 246) にして背景と輝度差を 1 にする", "点数を求める", "正常な点数より低いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "欠陥の画像の点数が正常以上だった"}}
    def test_flat_card_edge_scores_lower(self):
        img = make_screen(card=(246, 246, 246))
        score = score_of_image(img, self.folder, "card_flat")
        self.assertLess(score, self.good_score, f"欠陥 {score} / 正常 {self.good_score}")

    # {"責務": {"test_shifted_card_colour_scores_lower": "カードの色を文字との対比が 4.5 未満になる灰色に変えた時、カードの上の二行とも減点されることを確かめる"},
    #  "処理": ["カードの色を (110, 110, 110) にして、文字との対比を 3.6 にする", "点数を求める", "二行とも低コントラストとして減点されるため、正常より 4 点以上低いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "カードの上の文字が一行でも拾われず、減点が足りなかった"}}
    def test_shifted_card_colour_scores_lower(self):
        img = make_screen(card=(110, 110, 110))
        score = score_of_image(img, self.folder, "card_shifted")
        self.assertLessEqual(score, self.good_score - 4, f"欠陥 {score} / 正常 {self.good_score}")


if __name__ == "__main__":
    unittest.main()
