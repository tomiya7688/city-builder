# 撮った画面の PNG と UI Automation の状態（JSON）から、デザインの機械的な違反を見つける
# 使い方: design_checks.py --png <画面の画像> --state <状態のJSON> [--min-contrast 4.5] [--min-text-height 12]
# 検査: 文字のコントラスト・文字要素の重なり・画面からのはみ出し・文字の最小の高さ
# 終了コード: 0 は違反なし、1 は違反あり、2 は使い方の誤り
# 外部のホストにはアクセスせず、AI モデルも使わない（標準ライブラリと Pillow だけ）
import argparse
import json
import sys
from PIL import Image

# 文字のコントラストの既定の下限（WCAG 2.x の通常の文字の基準）
DEFAULT_MIN_CONTRAST = 4.5
# 文字の高さの既定の下限（px）
DEFAULT_MIN_TEXT_HEIGHT = 12
# 文字の色と見なす画素の割合の下限（これ未満の色は縁のぼけとして無視する）
FOREGROUND_MIN_RATIO = 0.01


def relative_luminance(rgb: tuple) -> float:
    """
    責務: sRGB の色の相対輝度（WCAG 2.x の定義）を求める。
    処理: 各成分を 0〜1 にして、ガンマを外してから重みを付けて合計する。
    引数: rgb（R・G・B の各 0〜255 の組）。
    戻り値: 0（黒）〜 1（白）の相対輝度。
    副作用: なし。
    エラー: なし。
    補足: 式は WCAG 2.x の定義どおり（閾値 0.03928）。
    """
    channels = []
    for value in rgb[:3]:
        c = value / 255.0
        if c <= 0.03928:
            channels.append(c / 12.92)
        else:
            channels.append(((c + 0.055) / 1.055) ** 2.4)
    return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2]


def contrast_ratio(color_a: tuple, color_b: tuple) -> float:
    """
    責務: 二つの色の対比（WCAG のコントラスト比）を求める。
    処理: 二つの相対輝度の明るい方と暗い方から、(明るい+0.05)/(暗い+0.05) を計算する。
    引数: color_a・color_b（RGB の組）。
    戻り値: 1（同じ色）〜 21（白と黒）の比。
    副作用: なし。
    エラー: なし。
    補足: 引数の順序は問わない。
    """
    la = relative_luminance(color_a)
    lb = relative_luminance(color_b)
    lighter, darker = max(la, lb), min(la, lb)
    return (lighter + 0.05) / (darker + 0.05)


def clip_rect(image_size: tuple, x: int, y: int, width: int, height: int) -> tuple:
    """
    責務: 矩形を画像の範囲に切り詰めた (left, top, right, bottom) を返す。
    処理: 左上と右下を画像の幅・高さの範囲に丸める。
    引数: image_size（幅, 高さ）、x・y（左上）、width・height（大きさ）。
    戻り値: 切り詰めた範囲の組。範囲が空なら left == right か top == bottom になる。
    副作用: なし。
    エラー: なし。
    補足: 矩形が画像の外に出ている部分は見ない（はみ出しは別の検査が報告する）。
    """
    img_w, img_h = image_size
    left = max(0, x)
    top = max(0, y)
    right = min(img_w, x + width)
    bottom = min(img_h, y + height)
    return left, top, max(left, right), max(top, bottom)


def text_contrast(image: Image.Image, x: int, y: int, width: int, height: int) -> float | None:
    """
    責務: 矩形の中の文字の色と背景の色の対比を求める。
    処理: 矩形の画素の色を数え、最も多い色を背景とする。残りの色のうち面積の割合が下限以上のものを文字の候補にし、背景との対比が最も大きいものを返す。
    引数: image（RGB の画像）、x・y（左上）、width・height（大きさ）。
    戻り値: 対比（1〜21）。矩形が画像の外、または大きさが 0 なら None。
    副作用: なし。
    エラー: なし。
    補足: 文字の候補が無い（一色だけの矩形）時は、文字が見えないとして 1 を返す。
    """
    left, top, right, bottom = clip_rect(image.size, x, y, width, height)
    if right <= left or bottom <= top:
        return None
    crop = image.crop((left, top, right, bottom))
    total = crop.width * crop.height
    colors = crop.getcolors(maxcolors=total)
    if not colors:
        return None
    # 最も多い色を背景とする
    background = max(colors, key=lambda item: item[0])[1]
    best = 1.0
    for count, color in colors:
        if color == background:
            continue
        if count / total < FOREGROUND_MIN_RATIO:
            continue
        best = max(best, contrast_ratio(color, background))
    return best


def check_text_contrast(image: Image.Image, elements: list, min_contrast: float = DEFAULT_MIN_CONTRAST) -> list:
    """
    責務: role が text の要素ごとに、文字と背景の対比が下限を満たすかを確かめる。
    処理: 大きさのある text 要素の矩形で text_contrast を求め、下限未満のものを違反として一行にする。
    引数: image（RGB の画像）、elements（要素の辞書の一覧）、min_contrast（対比の下限）。
    戻り値: 違反の文字列の一覧。違反が無ければ空の一覧。
    副作用: なし。
    エラー: 要素に必要な項目（x・y・width・height）が無い時は、その要素を飛ばす。
    補足: 矩形が画像の外に出ている要素は、コントラストを測れないので飛ばす（はみ出しの検査で扱う）。
    """
    violations = []
    for element in elements:
        if element.get("role") != "text":
            continue
        width, height = element.get("width", 0), element.get("height", 0)
        if width <= 0 or height <= 0:
            continue
        ratio = text_contrast(image, element.get("x", 0), element.get("y", 0), width, height)
        if ratio is None:
            continue
        if ratio < min_contrast:
            violations.append(
                f"コントラスト不足: {element.get('name', '')!r} ratio={ratio:.2f} min={min_contrast}"
            )
    return violations


def rects_overlap(a: dict, b: dict) -> bool:
    """
    責務: 二つの要素の矩形の面積の交差が 0 より大きいかを判定する。
    処理: 横方向と縦方向の交差の長さを求め、両方が 0 より大きいかを返す。
    引数: a・b（x・y・width・height を持つ辞書）。
    戻り値: 面積の交差が 0 より大きければ True。
    副作用: なし。
    エラー: なし。
    補足: 辺が接しているだけ（交差が 0）の場合は重なりと見なさない。
    """
    ax2 = a["x"] + a["width"]
    ay2 = a["y"] + a["height"]
    bx2 = b["x"] + b["width"]
    by2 = b["y"] + b["height"]
    overlap_w = min(ax2, bx2) - max(a["x"], b["x"])
    overlap_h = min(ay2, by2) - max(a["y"], b["y"])
    return overlap_w > 0 and overlap_h > 0


def check_text_overlap(elements: list) -> list:
    """
    責務: role が text の要素同士で、矩形が重なっていないかを確かめる。
    処理: 大きさのある text 要素の全ての組を比べ、面積の交差が 0 より大きい組を違反として一行にする。
    引数: elements（要素の辞書の一覧）。
    戻り値: 違反の文字列の一覧。違反が無ければ空の一覧。
    副作用: なし。
    エラー: 要素に x・y・width・height が無い時は、その要素を飛ばす。
    補足: 組の数は要素数の二乗に比例するため、大きな画面でも要素数が数百程度なら十分速い。
    """
    texts = [
        e for e in elements
        if e.get("role") == "text" and e.get("width", 0) > 0 and e.get("height", 0) > 0
        and all(k in e for k in ("x", "y"))
    ]
    violations = []
    for i in range(len(texts)):
        for j in range(i + 1, len(texts)):
            a, b = texts[i], texts[j]
            if rects_overlap(a, b):
                violations.append(
                    f"文字の重なり: {a.get('name', '')!r} と {b.get('name', '')!r}"
                )
    return violations


def check_bounds(elements: list, screen_size: tuple) -> list:
    """
    責務: 要素の矩形が画面（PNG の幅・高さ）の外へ出ていないかを確かめる。
    処理: 大きさのある要素ごとに、左・上が 0 未満、右・下が画面の幅・高さを超えるものを違反として一行にする。
    引数: elements（要素の辞書の一覧）、screen_size（画面の幅, 高さ）。
    戻り値: 違反の文字列の一覧。違反が無ければ空の一覧。
    副作用: なし。
    エラー: 大きさが 0 以下の要素は飛ばす。
    補足: role によらず全ての要素を見る（ボタンや文字のどちらも画面の外に出てはいけない）。
    """
    screen_w, screen_h = screen_size
    violations = []
    for element in elements:
        width, height = element.get("width", 0), element.get("height", 0)
        if width <= 0 or height <= 0:
            continue
        x, y = element.get("x", 0), element.get("y", 0)
        if x < 0 or y < 0 or x + width > screen_w or y + height > screen_h:
            violations.append(
                f"画面からのはみ出し: {element.get('name', '')!r} "
                f"x={x} y={y} w={width} h={height} screen={screen_w}x{screen_h}"
            )
    return violations


def check_min_text_height(elements: list, min_height: int = DEFAULT_MIN_TEXT_HEIGHT) -> list:
    """
    責務: role が text の要素の高さが、下限より小さくないかを確かめる。
    処理: text 要素の height を下限と比べ、下限未満のものを違反として一行にする。
    引数: elements（要素の辞書の一覧）、min_height（高さの下限, px）。
    戻り値: 違反の文字列の一覧。違反が無ければ空の一覧。
    副作用: なし。
    エラー: height が無い要素は 0 として扱い、違反にする。
    補足: 高さが 0 の text 要素（入力欄などの位置を持たない要素）も違反になる。
    """
    violations = []
    for element in elements:
        if element.get("role") != "text":
            continue
        height = element.get("height", 0)
        if height < min_height:
            violations.append(
                f"文字が小さい: {element.get('name', '')!r} height={height} min={min_height}"
            )
    return violations


def run_checks(image: Image.Image, state: dict, min_contrast: float, min_text_height: int) -> list:
    """
    責務: 四つの検査をまとめて実行し、違反の一覧を返す。
    処理: 状態の elements を取り出し、コントラスト・重なり・はみ出し・最小の高さの順に検査して結果をつなぐ。
    引数: image（RGB の画像）、state（elements を持つ辞書）、min_contrast（対比の下限）、min_text_height（高さの下限）。
    戻り値: 違反の文字列の一覧。
    副作用: なし。
    エラー: elements が無い時は空として扱う。
    補足: 検査の順番は、出力の並びを安定させるために固定している。
    """
    elements = state.get("elements", [])
    violations = []
    violations += check_text_contrast(image, elements, min_contrast)
    violations += check_text_overlap(elements)
    violations += check_bounds(elements, image.size)
    violations += check_min_text_height(elements, min_text_height)
    return violations


def main(argv: list | None = None) -> int:
    """
    責務: コマンドラインの引数を読み、画面の画像と状態のJSONを検査して終了コードを返す。
    処理: 引数を解析し、画像と状態を読み、run_checks の違反を一行ずつ表示する。
    引数: argv（省略時は sys.argv の残り）。--png・--state、任意で --min-contrast・--min-text-height。
    戻り値: 0（違反なし）・1（違反あり）・2（使い方の誤り）。
    副作用: 標準出力に違反を一行ずつ書く。
    エラー: 引数の誤り・ファイルが読めない時は、標準エラーに書いて 2 を返す。
    補足: 違反の表示は、見つかった順に一行ずつ出す。
    """
    parser = argparse.ArgumentParser(description="画面のデザインを機械的に検査する")
    parser.add_argument("--png", required=True, help="撮った画面の PNG")
    parser.add_argument("--state", required=True, help="UI Automation の状態の JSON")
    parser.add_argument("--min-contrast", type=float, default=DEFAULT_MIN_CONTRAST)
    parser.add_argument("--min-text-height", type=int, default=DEFAULT_MIN_TEXT_HEIGHT)
    try:
        args = parser.parse_args(argv)
    except SystemExit:
        return 2
    try:
        image = Image.open(args.png).convert("RGB")
        with open(args.state, encoding="utf-8") as f:
            state = json.load(f)
    except (OSError, ValueError) as error:
        print(f"読み込みに失敗: {error}", file=sys.stderr)
        return 2
    violations = run_checks(image, state, args.min_contrast, args.min_text_height)
    for line in violations:
        print(line)
    return 1 if violations else 0


if __name__ == "__main__":
    sys.exit(main())
