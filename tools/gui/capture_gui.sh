#!/usr/bin/env bash
# 仮想ディスプレイでゲームを起動し、決まった操作をして画面を撮る（CI と手元の両方で使う）
set -euo pipefail
# 出力先は引数を優先し、無ければ環境変数 CITY_BUILDER_CAPTURE_OUT を使う（どちらも無ければ止める）
OUT="${1:-${CITY_BUILDER_CAPTURE_OUT:-}}"
[ -n "$OUT" ] || { echo "出力先のフォルダを指定してください（引数または CITY_BUILDER_CAPTURE_OUT）"; exit 2; }
mkdir -p "$OUT"
export DISPLAY=:99
Xvfb :99 -screen 0 1280x800x24 >/dev/null 2>&1 &
XVFB_PID=$!
trap 'kill $XVFB_PID 2>/dev/null || true' EXIT
sleep 2
# setsid で別のプロセスグループにして、終了時に Java の子プロセスまで止める
CITY_BUILDER_BALANCE=config/city-builder.balance.example \
CITY_BUILDER_SCRIPT=tools/gui/scenes/city_with_buildings.txt \
JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dstderr.encoding=UTF-8 -Dstdout.encoding=UTF-8" \
CITY_BUILDER_UIA_STATE="$OUT/uia.json" \
  setsid desktop/build/install/desktop/bin/desktop > "$OUT/app.log" 2>&1 &
APP_PID=$!
trap 'kill -- -$APP_PID 2>/dev/null || true; kill $XVFB_PID 2>/dev/null || true' EXIT
for _ in $(seq 1 40); do [ -s "$OUT/uia.json" ] && break; sleep 1; done
# 起動できなかった時は、操作をせずに失敗にする（空の画面を基準と比べないため）
[ -s "$OUT/uia.json" ] || { echo "ゲームが起動しませんでした（$OUT/app.log を確認）"; exit 1; }
# 盤面は起動時の操作の文書で作る（日本語の文字は XTest で打てないため、マウスの操作は行わない）
sleep 1
# 画面を 1 枚撮って screen.png に保存する（撮り直しでも同じ処理を使う）
capture_screen() {
  import -window root "$OUT/screen.png"
}
# 平均輝度で黒い撮影かを判定し、判定結果の終了コードを返す（0: 黒ではない、1: 黒い、2: 判定不能）
check_black() {
  local rc=0
  python3 tools/gui/is_black_capture.py "$OUT/screen.png" || rc=$?
  return "$rc"
}
capture_screen
BLACK_RC=0
check_black || BLACK_RC=$?
# 黒い撮影なら、アプリは起動したままなので 1 回だけ撮り直す
if [ "$BLACK_RC" -eq 1 ]; then
  echo "黒い撮影を検出したため、1 回だけ撮り直します"
  sleep 1
  capture_screen
  BLACK_RC=0
  check_black || BLACK_RC=$?
  if [ "$BLACK_RC" -eq 1 ]; then echo "撮り直しても黒い撮影でした（$OUT/screen.png を確認）"; exit 1; fi
fi
# 判定できなかった時は、黒かどうか分からないまま成功にしない
[ "$BLACK_RC" -eq 0 ] || { echo "黒い撮影の判定に失敗しました（終了コード $BLACK_RC）"; exit 1; }
kill -- -"$APP_PID" 2>/dev/null || true
if grep -qi "exception" "$OUT/app.log"; then echo "アプリの例外を検出しました"; exit 1; fi
