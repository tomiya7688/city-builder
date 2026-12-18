package com.tomiya.citybuilder.ui

import com.badlogic.gdx.Input
import com.badlogic.gdx.utils.GdxNativesLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CameraInputControllerTest": "入力の変換（ドラッグ・ホイール・矢印キー）が CityCamera の操作として効くことを確かめる" }
}
*/
final class CameraInputControllerTest {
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
      "責務": { "rightDragRotatesYawAndPitch": "右ドラッグの最初の点は起点で、次の移動量から yaw と pitch が変わる" }
    }
    */
    @Test
    fun rightDragRotatesYawAndPitch() {
        val cam = CityCamera(800f, 600f)
        val controller = CameraInputController(cam)
        val yawBefore = cam.yawDeg
        val pitchBefore = cam.pitchDeg
        assertTrue(controller.touchDown(100, 100, 0, Input.Buttons.RIGHT))
        // 最初の点は起点なので、回転しない
        assertTrue(controller.touchDragged(100, 100, 0))
        assertEquals(yawBefore, cam.yawDeg, epsilon)
        assertEquals(pitchBefore, cam.pitchDeg, epsilon)
        // dx=10、dy=20 の移動で yaw は +2.5、pitch は +5
        assertTrue(controller.touchDragged(110, 120, 0))
        assertEquals(yawBefore + 10f * CameraInputController.ROTATE_DEG_PER_PIXEL, cam.yawDeg, epsilon)
        assertEquals(pitchBefore + 20f * CameraInputController.ROTATE_DEG_PER_PIXEL, cam.pitchDeg, epsilon)
    }

    /*
    {
      "責務": { "middleDragAlsoRotates": "中ボタンのドラッグも回転として扱われる" }
    }
    */
    @Test
    fun middleDragAlsoRotates() {
        val cam = CityCamera(800f, 600f)
        val controller = CameraInputController(cam)
        val yawBefore = cam.yawDeg
        assertTrue(controller.onDrag(0, 0, Input.Buttons.MIDDLE))
        assertTrue(controller.onDrag(40, 0, Input.Buttons.MIDDLE))
        assertEquals(yawBefore + 40f * CameraInputController.ROTATE_DEG_PER_PIXEL, cam.yawDeg, epsilon)
    }

    /*
    {
      "責務": { "leftDragIsNotHandled": "左ボタンのドラッグは false を返し、カメラを変えない" }
    }
    */
    @Test
    fun leftDragIsNotHandled() {
        val cam = CityCamera(800f, 600f)
        val controller = CameraInputController(cam)
        val yawBefore = cam.yawDeg
        val pitchBefore = cam.pitchDeg
        assertFalse(controller.touchDown(100, 100, 0, Input.Buttons.LEFT))
        assertFalse(controller.touchDragged(150, 160, 0))
        assertFalse(controller.onDrag(200, 200, Input.Buttons.LEFT))
        assertEquals(yawBefore, cam.yawDeg, epsilon)
        assertEquals(pitchBefore, cam.pitchDeg, epsilon)
    }

    /*
    {
      "責務": { "wheelZoomsDistance": "ホイールの上回転で距離が伸び、下回転で距離が縮む" }
    }
    */
    @Test
    fun wheelZoomsDistance() {
        val cam = CityCamera(800f, 600f)
        val controller = CameraInputController(cam)
        val before = cam.distance
        // 上回転（負）は縮小、距離は 1.1 倍になる
        assertTrue(controller.scrolled(0f, -1f))
        assertEquals(before * 1.1f, cam.distance, epsilon)
        // 下回転（正）は拡大、元の距離に戻る
        assertTrue(controller.onScroll(1))
        assertEquals(before, cam.distance, epsilon)
        // 目盛りが 0 なら扱わない
        assertFalse(controller.onScroll(0))
        assertEquals(before, cam.distance, epsilon)
    }

    /*
    {
      "責務": { "arrowKeysPanTarget": "矢印キーは 1 回の押下で注視点を 1.0 セル動かす" }
    }
    */
    @Test
    fun arrowKeysPanTarget() {
        val cam = CityCamera(800f, 600f)
        val controller = CameraInputController(cam)
        // 上は画面の奥（yaw 0 では -z）
        assertTrue(controller.keyDown(Input.Keys.UP))
        assertEquals(0f, cam.targetX, epsilon)
        assertEquals(-1f, cam.targetZ, epsilon)
        // 下は手前（+z）へ戻る
        assertTrue(controller.keyDown(Input.Keys.DOWN))
        assertEquals(0f, cam.targetZ, epsilon)
        // 右は +x、左は -x
        assertTrue(controller.onKey(Input.Keys.RIGHT))
        assertEquals(1f, cam.targetX, epsilon)
        assertTrue(controller.onKey(Input.Keys.LEFT))
        assertEquals(0f, cam.targetX, epsilon)
    }

    /*
    {
      "責務": { "unknownKeyIsNotHandled": "矢印以外のキーは false を返し、注視点を動かさない" }
    }
    */
    @Test
    fun unknownKeyIsNotHandled() {
        val cam = CityCamera(800f, 600f)
        val controller = CameraInputController(cam)
        assertFalse(controller.keyDown(Input.Keys.A))
        assertFalse(controller.onKey(Input.Keys.SPACE))
        assertEquals(0f, cam.targetX, epsilon)
        assertEquals(0f, cam.targetZ, epsilon)
    }
}
