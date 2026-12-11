"""採点器の校正に使う画像（良い画面 1 枚と、わざと悪い画像 3 枚）を作る。

乱数は seed 0 で固定し、何度実行しても同じ画像になる。
"""

import os
import random
import shutil
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
BASELINE = os.path.join(HERE, "baseline", "screen.png")
DEFAULT_OUT = os.path.join(HERE, "calibration")
# 文字をほぼ見えなくするための、背景へ寄せる割合。
BLEND_RATIO = 0.85


# {"責務": {"background_color": "画面で最も多い色を背景色として返す"},
#  "処理": ["画像の色とその画素数を数える", "画素数が最も多い色を返す"],
#  "引数": {"image": "RGB の PIL 画像"},
#  "戻り値": {"color": "背景色の RGB タプル"}}
def background_color(image):
    counts = image.getcolors(maxcolors=image.width * image.height)
    return max(counts)[1]


# {"責務": {"make_bad_images": "校正用の悪い画像を 3 枚作って保存する"},
#  "処理": ["flat 単色の画像を作る", "乱数（seed 0）の RGB ノイズ画像を作る", "基準画面を背景色へ 85 パーセント寄せた画像を作る"],
#  "引数": {"out_dir": "保存先のフォルダ", "baseline": "基準画面の画像"},
#  "戻り値": [],
#  "副作用": {"out_dir": "bad_blank.png、bad_noise.png、bad_lowcontrast.png を書く"}}
def make_bad_images(out_dir, baseline):
    base = Image.open(baseline).convert("RGB")
    size = base.size
    # 単色の画像：背景色と関係なく、中間の灰色で作る。
    Image.new("RGB", size, (128, 128, 128)).save(os.path.join(out_dir, "bad_blank.png"))
    # ノイズ画像：seed 0 の乱数で RGB の画素を埋める。
    rng = random.Random(0)
    noise = rng.randbytes(size[0] * size[1] * 3)
    Image.frombytes("RGB", size, noise).save(os.path.join(out_dir, "bad_noise.png"))
    # 低コントラスト：基準画面を背景色へ 85 パーセント寄せて、文字をほぼ見えなくする。
    bg = Image.new("RGB", size, background_color(base))
    Image.blend(base, bg, BLEND_RATIO).save(os.path.join(out_dir, "bad_lowcontrast.png"))


# {"責務": {"make_calibration": "校正用の画像一式（良い画面の複製と悪い画像 3 枚）を作る"},
#  "処理": ["出力フォルダを作る", "基準画面を good_screen.png として複製する", "悪い画像を 3 枚作る"],
#  "引数": {"out_dir": "保存先のフォルダ（既定は tools/gui/calibration）", "baseline": "基準画面の画像"},
#  "戻り値": {"paths": "作ったファイルのパスのリスト"},
#  "副作用": {"out_dir": "4 枚の PNG を書く（同名のファイルは上書き）"},
#  "エラー": {"FileNotFoundError": "基準画面が無い"}}
def make_calibration(out_dir=DEFAULT_OUT, baseline=BASELINE):
    os.makedirs(out_dir, exist_ok=True)
    good = os.path.join(out_dir, "good_screen.png")
    shutil.copyfile(baseline, good)
    make_bad_images(out_dir, baseline)
    names = ["good_screen.png", "bad_blank.png", "bad_noise.png", "bad_lowcontrast.png"]
    return [os.path.join(out_dir, name) for name in names]


if __name__ == "__main__":
    target = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_OUT
    for path in make_calibration(target):
        print(path)
