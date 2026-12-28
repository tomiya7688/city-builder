# 状態ファイル（uia.json）の文字の要素ごとに、画面の矩形の中に文字の画素があるかを確かめる
# 使い方: check_uia_text.py <uia.json> <screen.png>
# 終了コード: 0 は全部の文字が見つかった、1 は見つからない要素があった、2 は使い方の誤り
import json
import sys
from PIL import Image
from rect_text_check import DEFAULT_MIN_RATIO, bright_ratio


def main() -> int:
    """
    責務: 状態ファイルの文字の要素と画面の画像を照らし、矩形に文字があるかを要素ごとに判定する。
    処理: 役割が text で大きさのある要素を集め、矩形の明るい画素の割合を求めて、最小の割合と比べる。
    引数: コマンドライン（状態ファイル・画面の画像）。
    戻り値: 0（全部あり）・1（無い要素あり）・2（使い方の誤り）。
    副作用: 標準出力に要素ごとの結果を書く。
    エラー: 引数が足りない時は 2 を返す。
    補足: 大きさが 0 の要素（入力欄など）は、文字の位置を持たないため数えない。
    """
    if len(sys.argv) != 3:
        print("使い方: check_uia_text.py <uia.json> <screen.png>", file=sys.stderr)
        return 2
    with open(sys.argv[1], encoding="utf-8") as f:
        state = json.load(f)
    image = Image.open(sys.argv[2]).convert("RGB")
    missing = []
    checked = 0
    for element in state.get("elements", []):
        if element.get("role") != "text":
            continue
        width, height = element.get("width", 0), element.get("height", 0)
        if width <= 0 or height <= 0:
            continue
        checked += 1
        ratio = bright_ratio(image, element["x"], element["y"], width, height)
        print(f"{element['name']!r} bright_ratio={ratio:.4f}")
        if ratio < DEFAULT_MIN_RATIO:
            missing.append(element["name"])
    if checked == 0:
        print("大きさのある文字の要素が無い")
        return 1
    if missing:
        print("文字が見つからない要素: " + ", ".join(missing))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
