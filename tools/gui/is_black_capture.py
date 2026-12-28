#!/usr/bin/env python3
"""撮影画像が「黒い撮影」かどうかを、平均輝度で判定する。

責務:
  画面の撮影（screen.png）の平均輝度を測り、閾値未満なら黒い撮影と判定する。
処理:
  画像をグレースケール（L）に変換し、全画素の平均値（0〜255）を求める。
引数:
  path: 判定する画像ファイルのパス。
  --threshold: 黒と判定する平均輝度の閾値（既定 2.0）。
終了コード:
  0: 黒い撮影ではない（平均輝度が閾値以上）。
  1: 黒い撮影（平均輝度が閾値未満）。
  2: 判定できない（ファイルが無い、画像として読めない、引数が不正）。
副作用:
  画像ファイルは読むだけで、書き換えない。
"""

import argparse
import sys

from PIL import Image, ImageStat

# 黒い撮影と判定する既定の平均輝度の閾値
DEFAULT_THRESHOLD = 2.0


def mean_luminance(path):
    """画像の平均輝度（0〜255）を返す。

    責務:
      画像全体の明るさを 1 つの数値で表す。
    処理:
      画像を L（輝度）モードに変換し、Pillow の ImageStat で平均を求める。
    引数:
      path: 画像ファイルのパス。
    戻り値:
      平均輝度（float、0.0〜255.0）。
    エラー:
      ファイルが無い、または画像として読めない時は OSError を送出する。
    副作用:
      なし。
    """
    # 画像を開いて輝度（L）に変換する。with で読み込み後に閉じる
    with Image.open(path) as image:
        gray = image.convert("L")
        return float(ImageStat.Stat(gray).mean[0])


def is_black(path, threshold=DEFAULT_THRESHOLD):
    """画像が黒い撮影かどうかを返す。

    責務:
      平均輝度が閾値未満の画像を「黒い撮影」と判定する。
    処理:
      mean_luminance で平均輝度を求め、閾値と比べる。
    引数:
      path: 画像ファイルのパス。
      threshold: 黒と判定する平均輝度の閾値（既定 2.0）。
    戻り値:
      平均輝度が閾値未満なら True、それ以外は False。
    エラー:
      画像を読めない時は OSError を送出する。
    副作用:
      なし。
    """
    # 閾値は「未満」で黒と判定する（閾値ちょうどは黒ではない）
    return mean_luminance(path) < threshold


def main(argv=None):
    """コマンドラインから黒い撮影かを判定し、終了コードで結果を返す。

    責務:
      capture_gui.sh から呼ばれ、判定結果を終了コードで伝える。
    処理:
      引数を読み、is_black で判定する。判定できない時は理由を標準エラーに出して 2 を返す。
    引数:
      argv: コマンドライン引数の一覧（省略時は sys.argv[1:]）。
    戻り値:
      終了コード（0: 黒ではない、1: 黒い、2: 判定できない）。
    副作用:
      判定結果を標準出力に、エラーを標準エラーに書く。
    """
    parser = argparse.ArgumentParser(description="撮影画像が黒い撮影かを平均輝度で判定する")
    parser.add_argument("path", help="判定する画像ファイルのパス")
    parser.add_argument(
        "--threshold",
        type=float,
        default=DEFAULT_THRESHOLD,
        help="黒と判定する平均輝度の閾値（既定 %(default)s）",
    )
    args = parser.parse_args(argv)
    # 読めない画像は判定できないので、黒かどうかを決めずに 2 で返す
    try:
        luminance = mean_luminance(args.path)
    except OSError as error:
        print(f"判定できません: {error}", file=sys.stderr)
        return 2
    print(f"平均輝度: {luminance:.2f}（閾値 {args.threshold}）")
    # 閾値未満なら黒い撮影として 1 を返す
    return 1 if luminance < args.threshold else 0


if __name__ == "__main__":
    sys.exit(main())
