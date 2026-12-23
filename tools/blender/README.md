# tools/blender

City Builder の建物モデルを Blender の Python（bpy）で作り、libGDX 用の `.g3dj` に書き出すツール群です。

## 前提

- Python の実行環境は `bpy` モジュール（PyPI の Blender）です。`pip install bpy` で入れます。
- 動作確認に使ったのは bpy 5.3.1 です。
- 以下の `<blender-python>` は、bpy を入れた Python の実行パスに読み替えてください。

## スクリプト

| ファイル | 役割 |
| --- | --- |
| `build_buildings.py` | `build(kind)` で建物のオブジェクト群を作ります。kind は 5 種類（residential / commercial / industrial / office / school）です。マテリアルは `City_<kind>_<part>` の名前で作ります。 |
| `export_g3dj.py` | `export(objects, path)` で、オブジェクト群を libGDX の `.g3dj` に書き出します。 |
| `render_buildings_preview.py` | 建物の確認用プレビュー画像を CPU の Cycles で描きます。 |
| `render_hud_bar.py` | HUD のプレート画像を描きます。現在、ゲームでは使っていません。 |
| `test_build_buildings.py` | `build_buildings.py` の試験です。 |
| `test_export_g3dj.py` | `export_g3dj.py` の試験です。 |

## 使い方

プレビュー画像を作ります。

```
<blender-python> tools/blender/render_buildings_preview.py <out.png>
```

試験を実行します。試験も bpy の Python で実行します。

```
<blender-python> tools/blender/test_build_buildings.py
<blender-python> tools/blender/test_export_g3dj.py
```

## 出力先

生成したファイルは `tools/blender/out/` に書きます。このフォルダは `.gitignore` 済みで、コミットされません。

## 直近の変更

- **レンガの目地の色**: `build_buildings.py` の Brick Texture で、Mortar（目地）に基本色の 0.6 倍を入れます。従来は既定の黒だったため、壁が黒く見えていました。Color1 は基本色、Color2 は基本色の 0.9 倍です。
- **プレビューの解像度の指定**: `render_buildings_preview.py` は、環境変数 `BUILDINGS_W`（幅）と `BUILDINGS_H`（高さ）で描画の解像度を指定できます。既定は 1280×720 です。例: `BUILDINGS_W=1920 BUILDINGS_H=1080 <blender-python> tools/blender/render_buildings_preview.py <out.png>`
- **学校の玄関の扉**: `build_buildings.py` の学校（school）では、扉の奥行きを 0.1 m にします。扉の外側の面は玄関の張り出しの前面と同じ位置にし、張り出しの外へ出さないようにしました。
