package com.tomiya.citybuilder.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Graphics
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.GdxNativesLoader
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy

/*
{
  "責務": { "BoardPickingTest": "画面の点から地面のセルを正しく求め、盤面の外や空の方向は null になることを確かめる" },
  "補足": [
    "PerspectiveCamera は Gdx.graphics の画面の大きさを使うため、テストでは 800×600 の偽の Graphics を入れる",
    "各試験の後で元の Gdx.graphics に戻す"
  ]
}
*/
final class BoardPickingTest {
    /*
    {
      "責務": { "companion": "試験で使う定数と、試験の前のネイティブ読み込みを持つ" }
    }
    */
    companion object {
        // 試験で使う画面の大きさと視野角
        const val SCREEN_WIDTH = 800
        const val SCREEN_HEIGHT = 600
        const val FIELD_OF_VIEW = 67f

        /*
        {
          "責務": { "loadNatives": "PerspectiveCamera の投影に使う行列計算のネイティブライブラリを読み込む" },
          "補足": ["ネイティブが無い環境では読み込みに失敗し、試験は失敗する（CityCameraTest と同じ方式）"]
        }
        */
        @JvmStatic
        @BeforeAll
        fun loadNatives() {
            GdxNativesLoader.load()
        }
    }

    private var previousGraphics: Graphics? = null

    /*
    {
      "責務": { "installFakeGraphics": "テスト用に画面の大きさ 800×600 を返す Graphics を Gdx に入れる" },
      "処理": ["元の Graphics を退避し、getWidth と getHeight だけ値を返す偽物を入れる"],
      "副作用": "Gdx.graphics を書き換える（後で restoreGraphics で戻す）"
    }
    */
    @BeforeEach
    fun installFakeGraphics() {
        previousGraphics = Gdx.graphics
        Gdx.graphics = Proxy.newProxyInstance(
            Graphics::class.java.classLoader,
            arrayOf(Graphics::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getWidth" -> SCREEN_WIDTH
                "getHeight" -> SCREEN_HEIGHT
                else -> null
            }
        } as Graphics
    }

    /*
    {
      "責務": { "restoreGraphics": "installFakeGraphics で退避した Graphics を戻す" },
      "副作用": "Gdx.graphics を元の値に戻す"
    }
    */
    @AfterEach
    fun restoreGraphics() {
        Gdx.graphics = previousGraphics
    }

    /*
    {
      "責務": { "lookingCamera": "位置・注視点・上方向を指定したカメラを作り、行列を更新する" },
      "引数": {
        "position": "カメラの位置",
        "target": "注視点",
        "up": "上方向"
      },
      "戻り値": { "PerspectiveCamera": "行列を更新済みのカメラ" },
      "補足": ["視線と上方向が平行だと行列が壊れるため、呼び出し側で上方向を選ぶ"]
    }
    */
    private fun lookingCamera(position: Vector3, target: Vector3, up: Vector3): PerspectiveCamera {
        val camera = PerspectiveCamera(FIELD_OF_VIEW, SCREEN_WIDTH.toFloat(), SCREEN_HEIGHT.toFloat())
        camera.position.set(position)
        camera.up.set(up)
        camera.lookAt(target)
        camera.update()
        return camera
    }

    /*
    {
      "責務": { "centerPointOfTargetOnScreen": "注視点を画面へ投影し、その画面上の整数の点を返す" },
      "引数": { "camera": "投影に使うカメラ", "target": "画面へ投影する地面上の点" },
      "戻り値": { "Pair": "画面の (x, y)（整数）" }
    }
    */
    private fun screenPointOf(camera: PerspectiveCamera, target: Vector3): Pair<Int, Int> {
        val projected = camera.project(Vector3(target))
        return Pair(projected.x.toInt(), projected.y.toInt())
    }

    /*
    {
      "責務": { "centerOfViewHitsBoard": "注視点の画面位置が、盤面の中のセルを返す" },
      "処理": ["注視点を画面へ投影し、その点の cellAt が盤面内の (4〜5, 4〜5) を返すことを確かめる"],
      "補足": ["注視点（5, 0, 5）はセルの境目のため、丸めで隣のセルになっても盤面の中なら正しい"]
    }
    */
    @Test
    fun centerOfViewHitsBoard() {
        val camera = lookingCamera(Vector3(5f, 10f, 5f), Vector3(5f, 0f, 5f), Vector3(0f, 0f, -1f))
        val (x, y) = screenPointOf(camera, Vector3(5f, 0f, 5f))
        val cell = BoardPicking.cellAt(camera, x, y, 10, 10)
        assertNotNull(cell)
        assertTrue(cell!!.first in 4..5 && cell.second in 4..5, "注視点のセルが (5, 5) 付近ではない: $cell")
    }

    /*
    {
      "責務": { "cornerOutsideSmallBoardIsNull": "1×1 の盤面から遠い画面の隅は null" },
      "処理": ["cols=1, rows=1 の盤面に対して、画面の左上の隅の点を調べる"]
    }
    */
    @Test
    fun cornerOutsideSmallBoardIsNull() {
        val camera = lookingCamera(Vector3(5f, 10f, 5f), Vector3(5f, 0f, 5f), Vector3(0f, 0f, -1f))
        assertNull(BoardPicking.cellAt(camera, 0, 0, 1, 1))
    }

    /*
    {
      "責務": { "straightDownViewReturnsKnownCell": "真上から見下ろすと、注視点の既知のセルを返す" },
      "処理": [
        "カメラを (1.5, 10, 1.5) から (1.5, 0, 1.5) へ見下ろさせる（上方向は -z）",
        "注視点の画面位置が、セル (1, 1) を返すことを確かめる"
      ]
    }
    */
    @Test
    fun straightDownViewReturnsKnownCell() {
        val camera = lookingCamera(Vector3(1.5f, 10f, 1.5f), Vector3(1.5f, 0f, 1.5f), Vector3(0f, 0f, -1f))
        val (x, y) = screenPointOf(camera, Vector3(1.5f, 0f, 1.5f))
        assertEquals(Pair(1, 1), BoardPicking.cellAt(camera, x, y, 3, 3))
    }

    /*
    {
      "責務": { "skyRayIsNull": "空を向いた光線は地面と交わらず null" },
      "処理": ["上を向いたカメラの画面中央の点を調べる"]
    }
    */
    @Test
    fun skyRayIsNull() {
        val camera = lookingCamera(Vector3(5f, 1f, 5f), Vector3(5f, 2f, 4f), Vector3(0f, 1f, 0f))
        assertNull(BoardPicking.cellAt(camera, SCREEN_WIDTH / 2, SCREEN_HEIGHT / 2, 10, 10))
    }

    /*
    {
      "責務": { "horizontalRayIsNull": "地面と平行な光線は null" },
      "処理": ["水平に見るカメラの画面中央の点を調べる（方向の y が 0）"]
    }
    */
    @Test
    fun horizontalRayIsNull() {
        val camera = lookingCamera(Vector3(5f, 1f, 5f), Vector3(5f, 1f, 0f), Vector3(0f, 1f, 0f))
        assertNull(BoardPicking.cellAt(camera, SCREEN_WIDTH / 2, SCREEN_HEIGHT / 2, 10, 10))
    }

}
