# design_checks の四つの検査を、合成した PNG と状態で確かめる（画面を使わない）
import json
import os
import subprocess
import sys
import tempfile
import unittest
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import design_checks as dc

HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, "design_checks.py")


def solid_image(size: tuple, color: tuple) -> Image.Image:
    """
    責務: 一色で塗った RGB の画像を作る。
    処理: 指定の大きさと色で画像を生成する。
    引数: size（幅, 高さ）、color（RGB の組）。
    戻り値: RGB の画像。
    副作用: なし。
    エラー: なし。
    補足: 背景だけの画像として使う。
    """
    return Image.new("RGB", size, color)


def text_element(name: str, x: int, y: int, width: int, height: int) -> dict:
    """
    責務: role が text の要素の辞書を作る。
    処理: 引数を辞書の項目に詰める。
    引数: name（名前）、x・y（左上）、width・height（大きさ）。
    戻り値: 要素の辞書。
    副作用: なし。
    エラー: なし。
    補足: テストの状態 JSON の要素として使う。
    """
    return {"role": "text", "name": name, "x": x, "y": y, "width": width, "height": height}


class ContrastTest(unittest.TestCase):
    """
    責務: 文字のコントラストの検査を確かめる。
    処理: 白地に黒文字（合格）と、灰色地に近い灰色の文字（違反）の画像で判定する。
    引数: なし。
    戻り値: なし。
    副作用: なし。
    エラー: なし。
    補足: 合格の例と違反の例を一つずつ置く。
    """

    def test_pass_black_on_white(self):
        """
        責務: 黒文字が白地にあるとき、コントラストの違反が無いことを確かめる。
        処理: 白い画像の中に黒い矩形を描き、その矩形の要素を検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 対比は 21:1 になる。
        """
        image = solid_image((100, 40), (255, 255, 255))
        ImageDraw.Draw(image).rectangle([10, 10, 40, 20], fill=(0, 0, 0))
        elements = [text_element("ok", 5, 5, 60, 30)]
        self.assertEqual(dc.check_text_contrast(image, elements), [])

    def test_fail_gray_on_gray(self):
        """
        責務: 灰色の地に近い灰色の文字があるとき、コントラストの違反になることを確かめる。
        処理: #777777 の地に #666666 の矩形を描き、要素を検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 対比は約 1.3:1 で、下限 4.5 を下回る。
        """
        image = solid_image((100, 40), (0x77, 0x77, 0x77))
        ImageDraw.Draw(image).rectangle([10, 10, 40, 20], fill=(0x66, 0x66, 0x66))
        elements = [text_element("low", 5, 5, 60, 30)]
        violations = dc.check_text_contrast(image, elements)
        self.assertEqual(len(violations), 1)
        self.assertIn("コントラスト不足", violations[0])


class OverlapTest(unittest.TestCase):
    """
    責務: 文字要素の重なりの検査を確かめる。
    処理: 重なる二つの文字（違反）と、辺が接するだけの二つの文字（合格）で判定する。
    引数: なし。
    戻り値: なし。
    副作用: なし。
    エラー: なし。
    補足: 辺が接しているだけは重なりと見なさない。
    """

    def test_pass_touching_edges(self):
        """
        責務: 辺が接しているだけの文字が、重なりの違反にならないことを確かめる。
        処理: 横に隣り合う二つの矩形（右辺と左辺が同じ x）を検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 交差の幅が 0 になる。
        """
        elements = [text_element("a", 0, 0, 10, 10), text_element("b", 10, 0, 10, 10)]
        self.assertEqual(dc.check_text_overlap(elements), [])

    def test_fail_overlapping(self):
        """
        責務: 面積の交差がある文字同士が、違反になることを確かめる。
        処理: 五px 重なる二つの矩形を検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 違反は組ごとに一行になる。
        """
        elements = [text_element("a", 0, 0, 10, 10), text_element("b", 5, 5, 10, 10)]
        violations = dc.check_text_overlap(elements)
        self.assertEqual(len(violations), 1)
        self.assertIn("文字の重なり", violations[0])


class BoundsTest(unittest.TestCase):
    """
    責務: 画面からのはみ出しの検査を確かめる。
    処理: 画面の中に収まる要素（合格）と、右へ出る要素（違反）で判定する。
    引数: なし。
    戻り値: なし。
    副作用: なし。
    エラー: なし。
    補足: 画面は 100x50 とする。
    """

    def test_pass_inside(self):
        """
        責務: 画面の中に収まる要素が違反にならないことを確かめる。
        処理: 右下の辺が画面の幅・高さにちょうど一致する要素を検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 境界ちょうどは外へ出ていないと見なす。
        """
        elements = [text_element("in", 90, 40, 10, 10)]
        self.assertEqual(dc.check_bounds(elements, (100, 50)), [])

    def test_fail_outside(self):
        """
        責務: 右へ画面の外に出た要素が違反になることを確かめる。
        処理: x が 95 で幅 10 の要素（右端が 105）を検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 画面の幅 100 を超えるため違反になる。
        """
        elements = [text_element("out", 95, 10, 10, 10)]
        violations = dc.check_bounds(elements, (100, 50))
        self.assertEqual(len(violations), 1)
        self.assertIn("はみ出し", violations[0])


class MinTextHeightTest(unittest.TestCase):
    """
    責務: 文字の最小の高さの検査を確かめる。
    処理: 高さ 12 の文字（合格）と高さ 10 の文字（違反）を、既定値と任意の下限で判定する。
    引数: なし。
    戻り値: なし。
    副作用: なし。
    エラー: なし。
    補足: 下限ちょうどは違反にしない。
    """

    def test_pass_at_minimum(self):
        """
        責務: 高さが下限ちょうどの文字が違反にならないことを確かめる。
        処理: 高さ 12 の text 要素を既定値（12）で検査する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: 未満だけを違反とする。
        """
        elements = [text_element("ok", 0, 0, 50, 12)]
        self.assertEqual(dc.check_min_text_height(elements), [])

    def test_fail_small_and_custom_minimum(self):
        """
        責務: 高さが下限未満の文字が違反になり、下限は引数で変えられることを確かめる。
        処理: 高さ 10 の要素を既定値で違反にし、下限 8 では違反にならないことを見る。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: role が text 以外の要素は対象にしない。
        """
        elements = [text_element("small", 0, 0, 50, 10), {"role": "button", "name": "b", "x": 0, "y": 0, "width": 5, "height": 5}]
        violations = dc.check_min_text_height(elements)
        self.assertEqual(len(violations), 1)
        self.assertIn("文字が小さい", violations[0])
        self.assertEqual(dc.check_min_text_height(elements, min_height=8), [])


class MainTest(unittest.TestCase):
    """
    責務: コマンドラインの終了コードと出力を、一時ファイルで確かめる。
    処理: 合格の画面と違反の状態をそれぞれ一時ファイルに書き、スクリプトを実行する。
    引数: なし。
    戻り値: なし。
    副作用: 一時ディレクトリを作って、終了時に消す。
    エラー: なし。
    補足: 外部のホストには接続しない。
    """

    def run_script(self, png_path: str, state: dict) -> subprocess.CompletedProcess:
        """
        責務: 状態を一時 JSON に書き、design_checks.py を実行する。
        処理: 状態を JSON にして、--png と --state を渡して実行し、結果を返す。
        引数: png_path（画像のパス）、state（状態の辞書）。
        戻り値: subprocess の結果（終了コードと標準出力を含む）。
        副作用: 呼び出し元の一時ディレクトリに JSON を書く。
        エラー: 実行に失敗しても例外にせず、結果の終了コードで判断する。
        補足: 状態の JSON は png と同じ一時ディレクトリに置く。
        """
        state_path = os.path.join(os.path.dirname(png_path), "state.json")
        with open(state_path, "w", encoding="utf-8") as f:
            json.dump(state, f, ensure_ascii=False)
        return subprocess.run(
            [sys.executable, SCRIPT, "--png", png_path, "--state", state_path],
            capture_output=True, text=True, encoding="utf-8",
        )

    def test_exit_codes(self):
        """
        責務: 違反が無いときは 0、あるときは 1 で終わり、違反を一行ずつ出すことを確かめる。
        処理: 白地の画面に収まる文字で 0 を、画面の外へ出る文字で 1 を確かめる。
        引数: なし。戻り値: なし。副作用: 一時ディレクトリを作る。エラー: なし。
        補足: 違反の行数も見る。
        """
        with tempfile.TemporaryDirectory() as tmp:
            png = os.path.join(tmp, "screen.png")
            image = solid_image((100, 50), (255, 255, 255))
            ImageDraw.Draw(image).rectangle([5, 5, 30, 12], fill=(0, 0, 0))
            image.save(png)
            ok = self.run_script(png, {"elements": [text_element("ok", 0, 0, 50, 20)]})
            self.assertEqual(ok.returncode, 0, ok.stdout + ok.stderr)
            self.assertEqual(ok.stdout, "")
            # 左へ出る要素を、描いた文字の上に重ねる（コントラストの違反を混ぜないため）
            bad = self.run_script(png, {"elements": [text_element("out", -5, 0, 20, 20)]})
            self.assertEqual(bad.returncode, 1, bad.stdout + bad.stderr)
            self.assertEqual(len(bad.stdout.strip().splitlines()), 1)

    def test_usage_error(self):
        """
        責務: 引数が足りないとき、終了コード 2 を返すことを確かめる。
        処理: --png だけを渡して実行する。
        引数: なし。戻り値: なし。副作用: なし。エラー: なし。
        補足: argparse の既定の 2 をそのまま使う。
        """
        result = subprocess.run([sys.executable, SCRIPT, "--png", "x.png"], capture_output=True, text=True)
        self.assertEqual(result.returncode, 2)


if __name__ == "__main__":
    unittest.main()
