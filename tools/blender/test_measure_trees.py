# measure_trees の検査。建物の x 範囲の計算を bpy 無しで確かめ、bpy があれば計測の出力も確かめる。
# 実行: cd /home/user/city-builder && <bpy の入った python> tools/blender/test_measure_trees.py
# bpy が無い環境では、bpy を要る検査だけを skip する（純粋な計算の検査は動く）。
import contextlib
import io
import math
import os
import re
import sys
import types
import unittest

# bpy と mathutils が無い環境では、import できるように最小の代わりを入れる（計算の検査だけに使う）。
try:
    import bpy  # noqa: F401
    import mathutils  # noqa: F401
    HAS_BPY = True
except ImportError:
    HAS_BPY = False
    sys.modules.setdefault("bpy", types.ModuleType("bpy"))
    sys.modules.setdefault("mathutils", types.ModuleType("mathutils"))
    sys.modules.setdefault("bmesh", types.ModuleType("bmesh"))
    # 計算の検査で使う Vector の代わり（座標の組を x・y・z に分けて持つ）。
    sys.modules["mathutils"].Vector = lambda coords: types.SimpleNamespace(
        x=coords[0], y=coords[1], z=coords[2]
    )

# 同じフォルダのモジュールを読めるようにする。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import measure_trees  # noqa: E402
import render_buildings_preview as preview  # noqa: E402


# {
#   "責務": "行列の代わりに、x だけを平行移動する最小の物体を作る（bpy 無しの計算の検査用）",
#   "処理": ["@ の左側に置かれた時、点の x に tx を足した点を返す"],
#   "引数": {"tx": "x 方向の平行移動量（メートル）"},
#   "戻り値": "なし（インスタンスを作る）",
#   "フィールド": {"tx": "x 方向の平行移動量"},
#   "副作用": "なし",
#   "エラー": "なし",
#   "補足": "mathutils.Vector の代わりに、x・y・z を持つ単純な点を返す"
# }
class _Translate:
    def __init__(self, tx):
        self.tx = tx

    def __matmul__(self, point):
        return _Point(point.x + self.tx, point.y, point.z)


# {
#   "責務": "x・y・z を持つ単純な点を表す（bpy 無しの計算の検査用）",
#   "処理": ["座標の組を x・y・z に分けて持つ"],
#   "引数": {"coords": "座標の組 (x, y, z)"},
#   "戻り値": "なし（インスタンスを作る）",
#   "フィールド": {"x": "x 座標", "y": "y 座標", "z": "z 座標"},
#   "副作用": "なし",
#   "エラー": "なし",
#   "補足": "mathutils.Vector と同じく .x を読めればよい"
# }
class _Point:
    def __init__(self, x, y, z):
        self.x = x
        self.y = y
        self.z = z


# {
#   "責務": "x の範囲 [lo, hi]、y・z の範囲を持つ箱の物体を、平行移動つきで作る（bpy 無しの計算の検査用）",
#   "処理": ["局所座標の 8 隅を bound_box として持つ", "matrix_world として平行移動を持つ"],
#   "引数": {"lo": "局所座標の x の最小", "hi": "局所座標の x の最大", "tx": "x 方向の平行移動量"},
#   "戻り値": "なし（インスタンスを作る）",
#   "フィールド": {"bound_box": "局所座標の 8 隅", "matrix_world": "平行移動"},
#   "副作用": "なし",
#   "エラー": "なし",
#   "補足": "y は -1〜1、z は 0〜3 に固定する（x の計算に影響しないことも確かめるため）"
# }
class _FakeBox:
    def __init__(self, lo, hi, tx):
        self.bound_box = [(x, y, z) for x in (lo, hi) for y in (-1.0, 1.0) for z in (0.0, 3.0)]
        self.matrix_world = _Translate(tx)


# {
#   "責務": "建物の x の範囲が、物体の平行移動を含む 8 隅の最小と最大になることを確かめる",
#   "処理": [
#     "箱 A（局所 x -1〜1、移動 +10）の世界の x は 9〜11",
#     "箱 B（局所 x 0〜2、移動 0）の世界の x は 0〜2",
#     "箱 C（局所 x -3〜-2、移動 +5）の世界の x は 2〜3",
#     "全体の範囲は左端 0、右端 11 になることを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "なし",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "期待値は手で計算した。箱 A の右端 11 と箱 B の左端 0 が答えを決める"
# }
class XRangeTest(unittest.TestCase):
    def test_range_uses_translated_corners(self):
        boxes = [_FakeBox(-1.0, 1.0, 10.0), _FakeBox(0.0, 2.0, 0.0), _FakeBox(-3.0, -2.0, 5.0)]
        x_start, x_end = preview._building_x_range(boxes)
        self.assertAlmostEqual(x_start, 0.0, places=9)
        self.assertAlmostEqual(x_end, 11.0, places=9)

    # {
    #   "責務": "物体が無い時は範囲を決めずに ValueError を出すことを確かめる",
    #   "処理": ["空の一覧で呼び、ValueError を期待する"],
    #   "引数": "なし",
    #   "戻り値": "なし",
    #   "副作用": "なし",
    #   "エラー": "ValueError にならなければ検査は失敗する",
    #   "補足": "街路樹の範囲が決まらないまま進まないための確認"
    # }
    def test_empty_list_raises(self):
        with self.assertRaises(ValueError):
            preview._building_x_range([])


# {
#   "責務": "bpy がある時だけ、計測の出力が手で求めた関係を満たすことを確かめる",
#   "処理": [
#     "main の出力を読み、2 つの測定の見出しが順にあることを確かめる",
#     "街路樹の本数 = 2 × (floor(範囲 / 間隔 + 1e-9) + 1) を確かめる",
#     "シーン内の木の物体数 = 本数 × 2（幹と葉）を確かめる",
#     "場面を更新した後の範囲は、建物 5 種の間隔 4 × 34 = 136 m より広いことを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "bpy の場面を作り直す（保存・描画はしない）",
#   "エラー": "bpy が無い時は skip する",
#   "補足": "建物 5 種は間隔 34 m で並ぶので、左の建物の左端と右の建物の右端の差は 136 m を超える"
# }
@unittest.skipUnless(HAS_BPY, "bpy が無いため計測の検査を skip（bpy の入った python で実行すると動く）")
class MeasureOutputTest(unittest.TestCase):
    # {
    #   "責務": "main の標準出力を文字列として集める",
    #   "処理": ["標準出力を一時の箱に向けて main を呼び、箱の中身を返す"],
    #   "引数": "なし",
    #   "戻り値": {"text": "main が出した文字列"},
    #   "副作用": "bpy の場面を作り直す",
    #   "エラー": "main の例外はそのまま伝える",
    #   "補足": "出力の行を後で正規表現で読む"
    # }
    @staticmethod
    def _run_main():
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            measure_trees.main()
        return buf.getvalue()

    # {
    #   "責務": "2 つの測定の本数・範囲・物体数を、出力から取り出す",
    #   "処理": ["見出しで区切り、各区切りの中から数値を正規表現で読む"],
    #   "引数": {"text": "main の出力"},
    #   "戻り値": "見出しの名前をキーに、本数・物体数・x の範囲を入れた辞書",
    #   "副作用": "なし",
    #   "エラー": "読めない行があれば AssertionError を送出する",
    #   "補足": "範囲は小数点以下 3 桁で表示される"
    # }
    @staticmethod
    def _parse(text):
        sections = {}
        parts = re.split(r"^--- (.+) ---$", text, flags=re.M)
        # parts は [前置き, 見出し1, 本文1, 見出し2, 本文2] の並び。
        for i in range(1, len(parts), 2):
            label, body = parts[i], parts[i + 1]
            rng = re.search(r"建物の x 範囲: 左端 = (-?\d+\.\d+) m, 右端 = (-?\d+\.\d+) m", body)
            trees = re.search(r"街路樹の本数.*: (\d+)$", body, flags=re.M)
            scene = re.search(r"シーン内の木の物体数.*: (\d+)$", body, flags=re.M)
            assert rng and trees and scene, "出力の行が読めない: {}".format(label)
            sections[label] = {
                "x_start": float(rng.group(1)),
                "x_end": float(rng.group(2)),
                "trees": int(trees.group(1)),
                "scene_trees": int(scene.group(1)),
            }
        return sections

    # {
    #   "責務": "出力の見出しと間隔、2 つの測定の関係を一度にまとめて確かめる",
    #   "処理": [
    #     "間隔 8.0 m の行があることを確かめる",
    #     "見出しが 2 つあり、既定の経路と更新後の経路であることを確かめる",
    #     "本数・物体数・範囲の関係を両方の測定で確かめる"
    #   ],
    #   "引数": "なし",
    #   "戻り値": "なし（失敗すると AssertionError で終了する）",
    #   "副作用": "bpy の場面を作り直す",
    #   "エラー": "検査に失敗すると AssertionError を送出する",
    #   "補足": "期待値は本数の式と、建物 5 種の間隔 136 m から手で求めた"
    # }
    def test_counts_and_range_relations(self):
        text = self._run_main()
        self.assertIn("街路樹の間隔: 8.0 m", text)
        sections = self._parse(text)
        self.assertEqual(len(sections), 2, "見出しが 2 つでない: {}".format(list(sections)))
        before = sections["描画と同じ経路（更新前）"]
        after = sections["場面を更新してから範囲を求めた場合"]
        for name, sec in (("更新前", before), ("更新後", after)):
            width = sec["x_end"] - sec["x_start"]
            # 本数の式: 範囲に間隔 8 m で並ぶ木の数 n と、両側の 2 本。
            n = math.floor(width / 8.0 + 1e-9) + 1
            self.assertEqual(sec["trees"], 2 * n, "{} の本数が式と合わない".format(name))
            # 木の物体は幹と葉の 2 個ずつ。
            self.assertEqual(sec["scene_trees"], 2 * sec["trees"], "{} の物体数が合わない".format(name))
        # 更新後は、左端の建物と右端の建物の間隔 136 m を含むので、その幅より広い。
        self.assertGreater(after["x_end"] - after["x_start"], 136.0)


if __name__ == "__main__":
    unittest.main()
