"""校正セットの作成（make_set.py）の試験。

format_set_table が、画像の一覧を Markdown の表にすることを確かめる。
表の見出し行・区切り行・画像ごとの行の数と内容を見る。
"""

import os
import shutil
import sys
import tempfile
import unittest

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import make_set  # noqa: E402

HEADER = "| ファイル | サイズ | 想定の合否 |"
SEPARATOR = "| --- | --- | --- |"


# {"責務": {"TestFormatSetTable": "format_set_table の表の行数・見出し行・各行の内容を確かめる試験の集まり"},
#  "処理": ["一時フォルダに大きさの違う PNG を 4 枚作る", "表の行数と見出し行を確かめる", "各行の名前・サイズ・想定の合否を確かめる"],
#  "補足": "期待値は関数の出力を見て書き換えない"}
class TestFormatSetTable(unittest.TestCase):
    # {"責務": {"setUp": "一時フォルダを作り、大きさの違う良い画像 2 枚と悪い画像 2 枚を置く"},
    #  "処理": ["一時フォルダを作る", "良い画像と悪い画像を 2 枚ずつ、違う大きさで保存する"],
    #  "副作用": {"一時フォルダ": "PNG を 4 枚書く"}}
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        self.paths = []
        for name, size in [("good_01_padded.png", (1280, 800)), ("good_02_map_lighter.png", (1280, 800)),
                           ("bad_contrast_01.png", (640, 400)), ("bad_margin_01.png", (320, 200))]:
            path = os.path.join(self.dir, name)
            Image.new("RGB", size, (10, 20, 30)).save(path, format="PNG")
            self.paths.append(path)

    # {"責務": {"tearDown": "試験で作った一時フォルダを消す"},
    #  "処理": ["一時フォルダを再帰的に削除する"],
    #  "副作用": {"一時フォルダ": "削除する"}}
    def tearDown(self):
        shutil.rmtree(self.dir, ignore_errors=True)

    # {"責務": {"test_header_and_row_count": "見出し行と区切り行があり、画像 1 枚につき 1 行になることを確かめる"},
    #  "処理": ["表を作る", "行に分けて、見出し・区切り・画像の行の数を数える"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_header_and_row_count(self):
        table = make_set.format_set_table(self.paths)
        rows = table.rstrip("\n").split("\n")
        self.assertEqual(rows[0], HEADER)
        self.assertEqual(rows[1], SEPARATOR)
        # 見出しと区切りを除いた行は画像の数と同じ 4 行。
        self.assertEqual(len(rows) - 2, len(self.paths))

    # {"責務": {"test_row_contents": "各行に名前・幅x高さ・想定の合否が正しく入ることを確かめる"},
    #  "処理": ["表の画像の行を名前順に取り出す", "名前・サイズ・想定の合否を比べる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_row_contents(self):
        table = make_set.format_set_table(self.paths)
        rows = table.rstrip("\n").split("\n")[2:]
        expected = [
            "| bad_contrast_01.png | 640x400 | 不合格（欠陥あり） |",
            "| bad_margin_01.png | 320x200 | 不合格（欠陥あり） |",
            "| good_01_padded.png | 1280x800 | 合格（欠陥なし） |",
            "| good_02_map_lighter.png | 1280x800 | 合格（欠陥なし） |",
        ]
        self.assertEqual(rows, expected)

    # {"責務": {"test_empty_list": "画像が無い時は見出しと区切りだけの表になることを確かめる"},
    #  "処理": ["空のリストで表を作る", "行の数が 2 であることを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_empty_list(self):
        table = make_set.format_set_table([])
        self.assertEqual(table, HEADER + "\n" + SEPARATOR + "\n")


if __name__ == "__main__":
    unittest.main()
