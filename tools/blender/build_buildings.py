# 都市の建物の模型を bpy で 5 種類作る（住宅・商業・工業・事務所・学校）。
# 標準ライブラリと bpy のみを使い、外部の素材ファイルは読まない。
# 呼ぶ側が場面を初期化してから build() を呼ぶ。
import bmesh
import bpy

# 1 階分の高さ（メートル）。階数に掛けて壁の高さを決める。
FLOOR_H = 3.0
# 窓やドアを壁から外へ出す量（メートル）。窓は凹みではなく板として出す。
PROTRUDE = 0.12
# 窓枠の板を壁の中へ少し埋める量（メートル）。浮いて見えないようにする。
EMBED = 0.02
# 窓枠が窓の四方から外へ広がる量（メートル）。枠の縁の幅になる。
FRAME_MARGIN = 0.1
# 窓台（窓の下の薄い板）の高さと、壁から外へ出す量（メートル）。
SILL_H = 0.06
SILL_OUT = 0.2
# 住宅の窓の庇（窓の上端の薄い板）の厚さ、壁から外へ出す量、窓の幅より左右へ広げる量（メートル）。
HOOD_T = 0.05
HOOD_OUT = 0.1
HOOD_MARGIN = 0.05
# 壁の上端の出っ張り（コーニス）の高さと、壁から外へ出す量（メートル）。
CORNICE_H = 0.12
CORNICE_OUT = 0.15
# 建物の基部（基礎）の高さ（メートル）。壁の下端から地面までを覆う。
BASE_H = 0.4
# 1 種類あたりの物体数の上限（窓の格子を含む）。
MAX_OBJECTS = 500

# 種類ごとの階数。高さ = 階数 × FLOOR_H で決まる。
FLOORS = {
    "residential": 2,
    "commercial": 1,
    "industrial": 2,
    "office": 6,
    "school": 3,
}

# 写実的な基本色（RGB、0〜1）。種類と部位ごとに材料を分ける。
PALETTE = {
    "residential": {
        "wall": (0.86, 0.78, 0.58), "roof": (0.42, 0.14, 0.11),
        "window": (0.45, 0.62, 0.76), "door": (0.36, 0.22, 0.12),
        "base": (0.55, 0.53, 0.50), "trim": (0.92, 0.90, 0.85),
    },
    "commercial": {
        "wall": (0.84, 0.82, 0.76), "roof": (0.36, 0.36, 0.37),
        "window": (0.52, 0.70, 0.82), "door": (0.30, 0.32, 0.36),
        "base": (0.50, 0.50, 0.48), "sign": (0.12, 0.22, 0.48),
    },
    "industrial": {
        "wall": (0.58, 0.57, 0.54), "roof": (0.30, 0.31, 0.33),
        "window": (0.60, 0.72, 0.78), "door": (0.34, 0.38, 0.42),
        "base": (0.42, 0.42, 0.40), "chimney": (0.50, 0.27, 0.20),
    },
    "office": {
        "wall": (0.72, 0.74, 0.76), "roof": (0.40, 0.42, 0.46),
        "window": (0.40, 0.56, 0.70), "door": (0.25, 0.30, 0.36),
        "base": (0.48, 0.48, 0.50), "equip": (0.55, 0.58, 0.62),
    },
    "school": {
        "wall": (0.93, 0.88, 0.74), "roof": (0.48, 0.20, 0.14),
        "window": (0.48, 0.66, 0.80), "door": (0.40, 0.26, 0.14),
        "base": (0.56, 0.54, 0.50), "clock": (0.96, 0.96, 0.92),
    },
}

# 部位の質感ごとの粗さ（Roughness）。ガラスは別に設定する。
_ROUGHNESS = {"brick": 0.85, "concrete": 0.7, "speckle": 0.8, "flat": 0.8}

# {
#   "責務": "種類と部位に対応する材料を返す（無ければ作る）",
#   "処理": ["材料名を決める", "既にあれば再利用する", "無ければ PBR の材料を作る", "基本色を入れ、質感に応じてノードをつなぐ"],
#   "引数": {"kind": "建物の種類", "part": "部位名（wall・roof など）"},
#   "戻り値": {"material": "bpy の材料"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料を追加することがある。Base Color へのリンクを張り直す",
#   "エラー": {},
#   "補足": ["材料名は City_<種類>_<部位> の形にする", "部位が PALETTE に無い時は灰色にする", "壁はレンガかコンクリート、屋根は細かい斑点、窓はガラスの質感にする"]
# }
def _material(kind, part):
    # 材料名で既存の材料を探す。
    name = "City_{}_{}".format(kind, part)
    color = PALETTE[kind].get(part, (0.5, 0.5, 0.5))
    # 同じ名前の材料が場面にあれば再利用する（build を繰り返しても材料が増えない）。
    mat = bpy.data.materials.get(name)
    if mat is None:
        mat = bpy.data.materials.new(name=name)
    # ノードで基本色と粗さを入れる。
    mat.use_nodes = True
    bsdf = _find_principled(mat)
    if bsdf is not None:
        # 前回の張り方が残っていれば外し、基本色を既定の色にしてから張り直す。
        _unlink_base_color(mat, bsdf)
        bsdf.inputs["Base Color"].default_value = _shade(color, 1.0)
        style = _surface_style(kind, part)
        if style == "glass":
            _set_glass(bsdf, color)
        else:
            bsdf.inputs["Roughness"].default_value = _ROUGHNESS[style]
            _link_texture(mat, bsdf, style, color)
    return mat


# {
#   "責務": "材料のノード木から Principled BSDF のノードを探して返す",
#   "処理": ["ノード木の全ノードを順に見る", "種類が BSDF_PRINCIPLED のものを返す", "無ければ None を返す"],
#   "引数": {"mat": "調べる材料"},
#   "戻り値": {"bsdf": "見つけた Principled BSDF のノード。無ければ None"},
#   "フィールド": null,
#   "副作用": "なし",
#   "エラー": {},
#   "補足": ["既定の材料には Principled BSDF が 1 つ入っている"]
# }
def _find_principled(mat):
    # ノード木を順に見て、最初の Principled BSDF を返す。
    for node in mat.node_tree.nodes:
        if node.type == "BSDF_PRINCIPLED":
            return node
    return None


# {
#   "責務": "Base Color の入力に既に入っているリンクを外す",
#   "処理": ["Base Color に繋がっているリンクを集める", "そのリンクを順に外す"],
#   "引数": {"mat": "リンクを外す材料", "bsdf": "Principled BSDF のノード"},
#   "戻り値": {"なし": "戻り値は無い"},
#   "フィールド": null,
#   "副作用": "材料のノード木からリンクを削除する（ノードは残す）",
#   "エラー": {},
#   "補足": ["再実行で模様のリンクが二重にならないための後片付け"]
# }
def _unlink_base_color(mat, bsdf):
    # 繋がっているリンクを一覧にしてから外す（一覧を回しながら外すと壊れるため）。
    for link in list(bsdf.inputs["Base Color"].links):
        mat.node_tree.links.remove(link)


# {
#   "責務": "名前で指定したノードを返し、無ければ作る（同じ名前のノードを重ねない）",
#   "処理": ["同じ名前のノードがあれば取り出す", "無ければ種類を指定して作り、名前を付ける", "位置を決める"],
#   "引数": {
#     "nodes": "ノードの集まり（material.node_tree.nodes）",
#     "name": "ノードの名前",
#     "node_type": "作るノードの種類（例: ShaderNodeTexBrick）",
#     "loc": "ノードエディタ上の位置 (x, y)"
#   },
#   "戻り値": {"node": "取り出した、または作ったノード"},
#   "フィールド": null,
#   "副作用": "無ければノードを 1 つ追加する",
#   "エラー": {},
#   "補足": ["材料を繰り返し作っても、模様のノードが増えない"]
# }
def _node(nodes, name, node_type, loc):
    # 同じ名前のノードが既にあれば、それを使う。
    node = nodes.get(name)
    if node is None:
        node = nodes.new(node_type)
        node.name = name
    node.location = loc
    return node


# {
#   "責務": "基本色（RGB）を、明るさを k 倍した RGBA の 4 要素にする",
#   "処理": ["各成分に k を掛けて 0〜1 に収める", "アルファを 1.0 にして返す"],
#   "引数": {"color": "基本色 (r, g, b)", "k": "明るさの倍率（1.0 で元の色）"},
#   "戻り値": {"rgba": "(r, g, b, 1.0) の 4 要素のタプル"},
#   "フィールド": null,
#   "副作用": "なし",
#   "エラー": {},
#   "補足": ["モルタルや暗い灰色など、基本色に近い色を作るのに使う"]
# }
def _shade(color, k):
    # 各成分を k 倍し、1.0 を超えないように収める。
    return (min(1.0, color[0] * k), min(1.0, color[1] * k), min(1.0, color[2] * k), 1.0)


# {
#   "責務": "部位と種類から、その部位の質感（ガラス・レンガ・コンクリート・斑点・平ら）を決める",
#   "処理": ["窓ならガラス", "壁は住宅・商業・学校ならレンガ、事務所・工場ならコンクリート", "屋根は斑点", "それ以外は平ら"],
#   "引数": {"kind": "建物の種類", "part": "部位名"},
#   "戻り値": {"style": "質感の名前（glass・brick・concrete・speckle・flat のどれか）"},
#   "フィールド": null,
#   "副作用": "なし",
#   "エラー": {},
#   "補足": ["種類が 5 種類以外でも、壁は flat になる"]
# }
def _surface_style(kind, part):
    if part == "window":
        return "glass"
    if part == "wall":
        if kind in ("residential", "commercial", "school"):
            return "brick"
        if kind in ("office", "industrial"):
            return "concrete"
        return "flat"
    if part == "roof":
        return "speckle"
    return "flat"


# {
#   "責務": "質感に応じて、Base Color に模様のノードをつなぐ（平らな質感なら何もしない）",
#   "処理": ["brick ならレンガのノードをつなぐ", "concrete なら灰色の濃淡の模様をつなぐ", "speckle なら屋根の色の濃淡の斑点をつなぐ", "flat は何もしない"],
#   "引数": {"mat": "材料", "bsdf": "Principled BSDF のノード", "style": "質感の名前", "color": "基本色 (r, g, b)"},
#   "戻り値": {"なし": "戻り値は無い"},
#   "フィールド": null,
#   "副作用": "材料のノード木にノードを追加し、Base Color へリンクを張る",
#   "エラー": {},
#   "補足": ["glass は _set_glass が扱うので、ここでは何もしない"]
# }
def _link_texture(mat, bsdf, style, color):
    if style == "brick":
        _link_brick(mat, bsdf, color)
    elif style == "concrete":
        # 基本色の 0.8 倍と 1.15 倍の 2 段階で、コンクリートの粒の模様にする（遠景でも見えるよう差を強くする）。
        _link_noise_ramp(mat, bsdf, "City_concrete", color, 40.0, 4.0, 0.8, 1.15)
    elif style == "speckle":
        # 屋根は基本色の濃淡で、細かい斑点の模様にする。
        _link_noise_ramp(mat, bsdf, "City_speckle", color, 60.0, 6.0, 0.8, 1.1)


# {
#   "責務": "レンガの模様（基本色とモルタル色）を Base Color につなぐ",
#   "処理": ["Brick Texture のノードを用意し、Scale を 7 にする", "Color1 に基本色、Color2 に基本色の 0.9 倍の揺らぎ色、Mortar に基本色の 0.6 倍の目地色を入れる", "Fac を Bump の Height につなぎ、Strength を 0.3 にする", "Color を Base Color、Bump の Normal を Normal につなぐ"],
#   "引数": {"mat": "材料", "bsdf": "Principled BSDF のノード", "color": "基本色 (r, g, b)"},
#   "戻り値": {"なし": "戻り値は無い"},
#   "フィールド": null,
#   "副作用": "材料のノード木にレンガとBumpのノードを追加（既にあれば再利用）し、リンクを張り直す",
#   "エラー": {},
#   "補足": ["Color2 は仕様どおりモルタル色の意味で使う（Blender の Mortar 入力は使わない）", "遠くから見てもレンガの目地が見えるよう、模様を大きくし、目地の暗さを強くする"]
# }
def _link_brick(mat, bsdf, color):
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    # レンガの模様。遠景でも目地が見えるよう、Scale を大きくする。
    brick = _node(nodes, "City_brick", "ShaderNodeTexBrick", (-500, 300))
    brick.inputs["Scale"].default_value = 7.0
    brick.inputs["Color1"].default_value = _shade(color, 1.0)
    # Color2 はレンガごとの色の揺らぎ（わずかに暗い）にする。
    brick.inputs["Color2"].default_value = _shade(color, 0.9)
    # 目地（Mortar）は既定で黒になるため、基本色の 0.6 倍を明示して、壁が黒く見えないようにする。
    brick.inputs["Mortar"].default_value = _shade(color, 0.6)
    # 目地の凹凸を Bump で作る（再実行で同じリンクが重ならないよう、先に外す）。
    bump = _node(nodes, "City_brick_bump", "ShaderNodeBump", (-250, 100))
    bump.inputs["Strength"].default_value = 0.3
    for link in list(bump.inputs["Height"].links):
        links.remove(link)
    for link in list(bsdf.inputs["Normal"].links):
        links.remove(link)
    links.new(brick.outputs["Fac"], bump.inputs["Height"])
    links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    links.new(brick.outputs["Color"], bsdf.inputs["Base Color"])


# {
#   "責務": "ノイズの模様を 2 段階の色に変えて、Base Color につなぐ",
#   "処理": ["Noise Texture を用意し、Scale と Detail を入れる", "Color Ramp を用意し、暗い色と明るい色を入れる", "ノイズの Fac を Color Ramp に、Color Ramp の出力を Base Color につなぐ"],
#   "引数": {
#     "mat": "材料",
#     "bsdf": "Principled BSDF のノード",
#     "prefix": "ノードの名前の接頭辞（重ならないように分ける）",
#     "color": "基本色 (r, g, b)",
#     "scale": "ノイズの大きさ",
#     "detail": "ノイズの細かさ",
#     "dark": "暗い側の倍率",
#     "light": "明るい側の倍率"
#   },
#   "戻り値": {"なし": "戻り値は無い"},
#   "フィールド": null,
#   "副作用": "材料のノード木にノードを追加（既にあれば再利用）し、リンクを張る",
#   "エラー": {},
#   "補足": ["座標は Blender の既定の生成座標を使う（Mapping は置かない）"]
# }
def _link_noise_ramp(mat, bsdf, prefix, color, scale, detail, dark, light):
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    noise = _node(nodes, prefix + "_noise", "ShaderNodeTexNoise", (-700, 0))
    noise.inputs["Scale"].default_value = scale
    noise.inputs["Detail"].default_value = detail
    ramp = _node(nodes, prefix + "_ramp", "ShaderNodeValToRGB", (-400, 0))
    # 色の帯の両端を、基本色の暗い版と明るい版にする。
    ramp.color_ramp.elements[0].color = _shade(color, dark)
    ramp.color_ramp.elements[1].color = _shade(color, light)
    links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
    links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])


# {
#   "責務": "窓の材料をガラスの質感にする（光沢を強く、透明にはしない）",
#   "処理": ["基本色を入れる", "粗さを 0.05 にする", "金属性を 0 にする", "透過を 0 にする", "Specular IOR Level を 0.8 にする"],
#   "引数": {"bsdf": "Principled BSDF のノード", "color": "基本色 (r, g, b)"},
#   "戻り値": {"なし": "戻り値は無い"},
#   "フィールド": null,
#   "副作用": "bsdf の入力値を変える",
#   "エラー": {},
#   "補足": ["Transmission ノードは使わない。透過の重みは 0 のまま"]
# }
def _set_glass(bsdf, color):
    bsdf.inputs["Base Color"].default_value = _shade(color, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.05
    bsdf.inputs["Metallic"].default_value = 0.0
    bsdf.inputs["Transmission Weight"].default_value = 0.0
    bsdf.inputs["Specular IOR Level"].default_value = 0.8


# {
#   "責務": "bmesh で作った形を、場面に載る物体にする",
#   "処理": ["bmesh から Mesh を作る", "材料を 1 つ付ける", "場面の既定の集まりに物体を載せる"],
#   "引数": {"name": "物体の名前", "bm": "作り終えた bmesh", "mat": "付ける材料"},
#   "戻り値": {"obj": "場面に載った物体"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh と Object を追加し、場面の集まりに載せる",
#   "エラー": {},
#   "補足": ["bm は呼び出し後に解放する", "物体の原点は変えず、座標は建物の底面中心を基準にした値のまま"]
# }
def _new_object(name, bm, mat):
    # bmesh を Mesh に書き出す。
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    obj.data.materials.append(mat)
    # 場面の既定の集まりに載せる。
    bpy.context.scene.collection.objects.link(obj)
    return obj


# {
#   "責務": "直方体を 1 つの物体として作る",
#   "処理": ["8 頂点を作る", "6 面を張る", "面の向きを外向きに揃える", "物体にして返す"],
#   "引数": {"name": "物体の名前", "lo": "最小の角 (x, y, z)", "hi": "最大の角 (x, y, z)", "mat": "付ける材料"},
#   "戻り値": {"obj": "作った直方体の物体"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh と Object を追加する",
#   "エラー": {},
#   "補足": ["lo と hi の各成分は lo より大きい値を渡す前提", "窓・扉・壁・屋根の板に使う"]
# }
def _box_object(name, lo, hi, mat):
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    bm = bmesh.new()
    # 底の 4 頂点、上の 4 頂点の順に作る。
    corners = [
        (x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0),
        (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1),
    ]
    verts = [bm.verts.new(p) for p in corners]
    # 6 面を張る（頂点の番号で指定する）。
    for idx in ((0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4),
                (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)):
        bm.faces.new([verts[i] for i in idx])
    bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
    return _new_object(name, bm, mat)


# {
#   "責務": "2 次元の多角形を、もう一つの軸に沿って押し出した立体を作る（切妻の屋根・のこぎり屋根など）",
#   "処理": ["多角形の頂点を 3 次元にして、始点側と終点側の 2 枚を作る", "両者をつないで側面を張る", "面の向きを揃えて物体にする"],
#   "引数": {
#     "name": "物体の名前",
#     "profile": "多角形の頂点 [(u, v), ...]（凸で、順に並べる）",
#     "plane": "多角形のある平面（'xz'・'yz'・'xy'）。押し出す軸は残りの軸",
#     "a0": "押し出しの始点",
#     "a1": "押し出しの終点",
#     "mat": "付ける材料"
#   },
#   "戻り値": {"obj": "押し出した立体の物体"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh と Object を追加する",
#   "エラー": {},
#   "補足": ["plane が 'xz' の時は (u, v) = (x, z) で押し出しは y 軸", "plane が 'yz' の時は (u, v) = (y, z) で押し出しは x 軸"]
# }
def _extrude_object(name, profile, plane, a0, a1, mat):
    def to3(u, v, a):
        # 2 次元の点を、平面に応じて 3 次元の点にする。
        if plane == "yz":
            return (a, u, v)
        if plane == "xz":
            return (u, a, v)
        return (u, v, a)

    bm = bmesh.new()
    n = len(profile)
    # 始点側の頂点を先に、終点側の頂点を後に作る。
    front = [bm.verts.new(to3(u, v, a0)) for u, v in profile]
    back = [bm.verts.new(to3(u, v, a1)) for u, v in profile]
    # 始点側と終点側の両端の面を張る。
    bm.faces.new(front)
    bm.faces.new(list(reversed(back)))
    # 多角形の各辺から側面を張る。
    for i in range(n):
        j = (i + 1) % n
        bm.faces.new([front[i], front[j], back[j], back[i]])
    bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
    return _new_object(name, bm, mat)


# {
#   "責務": "建物の外壁のどれかの面に、壁から外へ出た板（窓・扉・看板）を作る",
#   "処理": ["面に応じて外へ出す範囲を決める", "u の範囲と z の範囲を板の大きさにする", "直方体の物体にする"],
#   "引数": {
#     "name": "物体の名前",
#     "face": "面（'front' 'back' 'left' 'right'）",
#     "W": "建物の幅（X 方向）",
#     "D": "建物の奥行き（Y 方向）",
#     "u0": "面の上の始点（front/back は X、left/right は Y）",
#     "u1": "面の上の終点",
#     "z0": "板の下端の高さ",
#     "z1": "板の上端の高さ",
#     "mat": "付ける材料",
#     "protrude": "壁から外へ出す量"
#   },
#   "戻り値": {"obj": "作った板の物体"},
#   "フィールド": null,
#   "副作用": "bpy.data に Mesh と Object を追加する",
#   "エラー": {"ValueError": "face が 4 つの面のどれでもない時"},
#   "補足": ["壁の中へ EMBED だけ埋めて、壁との隙間を作らない"]
# }
def _face_box(name, face, W, D, u0, u1, z0, z1, mat, protrude=PROTRUDE):
    # 面に応じて、外へ出す方向の範囲を決める。
    if face == "front":
        ylo, yhi = -D / 2 - protrude, -D / 2 + EMBED
        return _box_object(name, (u0, ylo, z0), (u1, yhi, z1), mat)
    if face == "back":
        ylo, yhi = D / 2 - EMBED, D / 2 + protrude
        return _box_object(name, (u0, ylo, z0), (u1, yhi, z1), mat)
    if face == "left":
        xlo, xhi = -W / 2 - protrude, -W / 2 + EMBED
        return _box_object(name, (xlo, u0, z0), (xhi, u1, z1), mat)
    if face == "right":
        xlo, xhi = W / 2 - EMBED, W / 2 + protrude
        return _box_object(name, (xlo, u0, z0), (xhi, u1, z1), mat)
    raise ValueError("面は front・back・left・right のどれかにしてください: {}".format(face))


# {
#   "責務": "ある面に窓の格子を手続きで並べ、窓の板を out に追加する",
#   "処理": ["面の長さを cols で等分する", "各列の中心に窓の板を作る", "窓の真下に窓台の薄い板を作る（sill が有る時）", "zs の各段に同じ窓を並べる", "skip が真の窓は作らない"],
#   "引数": {
#     "out": "作った物体を追加するリスト",
#     "name": "物体名の接頭辞",
#     "mat": "窓の材料",
#     "face": "面（'front' 'back' 'left' 'right'）",
#     "W": "建物の幅",
#     "D": "建物の奥行き",
#     "zs": "各段の窓の中心の高さのリスト",
#     "cols": "面に並べる列数",
#     "win_w": "窓の幅",
#     "win_h": "窓の高さ",
#     "skip": "(列の番号, 窓の中心の高さ) を受け、真なら作らない関数。無ければ None",
#     "frame": "窓枠の材料。無ければ None（枠を作らない）。枠は窓より一回り大きく、窓より浅く出す",
#     "sill": "窓台の材料。無ければ None（窓台を作らない）。窓台は窓の真下に、窓より深く出す"
#   },
#   "戻り値": {"out": "窓の物体を追加したリスト（同じオブジェクト）"},
#   "フィールド": null,
#   "副作用": "out に窓の物体（と枠の物体）を追加し、bpy.data に物体を追加する",
#   "エラー": {},
#   "補足": ["前後の面は X 方向、左右の面は Y 方向に列を並べる", "窓の数は cols × len(zs) 以下", "枠は窓の四方に FRAME_MARGIN だけ広く、半分の出っ張りにして、窓の周りに縁だけ見せる", "窓台は窓と同じ幅で、窓の下端から SILL_H だけ下に SILL_OUT 出す。窓と枠の数だけ物体が増える"]
# }
def _facade_windows(out, name, mat, face, W, D, zs, cols, win_w, win_h, skip=None, frame=None, sill=None):
    length = W if face in ("front", "back") else D
    for i in range(cols):
        # 列の中心（面の中央を基準にした位置）。
        uc = -length / 2 + (i + 0.5) * length / cols
        for z in zs:
            if skip is not None and skip(i, z):
                continue
            key = "{}_{}_{}".format(name, i, round(z, 2))
            # 枠があれば、窓の板より一回り大きく、浅く出した板を先に作る（窓が前に来て縁だけ見える）。
            if frame is not None:
                m = FRAME_MARGIN
                out.append(_face_box(
                    key + "_frame", face, W, D,
                    uc - win_w / 2 - m, uc + win_w / 2 + m,
                    z - win_h / 2 - m, z + win_h / 2 + m, frame, protrude=PROTRUDE / 2))
            # 窓の板を、列の中心から幅の半分ずつ両側へ広げて作る。
            out.append(_face_box(
                key, face, W, D,
                uc - win_w / 2, uc + win_w / 2,
                z - win_h / 2, z + win_h / 2, mat))
            # 窓台があれば、窓の真下に薄く出した板を作る（窓の下端に接する）。
            if sill is not None:
                out.append(_face_box(
                    key + "_sill", face, W, D,
                    uc - win_w / 2, uc + win_w / 2,
                    z - win_h / 2 - SILL_H, z - win_h / 2, sill, protrude=SILL_OUT))
    return out


# {
#   "責務": "ある面の窓の上端に、薄い庇の板を窓 1 つにつき 1 個作る",
#   "処理": ["窓の幅より左右 HOOD_MARGIN ずつ広い庇を作る", "庇は窓の上端から HOOD_T だけ上に置く", "庇は壁から HOOD_OUT だけ外へ出す", "zs の各段・各列に同じ庇を並べる", "skip が真の窓には庇を作らない"],
#   "引数": {
#     "out": "作った物体を追加するリスト",
#     "name": "物体名の接頭辞（例 res_hood）",
#     "mat": "庇の材料",
#     "face": "面（'front' 'back' 'left' 'right'）",
#     "W": "建物の幅",
#     "D": "建物の奥行き",
#     "zs": "各段の窓の中心の高さのリスト",
#     "cols": "面に並べる列数",
#     "win_w": "窓の幅",
#     "win_h": "窓の高さ",
#     "start": "最初の庇の番号（物体名は {name}_{番号}）",
#     "skip": "(列の番号, 窓の中心の高さ) を受け、真なら庇を作らない関数。無ければ None"
#   },
#   "戻り値": {"next": "次に使う番号（start に作った庇の数を足した値）"},
#   "フィールド": null,
#   "副作用": "out に庇の物体を追加し、bpy.data に物体を追加する",
#   "エラー": {},
#   "補足": ["庇の幅は窓の幅に HOOD_MARGIN を左右に足した幅", "窓と同じ列の位置と skip の条件を使うので、窓が無い所には庇も無い", "既存の窓台はそのまま残し、庇は窓台に重ねて足さない（窓台と庇は別の位置）"]
# }
def _window_hoods(out, name, mat, face, W, D, zs, cols, win_w, win_h, start, skip=None):
    length = W if face in ("front", "back") else D
    n = start
    for i in range(cols):
        # 列の中心（面の中央を基準にした位置）。
        uc = -length / 2 + (i + 0.5) * length / cols
        for z in zs:
            if skip is not None and skip(i, z):
                continue
            # 窓の上端から上へ薄く置く。
            top = z + win_h / 2
            out.append(_face_box(
                "{}_{}".format(name, n), face, W, D,
                uc - win_w / 2 - HOOD_MARGIN, uc + win_w / 2 + HOOD_MARGIN,
                top, top + HOOD_T, mat, protrude=HOOD_OUT))
            n += 1
    return n


# {
#   "責務": "2 階建ての住宅を作る（外壁・窓の格子・窓の庇・切妻の屋根・玄関の扉）",
#   "処理": ["基礎と外壁の箱を作る", "前後と左右の窓の格子を、窓枠と窓台つきで並べる", "窓の上端に庇を 1 個ずつ置く（窓台は既存のものを使う）", "玄関の扉を前面の中央に置く", "前面の 1 階分の高さに、バルコニーの薄い板を前へ出す", "前面の中央の窓の列の下に、階ごとのベランダの手すりの薄い箱を置く", "壁の上端にコーニスの薄い箱を載せる", "切妻の屋根を押し出して載せる", "切妻の屋根の下端の外形に沿って、縁の薄い箱を 4 個（前後・左右）輪のように載せる"],
#   "引数": null,
#   "戻り値": {"objs": "作った物体のリスト"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料と物体を追加する",
#   "エラー": {},
#   "補足": ["幅 10 m、奥行き 8 m、壁の高さは階数 × 3 m = 6 m", "切妻の棟の高さは壁の上に 2 m", "コーニスは壁の上端から 0.12 m 上、壁から 0.15 m 外へ出す", "バルコニーは幅が前面の幅から左右 0.4 m 短く、奥行き 1.6 m、厚さ 0.1 m で、床の高さ（3 m）に置く"]
# }

def _build_residential():
    kind = "residential"
    W, D, floors = 10.0, 8.0, FLOORS[kind]
    h = floors * FLOOR_H
    objs = []
    # 基礎と外壁。
    objs.append(_box_object("res_base", (-W / 2 - 0.1, -D / 2 - 0.1, 0.0), (W / 2 + 0.1, D / 2 + 0.1, BASE_H), _material(kind, "base")))
    objs.append(_box_object("res_wall", (-W / 2, -D / 2, 0.0), (W / 2, D / 2, h), _material(kind, "wall")))
    # 壁の上端の薄い出っ張り（コーニス）。
    objs.append(_box_object("res_cornice", (-W / 2 - CORNICE_OUT, -D / 2 - CORNICE_OUT, h), (W / 2 + CORNICE_OUT, D / 2 + CORNICE_OUT, h + CORNICE_H), _material(kind, "trim")))
    # 窓の段（各階の中央）。
    zs = [f * FLOOR_H + 1.5 for f in range(floors)]
    win = _material(kind, "window")
    frame = _material(kind, "door")
    sill = _material(kind, "trim")
    # 玄関の扉の列（前面の中央の列）を 1 階だけ空ける。
    door_col = 1
    _facade_windows(objs, "res_win_front", win, "front", W, D, zs, 3, 1.2, 1.4,
                    skip=lambda i, z: i == door_col and z < FLOOR_H, frame=frame, sill=sill)
    _facade_windows(objs, "res_win_back", win, "back", W, D, zs, 3, 1.2, 1.4, frame=frame, sill=sill)
    _facade_windows(objs, "res_win_left", win, "left", W, D, zs, 2, 1.2, 1.4, frame=frame, sill=sill)
    _facade_windows(objs, "res_win_right", win, "right", W, D, zs, 2, 1.2, 1.4, frame=frame, sill=sill)
    # 窓の上端の庇（窓 1 つにつき 1 個）。窓台は既存のものを使い、二重には足さない。
    hood = _material(kind, "trim")
    hood_no = 1
    hood_no = _window_hoods(objs, "res_hood", hood, "front", W, D, zs, 3, 1.2, 1.4, hood_no,
                            skip=lambda i, z: i == door_col and z < FLOOR_H)
    hood_no = _window_hoods(objs, "res_hood", hood, "back", W, D, zs, 3, 1.2, 1.4, hood_no)
    hood_no = _window_hoods(objs, "res_hood", hood, "left", W, D, zs, 2, 1.2, 1.4, hood_no)
    hood_no = _window_hoods(objs, "res_hood", hood, "right", W, D, zs, 2, 1.2, 1.4, hood_no)
    # 玄関の扉（前面の中央、床から 2.1 m）。
    objs.append(_face_box("res_door", "front", W, D, -0.5, 0.5, 0.0, 2.1, _material(kind, "door")))
    # 前面のバルコニー（1 階分の高さの床の線に、薄い板を前へ出す）。
    # 幅は前面の幅から左右 0.2 m ずつ引き、奥行きは 1.6 m、厚さは 0.1 m。
    balcony_inset, balcony_out, balcony_t = 0.2, 1.6, 0.1
    objs.append(_box_object("res_balcony", (-W / 2 + balcony_inset, -D / 2 - balcony_out, FLOOR_H), (W / 2 - balcony_inset, -D / 2 + EMBED, FLOOR_H + balcony_t), _material(kind, "trim")))
    # 前面の中央の窓の列の下に、階ごとのベランダの手すり（薄い箱）を置く。
    # 幅 2.4 m・高さ 0.9 m・厚さ 0.08 m。床の高さの 0.1 m 上から立ち上げ、壁から 0.4 m 外に置く。
    rail_w, rail_h, rail_t, rail_out, rail_lift = 2.4, 0.9, 0.08, 0.4, 0.1
    rail_y0 = -D / 2 - rail_out
    for f in range(floors):
        rail_z0 = f * FLOOR_H + rail_lift
        objs.append(_box_object("res_balcony_{}".format(f + 1), (-rail_w / 2, rail_y0, rail_z0), (rail_w / 2, rail_y0 + rail_t, rail_z0 + rail_h), _material(kind, "trim")))
    # 切妻の屋根。奥行き方向の断面を押し出して、棟を X 方向に通す。
    overhang = 0.4
    ridge = h + 2.0
    profile = [(-D / 2 - overhang, h), (D / 2 + overhang, h), (0.0, ridge)]
    objs.append(_extrude_object("res_roof", profile, "yz", -W / 2 - overhang, W / 2 + overhang, _material(kind, "roof")))
    # 屋根の縁（商業と同じ厚さ 0.1 m・外形より 0.1 m 外・下端の上 0.1 m から）。
    # 切妻は斜面なので、商業のように全面の板を載せると屋根に食い込む。そこで下端の外形に沿う輪にする。
    roof_out, edge_out, edge_lift, edge_t = overhang, 0.1, 0.1, 0.1
    edge_lo, edge_hi = h + edge_lift, h + edge_lift + edge_t
    ex, ey = W / 2 + roof_out, D / 2 + roof_out
    edge_mat = _material(kind, "roof")
    # 前後の縁（X 方向に屋根の外形を覆う）。
    objs.append(_box_object("res_roof_edge_front", (-ex - edge_out, -ey - edge_out, edge_lo), (ex + edge_out, -ey, edge_hi), edge_mat))
    objs.append(_box_object("res_roof_edge_back", (-ex - edge_out, ey, edge_lo), (ex + edge_out, ey + edge_out, edge_hi), edge_mat))
    # 左右の縁（前後の縁の間を埋める）。
    objs.append(_box_object("res_roof_edge_left", (-ex - edge_out, -ey, edge_lo), (-ex, ey, edge_hi), edge_mat))
    objs.append(_box_object("res_roof_edge_right", (ex, -ey, edge_lo), (ex + edge_out, ey, edge_hi), edge_mat))
    return objs


# {
#   "責務": "1 階の店舗を作る（大きな窓・看板の帯・平屋根）",
#   "処理": ["基礎と外壁の箱を作る", "前面に看板の帯を載せる", "大きな窓（ショーウィンドウ）を窓枠と窓台つきで並べ、中央に入口の扉を置く", "壁の上端にコーニスの薄い箱を載せる", "階の境ごとに、前面の胴蛇腹（壁から 0.05 m 外の薄い箱）を幅いっぱいに載せる", "平屋根の板を載せる", "屋根の外周に沿う縁の薄い箱を載せる"],
#   "引数": null,
#   "戻り値": {"objs": "作った物体のリスト"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料と物体を追加する",
#   "エラー": {},
#   "補足": ["幅 16 m、奥行き 10 m、壁の高さは 1 階 = 3 m", "看板の上端は 3.2 m で、建物の最高点になる"]
# }
def _build_commercial():
    kind = "commercial"
    W, D, floors = 16.0, 10.0, FLOORS[kind]
    h = floors * FLOOR_H
    objs = []
    objs.append(_box_object("com_base", (-W / 2 - 0.1, -D / 2 - 0.1, 0.0), (W / 2 + 0.1, D / 2 + 0.1, BASE_H), _material(kind, "base")))
    objs.append(_box_object("com_wall", (-W / 2, -D / 2, 0.0), (W / 2, D / 2, h), _material(kind, "wall")))
    # 壁の上端の薄い出っ張り（コーニス）。
    objs.append(_box_object("com_cornice", (-W / 2 - CORNICE_OUT, -D / 2 - CORNICE_OUT, h), (W / 2 + CORNICE_OUT, D / 2 + CORNICE_OUT, h + CORNICE_H), _material(kind, "roof")))
    # 看板の帯（前面の上部、壁の上端をまたぐ）。
    objs.append(_face_box("com_sign", "front", W, D, -W / 2 + 0.6, W / 2 - 0.6, 2.5, 3.2, _material(kind, "sign"), protrude=0.15))
    # ショーウィンドウ（大きな窓）。前面の中央は入口の扉にするため空ける。
    win = _material(kind, "window")
    frame = _material(kind, "door")
    sill = _material(kind, "trim")
    zc = 1.4
    _facade_windows(objs, "com_win_front", win, "front", W, D, [zc], 3, 3.0, 2.0,
                    skip=lambda i, z: i == 1, frame=frame, sill=sill)
    _facade_windows(objs, "com_win_back", win, "back", W, D, [zc], 3, 3.0, 2.0, frame=frame, sill=sill)
    _facade_windows(objs, "com_win_left", win, "left", W, D, [zc], 2, 3.0, 2.0, frame=frame, sill=sill)
    _facade_windows(objs, "com_win_right", win, "right", W, D, [zc], 2, 3.0, 2.0, frame=frame, sill=sill)
    # 入口の扉（前面の中央、床から 2.2 m）。
    objs.append(_face_box("com_door", "front", W, D, -0.6, 0.6, 0.0, 2.2, _material(kind, "door")))
    # 階の境ごとの胴蛇腹（前面の細い帯）。床の線を中心に厚さ 0.08 m、壁から 0.05 m 外へ出し、幅は建物と同じ。
    belt_t, belt_out = 0.08, 0.05
    belt = _material(kind, "roof")
    for f in range(1, floors + 1):
        line = f * FLOOR_H
        objs.append(_face_box("com_belt_{}".format(f), "front", W, D, -W / 2, W / 2,
                              line - belt_t / 2, line + belt_t / 2, belt, protrude=belt_out))
    # 平屋根の板（壁より少し大きく、薄く載せる）。
    objs.append(_box_object("com_roof", (-W / 2 - 0.2, -D / 2 - 0.2, h), (W / 2 + 0.2, D / 2 + 0.2, h + 0.15), _material(kind, "roof")))
    # 屋根の縁の帯（屋根の外形より 0.1 m 外へ出す薄い箱。屋根の下端の上 0.1 m から厚さ 0.1 m）。
    roof_out, edge_out, edge_lift, edge_t = 0.2, 0.1, 0.1, 0.1
    objs.append(_box_object("com_roof_edge", (-W / 2 - roof_out - edge_out, -D / 2 - roof_out - edge_out, h + edge_lift),
                            (W / 2 + roof_out + edge_out, D / 2 + roof_out + edge_out, h + edge_lift + edge_t), _material(kind, "roof")))
    return objs


# {
#   "責務": "工場を作る（のこぎり屋根・高い窓の帯・煙突 1 本）",
#   "処理": ["基礎と外壁の箱を作る", "高い位置に窓の帯を、窓枠と窓台つきで並べる", "のこぎり屋根の断面を押し出して 4 つ並べる", "煙突を後ろ側の角に立てる", "前面に大きな搬入の扉を置く", "のこぎり屋根の外周に沿う縁の薄い箱を載せる"],
#   "引数": null,
#   "戻り値": {"objs": "作った物体のリスト"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料と物体を追加する",
#   "エラー": {},
#   "補足": ["幅 20 m、奥行き 12 m、壁の高さは 2 階分 = 6 m", "煙突の上端は 10 m、のこぎり屋根の山は 7.5 m"]
# }
def _build_industrial():
    kind = "industrial"
    W, D, floors = 20.0, 12.0, FLOORS[kind]
    h = floors * FLOOR_H
    objs = []
    objs.append(_box_object("ind_base", (-W / 2 - 0.1, -D / 2 - 0.1, 0.0), (W / 2 + 0.1, D / 2 + 0.1, BASE_H), _material(kind, "base")))
    objs.append(_box_object("ind_wall", (-W / 2, -D / 2, 0.0), (W / 2, D / 2, h), _material(kind, "wall")))
    # 高い窓の帯（壁の上部に横長に並べる）。
    win = _material(kind, "window")
    frame = _material(kind, "door")
    sill = _material(kind, "trim")
    band = [h - 1.2]
    _facade_windows(objs, "ind_band_front", win, "front", W, D, band, 10, 1.6, 1.0, frame=frame, sill=sill)
    _facade_windows(objs, "ind_band_back", win, "back", W, D, band, 10, 1.6, 1.0, frame=frame, sill=sill)
    _facade_windows(objs, "ind_band_left", win, "left", W, D, band, 6, 2.0, 1.0, frame=frame, sill=sill)
    _facade_windows(objs, "ind_band_right", win, "right", W, D, band, 6, 2.0, 1.0, frame=frame, sill=sill)
    # 搬入の扉（前面の中央、大きな扉）。
    objs.append(_face_box("ind_door", "front", W, D, -2.0, 2.0, 0.0, 3.6, _material(kind, "door")))
    # のこぎり屋根。各山は、低い側から高い側へ傾いた斜面と、垂直の採光面からなる断面。
    roof = _material(kind, "roof")
    teeth = 4
    tooth_w = W / teeth
    low, high = h, h + 1.5
    for k in range(teeth):
        xa = -W / 2 + k * tooth_w
        xb = xa + tooth_w
        profile = [(xa, low), (xb, high), (xb, low)]
        objs.append(_extrude_object("ind_saw_{}".format(k), profile, "xz", -D / 2, D / 2, roof))
    # 煙突 1 本（後ろ側の右の角に、屋根から上へ立てる）。
    objs.append(_box_object("ind_chimney", (W / 2 - 3.0, D / 2 - 3.0, 5.0), (W / 2 - 1.6, D / 2 - 1.4, 10.0), _material(kind, "chimney")))
    # 屋根の縁の帯（のこぎり屋根の外形より 0.1 m 外へ出す薄い箱。屋根の下端の上 0.1 m から厚さ 0.1 m）。
    edge_out, edge_lift, edge_t = 0.1, 0.1, 0.1
    objs.append(_box_object("ind_roof_edge", (-W / 2 - edge_out, -D / 2 - edge_out, h + edge_lift),
                            (W / 2 + edge_out, D / 2 + edge_out, h + edge_lift + edge_t), roof))
    return objs


# {
#   "責務": "6 階建ての事務所（高層）を作る（各階の窓の格子・屋上の設備の箱）",
#   "処理": ["基礎と外壁の箱を作る", "各階の窓の格子を、窓枠と窓台つきで 4 面に並べる", "正面の窓の列の間に、1 階だけ縦の柱（マリオン）を足す（中央の入口の位置は除く）", "1 階の中央に入口を置く", "屋上の設備の箱を載せる", "屋上の中央に、高さ 1.2 m の屋根の段を載せる"],
#   "引数": null,
#   "戻り値": {"objs": "作った物体のリスト"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料と物体を追加する",
#   "エラー": {},
#   "補足": ["幅 24 m、奥行き 16 m、壁の高さは 6 階 = 18 m", "窓は 4 面の合計で 300 個前後で、物体数の上限 500 に収める", "屋根の段は設備の箱と重なり、幅と奥行きは屋上の 40%"]
# }
def _build_office():
    kind = "office"
    W, D, floors = 24.0, 16.0, FLOORS[kind]
    h = floors * FLOOR_H
    objs = []
    objs.append(_box_object("off_base", (-W / 2 - 0.1, -D / 2 - 0.1, 0.0), (W / 2 + 0.1, D / 2 + 0.1, BASE_H), _material(kind, "base")))
    objs.append(_box_object("off_wall", (-W / 2, -D / 2, 0.0), (W / 2, D / 2, h), _material(kind, "wall")))
    # 各階の窓の段（階ごとの中央）。
    zs = [f * FLOOR_H + 1.5 for f in range(floors)]
    win = _material(kind, "window")
    frame = _material(kind, "door")
    sill = _material(kind, "trim")
    # 1 階の中央の列は、入口のガラス扉にする。
    _facade_windows(objs, "off_win_front", win, "front", W, D, zs, 8, 1.6, 1.8,
                    skip=lambda i, z: i in (3, 4) and z < FLOOR_H, frame=frame, sill=sill)
    _facade_windows(objs, "off_win_back", win, "back", W, D, zs, 8, 1.6, 1.8, frame=frame, sill=sill)
    _facade_windows(objs, "off_win_left", win, "left", W, D, zs, 5, 1.6, 1.8, frame=frame, sill=sill)
    _facade_windows(objs, "off_win_right", win, "right", W, D, zs, 5, 1.6, 1.8, frame=frame, sill=sill)
    # 正面の窓の列の間（隣り合う窓の中間）に、縦の柱（マリオン）を 1 階だけ足す。
    # 6 階分だと 7 本 × 6 階 = 42 本で物体数の上限 500 を超えるため、1 階だけに絞る。
    # 柱は幅 0.12 m・厚さ 0.1 m、壁から 0.05 m 外へ出し、階の高さいっぱいにする。
    # 列の端（建物の両端）には足さない。中央（入口の扉の位置）の柱は足さない。
    mullion_cols = 8
    mullion_no = 0
    for k in range(1, mullion_cols):
        if k == mullion_cols // 2:
            continue
        mullion_no += 1
        xm = -W / 2 + k * W / mullion_cols
        objs.append(_box_object(
            "off_mullion_{}".format(mullion_no),
            (xm - 0.06, -D / 2 - 0.05, 0.0),
            (xm + 0.06, -D / 2 + 0.05, FLOOR_H),
            frame))
    # 入口のガラス扉（前面の中央、1 階）。
    objs.append(_face_box("off_door", "front", W, D, -1.5, 1.5, 0.0, 2.6, _material(kind, "door")))
    # 屋上の設備の箱（中央、屋上から 2 m）。
    objs.append(_box_object("off_equip", (-3.0, -2.0, h), (3.0, 2.0, h + 2.0), _material(kind, "equip")))
    # 屋根の段（屋上の中央に、幅と奥行きの 40% で、高さ 1.2 m の小さな箱）。
    objs.append(_box_object("off_roof_step", (-W * 0.2, -D * 0.2, h), (W * 0.2, D * 0.2, h + 1.2), _material(kind, "roof")))
    return objs


# {
#   "責務": "3 階建ての学校を作る（窓の格子・中央の玄関の張り出し・屋上の時計塔）",
#   "処理": ["基礎と外壁の箱を作る", "壁の上端にコーニスの薄い箱を載せる", "前後と左右の窓の格子を、窓枠と窓台つきで並べる", "中央の玄関の張り出しを前へ出す", "玄関の扉と時計盤を付ける", "階の境ごとに、前面の胴蛇腹（壁から 0.05 m 外の薄い箱）を幅いっぱいに載せる", "屋上の中央に、高さ 1.2 m の屋根の段を載せる", "屋上の中央に時計塔を載せる"],
#   "引数": null,
#   "戻り値": {"objs": "作った物体のリスト"},
#   "フィールド": null,
#   "副作用": "bpy.data に材料と物体を追加する",
#   "エラー": {},
#   "補足": ["幅 24 m、奥行き 12 m、壁の高さは 3 階 = 9 m", "時計塔の上端は 12 m", "屋根の段は時計塔と重なり、幅と奥行きは屋上の 40%", "玄関の扉は張り出しの前面より外へ出さず、張り出しの奥行きの内側に収める"]
# }
def _build_school():
    kind = "school"
    W, D, floors = 24.0, 12.0, FLOORS[kind]
    h = floors * FLOOR_H
    objs = []
    objs.append(_box_object("sch_base", (-W / 2 - 0.1, -D / 2 - 0.1, 0.0), (W / 2 + 0.1, D / 2 + 0.1, BASE_H), _material(kind, "base")))
    objs.append(_box_object("sch_wall", (-W / 2, -D / 2, 0.0), (W / 2, D / 2, h), _material(kind, "wall")))
    # 壁の上端の薄い出っ張り（コーニス）。
    objs.append(_box_object("sch_cornice", (-W / 2 - CORNICE_OUT, -D / 2 - CORNICE_OUT, h), (W / 2 + CORNICE_OUT, D / 2 + CORNICE_OUT, h + CORNICE_H), _material(kind, "roof")))
    # 中央の玄関の張り出し（前へ 2 m 出し、高さ 4 m）。
    canopy_depth = 2.0
    canopy_h = 4.0
    objs.append(_box_object("sch_canopy", (-3.0, -D / 2 - canopy_depth, 0.0), (3.0, -D / 2 + EMBED, canopy_h), _material(kind, "roof")))
    # 窓の段。玄関の張り出しに当たる前面の中央の窓は作らない。
    zs = [f * FLOOR_H + 1.5 for f in range(floors)]
    win = _material(kind, "window")
    frame = _material(kind, "door")
    sill = _material(kind, "trim")
    _facade_windows(objs, "sch_win_front", win, "front", W, D, zs, 6, 1.6, 1.6,
                    skip=lambda i, z: i in (2, 3) and z < canopy_h + 0.5, frame=frame, sill=sill)
    _facade_windows(objs, "sch_win_back", win, "back", W, D, zs, 6, 1.6, 1.6, frame=frame, sill=sill)
    _facade_windows(objs, "sch_win_left", win, "left", W, D, zs, 3, 1.6, 1.6, frame=frame, sill=sill)
    _facade_windows(objs, "sch_win_right", win, "right", W, D, zs, 3, 1.6, 1.6, frame=frame, sill=sill)
    # 玄関の扉（張り出しの前面の中央）。扉の外側の面は張り出しの前面と同じ位置にし、張り出しの外へ出さない。
    door_depth = 0.1
    objs.append(_box_object("sch_door", (-1.0, -D / 2 - canopy_depth, 0.0), (1.0, -D / 2 - canopy_depth + door_depth, 2.4), _material(kind, "door")))
    # 屋上の時計塔（中央、屋上から 3 m）と、その前後の時計盤。
    tower_top = h + 3.0
    objs.append(_box_object("sch_tower", (-2.0, -2.0, h), (2.0, 2.0, tower_top), _material(kind, "wall")))
    clock = _material(kind, "clock")
    objs.append(_box_object("sch_clock_front", (-0.9, -2.0 - PROTRUDE, h + 1.5), (0.9, -2.0 + EMBED, h + 2.4), clock))
    objs.append(_box_object("sch_clock_back", (-0.9, 2.0 - EMBED, h + 1.5), (0.9, 2.0 + PROTRUDE, h + 2.4), clock))
    # 屋根の段（屋上の中央に、幅と奥行きの 40% で、高さ 1.2 m の小さな箱）。時計塔はその上に立つ。
    objs.append(_box_object("sch_roof_step", (-W * 0.2, -D * 0.2, h), (W * 0.2, D * 0.2, h + 1.2), _material(kind, "roof")))
    # 階の境ごとの胴蛇腹（前面の細い帯）。床の線を中心に厚さ 0.08 m、壁から 0.05 m 外へ出し、幅は建物と同じ。
    belt_t, belt_out = 0.08, 0.05
    belt = _material(kind, "roof")
    for f in range(1, floors + 1):
        line = f * FLOOR_H
        objs.append(_face_box("sch_belt_{}".format(f), "front", W, D, -W / 2, W / 2,
                              line - belt_t / 2, line + belt_t / 2, belt, protrude=belt_out))
    return objs


# 種類 → 作る関数の対応表。
_BUILDERS = {
    "residential": _build_residential,
    "commercial": _build_commercial,
    "industrial": _build_industrial,
    "office": _build_office,
    "school": _build_school,
}


# {
#   "責務": "指定された種類の建物の模型を bpy で作り、作った物体のリストを返す",
#   "処理": ["種類が 5 種類のどれかを確かめる", "種類に対応する関数で物体を作る", "物体数が上限以内か確かめる", "物体のリストを返す"],
#   "引数": {"kind": "建物の種類（residential・commercial・industrial・office・school のどれか）"},
#   "戻り値": {"objs": "作った物体（bpy.types.Object）のリスト。原点は底面の中心"},
#   "フィールド": null,
#   "副作用": "現在の bpy の場面に物体と材料を追加する。場面は初期化しない",
#   "エラー": {
#     "ValueError": "kind が 5 種類のどれでもない時（何も作らない）",
#     "RuntimeError": "作った物体数が上限 500 を超えた時"
#   },
#   "補足": [
#     "高さは階数 × 3 m で決まり、屋根・時計塔・煙突などを足した最高点は種類ごとに違う",
#     "呼ぶ側が場面を初期化してから呼ぶ前提"
#   ]
# }
def build(kind):
    # 種類の検査（作る前に弾く）。
    if kind not in _BUILDERS:
        raise ValueError("未知の建物の種類です: {!r}（residential・commercial・industrial・office・school のどれか）".format(kind))
    objs = _BUILDERS[kind]()
    # 物体数の上限を確かめる。
    if len(objs) > MAX_OBJECTS:
        raise RuntimeError("物体数が上限 {} を超えました: {}".format(MAX_OBJECTS, len(objs)))
    return objs
