# Blender のメッシュ物体を libGDX の .g3dj（JSON 形式）に書き出す。
# 標準ライブラリと bpy（呼び出し側が渡すオブジェクト）だけで動く。

import json
import os

# 材料が無い時に使う灰色（RGB）。
DEFAULT_GRAY = (0.5, 0.5, 0.5)
# 灰色の材料の id。
DEFAULT_GRAY_ID = "default_gray"
# 頂点の重複判定に使う小数の桁数。同じ値の頂点をまとめる時の丸め幅。
ROUND_DIGITS = 6
# 出力する g3dj のバージョン（libGDX の G3dModelLoader が読む形式）。
G3DJ_VERSION = [0, 1]
# 頂点の属性（順番は頂点配列の並びと一致させる）。
ATTRIBUTES = ["POSITION", "NORMAL", "TEXCOORD0"]


# {
#   "責務": { "export": "メッシュ物体の群を libGDX の .g3dj（JSON）として path に書き出す" },
#   "処理": [
#     "物体ごとに mesh・node と材料を作る",
#     "同じ id の材料は 1 回だけ materials に入れる",
#     "全体を version・id・meshes・materials・nodes の JSON にまとめる",
#     "親フォルダを作り、UTF-8 で path に書く"
#   ],
#   "引数": {
#     "objects": "bpy のメッシュ物体のリスト",
#     "path": "書き出す .g3dj のパス"
#   },
#   "戻り値": [],
#   "副作用": { "path":"ファイルを作成・上書きする。親フォルダが無ければ作る" },
#   "エラー": {
#     "ValueError": "メッシュ物体でない、または三角形が 1 つも無い物体がある"
#   },
#   "補足": [
#     "Blender の座標系（Z 上）のまま書く。libGDX 側で扱いを決める",
#     "modifier は適用せず、mesh データのみ使う"
#   ]
# }
def export(objects, path):
    # 材料の id ごとに一度だけ書くための辞書（挿入順を保つ）
    materials_by_id = {}
    meshes = []
    nodes = []

    for obj in objects:
        # 物体ごとの mesh・node・材料を作る
        mesh_entry, node_entry, material_id, material_entry = _build_object(obj)
        meshes.append(mesh_entry)
        nodes.append(node_entry)
        # 同じ材料は 1 回だけ materials に入れる
        if material_id not in materials_by_id:
            materials_by_id[material_id] = material_entry

    document = {
        "version": list(G3DJ_VERSION),
        "id": os.path.splitext(os.path.basename(path))[0],
        "meshes": meshes,
        "materials": list(materials_by_id.values()),
        "nodes": nodes,
    }

    # 親フォルダが無ければ作る
    parent = os.path.dirname(os.path.abspath(path))
    os.makedirs(parent, exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(document, f, ensure_ascii=False, indent=2)


# {
#   "責務": { "_build_object": "1 つの物体から mesh・node・材料の辞書を作る" },
#   "処理": [
#     "メッシュ物体かを確かめ、三角形化する",
#     "ワールド変換の回転・拡大を頂点と法線に焼き込み、位置は node 側に分ける",
#     "ループごとの頂点を、位置・法線・UV が同じもの同士でまとめる",
#     "材料の id と辞書を決める"
#   ],
#   "引数": { "obj": "bpy のメッシュ物体" },
#   "戻り値": [
#     "mesh の辞書",
#     "node の辞書",
#     "材料の id",
#     "材料の辞書"
#   ],
#   "副作用": { "obj.data": "三角形キャッシュ（calc_loop_triangles）を更新する" },
#   "エラー": {
#     "ValueError": "メッシュ物体でない、または三角形が 1 つも無い"
#   },
#   "補足": [
#     "面ごとに頂点が分かれるので、エッジの両側で法線が違うハードエッジになる",
#     "鏡映（負の行列式）の物体は三角形の巻き順を反転して表裏を保つ"
#   ]
# }
def _build_object(obj):
    # メッシュ以外は書き出せない
    if getattr(obj, "type", None) != "MESH" or obj.data is None:
        raise ValueError("メッシュ物体ではないため書き出せません: %s" % obj.name)

    mesh = obj.data
    # 三角形化（loop_triangles を作る）
    mesh.calc_loop_triangles()
    if len(mesh.loop_triangles) == 0:
        raise ValueError("三角形が 1 つも無いため書き出せません: %s" % obj.name)

    # ワールド変換を回転・拡大（3x3）と位置に分ける
    matrix = obj.matrix_world
    linear = matrix.to_3x3()
    translation = matrix.to_translation()
    # 法線は逆転置行列で変換する（拡大があっても直交を保つため）
    normal_matrix = linear.inverted_safe().transposed()
    # 鏡映の時は三角形の巻き順を反転して表裏を保つ
    flip = linear.determinant() < 0

    # 有効な UV レイヤー（無い物体は None）
    uv_layer = mesh.uv_layers.active.data if mesh.uv_layers.active else None

    # 重複判定用の辞書: 頂点の値の組 → 出力の頂点番号
    vertex_index_by_key = {}
    # 出力する頂点の値（属性の順に平らに並べる）
    vertices = []
    # 三角形の頂点番号
    indices = []

    for tri in mesh.loop_triangles:
        loop_ids = list(tri.loops)
        if flip:
            loop_ids.reverse()
        for loop_id in loop_ids:
            loop = mesh.loops[loop_id]
            # 位置（回転・拡大のみ適用。位置は node 側に持つ）
            co = linear @ mesh.vertices[loop.vertex_index].co
            # 法線（ループごとの法線を使う）
            normal = (normal_matrix @ loop.normal).normalized()
            # UV（UV が無い時は 0, 0）
            if uv_layer is not None:
                uv = uv_layer[loop_id].uv
                u, v = float(uv[0]), float(uv[1])
            else:
                u, v = 0.0, 0.0

            # 重複判定の鍵（丸めた値の組）
            key = (
                round(co.x, ROUND_DIGITS), round(co.y, ROUND_DIGITS), round(co.z, ROUND_DIGITS),
                round(normal.x, ROUND_DIGITS), round(normal.y, ROUND_DIGITS), round(normal.z, ROUND_DIGITS),
                round(u, ROUND_DIGITS), round(v, ROUND_DIGITS),
            )
            # 同じ値の頂点が既にあれば、その番号を使う
            if key not in vertex_index_by_key:
                vertex_index_by_key[key] = len(vertex_index_by_key)
                vertices.extend(key)
            indices.append(vertex_index_by_key[key])

    mesh_id = obj.name + "_mesh"
    part_id = obj.name + "_part"
    material_id, material_entry = _build_material(obj)

    mesh_entry = {
        "id": mesh_id,
        "attributes": list(ATTRIBUTES),
        "vertices": vertices,
        "parts": [
            {
                "id": part_id,
                "type": "TRIANGLES",
                "indices": indices,
            }
        ],
    }
    node_entry = {
        "id": obj.name,
        "translation": [float(translation.x), float(translation.y), float(translation.z)],
        "parts": [
            {
                "meshpartid": part_id,
                "materialid": material_id,
            }
        ],
    }
    return mesh_entry, node_entry, material_id, material_entry


# {
#   "責務": { "_build_material": "物体の最初の材料から g3dj の材料辞書を作る。材料が無ければ灰色にする" },
#   "処理": [
#     "最初の空でない材料スロットを探す",
#     "材料が無ければ灰色の材料を返す",
#     "材料があれば基本色を取り出し、材料名を id にする"
#   ],
#   "引数": { "obj": "bpy のメッシュ物体" },
#   "戻り値": [
#     "材料の id",
#     "材料の辞書（id と diffuse）"
#   ],
#   "副作用": {},
#   "エラー": {},
#   "補足": [
#     "材料の id は Blender の材料名。材料が無い時は default_gray",
#     "物体の材料は 1 つ目だけ使う。複数スロットの面ごとの材料は分けない"
#   ]
# }
def _build_material(obj):
    # 最初の材料スロットを探す（空のスロットは飛ばす）
    material = None
    for slot_material in getattr(obj.data, "materials", []):
        if slot_material is not None:
            material = slot_material
            break

    # 材料が無ければ灰色
    if material is None:
        return DEFAULT_GRAY_ID, {"id": DEFAULT_GRAY_ID, "diffuse": list(DEFAULT_GRAY)}

    color = _base_color(material)
    return material.name, {"id": material.name, "diffuse": list(color)}


# {
#   "責務": { "_base_color": "材料の基本色（RGB）を取り出す" },
#   "処理": [
#     "ノードの Principled BSDF があれば Base Color を使う",
#     "無ければ viewport の diffuse_color を使う"
#   ],
#   "引数": { "material": "bpy の材料" },
#   "戻り値": { "color": "(r, g, b) の float の組。値は 0.0 から 1.0" },
#   "副作用": {},
#   "エラー": {},
#   "補足": [
#     "alpha は書き出さない"
#   ]
# }
def _base_color(material):
    # ノード材料の Principled BSDF を探す
    if material.use_nodes and material.node_tree is not None:
        for node in material.node_tree.nodes:
            if node.bl_idname == "ShaderNodeBsdfPrincipled":
                base = node.inputs["Base Color"].default_value
                return (float(base[0]), float(base[1]), float(base[2]))

    # ノードが無い材料は viewport の色を使う
    diffuse = material.diffuse_color
    return (float(diffuse[0]), float(diffuse[1]), float(diffuse[2]))
