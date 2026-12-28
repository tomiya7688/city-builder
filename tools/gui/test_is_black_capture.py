"""is_black_capture.py の試験。黒い画像と明るい画像で、判定と終了コードを確かめる。"""

import os
import subprocess
import sys
import tempfile
import unittest

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import is_black_capture  # noqa: E402

SCRIPT = os.path.join(HERE, "is_black_capture.py")


class IsBlackCaptureTest(unittest.TestCase):
    """黒い画像・明るい画像・壊れたファイルで判定を確かめる試験。"""

    def setUp(self):
        """試験用の一時フォルダを作る。

        責務: 各試験の画像を置く場所を用意する。
        副作用: 一時フォルダを作成し、後片付けを登録する。
        """
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = self._tmp.name
        self.addCleanup(self._tmp.cleanup)

    def _save(self, name, color):
        """単色の画像を一時フォルダに保存し、そのパスを返す。

        責務: 判定に使う単色の PNG を作る。
        引数:
          name: 保存するファイル名。
          color: 画素の色（RGB のタプル）。
        戻り値: 保存した画像のパス（str）。
        副作用: 一時フォルダに PNG を書く。
        """
        path = os.path.join(self.dir, name)
        Image.new("RGB", (64, 48), color).save(path)
        return path

    def test_black_image_is_black(self):
        """真っ黒な画像は黒い撮影と判定され、平均輝度は 0 に近い。"""
        path = self._save("black.png", (0, 0, 0))
        self.assertTrue(is_black_capture.is_black(path))
        self.assertLess(is_black_capture.mean_luminance(path), 0.5)

    def test_bright_image_is_not_black(self):
        """明るい画像は黒い撮影ではないと判定される。"""
        path = self._save("white.png", (255, 255, 255))
        self.assertFalse(is_black_capture.is_black(path))
        self.assertGreater(is_black_capture.mean_luminance(path), 200.0)

    def test_threshold_is_respected(self):
        """閾値を変えると同じ画像の判定が変わる（閾値は引数で渡せる）。"""
        path = self._save("gray.png", (20, 20, 20))
        self.assertFalse(is_black_capture.is_black(path, threshold=2.0))
        self.assertTrue(is_black_capture.is_black(path, threshold=50.0))

    def test_cli_exit_code_black_is_1(self):
        """CLI は黒い画像に対して終了コード 1 を返す。"""
        path = self._save("black_cli.png", (0, 0, 0))
        result = subprocess.run([sys.executable, SCRIPT, path], capture_output=True, text=True)
        self.assertEqual(result.returncode, 1, result.stdout + result.stderr)

    def test_cli_exit_code_bright_is_0(self):
        """CLI は明るい画像に対して終了コード 0 を返す。"""
        path = self._save("bright_cli.png", (200, 200, 200))
        result = subprocess.run([sys.executable, SCRIPT, path], capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_cli_missing_file_is_2(self):
        """存在しないファイルは判定できないので終了コード 2 を返す。"""
        missing = os.path.join(self.dir, "missing.png")
        result = subprocess.run([sys.executable, SCRIPT, missing], capture_output=True, text=True)
        self.assertEqual(result.returncode, 2, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
