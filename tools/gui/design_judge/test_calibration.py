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


# {"責務": {"_erase_body": "本文の二行を地の色（カード色）で消し、差し替えの文字を描けるようにする"},
#  "処理": ["カードの内側の本文の範囲を、カードと同じ色の矩形で塗る"],
#  "引数": {"img": "make_layout で作った画像", "card": "カードの色"},
#  "戻り値": {"img": "本文を消した同じ画像"}}
def _erase_body(img, card=(200, 220, 240)):
    ImageDraw.Draw(img).rectangle([22, 57, 298, 123], fill=card)
    return img


# {"責務": {"_text_block": "文字を描いた小さな見本の画像を作り、拡大または縮小して返す"},
#  "処理": ["背景色で塗った見本に文字を描く", "factor 倍に寸法を変える（縮小は BOX、拡大は NEAREST）"],
#  "引数": {"text": "描く文字", "fill": "文字の色", "bg": "見本の地の色", "factor": "寸法の倍率", "resample": "寸法を変える時の PIL の再標本化法（縮小は BOX、拡大は NEAREST）"},
#  "戻り値": {"block": "文字の見本の RGB 画像"}}
def _text_block(text, fill, bg, factor, resample):
    src = Image.new("RGB", (7 * len(text), 12), bg)
    ImageDraw.Draw(src).text((0, 0), text, fill=fill)
    size = (max(1, int(src.width * factor)), max(1, int(src.height * factor)))
    return src.resize(size, resample)


# {"責務": {"make_bad_tiny_text": "本文の文字を縮め、読めない大きさにした画像を作る（既存の 4 種類とは別の欠陥）"},
#  "処理": ["make_layout で基準の画面を作る", "本文を消す", "縮めた文字を本文の位置へ貼る"],
#  "引数": {},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "文字は 1/4 に縮め、高さ 3 px 程度にする"}
def make_bad_tiny_text():
    img = _erase_body(make_layout())
    fill, card = (20, 20, 20), (200, 220, 240)
    for y, text in ((70, "Population 1234"), (90, "Gold 500 Wood 80")):
        block = _text_block(text, fill, card, 0.25, Image.BOX)
        img.paste(block, (30, y))
    return img


# {"責務": {"make_bad_buried_button": "ボタンを、同じ色の大きな塊の中に埋めた画像を作る（既存の 4 種類とは別の欠陥）"},
#  "処理": ["make_layout で基準の画面を作る", "ボタンの周りに同じ色の大きな塊を描く", "その上にボタンと同じ色で塊を描き直す"],
#  "引数": {},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "塊の色はボタンの色と同じ (30, 60, 120) にし、ボタンの縁を見えなくする"}
def make_bad_buried_button():
    img = make_layout()
    draw = ImageDraw.Draw(img)
    draw.rectangle([8, 118, 312, 160], fill=(30, 60, 120))
    draw.rectangle([20, 130, 110, 154], fill=(30, 60, 120))
    draw.text((26, 135), "OK", fill=(255, 255, 255))
    return img


# {"責務": {"make_bad_top_overflow": "画面全体を上へずらし、見出しを画面の上端からはみ出させた画像を作る（既存の 4 種類とは別の欠陥）"},
#  "処理": ["make_layout で基準の画面を作る", "同じ地の色の新しい画面に、上へ 22 px ずらして貼る"],
#  "引数": {},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "見出しの文字が画面の上端より上に出て欠ける"}
def make_bad_top_overflow():
    base = make_layout()
    img = Image.new("RGB", base.size, base.getpixel((0, 199)))
    img.paste(base, (0, -22))
    return img


# {"責務": {"make_bad_same_colour_plot": "区画の色を地面の色と同じにした画像を作る（既存の 4 種類とは別の欠陥）"},
#  "処理": ["地の色を緑系にした基準の画面を作る", "右下の区画を地と同じ色で塗る"],
#  "引数": {},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "区画と地面に境目が無く、区画の輪郭が見えない"}
def make_bad_same_colour_plot():
    ground = (120, 160, 90)
    img = make_layout(bg=ground)
    ImageDraw.Draw(img).rectangle([150, 128, 300, 150], fill=ground)
    return img


# {"責務": {"make_bad_overlap_text": "二つの本文を同じ位置に重ねた画像を作る（既存の 4 種類とは別の欠陥）"},
#  "処理": ["make_layout で基準の画面を作る", "本文を消す", "二行の文字を二px ずらして同じ位置に描く"],
#  "引数": {},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "文字が重なって読めなくなる"}
def make_bad_overlap_text():
    img = _erase_body(make_layout())
    draw = ImageDraw.Draw(img)
    draw.text((30, 80), "Population 1234", fill=(20, 20, 20))
    draw.text((32, 82), "Gold 500 Wood 80", fill=(20, 20, 20))
    return img


# {"責務": {"make_bad_huge_text": "本文の文字を二倍に拡大した画像を作る（既存の 4 種類とは別の欠陥）"},
#  "処理": ["make_layout で基準の画面を作る", "本文を消す", "二倍に拡大した文字をカードの位置へ貼る"],
#  "引数": {},
#  "戻り値": {"image": "320x200 の RGB 画像"},
#  "補足": "拡大した文字はカードの中に収まるが、本文の文字として大きすぎる（はみ出しは起きない）"}
def make_bad_huge_text():
    img = _erase_body(make_layout())
    block = _text_block("Population 1234", (20, 20, 20), (200, 220, 240), 2, Image.NEAREST)
    img.paste(block, (30, 66))
    return img


# {"責務": {"_good_case": "良い画像を作る関数を、既定値の差し替えで返す"},
#  "処理": ["make_layout に引数を渡す関数を返す"],
#  "引数": {"kwargs": "make_layout に渡す色と位置の指定"},
#  "戻り値": {"build": "引数なしで画像を作る関数"}}
def _good_case(**kwargs):
    return lambda: make_layout(**kwargs)


# 追加の校正画像。各要素は (期待する合否, 画像を作る関数)。
# 良い画像は色・位置・背景だけを変え、欠陥を入れない。悪い画像は既存の 4 種類と別の欠陥を一つずつ入れる。
EXTRA_CASES = {
    "good_05": (True, _good_case(bg=(225, 232, 240), header=(90, 50, 120), card=(255, 255, 255), text=(15, 15, 15), body_x=25)),
    "good_06": (True, _good_case(bg=(15, 30, 20), header=(180, 140, 40), card=(235, 230, 215), text=(20, 20, 20))),
    "good_07": (True, _good_case(bg=(240, 225, 200), header=(20, 100, 100), card=(255, 255, 255), text=(40, 40, 40))),
    "good_08": (True, _good_case(bg=(225, 225, 225), header=(130, 20, 30), card=(250, 246, 210), text=(25, 25, 25), body_x=35)),
    "good_09": (True, _good_case(bg=(60, 90, 140), header=(20, 35, 70), card=(230, 240, 250), text=(10, 10, 20), footer_x=60, button_size=(110, 26))),
    "good_10": (True, _good_case(bg=(250, 250, 250), header=(30, 60, 120), card=(220, 235, 250), text=(20, 20, 20), button_size=(100, 28), body_x=28)),
    "bad_05_tiny_text": (False, make_bad_tiny_text),
    "bad_06_buried_button": (False, make_bad_buried_button),
    "bad_07_top_overflow": (False, make_bad_top_overflow),
    "bad_08_same_colour_plot": (False, make_bad_same_colour_plot),
    "bad_09_overlap_text": (False, make_bad_overlap_text),
    "bad_10_huge_text": (False, make_bad_huge_text),
}


# {"責務": {"observe_extra_cases": "追加の校正画像の点数を求め、期待と合否を並べた行を返す（試験の合否には使わない）"},
#  "処理": ["各画像を folder に PNG で保存する", "judge.judge_image で点数と検査の種類を求める", "期待と合否を行にまとめる"],
#  "引数": {"folder": "PNG を置く一時フォルダのパス"},
#  "戻り値": {"rows": "画像名・点数・合否・期待・検査の種類を持つ辞書のリスト"},
#  "副作用": {"一時ファイル": "folder に PNG を画像の数だけ書く"}}
def observe_extra_cases(folder):
    rows = []
    for name, (expected_pass, build) in EXTRA_CASES.items():
        path = os.path.join(folder, name + ".png")
        build().save(path)
        result = judge.judge_image(path)
        rows.append({
            "name": name,
            "score": result["score"],
            "passed": result["passed"],
            "expected": expected_pass,
            "kinds": [r["検査"] for r in result["reasons"]],
        })
    return rows


# {"責務": {"format_observation_table": "観測の行を Markdown の表にする"},
#  "処理": ["見出しと区切り行を作る", "各行を 画像名・点数・合否・期待・一致・検査の種類 の列に入れる"],
#  "引数": {"rows": "observe_extra_cases の戻り値"},
#  "戻り値": {"table": "Markdown の表の文字列"}}
def format_observation_table(rows):
    lines = ["| 画像 | 点数 | 合否 | 期待 | 一致 | 検査の種類 |", "| --- | --- | --- | --- | --- | --- |"]
    for row in rows:
        verdict = "合格" if row["passed"] else "不合格"
        expected = "合格" if row["expected"] else "不合格"
        match = "はい" if row["passed"] == row["expected"] else "いいえ"
        kinds = "、".join(row["kinds"]) or "なし"
        lines.append(f"| {row['name']} | {row['score']} | {verdict} | {expected} | {match} | {kinds} |")
    return "\n".join(lines)


class ExtraObservationTest(unittest.TestCase):
    """追加の校正画像を観測する。点数が期待と一致するかは判定せず、点数の形だけを確かめる。"""

    # {"責務": {"test_extra_cases_are_scored": "追加の画像すべてに 0〜100 の整数の点数が付くことを確かめる"},
    #  "処理": ["一時フォルダに追加の画像を書いて観測する", "件数が 12 件であることを確かめる", "各点数が 0〜100 の整数であることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "補足": "期待との不一致は失敗にしない。不一致は報告の表で示す"}
    def test_extra_cases_are_scored(self):
        with tempfile.TemporaryDirectory() as tmp:
            rows = observe_extra_cases(tmp)
        self.assertEqual(len(rows), 12)
        for row in rows:
            self.assertIsInstance(row["score"], int, row["name"])
            self.assertTrue(0 <= row["score"] <= 100, row["name"])


if __name__ == "__main__":
    unittest.main()
