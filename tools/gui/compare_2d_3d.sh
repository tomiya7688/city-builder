#!/usr/bin/env bash
# 用途: 同じ操作で 2D と 3D の盤面をそれぞれ撮り、並べて比べられるように保存する（撮影は capture_gui.sh に任せる）
# 出力: tools/gui/out/2d/screen.png と tools/gui/out/3d/screen.png
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CAPTURE="$ROOT/tools/gui/capture_gui.sh"
OUT_2D="$ROOT/tools/gui/out/2d"
OUT_3D="$ROOT/tools/gui/out/3d"
# capture_gui.sh は相対パスでゲームを起動するため、リポジトリの直下で実行する
cd "$ROOT"
# 2D の回は、呼び出し元の環境に CITY_BUILDER_THREE_D が残っていても 2D のままにする
env -u CITY_BUILDER_THREE_D bash "$CAPTURE" "$OUT_2D"
# 3D の回だけ CITY_BUILDER_THREE_D=1 を付けて起動する
CITY_BUILDER_THREE_D=1 bash "$CAPTURE" "$OUT_3D"
echo "2D: $OUT_2D/screen.png"
echo "3D: $OUT_3D/screen.png"
