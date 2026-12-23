# GUI 検査ツール

City Builder の画面を撮って検査するツールの一覧と、使い方です。
各ツールの使い方は、ファイル先頭のコメントを読んで確かめています。

## 前提

- 撮影は仮想ディスプレイ（Xvfb、ディスプレイ `:99`、1280x800）で行います。
- 画像の比較・文字の検査には Python と Pillow を使います。OCR には Tesseract（日本語データ `jpn`）が必要です。

## ツール一覧

| ツール | 役割 | 実行例 |
| --- | --- | --- |
| `capture_gui.sh` | 仮想ディスプレイでゲームを起動し、決まった操作をして画面を撮ります。 | `bash tools/gui/capture_gui.sh <出力先フォルダ>` |
| `compare_2d_3d.sh` | 同じ操作で 2D と 3D の盤面を撮り、並べて比べられるように保存します。 | `bash tools/gui/compare_2d_3d.sh` |
| `pixel_diff.py` | 基準の画像と撮った画像の盤面部分を比べ、ずれた割合が閾値を超えたら失敗にします。 | `python3 tools/gui/pixel_diff.py <基準の画像> <撮った画像> <閾値（0〜1）>` |
| `check_uia_text.py` | 状態ファイル（uia.json）の文字の要素ごとに、画面の矩形に文字の画素があるかを確かめます。 | `python3 tools/gui/check_uia_text.py <uia.json> <screen.png>` |
| `rect_text_check.py` | 1 つの矩形に文字（明るい画素）が描かれているかを確かめます。 | `python3 tools/gui/rect_text_check.py <画面の画像> <x> <y> <幅> <高さ> [最小の割合]` |
| `ocr_check.py` | 画面の文字を日本語 OCR で読み、期待する語（時刻・操作・ヘルプ）が読めるかを確かめます。 | `python3 tools/gui/ocr_check.py <画面の画像>` |
| `design_judge/judge.py` | 画素の値だけで見た目を 0〜100 点に採点します。 | 下の「design_judge」を参照 |
| `vlm_judge.py` | 視覚言語モデルで採点します（任意。ゲートではありません）。 | 下の「vlm_judge」を参照 |

## 各ツールの詳細

### capture_gui.sh

- 出力先は、第 1 引数を優先します。無ければ環境変数 `CITY_BUILDER_CAPTURE_OUT` を使います。どちらも無ければ終了コード 2 で止まります。
- 起動時に `CITY_BUILDER_BALANCE=config/city-builder.balance.example` と、操作の台本 `tools/gui/scenes/city_with_buildings.txt`（`CITY_BUILDER_SCRIPT`）を使います。
- 終了時に Xvfb と、`setsid` で分けたゲームのプロセスを止めます。

### compare_2d_3d.sh

- 2D の回は `CITY_BUILDER_THREE_D` を外して撮ります。3D の回だけ `CITY_BUILDER_THREE_D=1` を付けます。
- 出力は `tools/gui/out/2d/screen.png` と `tools/gui/out/3d/screen.png` です。
- 撮影は `capture_gui.sh` に任せます。リポジトリの直下で実行されます。

### pixel_diff.py

- 比べる範囲は盤面だけです（`BOARD_BOX = (384, 272, 896, 656)`）。時刻や文字の欄は毎回変わるため、除いています。
- 大きさが違う画像は失敗になります。
- 引数が 3 つでない時は、終了コード 2 で止まります。

### check_uia_text.py

- 役割が `text` で大きさのある要素だけを対象にします。
- 終了コードは、0 が全部見つかった、1 が見つからない要素あり、2 が使い方の誤りです。
- 判定には `rect_text_check.py` の `bright_ratio` と `DEFAULT_MIN_RATIO` を使います。

### rect_text_check.py

- 文字と判定する明るさの下限は 160 です（`BRIGHT_LEVEL`）。
- 最小の割合を省略した時は 0.02 です（`DEFAULT_MIN_RATIO`）。
- 終了コードは、0 が文字あり、1 が文字なし、2 が使い方の誤りです。

### ocr_check.py

- 期待する語は `時刻`・`操作`・`ヘルプ` です。
- 読めた文字列の中に、どれか 1 つでも一致度 0.8 以上で現れれば合格です。失敗なら終了コード 1 です。
- Tesseract を日本語の設定で呼びます。読めない時は空の文字列として扱います。

### design_judge/judge.py

- 学習済みモデルも鍵も使わず、計算だけで採点します。
- 検査は四つです。文字のコントラスト、画面端からの余白、区画と地面の色差、色数の少なさです。
- 点数は 100 から各検査の減点を引いた値です。
- 合格の閾値は 90 です（`PASS_THRESHOLD`）。閾値未満は終了コード 1 です。
- 出力形式は `--format markdown` を指定します。ただし、この指定は先頭 15 行の範囲では確認できていません。実行前に `python3 tools/gui/design_judge/judge.py --help` で確かめてください。
- `--format markdown` の出力には、色差の近い組（先頭 20 組まで）が一覧されます。合否の判定は変わりません（組の数は上限に関係なく数えます）。

### vlm_judge.py

- 公開の視覚言語モデルを CPU で読み込み、観点ごとの「はい／いいえ」の答えから点数を組み立てます。APIキーは使いません。
- 採点の入口は `--image <画像>` と `--backend`（例: `stub`、`transformers`）です。モデルは `--model` で指定します。
- 平均点が閾値以上なら終了コード 0、未満や採点できない項目があれば 1 です。
- 任意の判定です。CI の合否ゲートには使いません。
