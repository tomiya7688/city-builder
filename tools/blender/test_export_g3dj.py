# export_g3dj.export の検査。1 つの立方体（材料あり）と、材料の無い立方体を書き出し、JSON と値を assert で確かめる。
# 実行: cd /home/user/city-builder && <bpy の入った python> tools/blender/test_export_g3dj.py

import json
import os
import sys

import bpy

# 同じフォルダの export_g3dj を読めるようにする
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import export_g3dj  # noqa: E402

# テスト用の出力先（gitignore 済み）
OUT_DIR = os.path.join(HERE, "out")
OUT_PATH = os.path.join(OUT_DIR, "test_cube.g3dj")

# 立方体の頂点（一辺 2、中心は原点）
CUBE_VERTS = [
    (-1, -1, -1), (1, -1, -1), (1, 1, -1), (-1, 1, -1),
    (-1, -1, 1), (1, -1, 1), (1, 1, 1), (-1, 1, 1),
]
# 立方体の面（外向きの巻き順）
CUBE_FACES = [
    (0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4),
    (2, 3, 7, 6), (1, 2, 6, 5), (0, 4, 7, 3),
]


# 責務: 立方体のメッシュ物体をシーンに作る（材料は任意）。
# 引数: name（物体名）、location（位置）、color（Principled の Base Color。None なら材料を付けない）
# 戻り値: 作った bpy の物体
# 副作用: bpy.data とシーンに物体・メッシュ・材料を追加する
def make_cube(name, location, color):
    mesh = bpy.data.meshes.new(name + "_mesh")
    mesh.from_pydata(CUBE_VERTS, [], CUBE_FACES)
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.location = location
    if color is not None:
        mat = bpy.data.materials.new(name + "_mat")
        mat.use_nodes = True
        bsdf = mat.node_tree.nodes.get("Principled BSDF")
        bsdf.inputs["Base Color"].default_value = (color[0], color[1], color[2], 1.0)
        mesh.materials.append(mat)
    bpy.context.view_layer.update()
    return obj


# 責務: テストの本体。書き出しと検査をまとめて行う。
# 処理:
#   1. 既定のシーンを空にする
#   2. 赤い立方体（位置 1,2,3）と材料の無い立方体を作る
#   3. export で書き出し、JSON として読み直す
#   4. 頂点数・インデックス数・材料の色・node の位置を assert で確かめる
# 引数: なし
# 戻り値: なし
# 副作用: tools/blender/out/test_cube.g3dj を作る
def main():
    # 既定の物体（Cube など）を消して、テストの立方体だけにする
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)

    red = make_cube("RedCube", (1.0, 2.0, 3.0), (0.8, 0.2, 0.1))
    plain = make_cube("PlainCube", (0.0, 0.0, 0.0), None)

    export_g3dj.export([red, plain], OUT_PATH)

    # JSON として読めること
    with open(OUT_PATH, encoding="utf-8") as f:
        doc = json.load(f)

    assert doc["version"] == [0, 1], doc["version"]
    assert doc["id"] == "test_cube", doc["id"]
    assert len(doc["meshes"]) == 2, len(doc["meshes"])

    # 赤い立方体の mesh: 面ごとに頂点が分かれるので 24 頂点、インデックスは 36（12 三角形）
    red_mesh = doc["meshes"][0]
    assert red_mesh["attributes"] == ["POSITION", "NORMAL", "TEXCOORD0"], red_mesh["attributes"]
    vertex_count = len(red_mesh["vertices"]) // 8
    assert len(red_mesh["vertices"]) == vertex_count * 8, "頂点配列は 8 個ずつ（位置3・法線3・UV2）"
    assert vertex_count == 24, vertex_count
    indices = red_mesh["parts"][0]["indices"]
    assert len(indices) == 36, len(indices)
    assert all(0 <= i < vertex_count for i in indices), "インデックスが頂点数を超えている"
    # 法線が単位長であること（先頭の頂点で確かめる）
    nx, ny, nz = red_mesh["vertices"][3:6]
    assert abs((nx * nx + ny * ny + nz * nz) - 1.0) < 1e-6, (nx, ny, nz)

    # 材料の色（Principled の Base Color）と、材料の無い物体の灰色
    materials = {m["id"]: m for m in doc["materials"]}
    assert len(materials) == 2, sorted(materials)
    red_mat = materials["RedCube_mat"]
    assert all(abs(a - b) < 1e-6 for a, b in zip(red_mat["diffuse"], [0.8, 0.2, 0.1])), red_mat
    gray = materials["default_gray"]
    assert all(abs(a - 0.5) < 1e-6 for a in gray["diffuse"]), gray

    # node: 物体ごとに 1 つ。mesh と材料を指し、位置は物体の位置
    nodes = {n["id"]: n for n in doc["nodes"]}
    assert len(nodes) == 2, sorted(nodes)
    red_node = nodes["RedCube"]
    assert all(abs(a - b) < 1e-6 for a, b in zip(red_node["translation"], [1.0, 2.0, 3.0])), red_node
    assert red_node["parts"][0]["meshpartid"] == red_mesh["parts"][0]["id"]
    assert red_node["parts"][0]["materialid"] == "RedCube_mat"
    assert nodes["PlainCube"]["parts"][0]["materialid"] == "default_gray"

    print("OK: export_g3dj の検査に合格（頂点 %d、インデックス %d、材料 %d、node %d）"
          % (vertex_count, len(indices), len(materials), len(nodes)))


if __name__ == "__main__":
    main()
