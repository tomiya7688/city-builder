# UIA の要素の矩形に、画面の文字（明るい画素）が描かれているかを確かめる
# 使い方: rect_text_check.py <画面の画像> <x> <y> <幅> <高さ> [最小の割合]
# 終了コード: 0 は文字が見つかった、1 は見つからなかった、2 は使い方の誤り
import sys
from PIL import Image

# 文字と判定する明るさの下限（0〜255）
BRIGHT_LEVEL = 160
# 矩形の中で明るい画素が占めるべき最小の割合（既定値）
DEFAULT_MIN_RATIO = 0.02


def bright_ratio(image: Image.Image, x: int, y: int, width: int, height: int) -> float:
    """
    責務: 矩形の中で、明るい画素が占める割合を返す。
    処理: 矩形を画像の範囲で切り取り、輝度が下限以上の画素を数える。
    引数: image（RGB の画像）、x・y（左上）、width・height（大きさ）。
    戻り値: 0〜1 の割合。矩形が画像の外、または大きさが 0 以下なら 0。
    副作用: なし。
    エラー: なし（範囲外は 0 として扱う）。
    補足: 矩形は画像の範囲に切り詰めてから数える。
    """
    left = max(0, x)
    top = max(0, y)
    right = min(image.width, x + width)
    bottom = min(image.height, y + height)
    if width <= 0 or height <= 0 or right <= left or bottom <= top:
        return 0.0
    crop = image.crop((left, top, right, bottom)).convert("L")
    # 輝度のヒストグラムから、下限以上の画素の数を求める
    histogram = crop.histogram()
    bright = sum(histogram[BRIGHT_LEVEL:])
    return bright / (crop.width * crop.height)


def main() -> int:
    """
    責務: 画面の画像と矩形を受け取り、文字の有無を終了コードで返す。
    処理: 画像を読み、矩形の明るい画素の割合を最小の割合と比べる。
    引数: コマンドライン（画像・x・y・幅・高さ・任意で最小の割合）。
    戻り値: 0（文字あり）・1（文字なし）・2（使い方の誤り）。
    副作用: 標準出力に割合を一行で書く。
    エラー: 引数が足りない、数でない時は 2 を返す。
    補足: 文字の位置の厳密な一致は見ない（方針は設計書の「文字の矩形の確認方法」）。
    """
    if len(sys.argv) not in (6, 7):
        print("使い方: rect_text_check.py <画像> <x> <y> <幅> <高さ> [最小の割合]", file=sys.stderr)
        return 2
    try:
        x, y, width, height = (int(v) for v in sys.argv[2:6])
        min_ratio = float(sys.argv[6]) if len(sys.argv) == 7 else DEFAULT_MIN_RATIO
    except ValueError:
        print("座標と大きさは整数、割合は数で指定してください", file=sys.stderr)
        return 2
    image = Image.open(sys.argv[1]).convert("RGB")
    ratio = bright_ratio(image, x, y, width, height)
    print(f"bright_ratio={ratio:.4f} min={min_ratio}")
    return 0 if ratio >= min_ratio else 1


if __name__ == "__main__":
    sys.exit(main())
