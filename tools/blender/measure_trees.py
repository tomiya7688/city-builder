"""
{
  "責務": "BUILDINGS_TREES が 1 の時に置かれる街路樹の本数と物体数を、描画せずに bpy で数える",
  "処理": ["render_buildings_preview の道路と建物の配置を、描画と同じ順で行う", "建物の x の範囲を求め、place_street_trees を同じ間隔で呼ぶ", "描画と同じ経路（更新前）と、場面を更新した後の 2 通りを測り、本数・物体数・x の範囲を表示する"],
  "引数": null,
  "戻り値": "なし（標準出力に結果を書く）",
  "フィールド": null,
  "副作用": "bpy の場面を作り直す（ファイルは書き出さない・描画しない）",
  "エラー": "配置で例外が出ればそのまま終了コード 1 で止める",
  "補足": ["実行例: /tmp/claude-0/-home-user-city-builder/d59bbfa0-4534-57ca-adb6-982842fe3b0b/scratchpad/bpyenv/bin/python tools/blender/measure_trees.py", "描画の関数（カメラ・光・レンダー設定・render）は呼ばない", "更新前の測定は描画の main と同じ経路。建物の matrix_world が単位行列のままなので、範囲が実際の並びより狭くなる"]
}
"""

# bpy と、同じフォルダの描画用モジュールの配置関数を使う。
import os
import sys

import bpy
import mathutils

# 同じフォルダのモジュールを読めるように、このファイルの場所を検索の先頭に足す。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_buildings_preview as preview  # noqa: E402
import build_trees  # noqa: E402


# {
#   "責務": "場面を作り直し、道路・建物・街路樹を描画と同じ順で置いて、本数と物体数を表示する",
#   "処理": ["BUILDINGS_TREES を 1 にして描画時の分岐に合わせる", "空の場面で道路と建物を描画と同じ順に置く", "update_before_range が真なら、建物の範囲を求める前に場面を更新する", "建物の x 範囲で place_street_trees を呼び、本数を数える", "Tree_ で始まる物体の数と x の範囲を表示する"],
#   "引数": {"label": "表示に使う測定の名前", "update_before_range": "真なら建物の範囲を求める前に場面を更新する"},
#   "戻り値": "なし",
#   "フィールド": null,
#   "副作用": "bpy の場面を作り直し、物体を追加する（保存・描画はしない）",
#   "エラー": "配置の例外はそのまま伝える",
#   "補足": ["木の物体名は Tree_<側>_<番号>_trunk と Tree_<側>_<番号>_leaves"]
# }
def _measure(label, update_before_range):
    # 描画の分岐（BUILDINGS_TREES が 1 の時）と同じ設定にする。
    os.environ["BUILDINGS_TREES"] = "1"
    # 描画の main と同じく、空の場面から始める（描画はしない）。
    bpy.ops.wm.read_factory_settings(use_empty=True)
    preview._place_ground()
    buildings = preview._place_all()
    # 更新するかどうかは引数で決める（既定の描画経路は更新しない）。
    if update_before_range:
        bpy.context.view_layer.update()
    x_start, x_end = preview._building_x_range(buildings)
    trees = build_trees.place_street_trees(x_start, x_end, preview.STREET_TREE_SPACING)
    print("--- {} ---".format(label))
    print("建物の物体数:", len(buildings))
    print("建物の x 範囲: 左端 = {:.3f} m, 右端 = {:.3f} m".format(x_start, x_end))
    print("街路樹の本数（place_street_trees の戻り値の長さ）:", len(trees))
    # シーン内の木の物体を、名前の接頭辞で数える。
    tree_objects = [obj for obj in bpy.data.objects if obj.name.startswith("Tree_")]
    print("シーン内の木の物体数（Tree_ で始まる名前）:", len(tree_objects))
    # 木の物体の x 範囲を、更新後の行列で求める。
    bpy.context.view_layer.update()
    if tree_objects:
        xs = []
        for obj in tree_objects:
            for corner in obj.bound_box:
                xs.append((obj.matrix_world @ mathutils.Vector(corner)).x)
        print("木の物体の x 範囲: 左端 = {:.3f} m, 右端 = {:.3f} m".format(min(xs), max(xs)))
    else:
        print("木の物体の x 範囲: 木の物体が無い")


def main():
    # 街路樹の間隔（描画と同じ値）を表示する。
    print("街路樹の間隔: {} m".format(preview.STREET_TREE_SPACING))
    # 描画と同じ経路（建物の範囲を更新前に求める）。
    _measure("描画と同じ経路（更新前）", update_before_range=False)
    # 比較用に、更新してから範囲を求めた場合。
    _measure("場面を更新してから範囲を求めた場合", update_before_range=True)


if __name__ == "__main__":
    main()
