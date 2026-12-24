"""
{
  "責務": "5 種類の建物を並べて、斜めの視点から 1 枚の PNG に描き出す（見た目の確認用）",
  "処理": ["場面を初期化し、建物を 5 つ並べる", "斜めの透視投影カメラと太陽光・空の光を置く", "CPU の Cycles で描いて PNG に書き出す"],
  "引数": {"出力": "コマンドラインの最後の引数（書き出す PNG のパス）"},
  "戻り値": "なし（PNG を書き出す）",
  "フィールド": null,
  "副作用": "指定の PNG を書き出す",
  "エラー": "出力パスが無ければ終了コード 1 で止める",
  "補足": "build_buildings.build を使う。見た目の確認だけに使い、ゲームの素材は書き出さない"
}
"""

# bpy と、同じフォルダの建物の模型を使う。
import math
import os
import sys

import bpy
import mathutils

# 同じフォルダの build_buildings を読めるように、このファイルの場所を検索の先頭に足す。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_buildings  # noqa: E402
# 街路樹の模型（BUILDINGS_TREES が 1 の時だけ使う）。
import build_trees  # noqa: E402

# 並べる建物の種類と、横の間隔（メートル）。
KINDS = ["residential", "commercial", "industrial", "office", "school"]
SPACING = 34.0
# 街路樹の木の間隔（メートル）。BUILDINGS_TREES が 1 の時だけ使う。
STREET_TREE_SPACING = 8.0
# 画像の大きさ（ピクセル）。
WIDTH = int(os.environ.get("BUILDINGS_W", "1280"))
HEIGHT = int(os.environ.get("BUILDINGS_H", "720"))


def _place_all():
    """
    {
      "責務": "5 種類の建物を横に並べる",
      "処理": "種類ごとに build を呼び、x 方向にずらす",
      "引数": null,
      "戻り値": "並べた建物の物体の一覧（街路樹の範囲を求めるのに使う）",
      "フィールド": null,
      "副作用": "場面に建物を追加する",
      "エラー": "build が例外を出せばそのまま伝える",
      "補足": "並びは KINDS の順"
    }
    """
    # 並べた建物の物体を、順に集めておく。
    placed = []
    # 種類ごとに建物を作り、横にずらして並べる。
    for index, kind in enumerate(KINDS):
        objects = build_buildings.build(kind)
        for obj in objects:
            obj.location.x += index * SPACING
        placed.extend(objects)
    return placed


# {
#   "責務": "建物の物体の並びから、左右の端の x 座標（メートル）を求める",
#   "処理": ["各物体の境界の 8 隅を、ワールド座標に直す", "全部の隅の x の最小と最大を取り、左端と右端とする"],
#   "引数": {"objects": "並べた建物の物体の一覧（_place_all の戻り値）"},
#   "戻り値": {"x_start": "左端の x 座標（メートル）", "x_end": "右端の x 座標（メートル）"},
#   "フィールド": null,
#   "副作用": "なし（物体は変えない）",
#   "エラー": "物体が一つも無い時は ValueError を出す",
#   "補足": ["回転していない箱の並びを前提にしても、隅を全部見るので端の見落としを防ぐ", "街路樹はこの範囲に沿って並べる"]
# }
def _building_x_range(objects):
    # 物体が無ければ範囲を決められないので、ここで止める。
    if not objects:
        raise ValueError("建物の物体が無いため、街路樹の範囲を決められません")
    xs = []
    for obj in objects:
        # 境界の 8 隅をワールド座標に直し、x だけを集める。
        for corner in obj.bound_box:
            world = obj.matrix_world @ mathutils.Vector(corner)
            xs.append(world.x)
    return min(xs), max(xs)


# {
#   "責務": "地面の材料を作る（ノイズで色にむらを付けた Principled BSDF。任意で大きな斑と表面の凹凸を足す）",
#   "処理": ["新しい材料を作り、表面の粗さを設定する", "細かいノイズの模様（と任意で大きな斑の模様）を足し合わせ、カラーランプに通してベースカラーへつなぐ", "任意で細かいノイズを Bump に通し、法線へつなぐ（粒感・目地の凹凸）"],
#   "引数": {"name": "材料の名前", "dark_color": "むらの暗い側の色（RGBA）", "light_color": "むらの明るい側の色（RGBA）", "roughness": "表面の粗さ（0 から 1）", "noise_scale": "ノイズの細かさ（大きいほど細かい模様）", "patch_scale": "大きな斑の細かさ（None なら斑を足さない）", "detail_scale": "表面の凹凸ノイズの細かさ（None なら凹凸を付けない）", "bump_strength": "凹凸の強さ（0 なら凹凸を付けない）"},
#   "戻り値": "作った材料",
#   "フィールド": null,
#   "副作用": "bpy.data に材料を 1 つ追加する",
#   "エラー": "なし",
#   "補足": ["ノイズは乱数を使わないので、同じ引数なら毎回同じ模様になる", "ノードの名前は City_ で始めて、後から探しやすくする"]
# }
def _make_surface_material(name, dark_color, light_color, roughness, noise_scale, patch_scale=None, detail_scale=None, bump_strength=0.0):
    # 材料を作り、ノードを使う設定にする。
    material = bpy.data.materials.new(name=name)
    material.use_nodes = True
    tree = material.node_tree
    bsdf = tree.nodes["Principled BSDF"]
    bsdf.inputs["Roughness"].default_value = roughness
    # 細かい色むらのノイズを作る。
    noise = tree.nodes.new(type="ShaderNodeTexNoise")
    noise.name = "City_Base_Noise"
    noise.inputs["Scale"].default_value = noise_scale
    fac_output = noise.outputs["Fac"]
    # 大きな斑を指定された時だけ、細かいむらと半分ずつ足し合わせる。
    if patch_scale is not None:
        patch = tree.nodes.new(type="ShaderNodeTexNoise")
        patch.name = "City_Patch_Noise"
        patch.inputs["Scale"].default_value = patch_scale
        fine_half = _make_half_math(tree, "City_Fine_Half", noise.outputs["Fac"])
        patch_half = _make_half_math(tree, "City_Patch_Half", patch.outputs["Fac"])
        add = tree.nodes.new(type="ShaderNodeMath")
        add.name = "City_Mix_Add"
        add.operation = "ADD"
        tree.links.new(fine_half.outputs[0], add.inputs[0])
        tree.links.new(patch_half.outputs[0], add.inputs[1])
        fac_output = add.outputs[0]
    # 暗い色と明るい色の間に割り当て、ベースカラーへつなぐ。
    ramp = tree.nodes.new(type="ShaderNodeValToRGB")
    ramp.name = "City_Base_Ramp"
    ramp.color_ramp.elements[0].color = dark_color
    ramp.color_ramp.elements[1].color = light_color
    tree.links.new(fac_output, ramp.inputs["Fac"])
    tree.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    # 凹凸が指定された時だけ、細かいノイズを Bump に通して法線へつなぐ。
    if detail_scale is not None and bump_strength > 0.0:
        detail = tree.nodes.new(type="ShaderNodeTexNoise")
        detail.name = "City_Detail_Noise"
        detail.inputs["Scale"].default_value = detail_scale
        bump = tree.nodes.new(type="ShaderNodeBump")
        bump.name = "City_Bump"
        bump.inputs["Strength"].default_value = bump_strength
        tree.links.new(detail.outputs["Fac"], bump.inputs["Height"])
        tree.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    return material


# {
#   "責務": "ノイズの Fac を 0.5 倍にする小さな計算ノードを作る（むらの足し合わせに使う）",
#   "処理": ["Math ノードを掛け算に設定する", "入力 0 に元の Fac をつなぎ、入力 1 に 0.5 を入れる"],
#   "引数": {"tree": "材料のノードツリー", "node_name": "ノードの名前", "source": "つなぐ元の出力ソケット"},
#   "戻り値": "作った Math ノード",
#   "フィールド": null,
#   "副作用": "ノードツリーに Math ノードを 1 つ追加し、元の出力へつなぐ",
#   "エラー": "なし",
#   "補足": ["2 つの Fac を半分ずつ足すと、0 から 1 の範囲に収まる"]
# }
def _make_half_math(tree, node_name, source):
    # 掛け算のノードを作り、係数 0.5 を入れて元の Fac をつなぐ。
    node = tree.nodes.new(type="ShaderNodeMath")
    node.name = node_name
    node.operation = "MULTIPLY"
    node.inputs[1].default_value = 0.5
    tree.links.new(source, node.inputs[0])
    return node


# {
#   "責務": "地面の上に置く、四角い薄い板を 1 つ作って場面につなぐ",
#   "処理": ["四隅の頂点で面を 1 つ持つメッシュを作る", "中心と高さに置き、材料を付けて場面の集まりに入れる"],
#   "引数": {"name": "オブジェクトの名前", "center": "板の中心の (x, y)", "length": "x 方向の長さ（メートル）", "width": "y 方向の幅（メートル）", "z": "置く高さ（メートル）", "material": "付ける材料"},
#   "戻り値": "作った板のオブジェクト",
#   "フィールド": null,
#   "副作用": "bpy.data にメッシュとオブジェクトを追加し、場面の集まりにリンクする",
#   "エラー": "なし",
#   "補足": ["頂点は上から見て反時計回りにして、面が上を向くようにする"]
# }
def _make_strip(name, center, length, width, z, material):
    center_x, center_y = center
    half_length = length / 2.0
    half_width = width / 2.0
    # 四隅の頂点（高さ 0）で、面を 1 つだけ持つメッシュを作る。
    mesh = bpy.data.meshes.new(name + "_mesh")
    verts = [
        (-half_length, -half_width, 0.0),
        (half_length, -half_width, 0.0),
        (half_length, half_width, 0.0),
        (-half_length, half_width, 0.0),
    ]
    mesh.from_pydata(verts, [], [(0, 1, 2, 3)])
    mesh.update()
    mesh.materials.append(material)
    # 中心と高さを決めて、場面の集まりに入れる。
    obj = bpy.data.objects.new(name, mesh)
    obj.location = (center_x, center_y, z)
    bpy.context.scene.collection.objects.link(obj)
    return obj


# {
#   "責務": "地面の上に置く、低い細い箱を 1 つ作って場面につなぐ（縁石に使う）",
#   "処理": ["上下に 2 面ずつある 8 頂点の箱のメッシュを作る", "中心と下端の高さに置き、材料を付けて場面の集まりに入れる"],
#   "引数": {"name": "オブジェクトの名前", "center": "箱の中心の (x, y)", "size": "箱の大きさ (x, y, z)（メートル）", "z": "箱の下端の高さ（メートル）", "material": "付ける材料"},
#   "戻り値": "作った箱のオブジェクト",
#   "フィールド": null,
#   "副作用": "bpy.data にメッシュとオブジェクトを追加し、場面の集まりにリンクする",
#   "エラー": "なし",
#   "補足": ["箱の中心の高さは z に高さの半分を足して決める", "面の向きは外側を向くように頂点の順を決める"]
# }
def _make_box(name, center, size, z, material):
    center_x, center_y = center
    size_x, size_y, size_z = size
    half_x = size_x / 2.0
    half_y = size_y / 2.0
    # 8 頂点（下 4 つ、上 4 つ）と 6 面の箱を作る。
    mesh = bpy.data.meshes.new(name + "_mesh")
    verts = [
        (-half_x, -half_y, 0.0),
        (half_x, -half_y, 0.0),
        (half_x, half_y, 0.0),
        (-half_x, half_y, 0.0),
        (-half_x, -half_y, size_z),
        (half_x, -half_y, size_z),
        (half_x, half_y, size_z),
        (-half_x, half_y, size_z),
    ]
    faces = [
        (0, 3, 2, 1),
        (4, 5, 6, 7),
        (0, 1, 5, 4),
        (1, 2, 6, 5),
        (2, 3, 7, 6),
        (3, 0, 4, 7),
    ]
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    mesh.materials.append(material)
    # 中心と下端の高さを決めて、場面の集まりに入れる。
    obj = bpy.data.objects.new(name, mesh)
    obj.location = (center_x, center_y, z)
    bpy.context.scene.collection.objects.link(obj)
    return obj


# {
#   "責務": "建物の下に、芝生・大通り（道路）・歩道の板を重ねて敷く", "処理": ["芝生・道路・歩道の材料を作る", "芝生は一辺 400 m の板にし、道路と歩道は長さ 240 m のまま、芝生の上に重ねて高く置く（z 方向の重なりで前後を決める）"], "引数": null, "戻り値": null, "フィールド": null, "副作用": "場面に ground_grass・ground_road・ground_sidewalk_north・ground_sidewalk_south・ground_curb_north・ground_curb_south と、白線の破線 ground_line_00 から ground_line_39 を追加する", "エラー": {}, "補足": ["道路は y = -14 から 14 の帯で x 方向に伸びる大通り", "歩道は道路の両側に幅 4 m で置く", "縁石は道路と歩道の境（y = ±14）に幅 0.25 m・高さ 0.12 m の箱で置く", "中央の白線は幅 0.2 m・長さ 3 m の破線で、6 m おきに道路の長さ分だけ並べる（1 本 1 物体で、合計は 40 個）", "芝生は一辺 400 m に広げ、縁が地平線の先（画面の外）に出るようにして、空との硬い境目が見えないようにした（以前は 150 m で縁が画面に入っていた）", "見た目の確認用の簡単な地面。ゲームの地面の素材は別に作る"]
# }
def _place_ground():
    # 芝生の一辺の長さ（400 m、縁を地平線の先に出すため）と、道路・歩道の長さ（240 m のまま）。
    grass_size = 400.0
    strip_length = 240.0
    center_x = SPACING * 2.0
    # 道路の幅（y = -14 から 14）と、歩道の幅。
    road_half_width = 14.0
    sidewalk_width = 4.0
    # 材料は芝生・道路・歩道の 3 種類。
    # 芝生は大きな斑と細かいむらで濃淡を付け、道路は細かい粒感の凹凸を付ける。
    # 歩道は道路より明るい色にして、境目が見えるようにする。
    grass_material = _make_surface_material("芝生", (0.16, 0.24, 0.08, 1.0), (0.38, 0.44, 0.16, 1.0), 0.9, 24.0, patch_scale=3.0, detail_scale=120.0, bump_strength=0.05)
    road_material = _make_surface_material("道路", (0.06, 0.06, 0.07, 1.0), (0.12, 0.12, 0.13, 1.0), 0.85, 40.0, detail_scale=300.0, bump_strength=0.2)
    sidewalk_material = _make_surface_material("歩道", (0.66, 0.65, 0.61, 1.0), (0.78, 0.77, 0.73, 1.0), 0.9, 20.0, detail_scale=120.0, bump_strength=0.05)
    # 一番下の芝生、その上の道路、さらに上の歩道の順に置く。
    _make_strip("ground_grass", (center_x, 0.0), grass_size, grass_size, 0.0, grass_material)
    _make_strip("ground_road", (center_x, 0.0), strip_length, road_half_width * 2.0, 0.02, road_material)
    # 歩道は道路の両側に、道路の端から外へ置く。
    sidewalk_y = road_half_width + sidewalk_width / 2.0
    _make_strip("ground_sidewalk_north", (center_x, sidewalk_y), strip_length, sidewalk_width, 0.03, sidewalk_material)
    _make_strip("ground_sidewalk_south", (center_x, -sidewalk_y), strip_length, sidewalk_width, 0.03, sidewalk_material)
    # 縁石と白線の材料を作り、その上に乗せる。
    curb_material = _make_surface_material("縁石", (0.5, 0.5, 0.48, 1.0), (0.66, 0.66, 0.63, 1.0), 0.9, 40.0, detail_scale=150.0, bump_strength=0.05)
    line_material = _make_surface_material("白線", (0.82, 0.82, 0.8, 1.0), (0.95, 0.95, 0.93, 1.0), 0.6, 30.0)
    # 縁石は道路と歩道の境（y = ±14）に、歩道の上へ低く置く（下端 0.03、高さ 0.12）。
    curb_width = 0.25
    curb_height = 0.12
    curb_y = road_half_width + curb_width / 2.0
    curb_z = 0.03
    _make_box("ground_curb_north", (center_x, curb_y), (strip_length, curb_width, curb_height), curb_z, curb_material)
    _make_box("ground_curb_south", (center_x, -curb_y), (strip_length, curb_width, curb_height), curb_z, curb_material)
    # 中央の白線は、3 m の破線を 6 m おきに道路の長さ分だけ並べる（1 本 1 物体）。
    dash_length = 3.0
    dash_period = 6.0
    dash_width = 0.2
    line_z = 0.03
    dash_count = int(strip_length // dash_period)
    left_edge = center_x - strip_length / 2.0
    for i in range(dash_count):
        dash_x = left_edge + dash_length / 2.0 + dash_period * i
        _make_strip("ground_line_%02d" % i, (dash_x, 0.0), dash_length, dash_width, line_z, line_material)


# {
#   "責務": "斜めから全体を見るカメラと、光を置く", "処理": ["並びの中央の真正面・斜め手前（(center_x, -150, 95)）にカメラを置き、中央を見るように向ける", "太陽光と空の光を置く"], "引数": {"center_x": "並びの中央の x 座標"}, "戻り値": null, "フィールド": null, "副作用": "場面にカメラ・注視点・太陽光を追加し、そのカメラを使用カメラにする", "エラー": {}, "補足": ["カメラは中央の真上ではなく手前斜めから見下ろす（見下ろし角はおよそ 31 度）", "以前の位置 (center_x, -220, 140) から距離を約 0.65 倍に寄せ、5 棟が画面の幅のおよそ 70% を占めるようにした（注視点までの距離は約 175 m）", "x は中央に合わせ、左右の端が同じ余白になるようにする"]
# }
def _camera_and_light(center_x):
    # 中央の真正面寄りの斜め手前に、建物が画面の大部分に入る距離でカメラを置く。
    bpy.ops.object.camera_add(location=(center_x, -200.0, 125.0))
    camera = bpy.context.active_object
    target = bpy.data.objects.new("注視点", None)
    bpy.context.collection.objects.link(target)
    target.location = (center_x, 0.0, 6.0)
    track = camera.constraints.new(type="TRACK_TO")
    track.target = target
    track.track_axis = "TRACK_NEGATIVE_Z"
    track.up_axis = "UP_Y"
    bpy.context.scene.camera = camera
    # 太陽光（斜め上から）を強く置く。角度を下げて影を長くし、ふちを締めて影をくっきりさせる。
    bpy.ops.object.light_add(type="SUN", location=(20.0, -30.0, 40.0))
    sun = bpy.context.active_object
    sun.rotation_euler = (math.radians(40), 0.0, math.radians(30))
    sun.data.energy = 6.0
    sun.data.shadow_soft_size = 0.5


# {
#   "責務": "CPU の Cycles で、指定の大きさの PNG に書き出す設定にする", "処理": ["描画の機械を CPU にし、サンプル数と大きさを決める", "空の色を薄い青にし、背景の強さを 0.6 にする（Background ノードの Strength がある時だけ）"], "引数": {"output_path": "書き出す PNG のパス"}, "戻り値": null, "フィールド": null, "副作用": "場面の描画設定と世界（空）の設定を変える", "エラー": {}, "補足": ["空の色は背景に使う。透明にしない（建物の見た目を確かめるため）", "空が強すぎて場面が平らに見えるのを防ぐため、背景の強さを下げる"]
# }
def _configure_render(output_path):
    # 描画は CPU の Cycles にし、画質は見た目を確かめられる程度にする。
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 48
    scene.render.resolution_x = WIDTH
    scene.render.resolution_y = HEIGHT
    scene.render.image_settings.file_format = "PNG"
    scene.render.filepath = output_path
    # 背景は薄い青の空にする。
    world = bpy.data.worlds.new("空")
    world.use_nodes = True
    background = world.node_tree.nodes.get("Background")
    background.inputs["Color"].default_value = (0.55, 0.7, 0.9, 1.0)
    # Background ノードに Strength 入力がある時だけ、空の強さを 0.85 にする。
    if background is not None and "Strength" in background.inputs:
        background.inputs["Strength"].default_value = 0.85
    scene.world = world


# {
#   "責務": "縁石の近くから道路を見る、近景用のカメラの位置と向きに変える", "処理": ["使用カメラの位置を (15.5, -20, 2.5) に動かす（住宅と商業の間の隙間の中央）", "注視点を (15.5, 0, -2.859) に動かす（俯角 15 度）"], "引数": {"center_x": "並びの中央の x 座標"}, "戻り値": null, "フィールド": null, "副作用": "使用カメラと注視点の位置を変える（既定のカメラは BUILDINGS_CLOSEUP が 1 のときだけ変わる）", "エラー": {}, "補足": ["カメラは道路の南側の縁石（y = -14）より手前に置き、縁石の上を通して道路を見る", "注視点は _camera_and_light で作った「注視点」を使う", "呼び出しは main で BUILDINGS_CLOSEUP が \"1\" の時だけ行う"]
# }
def _closeup_camera(center_x):
    # 使用カメラ（_camera_and_light で置いたもの）を取り出す。
    camera = bpy.context.scene.camera
    # 住宅（x=0、幅 10 m、右端 x=5）と商業（x=34、幅 16 m、左端 x=26）の間の隙間の中央に置く（x=15.5）。
    house_x = center_x - 2.0 * SPACING
    gap_x = ((house_x + 5.0) + (house_x + SPACING - 8.0)) / 2.0
    camera_y = -20.0
    camera_z = 2.5
    # 俯角 15 度で見下ろす。縁石（y=-14）が画面の下寄りに入る角度。
    pitch = math.radians(15.0)
    camera.location = (gap_x, camera_y, camera_z)
    target = bpy.data.objects.get("注視点")
    if target is not None:
        # 注視点は y=0 の位置で、同じ俯角になる高さに置く（TRACK_TO の向きに使う）。
        target.location = (gap_x, 0.0, camera_z - (0.0 - camera_y) * math.tan(pitch))


def main():
    """
    {
      "責務": "5 種類の建物の見た目を 1 枚の PNG にする",
      "処理": "場面を初期化し、建物を並べ、光とカメラを置いて描く",
      "引数": {"出力": "コマンドラインの最後の引数（書き出す PNG のパス）"},
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "指定の PNG を書き出す",
      "エラー": "出力パスが無ければ終了コード 1 で止める",
      "補足": "例: python3 tools/blender/render_buildings_preview.py tools/blender/out/buildings.png"
    }
    """
    # 出力パスは必須にする。
    if len(sys.argv) < 2:
        print("出力先の PNG のパスを指定してください")
        sys.exit(1)
    output_path = sys.argv[-1]
    # 空の場面から始める。
    bpy.ops.wm.read_factory_settings(use_empty=True)
    _place_ground()
    buildings = _place_all()
    # 街路樹は BUILDINGS_TREES が "1" の時だけ、道路の縁に建物の並びの左右の端まで置く（既定は変えない）。
    if os.environ.get("BUILDINGS_TREES") == "1":
        # 建物を動かした直後は行列（matrix_world）が古いので、範囲を求める前にビューレイヤーを更新する。
        bpy.context.view_layer.update()
        x_start, x_end = _building_x_range(buildings)
        build_trees.place_street_trees(x_start, x_end, STREET_TREE_SPACING)
    center_x = SPACING * (len(KINDS) - 1) / 2.0
    _camera_and_light(center_x)
    # 近景の確認用。BUILDINGS_CLOSEUP が 1 の時だけ、縁石の近くのカメラに変える（既定は変えない）。
    if os.environ.get("BUILDINGS_CLOSEUP") == "1":
        _closeup_camera(center_x)
    _configure_render(output_path)
    bpy.ops.render.render(write_still=True)
    print("書き出しました:", output_path)


if __name__ == "__main__":
    main()
