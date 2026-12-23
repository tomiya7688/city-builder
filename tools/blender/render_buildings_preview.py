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

# 同じフォルダの build_buildings を読めるように、このファイルの場所を検索の先頭に足す。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_buildings  # noqa: E402

# 並べる建物の種類と、横の間隔（メートル）。
KINDS = ["residential", "commercial", "industrial", "office", "school"]
SPACING = 34.0
# 画像の大きさ（ピクセル）。
WIDTH = int(os.environ.get("BUILDINGS_W", "1280"))
HEIGHT = int(os.environ.get("BUILDINGS_H", "720"))


def _place_all():
    """
    {
      "責務": "5 種類の建物を横に並べる",
      "処理": "種類ごとに build を呼び、x 方向にずらす",
      "引数": null,
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "場面に建物を追加する",
      "エラー": "build が例外を出せばそのまま伝える",
      "補足": "並びは KINDS の順"
    }
    """
    # 種類ごとに建物を作り、横にずらして並べる。
    for index, kind in enumerate(KINDS):
        objects = build_buildings.build(kind)
        for obj in objects:
            obj.location.x += index * SPACING


# {
#   "責務": "地面の材料を作る（ノイズで色にむらを付けた Principled BSDF）",
#   "処理": ["新しい材料を作り、表面の粗さを設定する", "ノイズの模様をカラーランプに通し、ベースカラーへつなぐ"],
#   "引数": {"name": "材料の名前", "dark_color": "むらの暗い側の色（RGBA）", "light_color": "むらの明るい側の色（RGBA）", "roughness": "表面の粗さ（0 から 1）", "noise_scale": "ノイズの細かさ（大きいほど細かい模様）"},
#   "戻り値": "作った材料",
#   "フィールド": null,
#   "副作用": "bpy.data に材料を 1 つ追加する",
#   "エラー": "なし",
#   "補足": ["ノイズは乱数を使わないので、同じ引数なら毎回同じ模様になる"]
# }
def _make_surface_material(name, dark_color, light_color, roughness, noise_scale):
    # 材料を作り、ノードを使う設定にする。
    material = bpy.data.materials.new(name=name)
    material.use_nodes = True
    tree = material.node_tree
    bsdf = tree.nodes["Principled BSDF"]
    bsdf.inputs["Roughness"].default_value = roughness
    # ノイズの模様を作り、暗い色と明るい色の間に割り当ててベースカラーへつなぐ。
    noise = tree.nodes.new(type="ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = noise_scale
    ramp = tree.nodes.new(type="ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].color = dark_color
    ramp.color_ramp.elements[1].color = light_color
    tree.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
    tree.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    return material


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
#   "責務": "建物の下に、芝生・大通り（道路）・歩道の板を重ねて敷く", "処理": ["芝生・道路・歩道の材料を作る", "芝生は一辺 150 m の板にし、道路と歩道は長さ 240 m のまま、芝生の上に重ねて高く置く（z 方向の重なりで前後を決める）"], "引数": null, "戻り値": null, "フィールド": null, "副作用": "場面に ground_grass・ground_road・ground_sidewalk_north・ground_sidewalk_south の 4 つを追加する", "エラー": {}, "補足": ["道路は y = -14 から 14 の帯で x 方向に伸びる大通り", "歩道は道路の両側に幅 4 m で置く", "芝生を 150 m に縮めたので、画面の大部分を芝生が占めないようにした", "見た目の確認用の簡単な地面。ゲームの地面の素材は別に作る"]
# }
def _place_ground():
    # 芝生の一辺の長さ（150 m）と、道路・歩道の長さ（240 m のまま）。
    grass_size = 150.0
    strip_length = 240.0
    center_x = SPACING * 2.0
    # 道路の幅（y = -14 から 14）と、歩道の幅。
    road_half_width = 14.0
    sidewalk_width = 4.0
    # 材料は芝生・道路・歩道の 3 種類。
    grass_material = _make_surface_material("芝生", (0.20, 0.27, 0.10, 1.0), (0.36, 0.40, 0.16, 1.0), 0.9, 6.0)
    road_material = _make_surface_material("道路", (0.07, 0.07, 0.08, 1.0), (0.11, 0.11, 0.12, 1.0), 0.85, 40.0)
    sidewalk_material = _make_surface_material("歩道", (0.50, 0.49, 0.45, 1.0), (0.60, 0.59, 0.55, 1.0), 0.9, 20.0)
    # 一番下の芝生、その上の道路、さらに上の歩道の順に置く。
    _make_strip("ground_grass", (center_x, 0.0), grass_size, grass_size, 0.0, grass_material)
    _make_strip("ground_road", (center_x, 0.0), strip_length, road_half_width * 2.0, 0.02, road_material)
    # 歩道は道路の両側に、道路の端から外へ置く。
    sidewalk_y = road_half_width + sidewalk_width / 2.0
    _make_strip("ground_sidewalk_north", (center_x, sidewalk_y), strip_length, sidewalk_width, 0.03, sidewalk_material)
    _make_strip("ground_sidewalk_south", (center_x, -sidewalk_y), strip_length, sidewalk_width, 0.03, sidewalk_material)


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
    _place_all()
    center_x = SPACING * (len(KINDS) - 1) / 2.0
    _camera_and_light(center_x)
    _configure_render(output_path)
    bpy.ops.render.render(write_still=True)
    print("書き出しました:", output_path)


if __name__ == "__main__":
    main()
