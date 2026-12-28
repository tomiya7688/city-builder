"""計算判定器の校正セット（良い画像 4 枚と、欠陥ごとの悪い画像 8 枚）を作る。

基準の撮影 tools/gui/baseline/screen.png を元にする。無い時は、単純な盤面を Pillow で合成する。
乱数を使わないため、何度作っても同じバイト列の画像になる。
"""

import argparse
import os
import sys

from PIL import Image, ImageDraw, ImageEnhance

HERE = os.path.dirname(os.path.abspath(__file__))
BASELINE = os.path.join(HERE, "..", "baseline", "screen.png")
DEFAULT_OUT = os.path.join(HERE, "calibration")
# 基準画面の大きさ（無い時の合成画像も同じ大きさにする）。
SIZE = (1280, 800)
# 良い画像で、内容を画面の端から離す量（判定の余白の検査 MARGIN_PX より大きくする）。
PAD = 16


# {"責務": {"load_base": "基準画面を RGB で読む。無ければ合成の盤面を返す"},
#  "処理": ["基準画面のファイルがあれば RGB で開く", "無ければ synthetic_board で盤面を作る"],
#  "引数": {"baseline": "基準画面の画像のパス"},
#  "戻り値": {"image": "RGB の PIL 画像（1280x800）"}}
def load_base(baseline=BASELINE):
    if os.path.exists(baseline):
        return Image.open(baseline).convert("RGB")
    return synthetic_board(SIZE)


# {"責務": {"synthetic_board": "基準画面が無い時に、盤面と文字の矩形だけの画像を作る"},
#  "処理": ["黒の背景に、暗い盤面（区画）と右のパネルを描く", "パネルに白い文字の帯を並べる"],
#  "引数": {"size": "(幅, 高さ) のタプル"},
#  "戻り値": {"image": "RGB の PIL 画像"}}
def synthetic_board(size):
    img = Image.new("RGB", size, (0, 0, 0))
    draw = ImageDraw.Draw(img)
    # 盤面（区画）と右のパネル。
    draw.rectangle((68, 56, 771, 583), fill=(27, 31, 27))
    draw.rectangle((840, 36, size[0] - 1, 603), fill=(20, 22, 30))
    # パネルの文字の帯（白い細い矩形）。
    for k in range(10):
        top = 60 + k * 28
        draw.rectangle((856, top, 976, top + 12), fill=(235, 235, 235))
    return img


# {"責務": {"pad": "画像を黒い余白で囲み、同じ大きさに収め直す"},
#  "処理": ["元の画像を左上から (幅 - PAD) x (高さ - PAD) で切り出す", "黒い画面の (PAD, PAD) の位置に貼る"],
#  "引数": {"img": "RGB の PIL 画像"},
#  "戻り値": {"image": "端から PAD px 内側に寄せた RGB の画像"}}
def pad(img):
    width, height = img.size
    canvas = Image.new("RGB", img.size, (0, 0, 0))
    canvas.paste(img.crop((0, 0, width - PAD, height - PAD)), (PAD, PAD))
    return canvas


# {"責務": {"replace_colour": "画像の中で一つの色と完全に一致する画素を別の色に置き換える"},
#  "処理": ["画素を一つずつ見て、old と一致すれば new にする", "同じ大きさの新しい画像に書き込む"],
#  "引数": {"img": "RGB の PIL 画像", "old": "置き換える RGB の色", "new": "置き換え後の RGB の色"},
#  "戻り値": {"image": "置き換えた RGB の画像"}}
def replace_colour(img, old, new):
    out = Image.new("RGB", img.size)
    pixels = img.get_flattened_data() if hasattr(img, "get_flattened_data") else img.getdata()
    out.putdata([new if c == old else c for c in pixels])
    return out


# {"責務": {"blend": "画像を指定の色へ一定の割合で寄せる"},
#  "処理": ["各画素を target と ratio の割合で混ぜる（Pillow の blend）"],
#  "引数": {"img": "RGB の PIL 画像", "target": "寄せ先の RGB の色", "ratio": "寄せる割合（0〜1）"},
#  "戻り値": {"image": "寄せた RGB の画像"}}
def blend(img, target, ratio):
    return Image.blend(img, Image.new("RGB", img.size, target), ratio)


# {"責務": {"good_images": "良い見た目の画像を 4 枚作る"},
#  "処理": ["余白を付けた基準画面を、そのまま 1 枚とする", "盤面の色を少し明るくした版を 1 枚、全体を明るくした版を 1 枚、少し下へずらした版を 1 枚作る"],
#  "引数": {"base": "基準画面の RGB 画像", "map_colour": "盤面（区画）の色"},
#  "戻り値": {"images": "(名前, 画像) のリスト"}}
def good_images(base, map_colour):
    padded = pad(base)
    shifted = Image.new("RGB", SIZE, (0, 0, 0))
    shifted.paste(base.crop((0, 0, SIZE[0] - PAD, SIZE[1] - 2 * PAD)), (PAD, 2 * PAD))
    return [
        ("good_01_padded", padded),
        ("good_02_map_lighter", replace_colour(padded, map_colour, (36, 40, 36))),
        ("good_03_brighter", ImageEnhance.Brightness(padded).enhance(1.1)),
        ("good_04_shifted", shifted),
    ]


# {"責務": {"bad_images": "欠陥の種類ごとに 2 枚ずつ、計 8 枚の悪い画像を作る"},
#  "処理": ["文字の輝度差を下げた画像を 2 枚（文字のコントラスト）", "要素を画面の端へずらした画像を 2 枚（余白）", "盤面の色を地面（黒）へ近づけた画像を 2 枚（区画と地面の色差）", "単色と三色化の画像を 2 枚（色数の少なさ）"],
#  "引数": {"base": "基準画面の RGB 画像", "map_colour": "盤面（区画）の色"},
#  "戻り値": {"images": "(名前, 画像) のリスト"}}
def bad_images(base, map_colour):
    padded = pad(base)
    # 余白：全体を左上へ 14 px ずらし、上と左の要素を余白不足にする。
    margin_up = Image.new("RGB", SIZE, (0, 0, 0))
    margin_up.paste(padded, (-24, -24))
    # 余白：右のパネルを 300 px 右へずらし、文字を画面の右端で欠けさせる。
    margin_right = padded.copy()
    margin_right.paste((0, 0, 0), (856, 0, SIZE[0], SIZE[1]))
    margin_right.paste(padded.crop((856, 0, SIZE[0], SIZE[1])), (1156, 0))
    return [
        ("bad_contrast_01", blend(padded, (0, 0, 0), 0.6)),
        ("bad_contrast_02", blend(padded, (0, 0, 0), 0.8)),
        ("bad_margin_01", margin_up),
        ("bad_margin_02", margin_right),
        ("bad_plot_01", replace_colour(padded, map_colour, (4, 5, 4))),
        ("bad_plot_02", replace_colour(padded, map_colour, (7, 8, 7))),
        ("bad_monotone_01", Image.new("RGB", SIZE, (30, 32, 40))),
        ("bad_monotone_02", padded.quantize(colors=3).convert("RGB")),
    ]


# {"責務": {"make_calibration": "校正用の画像一式（良い 4 枚と悪い 8 枚）を PNG で書き出す"},
#  "処理": ["出力フォルダを作る", "基準画面から盤面の色を取る", "良い画像と悪い画像を作り、名前順に PNG で保存する"],
#  "引数": {"out_dir": "保存先のフォルダ（既定は calibration）", "baseline": "基準画面の画像のパス"},
#  "戻り値": {"paths": "作ったファイルのパスのリスト"},
#  "副作用": {"out_dir": "12 枚の PNG を書く（同名のファイルは上書き）"}}
def make_calibration(out_dir=DEFAULT_OUT, baseline=BASELINE):
    os.makedirs(out_dir, exist_ok=True)
    base = load_base(baseline)
    # 盤面の内側の一点の色を、盤面（区画）の色とみなす。
    map_colour = base.getpixel((300, 300))
    paths = []
    for name, img in good_images(base, map_colour) + bad_images(base, map_colour):
        path = os.path.join(out_dir, name + ".png")
        img.save(path, format="PNG")
        paths.append(path)
    return paths


# {"責務": {"write_index": "作った PNG の一覧を INDEX.md に書き、良い（good_）か悪い（bad_）かを示す"},
#  "処理": ["ファイル名の接頭辞から良い（good_）か悪い（bad_）かを決める", "表の形の Markdown を組み立てて out_dir/INDEX.md に UTF-8 で書く"],
#  "引数": {"out_dir": "INDEX.md を置くフォルダ（画像と同じフォルダ）", "paths": "make_calibration が返した PNG のパスのリスト"},
#  "戻り値": {"index_path": "書いた INDEX.md のパス"},
#  "副作用": {"out_dir": "INDEX.md を書く（同名のファイルは上書き）"}}
def write_index(out_dir, paths):
    lines = ["# 校正セットの一覧", "", "良い画像（good_）は欠陥なし、悪い画像（bad_）は欠陥ありの見本です。", "", "| ファイル | 判定 |", "| --- | --- |"]
    for path in sorted(paths):
        name = os.path.basename(path)
        # 接頭辞で判定し、どちらにも当たらない時は「不明」とする。
        if name.startswith("good_"):
            verdict = "良い（欠陥なし）"
        elif name.startswith("bad_"):
            verdict = "悪い（欠陥あり）"
        else:
            verdict = "不明"
        lines.append("| %s | %s |" % (name, verdict))
    index_path = os.path.join(out_dir, "INDEX.md")
    with open(index_path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    return index_path


# {"責務": {"format_set_table": "校正セットの画像の一覧（名前・サイズ・想定の合否）を Markdown の表の文字列にする"},
#  "処理": ["paths を名前順に並べる", "各 PNG を開いて幅と高さを取る", "接頭辞（good_ / bad_）から想定の合否を決める", "見出し行と一行ずつの表の行を組み立てる"],
#  "引数": {"paths": "校正セットの PNG のパスのリスト（空のリストも可）"},
#  "戻り値": {"table": "見出し行と区切り行と画像ごとの行からなる Markdown の表（末尾は改行）"},
#  "副作用": {"なし": "ファイルは書かず、文字列だけを返す"},
#  "補足": "画像が読めない時は、その例外をそのまま上へ送る"}
def format_set_table(paths):
    lines = ["| ファイル | サイズ | 想定の合否 |", "| --- | --- | --- |"]
    for path in sorted(paths, key=os.path.basename):
        name = os.path.basename(path)
        width, height = Image.open(path).size
        # 接頭辞で想定の合否を決め、どちらにも当たらない時は「不明」とする。
        if name.startswith("good_"):
            verdict = "合格（欠陥なし）"
        elif name.startswith("bad_"):
            verdict = "不合格（欠陥あり）"
        else:
            verdict = "不明"
        lines.append("| %s | %dx%d | %s |" % (name, width, height, verdict))
    return "\n".join(lines) + "\n"


# {"責務": {"main": "既定の保存先へ校正セットを作り、作ったファイルを表示して INDEX.md を書く。--index-only の時は PNG を作らず INDEX.md だけを書く"},
#  "処理": ["--index-only が無ければ make_calibration を既定の引数で呼ぶ", "--index-only の時は既存の PNG の一覧を保存先から集める", "作ったファイルの一覧を表示する", "同じ保存先に INDEX.md を書く"],
#  "引数": {"argv": "コマンドライン引数のリスト（None の時は sys.argv を使う）"},
#  "戻り値": {"code": "終了コード（0 は成功）"},
#  "副作用": {"標準出力": "作ったファイルの一覧を書く", "保存先": "INDEX.md を書く（--index-only の時は PNG を書き換えない）"}}
def main(argv=None):
    parser = argparse.ArgumentParser(description="校正セットを作り、INDEX.md を書く。")
    # 指定時は PNG を作り直さず、既存の PNG の一覧から INDEX.md だけを書く。
    parser.add_argument("--index-only", action="store_true", help="PNG は作らず、既存の PNG から INDEX.md だけを書く")
    args = parser.parse_args(argv)
    if args.index_only:
        # 既存の PNG（良い・悪い画像）の一覧を、保存先の中から名前順に集める。
        paths = [os.path.join(DEFAULT_OUT, name) for name in sorted(os.listdir(DEFAULT_OUT)) if name.endswith(".png")]
    else:
        paths = make_calibration()
    for path in paths:
        print(path)
    # 同じ保存先（既定の calibration）に一覧を書く。
    write_index(DEFAULT_OUT, paths)
    return 0


if __name__ == "__main__":
    sys.exit(main())
