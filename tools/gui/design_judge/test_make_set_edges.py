"""校正セットの作成（make_set.py）の境界の試験。

test_make_set.py と重ならない境界だけを確かめる。
（接頭辞が good_ でも bad_ でもない名前、大文字・小文字の違い、名前順の基準、
画像が一枚だけの時、サイズの書式、末尾の改行、ファイルを書かないこと、読めない入力。）
期待値は format_set_table の規則から手で計算して書いた。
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


# {"責務": {"write_png": "指定の大きさの小さな PNG を、指定のフォルダの指定の名前で作る"},
#  "処理": ["RGB の単色画像を作る", "PNG として保存し、そのパスを返す"],
#  "引数": {"folder": "保存先のフォルダ", "name": "ファイル名", "size": "(幅, 高さ) のタプル"},
#  "戻り値": {"path": "保存した PNG のパス"},
#  "副作用": {"folder": "PNG を 1 枚書く"}}
def write_png(folder, name, size=(2, 3)):
    path = os.path.join(folder, name)
    Image.new("RGB", size, (10, 20, 30)).save(path, format="PNG")
    return path


# {"責務": {"TestFormatSetTableEdges": "format_set_table の境界（不明な接頭辞・名前順・一枚・書式・改行・副作用・読めない入力）を確かめる試験の集まり"},
#  "処理": ["一時フォルダを作り、試験ごとに画像を置く", "境界ごとに表の文字列を作って期待値と比べる"],
#  "補足": "期待値は関数の規則から手で計算し、出力を見て書き換えない"}
class TestFormatSetTableEdges(unittest.TestCase):
    # {"責務": {"setUp": "試験ごとに空の一時フォルダを作る"},
    #  "処理": ["一時フォルダを作り、保存先として self.dir に入れる"],
    #  "副作用": {"一時フォルダ": "作る（tearDown で消す）"}}
    def setUp(self):
        self.dir = tempfile.mkdtemp()

    # {"責務": {"tearDown": "試験で作った一時フォルダを消す"},
    #  "処理": ["一時フォルダを再帰的に削除する"],
    #  "副作用": {"一時フォルダ": "削除する"}}
    def tearDown(self):
        shutil.rmtree(self.dir, ignore_errors=True)

    # {"責務": {"test_unknown_prefix_is_unknown": "good_ でも bad_ でも始まらない名前は、すべて「不明」になることを確かめる"},
    #  "処理": ["接頭辞が外れる名前の画像を作る", "表の各行の想定の合否が「不明」であることを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_unknown_prefix_is_unknown(self):
        names = ["snapshot.png", "good-01.png", "Good_01.png", "old_bad_1.png", "goodness.png"]
        paths = [write_png(self.dir, n) for n in names]
        rows = make_set.format_set_table(paths).rstrip("\n").split("\n")[2:]
        # 接頭辞に当たらない 5 枚は、すべて「不明」の行になる（大文字・ハイフン・語中・前方一致の誤判定を含む）。
        self.assertEqual(rows, [
            "| Good_01.png | 2x3 | 不明 |",
            "| good-01.png | 2x3 | 不明 |",
            "| goodness.png | 2x3 | 不明 |",
            "| old_bad_1.png | 2x3 | 不明 |",
            "| snapshot.png | 2x3 | 不明 |",
        ])

    # {"責務": {"test_sort_uses_basename_not_full_path": "名前順は親フォルダの名前ではなく、ファイル名（basename）で決まることを確かめる"},
    #  "処理": ["同じ一時フォルダの下に、名前の順が逆になる 2 つのフォルダを作る", "フォルダ名の順と違う順で表に並ぶことを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_sort_uses_basename_not_full_path(self):
        # フォルダ名は z の方が後だが、ファイル名は z_dir/a.png が先（a < b）。
        dir_a = os.path.join(self.dir, "a_dir")
        dir_z = os.path.join(self.dir, "z_dir")
        os.makedirs(dir_a)
        os.makedirs(dir_z)
        path_b = write_png(dir_a, "good_b.png")
        path_a = write_png(dir_z, "good_a.png")
        rows = make_set.format_set_table([path_b, path_a]).rstrip("\n").split("\n")[2:]
        self.assertEqual(rows, [
            "| good_a.png | 2x3 | 合格（欠陥なし） |",
            "| good_b.png | 2x3 | 合格（欠陥なし） |",
        ])

    # {"責務": {"test_single_image": "画像が一枚だけの時は、見出し・区切り・その一枚の行の 3 行になることを確かめる"},
    #  "処理": ["画像を一枚だけで表を作る", "行の数と、その行の内容を確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_single_image(self):
        path = write_png(self.dir, "bad_monotone_01.png", size=(5, 4))
        table = make_set.format_set_table([path])
        self.assertEqual(table, (
            "| ファイル | サイズ | 想定の合否 |\n"
            "| --- | --- | --- |\n"
            "| bad_monotone_01.png | 5x4 | 不合格（欠陥あり） |\n"
        ))

    # {"責務": {"test_size_is_width_then_height": "サイズは幅x高さの順で書かれ、非正方形と 1x1 でも崩れないことを確かめる"},
    #  "処理": ["幅と高さが違う画像と 1x1 の画像を作る", "行のサイズの欄が幅x高さの順になることを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_size_is_width_then_height(self):
        wide = write_png(self.dir, "good_wide.png", size=(30, 7))
        tall = write_png(self.dir, "good_tall.png", size=(7, 30))
        dot = write_png(self.dir, "good_dot.png", size=(1, 1))
        rows = make_set.format_set_table([wide, tall, dot]).rstrip("\n").split("\n")[2:]
        self.assertEqual(rows, [
            "| good_dot.png | 1x1 | 合格（欠陥なし） |",
            "| good_tall.png | 7x30 | 合格（欠陥なし） |",
            "| good_wide.png | 30x7 | 合格（欠陥なし） |",
        ])

    # {"責務": {"test_ends_with_exactly_one_newline": "表の末尾は改行 1 つで終わり、空行が付かないことを確かめる"},
    #  "処理": ["画像を 1 枚入れて表を作る", "末尾が改行 1 つで、改行 2 つでは終わらないことを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_ends_with_exactly_one_newline(self):
        path = write_png(self.dir, "good_01.png")
        table = make_set.format_set_table([path])
        self.assertTrue(table.endswith("\n"))
        self.assertFalse(table.endswith("\n\n"))

    # {"責務": {"test_does_not_write_files": "表を作っても、フォルダに新しいファイルが増えないことを確かめる"},
    #  "処理": ["保存先のファイル一覧を取る", "表を作る", "ファイル一覧が変わらないことを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_does_not_write_files(self):
        path = write_png(self.dir, "good_01.png")
        before = sorted(os.listdir(self.dir))
        make_set.format_set_table([path])
        self.assertEqual(sorted(os.listdir(self.dir)), before)

    # {"責務": {"test_missing_file_raises": "存在しないパスを渡すと、例外をそのまま上へ送ることを確かめる"},
    #  "処理": ["存在しないパスで表を作ろうとする", "FileNotFoundError が上がることを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_missing_file_raises(self):
        missing = os.path.join(self.dir, "good_missing.png")
        with self.assertRaises(FileNotFoundError):
            make_set.format_set_table([missing])

    # {"責務": {"test_unreadable_image_raises": "画像として読めないファイルは、例外をそのまま上へ送ることを確かめる"},
    #  "処理": ["文字だけのファイルを good_ の名前で作る", "Pillow の例外（OSError の仲間）が上がることを確かめる"],
    #  "引数": {"self": "試験のインスタンス"},
    #  "戻り値": {"なし": "試験の結果は assert で示す"}}
    def test_unreadable_image_raises(self):
        path = os.path.join(self.dir, "good_text.png")
        with open(path, "w", encoding="utf-8") as f:
            f.write("これは画像ではありません\n")
        with self.assertRaises(OSError):
            make_set.format_set_table([path])


if __name__ == "__main__":
    unittest.main()
