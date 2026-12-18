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

/*
{
  "責務": { "Board3DRenderer": "3D の盤面の地面と建物の箱を、GPU のメッシュにして ModelBatch で描く" },
  "処理": [
    "BoardMeshData の頂点データ（位置・法線・色の 9 float）から、地面と箱の Mesh を作る",
    "盤面が変わったら、古いメッシュを解放して作り直す",
    "render で ModelBatch に地面と箱を渡して描く"
  ],
  "フィールド": {
    "groundColor": "地面の基準の色（0xRRGGBB）",
    "buildingColor": "建物の基準の色（0xRRGGBB）",
    "modelBatch": "描画に使う ModelBatch。dispose で解放する",
    "renderables": "描画対象（地面と建物の Mesh を指す Renderable）",
    "meshes": "GPU 上の Mesh。盤面が変わるたびに作り直し、dispose で解放する"
  },
  "副作用": "GPU のメッシュ（Mesh）と ModelBatch を作り、dispose で解放する。GL に触れるため、GL の無い環境では試験しない",
  "補足": [
    "頂点は GPU では RGBA の 10 float（ColorUnpacked）で渡す。BoardMeshData の 9 float に alpha=1 を足す",
    "盤面の変更が来るまで作り直さない。setBoard が呼ばれるたびに全体を作り直す"
  ]
}
*/
final class Board3DRenderer(
    private val groundColor: Int = DEFAULT_GROUND_COLOR,
    private val buildingColor: Int = DEFAULT_BUILDING_COLOR,
) {
    /*
    {
      "責務": { "companion": "色の既定値、GPU の頂点レイアウト、純粋な頂点データの組み立てをまとめる" }
    }
    */
    companion object {
        /** 地面の既定の色（0xRRGGBB）。 */
        const val DEFAULT_GROUND_COLOR = 0x6B8E5A

        /** 建物の既定の色（0xRRGGBB）。 */
        const val DEFAULT_BUILDING_COLOR = 0xB8B2A7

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
          "責務": { "buildMeshParts": "盤面の地面と建物の箱の頂点データを、描画用の部品の列にする（GL を使わない）" },
          "処理": [
            "先頭の要素は地面の頂点データ（cols×rows×6 頂点）",
            "続く要素は段数 1 以上のセルごとの箱の頂点データ（1 箱 18 頂点）",
            "段数が 0 以下のセルは箱を作らない"
          ],
          "引数": {
            "cols": "列数（0 以上）",
            "rows": "行数（0 以上）",
            "floorsAt": "セル (col, row) の段数を返す関数。0 以下なら箱を作らない",
            "groundColor": "地面の基準の色（0xRRGGBB）",
            "buildingColor": "建物の基準の色（0xRRGGBB）"
          },
          "戻り値": { "parts": "[0] が地面、[1] 以降が建物の箱。各要素は 9 float 単位の頂点データ" },
          "副作用": {},
          "エラー": {
            "IllegalArgumentException": "cols または rows が負、または色が範囲外（BoardMeshData が投げる）"
          }
        }
        */
        internal fun buildMeshParts(
            cols: Int,
            rows: Int,
            floorsAt: (Int, Int) -> Int,
            groundColor: Int,
            buildingColor: Int,
        ): List<FloatArray> {
            val parts = mutableListOf<FloatArray>()
            parts.add(BoardMeshData.buildGround(cols, rows, groundColor))
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    val floors = floorsAt(col, row)
                    // 段数 0 以下のセルは建物がないので、箱を作らない
                    if (floors <= 0) continue
                    parts.add(BoardMeshData.buildBox(col, row, floors, buildingColor))
                }
            }
            return parts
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
      "責務": { "setBoard": "盤面の大きさと段数が変わったので、地面と建物のメッシュを作り直す" },
      "処理": [
        "古いメッシュを解放する",
        "buildMeshParts で頂点データを作り、地面と建物（箱をまとめたもの）をそれぞれ Mesh にする",
        "頂点が 0 件の部品は作らない"
      ],
      "引数": {
        "cols": "列数（0 以上）",
        "rows": "行数（0 以上）",
        "floorsAt": "セル (col, row) の段数を返す関数。0 以下なら建物を置かない"
      },
      "副作用": "古い Mesh を解放し、新しい Mesh と Renderable を作る",
      "エラー": {
        "IllegalArgumentException": "cols または rows が負（buildMeshParts から伝わる）"
      }
    }
    */
    fun setBoard(cols: Int, rows: Int, floorsAt: (Int, Int) -> Int) {
        releaseMeshes()
        val parts = buildMeshParts(cols, rows, floorsAt, groundColor, buildingColor)
        addPart("ground", parts[0])
        // 建物は箱を 1 つの配列にまとめ、1 つの Mesh にする（描画の呼び出しを減らす）
        addPart("buildings", concat(parts.drop(1)))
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
