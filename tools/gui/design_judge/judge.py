"""計算だけで GUI の見た目を 0〜100 点に採点する判定器。

学習済みモデルも鍵も使わず、画素の値から次の四つを検査する。
文字のコントラスト、画面端からの余白、区画と地面の色差、色数の少なさ。
点数は 100 から各検査の減点を引いた値で、閾値未満は不合格（終了コード 1）。
"""

import argparse
import functools
import json
import sys
from collections import Counter

from PIL import Image, ImageFilter

# {"定数": "PASS_THRESHOLD", "値": 90,
#  "根拠": {"校正の良い画像": "4 枚とも 100 点（最小 100）", "校正の悪い画像": "8 枚とも 80 点以下（最大 80）", "決め方": "良い画像の最小と悪い画像の最大の間の中央を取る"},
#  "補足": "校正セットを作り直して点数が変わったら、この根拠も直す。test_judge.py が良い 4 枚の合格と悪い 8 枚の不合格を確かめる"}
PASS_THRESHOLD = 90
# 判定の区画（タイル）の一辺。各タイルの最頻色を、そのタイルの背景とみなす。
TILE = 24
# 背景との差がこの比（WCAG のコントラスト比）未満の画素は、文字の候補にしない。
INK_CONTRAST = 1.1
# 文字と背景の必要な比（WCAG 2.x の本文の基準）。
WCAG_MIN_CONTRAST = 4.5
# 文字の候補の最小の画素数、充填率の上限、色味（最大と最小の差）の上限。
TEXT_MIN_INK = 12
TEXT_MAX_FILL = 0.6
TEXT_MAX_CHROMA = 25
# 文字の候補の高さと幅の範囲（px）。
TEXT_MIN_HEIGHT = 6
TEXT_MAX_HEIGHT = 40
TEXT_MAX_WIDTH = 400
# 画面端からこの距離（px）未満に要素があると余白不足。
MARGIN_PX = 8
# タイルの最頻色がこの割合以上なら、単色の区画とみなす。
TILE_FLAT_SHARE = 0.6
# 単色の隣り合う区画の輝度差がこの値以下なら、色差が小さいとみなす。
EDGE_LUMA_MAX = 8
# Markdown に書く色差の組の数の上限。組の数（減点の根拠）は上限に関係なく数える。
EDGE_PAIRS_SHOWN = 20
# 色数の下限。これより少ない色数は単調とみなす。
MIN_COLOURS = 6
# 色を数えるときに、この画素数以上の色だけを数える（ごく少ない色を除く）。
MIN_COLOUR_PIXELS = 64


# {"責務": {"relative_luminance": "sRGB の色の WCAG 相対輝度を返す"},
#  "処理": ["各チャンネルを 0〜1 に直し、ガンマを外す", "0.2126 R + 0.7152 G + 0.0722 B で合成する"],
#  "引数": {"rgb": "RGB の 3 つ組（整数 0〜255）"},
#  "戻り値": {"luminance": "0〜1 の相対輝度"},
#  "補足": "同じ色は何度も計算されるため、lru_cache で結果を覚える"}
@functools.lru_cache(maxsize=None)
def relative_luminance(rgb):
    # 各チャンネルを線形の値に直す（WCAG 2.x の式）。
    def linear(value):
        s = value / 255
        return s / 12.92 if s <= 0.03928 else ((s + 0.055) / 1.055) ** 2.4

    r, g, b = rgb
    return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)


# {"責務": {"contrast_ratio": "二つの色の WCAG コントラスト比（1〜21）を返す"},
#  "処理": ["二つの色の相対輝度を求める", "明るい方に 0.05 を足した値を、暗い方に 0.05 を足した値で割る"],
#  "引数": {"a": "RGB の色", "b": "RGB の色"},
#  "戻り値": {"ratio": "1 以上 21 以下の比"}}
def contrast_ratio(a, b):
    la = relative_luminance(a)
    lb = relative_luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


# {"責務": {"tile_modes": "各タイルの最頻色と、その色が占める割合を求める"},
#  "処理": ["画像を TILE の正方形に分ける", "各タイルの色の数を数え、最も多い色と割合を記録する"],
#  "引数": {"img": "RGB の PIL 画像"},
#  "戻り値": {"modes": "タイルごとの (色, 割合) のリスト（行優先）", "tw": "一行あたりのタイル数"},
#  "補足": "端のタイルは TILE より小さいため、割合は実際の画素数で割る"}
def tile_modes(img):
    width, height = img.size
    tw = -(-width // TILE)
    th = -(-height // TILE)
    modes = []
    for ty in range(th):
        for tx in range(tw):
            box = (tx * TILE, ty * TILE, min(width, (tx + 1) * TILE), min(height, (ty + 1) * TILE))
            count_total = (box[2] - box[0]) * (box[3] - box[1])
            # 色ごとの画素数のうち、最も多いものを選ぶ。
            count, colour = max(img.crop(box).getcolors(maxcolors=count_total))
            modes.append((colour, count / count_total))
    return modes, tw


# {"責務": {"pixel_list": "画像の画素を左上から行順に並べたリストを返す"},
#  "処理": ["Pillow が新しい取得関数を持てばそれを使い、無ければ getdata を使う"],
#  "引数": {"img": "RGB の PIL 画像"},
#  "戻り値": {"pixels": "RGB の 3 つ組のリスト"}}
def pixel_list(img):
    if hasattr(img, "get_flattened_data"):
        return list(img.get_flattened_data())
    return list(img.getdata())


# {"責務": {"ink_mask": "背景と十分に違う画素（文字の候補）を 255 で示すマスクを作る"},
#  "処理": ["各画素について、所属するタイルの最頻色（背景）を求める", "背景と異なり、かつ比が INK_CONTRAST 以上なら 255 を立てる"],
#  "引数": {"img": "RGB の PIL 画像", "modes": "tile_modes の結果", "tw": "一行あたりのタイル数"},
#  "戻り値": {"ink": "画素数と同じ長さの bytearray（255 が文字の候補）"}}
def ink_mask(img, modes, tw):
    width, height = img.size
    ink = bytearray(width * height)
    for i, colour in enumerate(pixel_list(img)):
        y, x = divmod(i, width)
        bg = modes[(y // TILE) * tw + x // TILE][0]
        if colour != bg and contrast_ratio(colour, bg) >= INK_CONTRAST:
            ink[i] = 255
    return ink


# {"責務": {"text_components": "文字の候補の画素を、近いもの同士でまとめた塊の一覧を返す"},
#  "処理": ["ink を 5x5 で膨らませ、文字の画素を単語の単位にまとめる", "膨らませたマスクを 8 近傍で塊に分ける", "各塊の中の文字の候補の画素だけを残す"],
#  "引数": {"ink": "ink_mask の結果", "width": "画像の幅", "height": "画像の高さ"},
#  "戻り値": {"components": "各塊の画素番号（一次元の番号）のリスト"},
#  "補足": "膨張で隣の文字とつながるのを防ぐため、膨らませる幅は 2 px に抑える"}
def text_components(ink, width, height):
    dilated = Image.frombytes("L", (width, height), bytes(ink)).filter(ImageFilter.MaxFilter(5)).tobytes()
    seen = bytearray(width * height)
    components = []
    for start in range(width * height):
        if not dilated[start] or seen[start]:
            continue
        seen[start] = 1
        stack = [start]
        members = []
        # 深さ優先で、膨らませた画素の塊を集める。
        while stack:
            i = stack.pop()
            members.append(i)
            y, x = divmod(i, width)
            for ny in range(max(0, y - 1), min(height, y + 2)):
                for nx in range(max(0, x - 1), min(width, x + 2)):
                    j = ny * width + nx
                    if dilated[j] and not seen[j]:
                        seen[j] = 1
                        stack.append(j)
        ink_members = [i for i in members if ink[i]]
        if ink_members:
            components.append(ink_members)
    return components


# {"責務": {"inner_ink_mask": "文字として外された大きな塊の内側で、塊の地の色と十分に違う画素（文字の候補）を 255 で示すマスクを作る"},
#  "処理": ["各塊で最も多い色を、塊の地の色とみなす", "塊の画素のうち、地の色と違い、比が INK_CONTRAST 以上のものに 255 を立てる", "地の色と同じ画素（カードの縁など）は候補にしない"],
#  "引数": {"big": "文字として外された塊の画素番号のリストの一覧", "px": "画像のピクセルアクセス", "width": "画像の幅", "height": "画像の高さ"},
#  "戻り値": {"ink": "画像と同じ大きさの bytearray（255 が内側の文字の候補）"},
#  "補足": "カードの上の文字は、カードの縁と一つの塊につながって外されるため、この関数で拾い直す。背景は塊の地の色で、タイルの最頻色は使わない"}
def inner_ink_mask(big, px, width, height):
    ink = bytearray(width * height)
    for members in big:
        # 塊の中で最も多い色を、地の色とみなす。
        ground = Counter(px[i % width, i // width] for i in members).most_common(1)[0][0]
        for i in members:
            y, x = divmod(i, width)
            colour = px[x, y]
            if colour != ground and contrast_ratio(colour, ground) >= INK_CONTRAST:
                ink[i] = 255
    return ink


# {"責務": {"describe_text": "塊が文字らしければ、その箱と文字と背景のコントラストを返す"},
#  "処理": ["塊の画素の範囲（箱）と、最も背景と離れた画素の色を求める", "大きさ・充填率・色味が文字の範囲なら記録する", "装飾の矩形（充填率が高い塊）や色付きの塊は文字にしない"],
#  "引数": {"members": "一つの塊の画素番号のリスト", "px": "画像のピクセルアクセス", "modes": "tile_modes の結果", "tw": "一行あたりのタイル数", "width": "画像の幅"},
#  "戻り値": {"text": "文字と判定した時は {box, contrast, fill}、そうでなければ None"}}
def describe_text(members, px, modes, tw, width):
    min_x = min_y = 10**9
    max_x = max_y = -1
    best_contrast = 0.0
    best_colour = None
    for i in members:
        y, x = divmod(i, width)
        min_x, max_x = min(min_x, x), max(max_x, x)
        min_y, max_y = min(min_y, y), max(max_y, y)
        colour = px[x, y]
        bg = modes[(y // TILE) * tw + x // TILE][0]
        contrast = contrast_ratio(colour, bg)
        if best_colour is None or contrast > best_contrast:
            best_contrast = contrast
            best_colour = colour
    box_w = max_x - min_x + 1
    box_h = max_y - min_y + 1
    fill = len(members) / (box_w * box_h)
    chroma = max(best_colour) - min(best_colour)
    if not (TEXT_MIN_HEIGHT <= box_h <= TEXT_MAX_HEIGHT and box_w <= TEXT_MAX_WIDTH):
        return None
    if len(members) < TEXT_MIN_INK or fill > TEXT_MAX_FILL or chroma > TEXT_MAX_CHROMA:
        return None
    return {"box": (min_x, min_y, max_x + 1, max_y + 1), "contrast": best_contrast, "fill": fill}


# {"責務": {"in_margin": "要素の箱が画面端から余白不足の距離にあるかを返す"},
#  "処理": ["箱の四辺と画面の端との距離を求める", "どれか一つでも MARGIN_PX 未満なら真を返す"],
#  "引数": {"box": "(x0, y0, x1, y1) の箱（x1, y1 は含まない）", "width": "画像の幅", "height": "画像の高さ"},
#  "戻り値": {"in_margin": "余白不足なら True"}}
def in_margin(box, width, height):
    x0, y0, x1, y1 = box
    return x0 < MARGIN_PX or y0 < MARGIN_PX or x1 > width - MARGIN_PX or y1 > height - MARGIN_PX


# {"責務": {"similar_region_edges": "輝度差が小さい、隣り合う単色の区画の組の一覧を返す"},
#  "処理": ["最頻色の割合が TILE_FLAT_SHARE 以上のタイルだけを単色の区画とする", "右と下に隣るタイルの色が違い、輝度差が EDGE_LUMA_MAX 以下の組を一覧に入れる", "各組の二つの色を #rrggbb の文字列にし、輝度差を一桁の小数で添える"],
#  "引数": {"modes": "tile_modes の結果", "tw": "一行あたりのタイル数", "th": "タイルの行数"},
#  "戻り値": {"pairs": "色差が小さい隣接の組のリスト。各要素は {a: 色, b: 色, 差: 輝度差}、件数は len で数える"}}
def similar_region_edges(modes, tw, th):
    def luma(colour):
        return 0.299 * colour[0] + 0.587 * colour[1] + 0.114 * colour[2]

    def hex_colour(colour):
        return "#{:02x}{:02x}{:02x}".format(*colour)

    pairs = []
    for ty in range(th):
        for tx in range(tw):
            colour, share = modes[ty * tw + tx]
            if share < TILE_FLAT_SHARE:
                continue
            for nx, ny in ((tx + 1, ty), (tx, ty + 1)):
                if nx >= tw or ny >= th:
                    continue
                other, other_share = modes[ny * tw + nx]
                if other_share < TILE_FLAT_SHARE or other == colour:
                    continue
                diff = abs(luma(colour) - luma(other))
                if diff <= EDGE_LUMA_MAX:
                    pairs.append({"a": hex_colour(colour), "b": hex_colour(other), "差": round(diff, 1)})
    return pairs


# {"責務": {"colour_count": "十分な画素数がある色の種類の数を返す"},
#  "処理": ["画像の色とその画素数を数える", "MIN_COLOUR_PIXELS 以上の色の数を返す"],
#  "引数": {"img": "RGB の PIL 画像"},
#  "戻り値": {"count": "色の種類の数"}}
def colour_count(img):
    colours = img.getcolors(maxcolors=img.width * img.height)
    return sum(1 for pixels, _ in colours if pixels >= MIN_COLOUR_PIXELS)


# {"責務": {"judge_image": "一枚の画像を四つの検査で採点し、点数と減点の理由を返す"},
#  "処理": ["画像を RGB で開き、タイルの最頻色と文字の候補を求める", "文字と判定されなかった大きな塊の内側を、塊の地の色との対比で拾い直す", "文字のコントラスト、余白、区画の色差、色数の四つの減点を集める", "100 から減点の合計を引き、0〜100 に収める"],
#  "引数": {"path": "判定する画像ファイルのパス"},
#  "戻り値": {"result": "{score, passed, reasons, threshold} の辞書。reasons は {検査, 減点, 理由} のリスト。区画と地面の色差の理由には、色差の組の一覧を 近い組 として添える"},
#  "エラー": {"FileNotFoundError": "画像が無い", "PIL.UnidentifiedImageError": "画像として開けない"}}
def judge_image(path):
    img = Image.open(path).convert("RGB")
    width, height = img.size
    modes, tw = tile_modes(img)
    th = len(modes) // tw
    ink = ink_mask(img, modes, tw)
    px = img.load()
    texts = []
    # 文字と判定されなかった大きな塊は、内側の文字を拾い直すために残す。
    big = []
    for members in text_components(ink, width, height):
        text = describe_text(members, px, modes, tw, width)
        if text is not None:
            texts.append(text)
        else:
            big.append(members)
    # カードの上の文字を、塊の地の色との対比で候補にし直す。
    if big:
        for members in text_components(inner_ink_mask(big, px, width, height), width, height):
            text = describe_text(members, px, modes, tw, width)
            if text is not None:
                texts.append(text)

    low = [t for t in texts if t["contrast"] < WCAG_MIN_CONTRAST]
    margin = [t for t in texts if in_margin(t["box"], width, height)]
    edges = similar_region_edges(modes, tw, th)
    colours = colour_count(img)
    edge_count = len(edges)

    reasons = []
    if texts:
        if low:
            worst = min(t["contrast"] for t in low)
            reasons.append({
                "検査": "文字のコントラスト",
                "減点": min(40, 2 * len(low)),
                "理由": f"WCAG {WCAG_MIN_CONTRAST} 未満の文字が {len(low)} 件（最小 {worst:.2f}）",
            })
    if margin:
        reasons.append({
            "検査": "画面端の余白",
            "減点": min(40, 5 * len(margin)),
            "理由": f"画面端から {MARGIN_PX} px 未満の文字が {len(margin)} 件",
        })
    if edges:
        reasons.append({
            "検査": "区画と地面の色差",
            "減点": min(30, edge_count // 4),
            "理由": f"輝度差 {EDGE_LUMA_MAX} 以下で隣り合う単色の区画が {edge_count} 組",
            "近い組": edges,
        })
    if colours < MIN_COLOURS:
        reasons.append({
            "検査": "色数の少なさ",
            "減点": 50,
            "理由": f"十分な画素数の色が {colours} 色（下限 {MIN_COLOURS} 色）",
        })

    total = sum(r["減点"] for r in reasons)
    score = max(0, min(100, 100 - total))
    return {"score": score, "passed": score >= PASS_THRESHOLD, "reasons": reasons, "threshold": PASS_THRESHOLD}


# {"責務": {"render_markdown": "一枚の判定結果を、CI の job summary に貼れる Markdown の文字列にする"},
#  "処理": ["見出しに画像のパスを書く", "点数・合否・閾値を一つの表にする", "減点の理由を 検査・減点・理由 の表にする（理由が無ければその旨を書く）", "色差の組があれば、先頭 EDGE_PAIRS_SHOWN 組を 色 A・色 B・輝度差 の表にする"],
#  "引数": {"result": "judge_image の結果に path を足した辞書"},
#  "戻り値": {"text": "Markdown の文字列（末尾に改行を含む）"},
#  "補足": "表のセル内の | は \\| に置き換え、改行は空白にして、表が崩れないようにする。組の数は全件、表は先頭 20 組まで"}
def render_markdown(result):
    # 表のセルに入れる値を一行の文字列にする。
    def cell(value):
        return str(value).replace("|", "\\|").replace("\n", " ")

    verdict = "合格" if result["passed"] else "不合格"
    lines = [
        f"### 採点: `{cell(result['path'])}`",
        "",
        "| 項目 | 値 |",
        "| --- | --- |",
        f"| 点数 | {result['score']} |",
        f"| 合否 | {verdict} |",
        f"| 閾値 | {result['threshold']} |",
        "",
    ]
    # 減点が無い時は表を出さず、その旨を一行で書く。
    if result["reasons"]:
        lines += ["| 検査 | 減点 | 理由 |", "| --- | --- | --- |"]
        for r in result["reasons"]:
            lines.append(f"| {cell(r['検査'])} | {r['減点']} | {cell(r['理由'])} |")
        # 近い組は全件の数を書き、表は先頭だけを載せる（長い表で報告が埋もれないように）。
        for r in result["reasons"]:
            pairs = r.get("近い組")
            if not pairs:
                continue
            shown = pairs[:EDGE_PAIRS_SHOWN]
            lines += ["", f"近い組（先頭 {len(shown)} 組、全 {len(pairs)} 組）:", "", "| 色 A | 色 B | 輝度差 |", "| --- | --- | --- |"]
            for p in shown:
                lines.append(f"| `{cell(p['a'])}` | `{cell(p['b'])}` | {p['差']:.1f} |")
    else:
        lines.append("減点の理由はありません。")
    return "\n".join(lines) + "\n"


# {"責務": {"main": "画像パスを受け取り、点数を JSON（既定）か Markdown で表示し、閾値未満があれば終了コード 1 を返す"},
#  "処理": ["引数を argparse で読む（--format は json が既定、markdown も選べる）", "画像が無ければ使い方を表示して 2 を返す", "各画像を判定し、json なら一行の JSON、markdown なら Markdown を表示する", "一枚でも不合格なら 1、全て合格なら 0 を返す"],
#  "引数": {"argv": "コマンドライン引数（--format と画像パスのリスト）。None なら sys.argv を使う"},
#  "戻り値": {"code": "終了コード（0 合格、1 不合格、2 使い方の誤り）"},
#  "副作用": {"標準出力": "json では画像ごとの判定結果を一行の JSON で、markdown では画像ごとの表を書く"},
#  "補足": "点数・合否・終了コードは変わらない。json には 区画と地面の色差の理由に 近い組 が増える（キーの追加のみ）"}
def main(argv=None):
    parser = argparse.ArgumentParser(description="GUI の画像を計算だけで採点する")
    parser.add_argument("--format", choices=["json", "markdown"], default="json", help="出力の形式（既定は json）")
    parser.add_argument("paths", nargs="*", metavar="画像", help="判定する画像ファイル")
    args = parser.parse_args(argv)
    if not args.paths:
        print("使い方: python3 judge.py [--format json|markdown] 画像.png [画像.png ...]", file=sys.stderr)
        return 2
    failed = False
    for path in args.paths:
        result = judge_image(path)
        result["path"] = path
        if args.format == "markdown":
            print(render_markdown(result))
        else:
            print(json.dumps(result, ensure_ascii=False))
        failed = failed or not result["passed"]
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
