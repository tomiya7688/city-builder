package com.tomiya.citybuilder.ui

import com.badlogic.gdx.utils.GdxNativesLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityCameraTest": "斜め俯瞰カメラの制限・操作の向き・見る向きが仕様どおりであることを確かめる" }
}
*/
final class CityCameraTest {
    /*
    {
      "責務": { "companion": "試験の前に、描画の数学（ネイティブ）を読み込む" }
    }
    */
    companion object {
        /*
        {
          "責務": { "loadNatives": "PerspectiveCamera が使う行列計算のネイティブライブラリを読み込む" },
          "補足": ["ネイティブが無い環境では読み込みに失敗し、試験は失敗する"]
        }
        */
        @JvmStatic
        @BeforeAll
        fun loadNatives() {
            GdxNativesLoader.load()
        }
    }

    private val epsilon = 1e-3f

    /*
    {
      "責務": { "pitchAndDistanceAreClamped": "見下ろす角と距離は、範囲の外なら範囲の端に収まる" }
    }
    */
    @Test
    fun pitchAndDistanceAreClamped() {
        val camera = CityCamera(800f, 600f)
        camera.rotate(0f, 1000f)
        assertEquals(85f, camera.pitchDeg, epsilon)
        camera.rotate(0f, -1000f)
        assertEquals(20f, camera.pitchDeg, epsilon)
        camera.zoom(0.0001f)
        assertEquals(8f, camera.distance, epsilon)
        camera.zoom(100000f)
        assertEquals(120f, camera.distance, epsilon)
    }

    /*
    {
      "責務": { "zoomScalesAndIgnoresNonPositive": "zoom は距離に倍率を掛け、0 以下の倍率は無視する" }
    }
    */
    @Test
    fun zoomScalesAndIgnoresNonPositive() {
        val camera = CityCamera(800f, 600f)
        val before = camera.distance
        camera.zoom(2f)
        assertEquals(before * 2f, camera.distance, epsilon)
        camera.zoom(0f)
        camera.zoom(-1f)
        assertEquals(before * 2f, camera.distance, epsilon)
    }

    /*
    {
      "責務": { "rotationWrapsAround360": "水平の回転は 0〜360 度に折り返す" }
    }
    */
    @Test
    fun rotationWrapsAround360() {
        val camera = CityCamera(800f, 600f)
        camera.rotate(370f, 0f)
        assertEquals(10f, camera.yawDeg, epsilon)
        camera.rotate(-20f, 0f)
        assertEquals(350f, camera.yawDeg, epsilon)
    }

    /*
    {
      "責務": { "cameraLooksDownAtTarget": "update 後、カメラは注視点より上にあり、注視点の方を向く" }
    }
    */
    @Test
    fun cameraLooksDownAtTarget() {
        val camera = CityCamera(800f, 600f)
        camera.pan(12f, -7f)
        camera.rotate(135f, 10f)
        camera.update()
        val cam = camera.camera
        assertTrue(cam.position.y > 0f, "カメラの高さは地面より上であること")
        val toTargetX = camera.targetX - cam.position.x
        val toTargetY = 0f - cam.position.y
        val toTargetZ = camera.targetZ - cam.position.z
        val dot = cam.direction.x * toTargetX + cam.direction.y * toTargetY + cam.direction.z * toTargetZ
        assertTrue(dot > 0f, "カメラの向きは注視点を向くこと（内積 $dot）")
    }

    /*
    {
      "責務": { "panRightMovesTargetAlongX": "yaw 0 のとき、dx は画面の右（x 方向）へ動き、dz は画面の奥（-z 方向）へ動く" }
    }
    */
    @Test
    fun panRightMovesTargetAlongX() {
        val camera = CityCamera(800f, 600f)
        camera.pan(5f, 0f)
        assertEquals(5f, camera.targetX, epsilon)
        assertEquals(0f, camera.targetZ, epsilon)
        camera.pan(0f, 3f)
        assertEquals(5f, camera.targetX, epsilon)
        assertEquals(-3f, camera.targetZ, epsilon)
    }

    /*
    {
      "責務": { "resizeUpdatesViewport": "resize は投影の縦横比に使う画面の大きさを更新する" }
    }
    */
    @Test
    fun resizeUpdatesViewport() {
        val camera = CityCamera(800f, 600f)
        camera.resize(1600f, 900f)
        assertEquals(1600f, camera.camera.viewportWidth, epsilon)
        assertEquals(900f, camera.camera.viewportHeight, epsilon)
    }

    // 盤面に合わせると注視点が中心になり、距離が盤面の大きさに比例することを確かめる
    @Test
    fun focusBoardCentersTargetAndScalesDistance() {
        val camera = CityCamera(800f, 600f)
        camera.focusBoard(10, 8)
        assertEquals(5f, camera.targetX, 1e-4f)
        assertEquals(4f, camera.targetZ, 1e-4f)
        assertEquals(8f, camera.distance, 1e-4f)
    }

    // 道路や区画の範囲に合わせると、注視点が範囲の中心になり、距離が範囲の大きさで決まることを確かめる
    @Test
    fun focusAreaCentersTargetOnContentRange() {
        val camera = CityCamera(800f, 600f)
        camera.focusArea(2, 1, 5, 3)
        // 列 2〜5 の中心は境界 2 と 6 の中点、行 1〜3 の中心は境界 1 と 4 の中点
        assertEquals(4f, camera.targetX, 1e-4f)
        assertEquals(2.5f, camera.targetZ, 1e-4f)
        // 範囲は列 4、行 3。長い辺 4 セル × 1.0 + 余白 4 = 8
        assertEquals(8f, camera.distance, 1e-4f)
    }
}
