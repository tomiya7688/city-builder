# 道路の縁に沿って街路樹の模型を bpy で作る。1 本の木は幹の箱 1 個と葉の箱 1 個。
# 標準ライブラリと bpy のみを使い、外部の素材ファイルは読まない。
# 描画（render_buildings_preview.py）へはまだ接続しない。呼ぶ側が場面を初期化してから呼ぶ。
import os
import sys

import bpy

# 同じフォルダの build_buildings を読めるようにする（箱の作成を共用する）。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import build_buildings  # noqa: E402

# 道路の縁の位置（メートル）。木は y = ±ROAD_EDGE_Y に沿って並べる。
ROAD_EDGE_Y = 16.0
# 幹の一辺の長さ（メートル）と、幹の高さ（メートル）。幹は地面から立つ。
TRUNK_W = 0.3
TRUNK_H = 2.5
# 葉の箱の一辺の長さ（メートル）。葉は幹の上に載る。
LEAVES_W = 1.8
# 物体の数の上限。1 本の木は 2 個（幹と葉）なので、木の本数はこの半分まで。
MAX_OBJECTS = build_buildings.MAX_OBJECTS
# 1 本あたりの物体数（幹と葉）。
OBJECTS_PER_TREE = 2

# 幹と葉の基本色（RGB、0〜1）。
TREE_COLORS = {
    "trunk": (0.36, 0.25, 0.15),
    "leaves": (0.22, 0.45, 0.20),
}
# 幹と葉の粗さ（Roughness）。木の表面は艶を消す。
TREE_ROUGHNESS = 0.8


# {
#   "責務": "街路樹の幹か葉の材料を返す（無ければ作る）",
#   "処理": ["材料名 City_tree_<部位> を決める", "既にあれば再利用する", "無ければ Principled BSDF の材料を作る", "基本色と粗さを入れる"],
#   "引数": {"part": "部位名（trunk か leaves）"},
#   "戻り値": {"material": "bpy の材料"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料を追加することがある",
#   "エラー": {"KeyError": "部位が TREE_COLORS に無い時"},
#   "補足": ["build_buildings の材料名（City_<種類>_<部位>）と重ならないよう City_tree_ の接頭辞を付ける", "build を繰り返しても材料が増えない"]
# }
def _tree_material(part):
    # 材料名で既存の材料を探す。
    name = "City_tree_{}".format(part)
    color = TREE_COLORS[part]
    # 同じ名前の材料が場面にあれば再利用する。
    mat = bpy.data.materials.get(name)
    if mat is None:
        mat = bpy.data.materials.new(name=name)
    # ノードで基本色と粗さを入れる。
    mat.use_nodes = True
    bsdf = None
    for node in mat.node_tree.nodes:
        if node.type == "BSDF_PRINCIPLED":
            bsdf = node
            break
    if bsdf is not None:
        bsdf.inputs["Base Color"].default_value = (color[0], color[1], color[2], 1.0)
        bsdf.inputs["Roughness"].default_value = TREE_ROUGHNESS
    return mat


# {
#   "責務": "道路の縁に沿って、一定の間隔で街路樹を並べる（幹の箱と葉の箱の組）",
#   "処理": [
#     "間隔と範囲から木の位置（x）を決める",
#     "両側（y = +16 と y = -16）の本数を数え、物体の数の上限を確かめる",
#     "上限を超えるなら何も作らずに失敗する",
#     "木ごとに幹の箱と葉の箱を作る"
#   ],
#   "引数": {
#     "x_start": "最初の木の x 座標（メートル）",
#     "x_end": "木を置く x の終わり（メートル）。これを超える位置には置かない",
#     "spacing": "木と木の間隔（メートル）。0 より大きいこと",
#     "sides": "置く側のリスト。1 は +y 側、-1 は -y 側。省略時は両側"
#   },
#   "戻り値": {"trees": "(幹の物体, 葉の物体) の組のリスト"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh・Object・材料を追加する",
#   "エラー": {
#     "ValueError": "spacing が 0 以下、または sides に 1 と -1 以外の値が含まれる時",
#     "RuntimeError": "物体の数が MAX_OBJECTS を超える時（何も作らない）"
#   },
#   "補足": ["木の本数 × 2 が MAX_OBJECTS 以下になる必要がある", "物体の名前は Tree_<側>_<番号>_trunk と Tree_<側>_<番号>_leaves"]
# }
def place_street_trees(x_start, x_end, spacing, sides=(1, -1)):
    # 間隔は正の値だけを受け付ける（0 以下だと無限に並ぶ）。
    if spacing <= 0:
        raise ValueError("間隔は 0 より大きい必要があります: {}".format(spacing))
    for side in sides:
        if side not in (1, -1):
            raise ValueError("側は 1 か -1 で指定します: {}".format(side))
    # 木の位置（x）を範囲内に並べる。
    xs = []
    x = x_start
    while x <= x_end + 1e-9:
        xs.append(x)
        x += spacing
    # 両側の本数で物体の数を先に数え、上限を超えるなら何も作らない。
    total = len(xs) * len(sides) * OBJECTS_PER_TREE
    if total > MAX_OBJECTS:
        raise RuntimeError("物体数が上限 {} を超えます: {}".format(MAX_OBJECTS, total))
    trunk_mat = _tree_material("trunk")
    leaves_mat = _tree_material("leaves")
    trees = []
    for side in sides:
        # +1 は +y 側、-1 は -y 側（道路の縁の中心線の位置）。
        y = side * ROAD_EDGE_Y
        tag = "P" if side == 1 else "N"
        for i, x in enumerate(xs):
            trunk = _tree_trunk(x, y, "Tree_{}_{}_trunk".format(tag, i), trunk_mat)
            leaves = _tree_leaves(x, y, "Tree_{}_{}_leaves".format(tag, i), leaves_mat)
            trees.append((trunk, leaves))
    return trees


# {
#   "責務": "街路樹の幹を、地面から立つ細い箱として作る",
#   "処理": ["幹の中心を (x, y) に置く", "一辺 TRUNK_W の正方形の断面で、高さ TRUNK_H まで立てる", "build_buildings の箱の作成で物体にする"],
#   "引数": {
#     "x": "幹の中心の x 座標（メートル）",
#     "y": "幹の中心の y 座標（メートル）",
#     "name": "物体の名前",
#     "mat": "付ける材料"
#   },
#   "戻り値": {"obj": "作った幹の物体"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh と Object を追加する",
#   "エラー": {},
#   "補足": ["幹の下端は z = 0（地面）", "幹の上端は z = TRUNK_H"]
# }
def _tree_trunk(x, y, name, mat):
    h = TRUNK_W / 2.0
    lo = (x - h, y - h, 0.0)
    hi = (x + h, y + h, TRUNK_H)
    return build_buildings._box_object(name, lo, hi, mat)


# {
#   "責務": "街路樹の葉を、幹の上に載る箱として作る",
#   "処理": ["葉の中心を (x, y) に置く", "一辺 LEAVES_W の立方体にする", "幹の上端から上に載せる", "build_buildings の箱の作成で物体にする"],
#   "引数": {
#     "x": "葉の中心の x 座標（メートル）",
#     "y": "葉の中心の y 座標（メートル）",
#     "name": "物体の名前",
#     "mat": "付ける材料"
#   },
#   "戻り値": {"obj": "作った葉の物体"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh と Object を追加する",
#   "エラー": {},
#   "補足": ["葉の下端は幹の上端（z = TRUNK_H）と同じ高さ", "葉の上端は TRUNK_H + LEAVES_W"]
# }
def _tree_leaves(x, y, name, mat):
    h = LEAVES_W / 2.0
    lo = (x - h, y - h, TRUNK_H)
    hi = (x + h, y + h, TRUNK_H + LEAVES_W)
    return build_buildings._box_object(name, lo, hi, mat)
