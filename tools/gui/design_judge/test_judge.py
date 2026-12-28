"""計算判定器（judge.py）と校正セット（calibration）を確かめる試験。

鍵も学習済みモデルも使わず、校正セットの良い 4 枚が合格し、悪い 8 枚が不合格になることを確かめる。
"""

import glob
import json
import os
import subprocess
import sys
import tempfile
import unittest

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import judge  # noqa: E402
import make_set  # noqa: E402
import test_calibration as tc  # noqa: E402

CALIBRATION = os.path.join(HERE, "calibration")
GOOD = sorted(glob.glob(os.path.join(CALIBRATION, "good_*.png")))
BAD = sorted(glob.glob(os.path.join(CALIBRATION, "bad_*.png")))
BASELINE = os.path.join(HERE, "..", "baseline", "screen.png")
CAPTURES = os.path.join(HERE, "..", "out")


# {"責務": {"score_of": "校正画像一枚の判定結果を返す（同じ画像は一度だけ計算する）"},
#  "処理": ["キャッシュに無ければ judge_image を呼ぶ", "結果をキャッシュに入れて返す"],
#  "引数": {"path": "校正画像のパス"},
#  "戻り値": {"result": "judge_image の結果の辞書"}}
_CACHE = {}


def score_of(path):
    if path not in _CACHE:
        _CACHE[path] = judge.judge_image(path)
    return _CACHE[path]


class CalibrationSetTest(unittest.TestCase):
    """校正セットの枚数と、良い画像・悪い画像の判定を確かめる。"""

    # {"責務": {"test_set_counts": "校正セットが良い 4 枚と悪い 8 枚であることを確かめる"},
    #  "処理": ["calibration の良い画像の数を数える", "悪い画像の数を数える"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "枚数が 4 と 8 でない"}}
    def test_set_counts(self):
        self.assertEqual(len(GOOD), 4)
        self.assertEqual(len(BAD), 8)

    # {"責務": {"test_good_pass": "良い 4 枚が閾値以上で合格することを確かめる"},
    #  "処理": ["良い画像の一枚ずつを判定する", "点数が閾値以上で、合格になることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "良い画像が不合格になった"}}
    def test_good_pass(self):
        for path in GOOD:
            with self.subTest(image=os.path.basename(path)):
                result = score_of(path)
                self.assertTrue(result["passed"], result)
                self.assertGreaterEqual(result["score"], judge.PASS_THRESHOLD)

    # {"責務": {"test_bad_fail": "悪い 8 枚が閾値未満で不合格になることを確かめる"},
    #  "処理": ["悪い画像の一枚ずつを判定する", "点数が閾値未満で、不合格になることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "悪い画像が合格になった"}}
    def test_bad_fail(self):
        for path in BAD:
            with self.subTest(image=os.path.basename(path)):
                result = score_of(path)
                self.assertFalse(result["passed"], result)
                self.assertLess(result["score"], judge.PASS_THRESHOLD)

    # {"責務": {"test_reasons_name_the_defect": "悪い画像の減点の理由が、欠陥の種類と合っていることを確かめる"},
    #  "処理": ["文字の欠陥と余白の欠陥と色差の欠陥と単調の欠陥の画像を判定する", "それぞれの理由に対応する検査名が含まれることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "理由と欠陥の種類が合わない"}}
    def test_reasons_name_the_defect(self):
        expected = {
            "bad_contrast_01": "文字のコントラスト",
            "bad_margin_01": "画面端の余白",
            "bad_plot_01": "区画と地面の色差",
            "bad_monotone_01": "色数の少なさ",
        }
        for name, check in expected.items():
            with self.subTest(image=name):
                reasons = [r["検査"] for r in score_of(os.path.join(CALIBRATION, name + ".png"))["reasons"]]
                self.assertIn(check, reasons)

    # {"責務": {"test_make_set_is_reproducible": "校正セットを作り直すと、同じバイト列の PNG になることを確かめる"},
    #  "処理": ["一時フォルダへ校正セットを作る", "保存済みの画像と一枚ずつバイト列を比べる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "副作用": {"一時フォルダ": "一時フォルダに 12 枚の PNG を書く（試験の後に消える）"},
    #  "エラー": {"AssertionError": "作り直した画像が保存済みと一致しない"}}
    def test_make_set_is_reproducible(self):
        with tempfile.TemporaryDirectory() as tmp:
            for path in make_set.make_calibration(out_dir=tmp):
                name = os.path.basename(path)
                with self.subTest(image=name):
                    with Image.open(path) as a, Image.open(os.path.join(CALIBRATION, name)) as b:
                        self.assertEqual(a.convert("RGBA").tobytes(), b.convert("RGBA").tobytes())


# {"責務": {"capture_cases": "git に含まれる画像だけで、合否の期待を組にして返す。基準画面は合格の期待、校正セットは名前の接頭辞で決める（bad_ は不合格、good_ は合格）"},
#  "処理": ["基準画面を合格の期待で入れる", "校正セットの bad_ 画像を不合格の期待で入れる", "校正セットの good_ 画像を合格の期待で入れる"],
#  "引数": {},
#  "戻り値": {"cases": "(パス, 合格か) の組のリスト"}}
def capture_cases():
    cases = [(BASELINE, True)]
    for path in BAD:
        cases.append((path, False))
    for path in GOOD:
        cases.append((path, True))
    return cases


class CaptureJudgeTest(unittest.TestCase):
    """git に含まれる画像（基準画面と校正セット）で、良い画像が合格し、悪い画像が不合格になることを確かめる。"""

    # {"責務": {"test_captures_pass_and_fail": "基準画面と校正セットの合否が、名前から決めた期待どおりになることを確かめる"},
    #  "処理": ["capture_cases の組を一つずつ判定する", "合否が期待と一致することを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "撮影の合否が期待と違う"}}
    def test_captures_pass_and_fail(self):
        for path, expected in capture_cases():
            with self.subTest(image=os.path.relpath(path, HERE)):
                self.assertEqual(score_of(path)["passed"], expected, score_of(path))


class ScoringTest(unittest.TestCase):
    """計算の部分（コントラスト比と減点の形）を確かめる。"""

    # {"責務": {"test_contrast_formula": "WCAG のコントラスト比の式が既知の値と一致することを確かめる"},
    #  "処理": ["白と黒の比が 21 になることを確かめる", "同じ色の比が 1 になることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "式の値が既知の値と一致しない"}}
    def test_contrast_formula(self):
        self.assertAlmostEqual(judge.contrast_ratio((255, 255, 255), (0, 0, 0)), 21.0, places=6)
        self.assertAlmostEqual(judge.contrast_ratio((40, 40, 40), (40, 40, 40)), 1.0, places=6)

    # {"責務": {"test_close_pair_listed": "単色で隣り合う、輝度差の小さい二色の組が一覧に入ることを確かめる"},
    #  "処理": ["左右で色の違う（輝度差 1 程度の）単色の画像を作る", "タイルの最頻色から similar_region_edges を呼ぶ", "組が一件で、二色の #rrggbb と輝度差が入ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "組の数、二色の値、輝度差のいずれかが期待と違う"}}
    def test_close_pair_listed(self):
        img = Image.new("RGB", (48, 24), (100, 100, 100))
        img.paste((104, 100, 100), (24, 0, 48, 24))
        modes, tw = judge.tile_modes(img)
        th = len(modes) // tw
        pairs = judge.similar_region_edges(modes, tw, th)
        self.assertEqual(len(pairs), 1, pairs)
        self.assertEqual(pairs[0]["a"], "#646464")
        self.assertEqual(pairs[0]["b"], "#686464")
        self.assertAlmostEqual(pairs[0]["差"], 1.2, places=1)

    # {"責務": {"test_cli_exit_codes": "終了コードが合格で 0、不合格で 1、使い方の誤りで 2 になることを確かめる"},
    #  "処理": ["良い画像を CLI に渡し、0 を確かめる", "悪い画像を渡し、1 を確かめる", "引数無しで 2 を確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "終了コードが期待と違う"}}
    def test_cli_exit_codes(self):
        script = os.path.join(HERE, "judge.py")
        good = subprocess.run([sys.executable, "-I", "-X", "utf8", script, GOOD[0]], capture_output=True, text=True, encoding="utf-8")
        bad = subprocess.run([sys.executable, "-I", "-X", "utf8", script, BAD[0]], capture_output=True, text=True, encoding="utf-8")
        usage = subprocess.run([sys.executable, "-I", "-X", "utf8", script], capture_output=True, text=True, encoding="utf-8")
        self.assertEqual(good.returncode, 0, good.stderr)
        self.assertEqual(bad.returncode, 1, bad.stderr)
        self.assertEqual(usage.returncode, 2)

    # {"責務": {"test_markdown_output": "--format markdown が点数・合否・閾値と減点の表を出し、既定の出力は JSON のままであることを確かめる"},
    #  "処理": ["良い画像を --format markdown で CLI に渡し、閾値と合格の行を確かめる", "文字の欠陥の画像を渡し、検査・減点・理由の表の見出しと不合格の行を確かめる", "形式を付けない時の出力が JSON の一行として読めることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "副作用": {"標準出力": "CLI の出力を受け取って比べる（画面には出さない）"},
    #  "エラー": {"AssertionError": "Markdown の表の内容、終了コード、既定の JSON の形が期待と違う"}}
    def test_markdown_output(self):
        script = os.path.join(HERE, "judge.py")
        bad_path = os.path.join(CALIBRATION, "bad_contrast_01.png")
        good = subprocess.run([sys.executable, "-I", "-X", "utf8", script, "--format", "markdown", GOOD[0]], capture_output=True, text=True, encoding="utf-8")
        bad = subprocess.run([sys.executable, "-I", "-X", "utf8", script, "--format", "markdown", bad_path], capture_output=True, text=True, encoding="utf-8")
        default = subprocess.run([sys.executable, "-I", "-X", "utf8", script, GOOD[0]], capture_output=True, text=True, encoding="utf-8")
        self.assertEqual(good.returncode, 0, good.stderr)
        self.assertIn("| 合否 | 合格 |", good.stdout)
        self.assertIn(f"| 閾値 | {judge.PASS_THRESHOLD} |", good.stdout)
        self.assertEqual(bad.returncode, 1, bad.stderr)
        self.assertIn("| 合否 | 不合格 |", bad.stdout)
        self.assertIn("| 検査 | 減点 | 理由 |", bad.stdout)
        self.assertIn("| 文字のコントラスト |", bad.stdout)
        self.assertEqual(default.returncode, 0, default.stderr)
        self.assertTrue(json.loads(default.stdout)["passed"])


class TinyTextTest(unittest.TestCase):
    """読めない大きさの文字（高さが TEXT_MIN_HEIGHT 未満）の検査を確かめる。"""

    # {"責務": {"test_bad_05_tiny_text_is_penalised": "本文を縮めた画像（bad_05）が「文字の大きさ」で減点され、不合格になることを確かめる"},
    #  "処理": ["縮めた文字の画像を一時ファイルに保存する", "judge_image で判定する", "文字の大きさの減点が 20 点、点数が閾値未満になることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "副作用": {"一時ファイル": "一時フォルダに PNG を一つ書く（TemporaryDirectory で消える）"},
    #  "エラー": {"AssertionError": "減点の検査が無い、減点の値が違う、または点数が閾値以上になった"}}
    def test_bad_05_tiny_text_is_penalised(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "bad_05.png")
            tc.make_bad_tiny_text().save(path)
            result = judge.judge_image(path)
        tiny = [r for r in result["reasons"] if r["検査"] == "文字の大きさ"]
        self.assertEqual(len(tiny), 1, result["reasons"])
        self.assertEqual(tiny[0]["減点"], 2 * judge.TINY_TEXT_POINTS)
        self.assertLess(result["score"], judge.PASS_THRESHOLD)

    # {"責務": {"test_good_images_have_no_tiny_text": "良い画像（校正セットと 320x200 の既定の画面）に「文字の大きさ」の減点が無いことを確かめる"},
    #  "処理": ["校正セットの良い画像の判定結果で、文字の大きさの検査が無いことを確かめる", "良い画像の既定の画面を一時ファイルに保存して判定し、同じく無いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "副作用": {"一時ファイル": "一時フォルダに PNG を書く（TemporaryDirectory で消える）"},
    #  "エラー": {"AssertionError": "良い画像に文字の大きさの減点が付いた"}}
    def test_good_images_have_no_tiny_text(self):
        for path in GOOD:
            with self.subTest(image=os.path.basename(path)):
                kinds = [r["検査"] for r in score_of(path)["reasons"]]
                self.assertNotIn("文字の大きさ", kinds)
        with tempfile.TemporaryDirectory() as tmp:
            for name, kwargs in tc.GOOD_CASES.items():
                path = os.path.join(tmp, name + ".png")
                tc.make_layout(**kwargs).save(path)
                with self.subTest(image=name):
                    kinds = [r["検査"] for r in judge.judge_image(path)["reasons"]]
                    self.assertNotIn("文字の大きさ", kinds)

    # {"責務": {"test_solid_bar_is_not_text": "高さが低い実線の帯（充填率が 1 に近い）は、読めない文字として数えないことを確かめる"},
    #  "処理": ["白地に高さ 2 px の黒い帯を描く", "主の候補のマスクを作り、tiny_text_boxes を呼ぶ", "箱が無いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "実線の帯が文字として数えられた"}}
    def test_solid_bar_is_not_text(self):
        img = Image.new("RGB", (100, 60), (255, 255, 255))
        img.paste((0, 0, 0), (10, 20, 60, 22))
        modes, tw = judge.tile_modes(img)
        ink = judge.ink_mask(img, modes, tw)
        self.assertEqual(judge.tiny_text_boxes(ink, 100, 60), [])

    # {"責務": {"test_tiny_text_boxes_found": "縮めた文字の二行が、それぞれ一つの箱として見つかることを確かめる"},
    #  "処理": ["bad_05 の画像を作る", "主の候補のマスクを作り、tiny_text_boxes を呼ぶ", "箱が二つで、高さが TEXT_MIN_HEIGHT 未満であることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "箱の数や高さが期待と違う"}}
    def test_tiny_text_boxes_found(self):
        img = tc.make_bad_tiny_text().convert("RGB")
        modes, tw = judge.tile_modes(img)
        ink = judge.ink_mask(img, modes, tw)
        boxes = judge.tiny_text_boxes(ink, img.width, img.height)
        self.assertEqual(len(boxes), 2, boxes)
        for x0, y0, x1, y1 in boxes:
            self.assertLess(y1 - y0, judge.TEXT_MIN_HEIGHT)


class SameColourPlotTest(unittest.TestCase):
    """区画が地面と同色の画面（bad_08）は、画素だけでは判定器が見分けられないことを確かめる。"""

    # {"責務": {"test_same_colour_plot_equals_ground_only_screen": "bad_08 の画像が、区画の無い地面だけの画面と画素で一致することを確かめる"},
    #  "処理": ["bad_08 の画像を作る", "同じ地の色で区画を描かない画面を作る", "二つの画像の差分が無いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "二つの画像に差があった（区画の見分けが画素で可能になった、または作り方が変わった）"},
    #  "補足": "画素が一致するなら、どの検査も両者を区別できない。減点を増やすには、区画の位置の情報（基準の画面など）を判定器に渡す必要がある"}
    def test_same_colour_plot_equals_ground_only_screen(self):
        from PIL import ImageChops
        plot = tc.make_bad_same_colour_plot().convert("RGB")
        ground_only = tc.make_layout(bg=(120, 160, 90)).convert("RGB")
        self.assertIsNone(ImageChops.difference(plot, ground_only).getbbox())


# 校正画面の本文カードの矩形（make_layout が描く位置。画素座標 x, y, w, h）。
CARD_LAYOUT = {"plots": [{"x": 20, "y": 55, "w": 281, "h": 71}]}
# bad_08 の区画の矩形（test_calibration の make_bad_same_colour_plot が塗る範囲と同じ）。
BAD_08_LAYOUT = {"plots": [{"x": 150, "y": 128, "w": 151, "h": 23}]}


class LayoutPlotTest(unittest.TestCase):
    """layout を渡した時の区画と地面の同色の検査と、layout が無い時の点数の不変を確かめる。"""

    # {"責務": {"test_no_layout_scores_unchanged": "layout を渡さない時の点数が、変更前の記録と同じで、layout=None と省略が同じ結果になることを確かめる"},
    #  "処理": ["校正の代表画像（bad_08, bad_06, bad_contrast_01）を省略形と layout=None で判定する", "両者の結果が同じことを確かめる", "変更前に記録した点数（100, 94, 30）と一致することを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "layout 無しの点数や理由が変更前と違う"}}
    def test_no_layout_scores_unchanged(self):
        # 変更前に記録した点数（bad_08 は 100、bad_06 は 94、bad_contrast_01 は 30、bad_plot_01 は 70）。
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "bad_08.png")
            tc.make_bad_same_colour_plot().save(path)
            self.assertEqual(judge.judge_image(path), judge.judge_image(path, layout=None))
            self.assertEqual(judge.judge_image(path)["score"], 100)
        with tempfile.TemporaryDirectory() as tmp:
            buried = os.path.join(tmp, "bad_06.png")
            tc.make_bad_buried_button().save(buried)
            for path, score in [(buried, 94), (os.path.join(CALIBRATION, "bad_contrast_01.png"), 30), (os.path.join(CALIBRATION, "bad_plot_01.png"), 70)]:
                with self.subTest(image=os.path.basename(path)):
                    self.assertEqual(judge.judge_image(path)["score"], score)
                    self.assertEqual(judge.judge_image(path), judge.judge_image(path, layout=None))

    # {"責務": {"test_bad_08_penalised_with_layout": "bad_08 の区画を layout で渡すと「区画と地面の同色」で減点され、不合格になることを確かめる"},
    #  "処理": ["bad_08 の画像を一時ファイルに保存する", "BAD_08_LAYOUT を渡して判定する", "同色の検査が 20 点、点数が閾値未満になることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "副作用": {"一時ファイル": "一時フォルダに PNG を一つ書く（TemporaryDirectory で消える）"},
    #  "エラー": {"AssertionError": "減点が無い、減点の値が違う、または点数が閾値以上になった"}}
    def test_bad_08_penalised_with_layout(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "bad_08.png")
            tc.make_bad_same_colour_plot().save(path)
            result = judge.judge_image(path, layout=BAD_08_LAYOUT)
        same = [r for r in result["reasons"] if r["検査"] == "区画と地面の同色"]
        self.assertEqual(len(same), 1, result["reasons"])
        self.assertEqual(same[0]["減点"], judge.PLOT_SAME_POINTS)
        self.assertEqual(result["score"], 100 - judge.PLOT_SAME_POINTS)
        self.assertFalse(result["passed"])

    # {"責務": {"test_good_images_not_penalised_with_layout": "良い 10 枚（生成の校正画像）に、本文カードの矩形を layout で渡しても同色の減点が付かないことを確かめる"},
    #  "処理": ["GOOD_CASES と EXTRA_CASES の良い画像を一時ファイルに保存する", "CARD_LAYOUT を渡して判定する", "「区画と地面の同色」の理由が無いことを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "副作用": {"一時ファイル": "一時フォルダに PNG を 10 枚書く（TemporaryDirectory で消える）"},
    #  "エラー": {"AssertionError": "良い画像に区画と地面の同色の減点が付いた"}}
    def test_good_images_not_penalised_with_layout(self):
        goods = {name: (lambda kw=kw: tc.make_layout(**kw)) for name, kw in tc.GOOD_CASES.items()}
        goods.update({name: fn for name, (ok, fn) in tc.EXTRA_CASES.items() if ok})
        self.assertEqual(len(goods), 10)
        with tempfile.TemporaryDirectory() as tmp:
            for name, make in sorted(goods.items()):
                path = os.path.join(tmp, name + ".png")
                make().save(path)
                with self.subTest(image=name):
                    kinds = [r["検査"] for r in judge.judge_image(path, layout=CARD_LAYOUT)["reasons"]]
                    self.assertNotIn("区画と地面の同色", kinds)


if __name__ == "__main__":
    unittest.main()
