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
WIDTH = 1280
HEIGHT = 720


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


def _place_ground():
    """
    {
      "責務": "建物の下に、地面の板を敷く",
      "処理": "大きな平面を作り、舗装の灰色（道路）に近い色の材料を付ける",
      "引数": null,
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "場面に平面を 1 つ追加する",
      "エラー": "なし",
      "補足": "地面は見た目の確認用の単純な平面。ゲームの地面の素材は別に作る"
    }
    """
    # 建物の並びより広い平面を、原点の下に置く。
    bpy.ops.mesh.primitive_plane_add(size=240.0, location=(SPACING * 2.0, 0.0, 0.0))
    ground = bpy.context.active_object
    material = bpy.data.materials.new(name="地面")
    material.use_nodes = True
    material.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0.42, 0.42, 0.40, 1.0)
    ground.data.materials.append(material)


def _camera_and_light(center_x):
    """
    {
      "責務": "斜めから全体を見るカメラと、光を置く",
      "処理": "並びの中央を見る透視投影カメラと、太陽光と空の光を置く",
      "引数": {"center_x": "並びの中央の x 座標"},
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "場面にカメラと光を追加する",
      "エラー": "なし",
      "補足": "見下ろす角度は 35 度、横からの角度は 45 度"
    }
    """
    # 斜めの位置から、並び全体が入る距離に置く。
    bpy.ops.object.camera_add(location=(center_x - 40.0, -110.0, 70.0))
    camera = bpy.context.active_object
    target = bpy.data.objects.new("注視点", None)
    bpy.context.collection.objects.link(target)
    target.location = (center_x, 0.0, 6.0)
    track = camera.constraints.new(type="TRACK_TO")
    track.target = target
    track.track_axis = "TRACK_NEGATIVE_Z"
    track.up_axis = "UP_Y"
    bpy.context.scene.camera = camera
    # 太陽光（斜め上から）と、空の光を弱く置く。
    bpy.ops.object.light_add(type="SUN", location=(20.0, -30.0, 40.0))
    sun = bpy.context.active_object
    sun.rotation_euler = (math.radians(50), 0.0, math.radians(30))
    sun.data.energy = 4.0


def _configure_render(output_path):
    """
    {
      "責務": "CPU の Cycles で、指定の大きさの PNG に書き出す設定にする",
      "処理": "描画の機械を CPU にし、サンプル数と大きさを決め、空の色を薄い青にする",
      "引数": {"output_path": "書き出す PNG のパス"},
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "場面の描画設定を変える",
      "エラー": "なし",
      "補足": "空の色は背景に使う。透明にしない（建物の見た目を確かめるため）"
    }
    """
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
