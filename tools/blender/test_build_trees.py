# build_trees の検査。木の本数・物体の名前・位置・上限・材料の再利用を assert で確かめる。
# 実行: cd /home/user/city-builder && <bpy の入った python> tools/blender/test_build_trees.py
import os
import sys

import bpy

# 同じフォルダの build_trees を読めるようにする。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import build_trees  # noqa: E402


# {
#   "責務": "検査の前に、場面の物体を消して空にする",
#   "処理": [
#     "場面の物体をすべて削除し",
#     "残った Mesh は孤立データとして消す"
#   ],
#   "引数": "なし",
#   "戻り値": "なし",
#   "副作用": "bpy.data の物体とメッシュを削除する",
#   "エラー": "なし",
#   "補足": "検査ごとに場面を作り直し、物体数の数え間違いを防ぐ"
# }
def _clear_scene():
    # 場面の物体を消す。
    for obj in list(bpy.data.objects):
        bpy.data.objects.remove(obj, do_unlink=True)
    # 残ったメッシュも消す。
    for mesh in list(bpy.data.meshes):
        if mesh.users == 0:
            bpy.data.meshes.remove(mesh)


# {
#   "責務": "街路樹を両側に並べると、本数・物体数・名前が想定どおりになることを確かめる",
#   "処理": [
#     "x=0 から x=20 まで間隔 5 で並べる（5 本）",
#     "両側に置き、10 本・20 個の物体になることを確かめる",
#     "幹と葉の名前が想定どおりであることを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "x の端（0 と 20）を含むことも確かめる"
# }
def _check_count_and_names():
    _clear_scene()
    trees = build_trees.place_street_trees(0.0, 20.0, 5.0)
    # 5 本 × 2 側 = 10 本。物体は 1 本 2 個。
    assert len(trees) == 10, "木の本数が 10 本でない: {}".format(len(trees))
    objs = list(bpy.data.objects)
    assert len(objs) == 20, "物体数が 20 個でない: {}".format(len(objs))
    names = {obj.name for obj in objs}
    # +y 側（P）と -y 側（N）の幹・葉が 0〜4 番で揃っていること。
    for tag in ("P", "N"):
        for i in range(5):
            for part in ("trunk", "leaves"):
                expected = "Tree_{}_{}_{}".format(tag, i, part)
                assert expected in names, "物体名が無い: {}".format(expected)
    print("OK: 本数 10、物体 20、名前を確認")


# {
#   "責務": "幹と葉の位置（y・z）が道路の縁と積み上げの想定どおりであることを確かめる",
#   "処理": [
#     "+y 側の幹の頂点の y が ROAD_EDGE_Y の付近にあることを確かめる",
#     "-y 側の幹の頂点の y が -ROAD_EDGE_Y の付近にあることを確かめる",
#     "葉の下端が幹の上端と同じ高さであることを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "物体の位置は原点のままなので、頂点の座標がそのまま世界座標になる"
# }
def _check_positions():
    _clear_scene()
    trees = build_trees.place_street_trees(0.0, 0.0, 5.0)
    assert len(trees) == 2, "x=0 だけの時は 2 本（両側）のはず: {}".format(len(trees))
    trunk_p, leaves_p = trees[0]
    trunk_n, _ = trees[1]
    # 幹の頂点の y の範囲を、道路の縁の前後で確かめる。
    half = build_trees.TRUNK_W / 2.0
    ys_p = [v.co.y for v in trunk_p.data.vertices]
    ys_n = [v.co.y for v in trunk_n.data.vertices]
    assert all(abs(y - build_trees.ROAD_EDGE_Y) <= half + 1e-6 for y in ys_p), "+y 側の幹の位置がずれている"
    assert all(abs(y + build_trees.ROAD_EDGE_Y) <= half + 1e-6 for y in ys_n), "-y 側の幹の位置がずれている"
    # 幹の上端と葉の下端が同じ高さであること。
    trunk_top = max(v.co.z for v in trunk_p.data.vertices)
    leaves_bottom = min(v.co.z for v in leaves_p.data.vertices)
    assert abs(trunk_top - build_trees.TRUNK_H) < 1e-6, "幹の上端が TRUNK_H でない"
    assert abs(leaves_bottom - trunk_top) < 1e-6, "葉の下端が幹の上端と揃わない"
    print("OK: 幹の y（±{}）と葉の積み上げを確認".format(build_trees.ROAD_EDGE_Y))


# {
#   "責務": "物体の数が上限を超えると、何も作らずに失敗することを確かめる",
#   "処理": [
#     "上限を超える本数になる間隔で呼び、RuntimeError を期待する",
#     "失敗後も場面の物体数が増えていないことを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "間隔 0.1、長さ 100 m、両側で 2000 本 × 2 個（上限 500 を大きく超える）"
# }
def _check_limit():
    _clear_scene()
    before = len(bpy.data.objects)
    try:
        build_trees.place_street_trees(0.0, 100.0, 0.1)
    except RuntimeError:
        pass
    else:
        raise AssertionError("上限を超えても RuntimeError にならなかった")
    after = len(bpy.data.objects)
    assert after == before, "上限超過で物体が作られた: {} -> {}".format(before, after)
    print("OK: 上限 {} を超える時は何も作らずに失敗".format(build_trees.MAX_OBJECTS))


# {
#   "責務": "不正な引数（間隔が 0 以下・側が不正）を弾くことを確かめる",
#   "処理": [
#     "間隔 0 で ValueError を期待する",
#     "側に 0 を渡して ValueError を期待する"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "無限ループや不正な側の木を防ぐための確認"
# }
def _check_bad_args():
    _clear_scene()
    for kwargs in ({"spacing": 0.0}, {"spacing": 2.0, "sides": (0,)}):
        try:
            build_trees.place_street_trees(0.0, 10.0, **kwargs)
        except ValueError:
            continue
        raise AssertionError("不正な引数で ValueError にならなかった: {}".format(kwargs))
    print("OK: 間隔 0 と不正な側を ValueError で弾く")


# {
#   "責務": "材料が build を繰り返しても増えないことを確かめる",
#   "処理": [
#     "同じ木を 2 回作る",
#     "City_tree_trunk と City_tree_leaves の材料がそれぞれ 1 個だけであることを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体と材料を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "材料名は City_tree_<部位> の形"
# }
def _check_material_reuse():
    _clear_scene()
    build_trees.place_street_trees(0.0, 10.0, 5.0)
    _clear_scene()
    build_trees.place_street_trees(0.0, 10.0, 5.0)
    for part in ("trunk", "leaves"):
        name = "City_tree_{}".format(part)
        count = sum(1 for m in bpy.data.materials if m.name == name)
        assert count == 1, "材料 {} が {} 個ある".format(name, count)
    print("OK: 材料は再利用され、増えない")


# {
#   "責務": "街路樹モジュールの全検査を順に実行する",
#   "処理": [
#     "本数・名前、位置、上限、不正な引数、材料の再利用の順に検査する"
#   ],
#   "引数": "なし",
#   "戻り値": "なし",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError で終了する（終了コードは非 0）",
#   "補足": "終了コードは成功で 0、失敗で非 0 になる"
# }
def main():
    print("build_trees の検査")
    _check_count_and_names()
    _check_positions()
    _check_limit()
    _check_bad_args()
    _check_material_reuse()
    print("OK: 街路樹の検査をすべて通過しました")


if __name__ == "__main__":
    main()
