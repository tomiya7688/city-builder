package com.tomiya.citybuilder.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Camera
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.Renderable
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute
import com.tomiya.citybuilder.process.BuildingState
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "Board3DRenderer": "3D の盤面の地面・道路や敷地の板・建物の箱を、GPU のメッシュにして ModelBatch で描く" },
  "処理": [
    "BoardMeshData の頂点データ（位置・法線・色の 9 float）から、地面・板・箱の Mesh を作る",
    "盤面が変わったら、古いメッシュを解放して作り直す（setBoard の時だけ）",
    "render で ModelBatch に地面・板・建物を渡して描く"
  ],
  "フィールド": {
    "groundColor": "地面の基準の色（0xRRGGBB）",
    "modelBatch": "描画に使う ModelBatch。dispose で解放する",
    "renderables": "描画対象（地面・板・建物の Mesh を指す Renderable）",
    "meshes": "GPU 上の Mesh。盤面が変わるたびに作り直し、dispose で解放する"
  },
  "副作用": "GPU のメッシュ（Mesh）と ModelBatch を作り、dispose で解放する。GL に触れるため、GL の無い環境では試験しない",
  "補足": [
    "頂点は GPU では RGBA の 10 float（ColorUnpacked）で渡す。BoardMeshData の 9 float に alpha=1 を足す",
    "盤面の変更が来るまで作り直さない。setBoard が呼ばれるたびに全体を作り直す",
    "板と建物の色は、呼び出し側が渡す関数で決める（板が無いセルは 0 を返す）"
  ]
}
*/
final class Board3DRenderer(
    private val groundColor: Int = DEFAULT_GROUND_COLOR,
) {
    /*
    {
      "責務": { "companion": "色の既定値、GPU の頂点レイアウト、純粋な頂点データの組み立てをまとめる" }
    }
    */
    companion object {
        /** 地面の既定の色（0xRRGGBB）。 */
        // 2D の地面の色（CityBoardRenderer.GROUND）と同じ暗い色。用途の色の板が見えるように、地面は暗くする
        const val DEFAULT_GROUND_COLOR = 0x1A1F1A

        /** 3D の板の道路の色（0xRRGGBB）。2D の道路（灰色）より明るくし、用途の色と輝度を離す。 */
        internal const val ROAD_COLOR_3D = 0x939393

        /*
        {
          "責務": { "zoneColor3D": "用途の板の色（0xRRGGBB）を 3D 用の表から返す。2D の色とは別に持つ" },
          "処理": [
            "用途ごとに、3D 専用の色を返す（未定は暗い灰茶）",
            "各色の輝度（0.299R + 0.587G + 0.114B）を、地面の輝度（約 29）から 12 以上離し、隣り合う用途の輝度も互いに 8 より大きく離す"
          ],
          "引数": { "zone": "用途（未定は null）" },
          "戻り値": { "color": "板の色（0xRRGGBB）" },
          "副作用": {},
          "補足": [
            "方式: 3D だけ色の表を別に持つ。CityBoardRenderer.zoneColor（2D の色）は変えない",
            "2D の色は輝度が近い組（住宅と商業など）があり、3D で隣接すると区画の境が見えにくいので、3D では輝度を段階ごとに離す"
          ]
        }
        */
        internal fun zoneColor3D(zone: ZoneUse?): Int = when (zone) {
            ZoneUse.RESIDENTIAL -> 0x275A31
            ZoneUse.COMMERCIAL -> 0x2D68B5
            ZoneUse.INDUSTRIAL -> 0xC8782A
            ZoneUse.OFFICE -> 0x5F4389
            ZoneUse.SCHOOL -> 0xF2D24B
            null -> 0x3F3830
        }

        /*
        {
          "責務": { "buildingColor3D": "建物の箱の色（0xRRGGBB）を 3D 用の表から返す。2D の状態の色とは別に持つ" },
          "処理": [
            "状態ごとに、3D 専用の色を返す",
            "各色の輝度を、用途の板の輝度と 12 以上離し、隣り合う色の輝度も互いに 8 より大きく離す（区画と建物の境を見分けるため）"
          ],
          "引数": { "state": "建物の状態" },
          "戻り値": { "color": "建物の色（0xRRGGBB）" },
          "副作用": {},
          "補足": [
            "方式: 3D だけ色の表を別に持つ。CityBoardRenderer.stateColor（2D の色）は変えない",
            "2D の状態の色は輝度が区画の色に近く、3D で建物が区画に重なると境が消えるので、3D では輝度を段階ごとに離す"
          ]
        }
        */
        internal fun buildingColor3D(state: BuildingState): Int = when (state) {
            BuildingState.ABANDONED -> 0x4E1F1F
            BuildingState.DEMOLISHING -> 0xB84E44
            BuildingState.VACANT -> 0x7A7A7A
            BuildingState.RENOVATING -> 0x46C8C8
            BuildingState.UNDER_CONSTRUCTION -> 0xD9B43A
            BuildingState.OPERATING -> 0xF6F1E0
        }

        /** 板が無いセルを表す色の値。tileColorAt がこの値を返したセルには板を作らない。 */
        internal const val NO_TILE = 0

        /** GPU に渡す 1 頂点の float 個数（位置 3・法線 3・色 RGBA 4）。 */
        internal const val GPU_FLOATS_PER_VERTEX = 10

        /** GPU の頂点レイアウト。色は ColorUnpacked（RGBA の float）を使う。 */
        private val ATTRIBUTES = VertexAttributes(
            VertexAttribute.Position(),
            VertexAttribute.Normal(),
            VertexAttribute.ColorUnpacked(),
        )

        /*
        {
          "責務": { "buildTiles": "盤面の全セルの板（道路・敷地）を、一つの頂点データにまとめる（GL を使わない）" },
          "処理": [
            "セルごとに tileColorAt の色を求める",
            "色が 0 のセルは板を作らない",
            "残りのセルの板（1 枚 6 頂点）を前から順に連結する"
          ],
          "引数": {
            "cols": "列数（0 以上）",
            "rows": "行数（0 以上）",
            "tileColorAt": "セル (col, row) の板の色（0xRRGGBB）を返す関数。板が無いセルは 0 を返す"
          },
          "戻り値": { "vertices": "板の頂点データを連結した配列（板が無ければ空）" },
          "副作用": {},
          "エラー": {
            "IllegalArgumentException": "cols または rows が負、または色が範囲外（BoardMeshData が投げる）"
          }
        }
        */
        internal fun buildTiles(cols: Int, rows: Int, tileColorAt: (Int, Int) -> Int): FloatArray {
            require(cols >= 0) { "列数は 0 以上である必要があります: $cols" }
            require(rows >= 0) { "行数は 0 以上である必要があります: $rows" }
            val parts = mutableListOf<FloatArray>()
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    val color = tileColorAt(col, row)
                    // 色が 0 のセルは板が無いので、板を作らない
                    if (color == NO_TILE) continue
                    parts.add(BoardMeshData.buildTile(col, row, color))
                }
            }
            return concat(parts)
        }

        /*
        {
          "責務": { "buildBuildings": "段数 1 以上のセルの箱を、一つの頂点データにまとめる（GL を使わない）" },
          "処理": [
            "セルごとに段数を求め、0 以下のセルは箱を作らない",
            "段数 1 以上のセルは buildingColorAt の色で箱（1 箱 18 頂点）を作る",
            "箱を前から順に連結する"
          ],
          "引数": {
            "cols": "列数（0 以上）",
            "rows": "行数（0 以上）",
            "floorsAt": "セル (col, row) の段数を返す関数。0 以下なら箱を作らない",
            "buildingColorAt": "セル (col, row) の建物の色（0xRRGGBB）を返す関数"
          },
          "戻り値": { "vertices": "箱の頂点データを連結した配列（箱が無ければ空）" },
          "副作用": {},
          "エラー": {
            "IllegalArgumentException": "cols または rows が負、または色が範囲外（BoardMeshData が投げる）"
          }
        }
        */
        internal fun buildBuildings(
            cols: Int,
            rows: Int,
            floorsAt: (Int, Int) -> Int,
            buildingColorAt: (Int, Int) -> Int,
        ): FloatArray {
            require(cols >= 0) { "列数は 0 以上である必要があります: $cols" }
            require(rows >= 0) { "行数は 0 以上である必要があります: $rows" }
            val parts = mutableListOf<FloatArray>()
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    val floors = floorsAt(col, row)
                    // 段数 0 以下のセルは建物がないので、箱を作らない
                    if (floors <= 0) continue
                    parts.add(BoardMeshData.buildBox(col, row, floors, buildingColorAt(col, row)))
                }
            }
            return concat(parts)
        }

        /*
        {
          "責務": { "toGpuVertices": "9 float の頂点データを、GPU 用の RGBA 10 float の頂点データに変える" },
          "処理": [
            "位置 3 と法線 3 はそのまま写す",
            "色の r・g・b の後ろに alpha = 1 を足す"
          ],
          "引数": { "data": "9 float 単位の頂点データ（位置・法線・r・g・b）" },
          "戻り値": { "gpu": "10 float 単位の頂点データ（位置・法線・r・g・b・a）" },
          "副作用": {},
          "エラー": {
            "IllegalArgumentException": "data の長さが 9 の倍数でない"
          }
        }
        */
        internal fun toGpuVertices(data: FloatArray): FloatArray {
            require(data.size % BoardMeshData.FLOATS_PER_VERTEX == 0) {
                "頂点データの長さは 9 の倍数である必要があります: ${data.size}"
            }
            val vertexCount = data.size / BoardMeshData.FLOATS_PER_VERTEX
            val out = FloatArray(vertexCount * GPU_FLOATS_PER_VERTEX)
            var src = 0
            var dst = 0
            for (v in 0 until vertexCount) {
                // 位置・法線（6 個）を写す
                for (i in 0 until 6) out[dst++] = data[src++]
                // 色（3 個）を写し、alpha を足す
                for (i in 0 until 3) out[dst++] = data[src++]
                out[dst++] = 1f
            }
            return out
        }

        /*
        {
          "責務": { "concat": "複数の頂点データを一つの配列にまとめる" },
          "引数": { "parts": "連結する頂点データの列" },
          "戻り値": { "joined": "全部を前から順に並べた配列" },
          "副作用": {}
        }
        */
        internal fun concat(parts: List<FloatArray>): FloatArray {
            val total = parts.sumOf { it.size }
            val joined = FloatArray(total)
            var pos = 0
            for (part in parts) {
                part.copyInto(joined, pos)
                pos += part.size
            }
            return joined
        }
    }

    /*
    {
      "責務": { "modelBatch": "地面と建物を描く ModelBatch。dispose で解放する" }
    }
    */
    private val modelBatch = ModelBatch()

    /*
    {
      "責務": { "renderables": "描画対象の Renderable（地面と建物の 2 件まで）" },
      "補足": ["setBoard で作り直す。空なら何も描かない"]
    }
    */
    private val renderables = mutableListOf<Renderable>()

    /*
    {
      "責務": { "meshes": "GPU 上の Mesh。作り直す前と dispose の時に解放する" }
    }
    */
    private val meshes = mutableListOf<Mesh>()

    /*
    {
      "責務": { "setBoard": "盤面の大きさ・段数・色が変わったので、地面・板・建物のメッシュを作り直す" },
      "処理": [
        "古いメッシュを解放する",
        "地面（cols×rows の四角形）を一つの Mesh にする",
        "板（色が 0 のセルは無し）を一つの Mesh にする",
        "建物（段数 0 のセルは無し）を一つの Mesh にする",
        "頂点が 0 件の部品は作らない"
      ],
      "引数": {
        "cols": "列数（0 以上）",
        "rows": "行数（0 以上）",
        "floorsAt": "セル (col, row) の段数を返す関数。0 以下なら建物を置かない",
        "tileColorAt": "セル (col, row) の板の色（0xRRGGBB）を返す関数。板が無いセルは 0 を返す",
        "buildingColorAt": "セル (col, row) の建物の色（0xRRGGBB）を返す関数"
      },
      "副作用": "古い Mesh を解放し、新しい Mesh と Renderable を作る",
      "エラー": {
        "IllegalArgumentException": "cols または rows が負、または色が範囲外（頂点データを作る関数が投げる）"
      }
    }
    */
    fun setBoard(
        cols: Int,
        rows: Int,
        floorsAt: (Int, Int) -> Int,
        tileColorAt: (Int, Int) -> Int,
        buildingColorAt: (Int, Int) -> Int,
    ) {
        releaseMeshes()
        addPart("ground", BoardMeshData.buildGround(cols, rows, groundColor))
        addPart("tiles", buildTiles(cols, rows, tileColorAt))
        addPart("buildings", buildBuildings(cols, rows, floorsAt, buildingColorAt))
    }

    /*
    {
      "責務": { "render": "地面と建物を ModelBatch で描く" },
      "処理": [
        "深度テストを有効にする（3D の前後関係のため）",
        "ModelBatch.begin(camera) で描き始め、各 Renderable を描き、end で終える"
      ],
      "引数": { "camera": "描画に使うカメラ（CityCamera.camera など）" },
      "副作用": "GL の深度テストを有効にし、フレームバッファへ描く"
    }
    */
    fun render(camera: Camera) {
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        modelBatch.begin(camera)
        for (renderable in renderables) {
            modelBatch.render(renderable)
        }
        modelBatch.end()
    }

    /*
    {
      "責務": { "dispose": "GPU の Mesh と ModelBatch を解放する" },
      "副作用": "Mesh と ModelBatch を解放する。解放後に render を呼んではならない"
    }
    */
    fun dispose() {
        releaseMeshes()
        modelBatch.dispose()
    }

    /*
    {
      "責務": { "addPart": "頂点データを一つの Mesh と Renderable にして登録する" },
      "処理": [
        "頂点が無ければ何もしない",
        "RGBA の頂点データを Mesh に書き込む",
        "Mesh 全体を TRIANGLES で描く Renderable を作る"
      ],
      "引数": {
        "id": "部品の名前（デバッグ用）",
        "data": "9 float 単位の頂点データ"
      },
      "副作用": "meshes と renderables に追加する"
    }
    */
    private fun addPart(id: String, data: FloatArray) {
        if (data.isEmpty()) return
        val vertexCount = data.size / BoardMeshData.FLOATS_PER_VERTEX
        val mesh = Mesh(true, vertexCount, 0, ATTRIBUTES)
        mesh.setVertices(toGpuVertices(data))
        meshes.add(mesh)

        val renderable = Renderable()
        renderable.meshPart.set(id, mesh, 0, vertexCount, GL20.GL_TRIANGLES)
        // 素材ごとの「後ろ向きの面を捨てる」設定を外す（地面は上から見る向きで作るため、捨てると消える）
        renderable.material = Material(IntAttribute.createCullFace(GL20.GL_NONE))
        renderables.add(renderable)
    }

    /*
    {
      "責務": { "releaseMeshes": "登録済みの Mesh を解放し、描画対象を空にする" },
      "副作用": "meshes を解放して空にし、renderables も空にする"
    }
    */
    private fun releaseMeshes() {
        for (mesh in meshes) {
            mesh.dispose()
        }
        meshes.clear()
        renderables.clear()
    }
}
