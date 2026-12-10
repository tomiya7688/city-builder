# 基準のスクリーンショットと撮った画面の画素を比べ、ずれた割合が閾値を超えたら失敗にする
# 時刻や文字の欄は毎回変わるため、盤面の範囲だけを比べる（範囲は盤面の描画位置に合わせる）
import sys
from PIL import Image, ImageChops

BOARD_BOX = (384, 272, 896, 656)

def main() -> int:
    if len(sys.argv) != 4:
        print("使い方: pixel_diff.py <基準の画像> <撮った画像> <閾値（0〜1）>", file=sys.stderr)
        return 2
    base = Image.open(sys.argv[1]).convert("RGB").crop(BOARD_BOX)
    shot = Image.open(sys.argv[2]).convert("RGB").crop(BOARD_BOX)
    if base.size != shot.size:
        print(f"画像の大きさが違います: 基準 {base.size}、撮影 {shot.size}")
        return 1
    diff = ImageChops.difference(base, shot).convert("L").point(lambda v: 255 if v > 16 else 0)
    changed = diff.histogram()[255]
    ratio = changed / (base.size[0] * base.size[1])
    print(f"ずれた画素の割合: {ratio:.4%}（閾値 {float(sys.argv[3]):.4%}）")
    return 0 if ratio <= float(sys.argv[3]) else 1

if __name__ == "__main__":
    sys.exit(main())
