"""
{
  "責務": "上の帯（HUD）の背景を Blender で 1 枚作り、透明背景の PNG に描き出す",
  "処理": ["角を丸めた薄い板を作る", "正面の平行投影カメラで撮る", "透明背景で PNG を書き出す"],
  "引数": {"出力": "書き出す PNG のパス（コマンドラインの最後の引数）"},
  "戻り値": "なし（PNG を書き出す）",
  "フィールド": null,
  "副作用": "出力先の PNG を上書きする",
  "エラー": "出力パスが無ければ終了コード 1",
  "補足": "bpy（PyPI の Blender）で動く。GPU は使わず CPU の Cycles で描く。書き出し先は tools/blender/out/（.gitignore 済み）"
}
"""

# 標準の bpy だけを使う（外部素材は読まない）。
import math
import sys

import bpy

# 画像の大きさ（ピクセル）。帯の幅に合わせて横長にする。
WIDTH = 1280
HEIGHT = 48
# 角の丸み（板の厚さに対する割合の目安）。
BEVEL = 0.12


def _clear_scene():
    """
    {
      "責務": "既定の立方体やライトを消し、空の場面にする",
      "処理": "工場設定に戻してから、すべての物体を消す",
      "引数": null,
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "現在の bpy の場面を初期化する",
      "エラー": "なし",
      "補足": "書き出しを繰り返しても同じ結果になるように、毎回初期化する"
    }
    """
    # 既定の場面を消して、物体を残さない。
    bpy.ops.wm.read_factory_settings(use_empty=True)


def _make_panel():
    """
    {
      "責務": "角を丸めた、帯の形の板を作る",
      "処理": "立方体を帯の縦横比に伸ばし、角に面取りを付ける",
      "引数": null,
      "戻り値": "作った物体",
      "フィールド": null,
      "副作用": "場面に物体を 1 つ追加する",
      "エラー": "なし",
      "補足": "縦横比は 1280:48 を、横 12.8、縦 0.48 の板で表す"
    }
    """
    # 帯の形（横長）の立方体を作る。
    bpy.ops.mesh.primitive_cube_add(size=1.0)
    panel = bpy.context.active_object
    # 横 12.8、縦（Z）0.48、奥行き（Y）0.1 の板にする。正面から見ると帯の形になる。
    panel.scale = (12.8, 0.1, 0.48)
    bpy.ops.object.transform_apply(scale=True)
    # 角を丸めて、平らな帯に見せる。
    bevel = panel.modifiers.new(name="角", type="BEVEL")
    bevel.width = BEVEL * 0.1
    bevel.segments = 6
    # 色は濃い紺（画面の帯と同じ系統）にする。ノードの基本色に設定する。
    material = bpy.data.materials.new(name="帯の色")
    material.use_nodes = True
    principled = material.node_tree.nodes.get("Principled BSDF")
    principled.inputs["Base Color"].default_value = (0.16, 0.20, 0.34, 1.0)
    # 照明の向きに左右されないように、同じ色で発光させる。
    principled.inputs["Emission Color"].default_value = (0.16, 0.20, 0.34, 1.0)
    principled.inputs["Emission Strength"].default_value = 1.0
    panel.data.materials.append(material)
    return panel


def _setup_camera_and_light():
    """
    {
      "責務": "正面から撮る平行投影カメラと、照明を置く",
      "処理": "カメラを板の正面に置き、太陽光を 1 つ置く",
      "引数": null,
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "場面にカメラと照明を追加する",
      "エラー": "なし",
      "補足": "平行投影なので、板の大きさがそのまま画像の大きさになる"
    }
    """
    # 正面から見る平行投影のカメラ。
    bpy.ops.object.camera_add(location=(0.0, -2.0, 0.0), rotation=(math.radians(90), 0.0, 0.0))
    camera = bpy.context.active_object
    camera.data.type = "ORTHO"
    camera.data.ortho_scale = 12.8
    bpy.context.scene.camera = camera
    # 照明は太陽光を 1 つ、弱めに置く。
    bpy.ops.object.light_add(type="SUN", location=(0.0, -3.0, 3.0))
    sun = bpy.context.active_object
    sun.data.energy = 6.0


def _configure_render(output_path):
    """
    {
      "責務": "透明背景の PNG として書き出す設定にする",
      "処理": "Cycles を CPU で使い、背景を透明にし、画像の大きさを決める",
      "引数": {"output_path": "書き出す PNG のパス"},
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "場面の描画設定を変える",
      "エラー": "なし",
      "補足": "GPU が無い環境でも動くように CPU を指定する"
    }
    """
    # 描画の機械は CPU の Cycles にする。
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 32
    # 背景は透明にして、板だけを画像に残す。
    scene.render.film_transparent = True
    scene.render.resolution_x = WIDTH
    scene.render.resolution_y = HEIGHT
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGBA"
    scene.render.filepath = output_path


def main():
    """
    {
      "責務": "帯の背景を作って PNG に書き出す手順を通す",
      "処理": "場面を初期化し、板・カメラ・照明を作り、描画して書き出す",
      "引数": {"出力": "コマンドラインの最後の引数（書き出す PNG のパス）"},
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "指定の PNG を書き出す",
      "エラー": "出力パスが無ければ終了コード 1 で止める",
      "補足": "例: python3 tools/blender/render_hud_bar.py desktop/src/main/resources/ui/hud_bar.png"
    }
    """
    # 出力パスは必須にする（無ければ書き出さずに止める）。
    if len(sys.argv) < 2:
        print("出力先の PNG のパスを指定してください")
        sys.exit(1)
    output_path = sys.argv[-1]
    _clear_scene()
    _make_panel()
    _setup_camera_and_light()
    _configure_render(output_path)
    bpy.ops.render.render(write_still=True)
    print("書き出しました:", output_path)


if __name__ == "__main__":
    main()
