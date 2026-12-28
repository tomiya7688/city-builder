# build_buildings.build() の検査。5 種類すべてについて、物体・頂点・高さ・材料を assert で確かめる。
# 実行: cd /home/user/city-builder && <bpy の入った python> tools/blender/test_build_buildings.py
import os
import sys

import bpy

# 同じフォルダの build_buildings を読めるようにする。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import build_buildings  # noqa: E402

# 種類ごとの想定の最高点（メートル）。階数と屋根・塔・煙突の高さから決まる。
EXPECTED_ZMAX = {
    "residential": 8.0,   # 2 階 = 6 m + 切妻の棟 2 m
    "commercial": 3.2,    # 1 階 = 3 m + 看板の上端 0.2 m
    "industrial": 10.0,   # 2 階 = 6 m + 煙突の上端 4 m
    "office": 20.0,       # 6 階 = 18 m + 屋上の設備 2 m
    "school": 12.0,       # 3 階 = 9 m + 時計塔 3 m
}
# 種類ごとの窓などを含む物体数の上限。
MAX_OBJECTS = build_buildings.MAX_OBJECTS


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
#   "補足": "種類ごとに場面を作り直し、物体数の数え間違いを防ぐ"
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
#   "責務": "物体の頂点から最も高い Z 座標を求める",
#   "処理": [
#     "各物体の頂点の Z を集め",
#     "最大値を返す"
#   ],
#   "引数": "objs（物体のリスト）",
#   "戻り値": "最大の Z（メートル）",
#   "副作用": "なし",
#   "エラー": "頂点が無い物体があれば検査が失敗する",
#   "補足": "物体の位置は原点のままなので、頂点座標がそのまま世界座標になる"
# }
def _zmax(objs):
    # 全物体の頂点の Z の最大値。
    return max(v.co.z for obj in objs for v in obj.data.vertices)


# {
#   "責務": "物体の頂点から最も低い Z 座標を求める",
#   "処理": [
#     "各物体の頂点の Z を集め",
#     "最小値を返す"
#   ],
#   "引数": "objs（物体のリスト）",
#   "戻り値": "最小の Z（メートル）",
#   "副作用": "なし",
#   "エラー": "頂点が無い物体があれば検査が失敗する",
#   "補足": "底面が地面（Z=0）に乗っているかを確かめるために使う"
# }
def _zmin(objs):
    # 全物体の頂点の Z の最小値。
    return min(v.co.z for obj in objs for v in obj.data.vertices)


# {
#   "責務": "1 種類の建物について、物体・頂点・高さ・材料の検査を行う",
#   "処理": [
#     "場面を空にして build する",
#     "物体数・頂点・底面・最高点・材料を assert する"
#   ],
#   "引数": "kind（建物の種類）",
#   "戻り値": "最高点（メートル）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "材料は部位ごとに分かれていること（4 種類以上）を確かめる"
# }
def _check_kind(kind):
    _clear_scene()
    objs = build_buildings.build(kind)
    # 物体が返ること、上限を超えないこと。
    assert len(objs) > 0, "{}: 物体が返らない".format(kind)
    assert len(objs) <= MAX_OBJECTS, "{}: 物体数が上限を超える: {}".format(kind, len(objs))
    # 各物体の頂点が空でないこと、原点が (0, 0, 0) であること。
    for obj in objs:
        assert len(obj.data.vertices) > 0, "{}: 頂点が空の物体: {}".format(kind, obj.name)
        assert tuple(obj.location) == (0.0, 0.0, 0.0), "{}: 原点が 0 でない: {}".format(kind, obj.name)
    # 底面が地面（Z=0）に乗っていること。
    zmin = _zmin(objs)
    assert abs(zmin) < 1e-6, "{}: 底面が Z=0 に乗っていない: {}".format(kind, zmin)
    # 最高点が想定どおり。
    zmax = _zmax(objs)
    assert abs(zmax - EXPECTED_ZMAX[kind]) < 1e-3, "{}: 最高点 {} が想定 {} と違う".format(kind, zmax, EXPECTED_ZMAX[kind])
    # 材料が部位ごとに分かれていること（壁・窓・屋根・扉など）。
    materials = {slot.material.name for obj in objs for slot in obj.material_slots if slot.material}
    assert len(materials) >= 4, "{}: 材料が 4 種類未満: {}".format(kind, sorted(materials))
    print("  {:<12} 物体 {:>4} 個  最高点 {:>5.2f} m  材料 {}".format(kind, len(objs), zmax, len(materials)))
    return zmax


# {
#   "責務": "未知の種類で ValueError が出ることを確かめる",
#   "処理": [
#     "未知の種類で build を呼び",
#     "ValueError を捕まえる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし",
#   "副作用": "何も作らない（物体数が増えないことも確かめる）",
#   "エラー": "ValueError が出ないと AssertionError を送出する",
#   "補足": "検査の途中で物体を作ってから失敗しないことも確かめる"
# }
def _check_error():
    _clear_scene()
    before = len(bpy.data.objects)
    raised = False
    try:
        build_buildings.build("castle")
    except ValueError:
        raised = True
    assert raised, "未知の種類で ValueError が出ない"
    assert len(bpy.data.objects) == before, "未知の種類で物体が作られた"


# {
#   "責務": "住宅の屋根の縁とベランダの手すりの名前と数が仕様どおりかを確かめる",
#   "処理": [
#     "住宅を作り直す",
#     "屋根の縁が前後左右の 4 個だけであることを確かめる",
#     "ベランダの手すりが階ごとに 1 個ずつ、階数と同じ数だけあり、名前が res_balcony_1 から順に並ぶことを確かめる",
#     "階の床の線 res_balcony が 1 個だけあることを確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "名前や数が違うと AssertionError を送出する",
#   "補足": "住宅は 2 階建て（FLOORS の residential = 2）なので、手すりは 2 個、屋根の縁は 4 個になる"
# }
def _check_residential_parts():
    _clear_scene()
    objs = build_buildings.build("residential")
    names = [obj.name for obj in objs]
    # 屋根の縁は前後左右の 4 個だけ。
    roof_edges = sorted(n for n in names if n.startswith("res_roof_edge_"))
    expected_roof_edges = sorted([
        "res_roof_edge_back",
        "res_roof_edge_front",
        "res_roof_edge_left",
        "res_roof_edge_right",
    ])
    assert roof_edges == expected_roof_edges, "屋根の縁の名前が違う: {}".format(roof_edges)
    # ベランダの手すりは階ごとに 1 個。2 階建てなので res_balcony_1 と res_balcony_2。
    floors = build_buildings.FLOORS["residential"]
    rails = sorted(n for n in names if n.startswith("res_balcony_"))
    expected_rails = sorted("res_balcony_{}".format(f + 1) for f in range(floors))
    assert rails == expected_rails, "ベランダの手すりの名前・数が違う: {}".format(rails)
    assert len(rails) == 2, "2 階建てなのに手すりが {} 個".format(len(rails))
    # 階の床の線 res_balcony は 1 個だけ（手すりとは別の名前）。
    slabs = [n for n in names if n == "res_balcony"]
    assert len(slabs) == 1, "階の床の線 res_balcony が {} 個".format(len(slabs))
    print("  residential 部品: 屋根の縁 {} 個、ベランダ手すり {} 個".format(len(roof_edges), len(rails)))


# {
#   "責務": "5 種類の検査と、高さの大小関係の検査を順に行う",
#   "処理": [
#     "未知の種類のエラーを確かめる",
#     "5 種類それぞれを検査する",
#     "高さの順（事務所 > 学校 > 工業 > 住宅 > 商業）を確かめる"
#   ],
#   "引数": "なし",
#   "戻り値": "なし（失敗すると AssertionError で終了する）",
#   "副作用": "場面の物体を作り直す",
#   "エラー": "検査に失敗すると AssertionError を送出する",
#   "補足": "終了コードは成功で 0、失敗で非 0 になる"
# }
def main():
    print("build_buildings の検査")
    _check_error()
    heights = {}
    for kind in ("residential", "commercial", "industrial", "office", "school"):
        heights[kind] = _check_kind(kind)
    _check_residential_parts()
    # 階数の大小が高さの大小に表れていること。
    assert heights["office"] > heights["school"], "事務所が学校より低い"
    assert heights["school"] > heights["industrial"], "学校が工業より低い"
    assert heights["industrial"] > heights["residential"], "工業が住宅より低い"
    assert heights["residential"] > heights["commercial"], "住宅が商業より低い"
    print("OK: 5 種類すべて検査を通過しました")


if __name__ == "__main__":
    main()
