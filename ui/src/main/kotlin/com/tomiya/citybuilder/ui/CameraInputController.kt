package com.tomiya.citybuilder.ui

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputProcessor
import kotlin.math.pow
import kotlin.math.roundToInt

/*
{
  "責務": { "CameraInputController": "画面の入力（右・中ボタンのドラッグ、ホイール、矢印キー）を CityCamera の回転・ズーム・平行移動に変換する" },
  "処理": [
    "右または中ボタンのドラッグの最初の点を起点にし、以降の移動量で yaw と pitch を変える",
    "ホイールの 1 目盛りごとに距離を 1.1 倍、または 1/1.1 倍にする",
    "矢印キーの 1 回の押下で注視点を 1.0 セル動かす",
    "扱わない入力（左ボタンなど）は何もせず false を返す"
  ],
  "フィールド": {
    "cityCamera": "操作を受けるカメラ（参照のみ。この部品は所有しない）",
    "activeButton": "touchDown で記録した、今のドラッグのボタン。ドラッグ中でなければ NO_BUTTON",
    "lastX": "前回のドラッグ位置の x（画面ピクセル）。起点が無ければ null",
    "lastY": "前回のドラッグ位置の y（画面ピクセル）。起点が無ければ null"
  },
  "副作用": "CityCamera の yaw・pitch・distance・注視点を書き換える。camera は CityCamera.update を呼ぶまで変わらない",
  "補足": [
    "画面の y は下向きが正。下へドラッグすると見下ろす角が増える（より真上から見る）",
    "ホイールの上回転は縮小（距離が伸びる）、下回転は拡大（距離が縮む）。CityCamera.zoom は factor が 1 より小さいと近づく",
    "矢印キーは画面に対して固定の向き。上は画面の奥（dz が +1）、下は手前（dz が -1）、左は -x、右は +x",
    "update は呼ばない。呼び出し側が CityCamera.update を呼ぶ"
  ]
}
*/
final class CameraInputController(private val cityCamera: CityCamera) : InputProcessor {
    /*
    {
      "責務": { "companion": "入力の感度・ボタン・キーの対応を一か所にまとめる" }
    }
    */
    companion object {
        // ドラッグの 1 ピクセルあたりの回転角（度）
        const val ROTATE_DEG_PER_PIXEL = 0.25f
        // ホイール 1 目盛りあたりの距離の倍率
        const val ZOOM_FACTOR_PER_NOTCH = 1.1f
        // 矢印キー 1 回の押下で動かすセル数
        const val PAN_CELLS_PER_KEY = 1.0f
        // ドラッグ中でないことを表す値
        const val NO_BUTTON = -1
    }

    // 今のドラッグで使うボタン（touchDown で記録する）
    private var activeButton: Int = NO_BUTTON

    // 前回のドラッグ位置。起点が決まるまでは null
    private var lastX: Int? = null
    private var lastY: Int? = null

    /*
    {
      "責務": { "touchDown": "ドラッグのボタンを記録し、新しいドラッグの起点を待つ状態にする" },
      "処理": [
        "回転に使うボタン（右・中）でなければ、ドラッグを無効にして false を返す",
        "回転に使うボタンなら、ボタンを記録し前回位置を消して true を返す"
      ],
      "引数": {
        "screenX": "押した画面の x（ピクセル）。起点には使わない",
        "screenY": "押した画面の y（ピクセル）。起点には使わない",
        "pointer": "指やポインタの番号。使わない",
        "button": "押したボタン（Input.Buttons の値）"
      },
      "戻り値": { "handled": "回転に使うボタンなら true、それ以外は false" },
      "副作用": "activeButton と lastX・lastY を書き換える"
    }
    */
    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        // 右・中以外のボタンはこの部品では扱わない
        if (!isRotateButton(button)) {
            activeButton = NO_BUTTON
            clearLastPoint()
            return false
        }
        activeButton = button
        clearLastPoint()
        return true
    }

    /*
    {
      "責務": { "touchDragged": "touchDown で記録したボタンのドラッグとして onDrag に渡す" },
      "引数": {
        "screenX": "今の画面の x（ピクセル）",
        "screenY": "今の画面の y（ピクセル）",
        "pointer": "指やポインタの番号。使わない"
      },
      "戻り値": { "handled": "onDrag の戻り値" },
      "副作用": "onDrag の副作用に従う"
    }
    */
    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        return onDrag(screenX, screenY, activeButton)
    }

    /*
    {
      "責務": { "touchUp": "押していたボタンを離したら、ドラッグの状態を消す" },
      "引数": {
        "screenX": "離した画面の x（ピクセル）。使わない",
        "screenY": "離した画面の y（ピクセル）。使わない",
        "pointer": "指やポインタの番号。使わない",
        "button": "離したボタン"
      },
      "戻り値": { "handled": "今のドラッグを終えたなら true、それ以外は false" },
      "副作用": "activeButton と lastX・lastY を消す"
    }
    */
    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val ended = button == activeButton
        if (ended) {
            activeButton = NO_BUTTON
        }
        clearLastPoint()
        return ended
    }

    /*
    {
      "責務": { "onDrag": "右・中ボタンのドラッグの移動量で、カメラの yaw と pitch を変える" },
      "処理": [
        "回転に使うボタンでなければ、前回位置を消して false を返す",
        "前回位置が無ければ、この点を起点として記録し true を返す（回転はしない）",
        "前回位置からの移動量に ROTATE_DEG_PER_PIXEL を掛け、rotate で反映する",
        "今の点を前回位置として記録し、true を返す"
      ],
      "引数": {
        "screenX": "今の画面の x（ピクセル）",
        "screenY": "今の画面の y（ピクセル）",
        "button": "ドラッグしているボタン（Input.Buttons の値）"
      },
      "戻り値": { "handled": "処理したら true、扱わない入力は false" },
      "副作用": "CityCamera の yaw・pitch を書き換え、lastX・lastY を更新する",
      "補足": ["横の移動量が yaw、縦の移動量が pitch。下へ動かすと pitch が増える"]
    }
    */
    fun onDrag(screenX: Int, screenY: Int, button: Int): Boolean {
        // 回転に使わないボタンのドラッグは、前回位置を消して扱わない
        if (!isRotateButton(button)) {
            clearLastPoint()
            return false
        }
        val previousX = lastX
        val previousY = lastY
        lastX = screenX
        lastY = screenY
        // 起点の点は記録するだけで、回転はしない
        if (previousX == null || previousY == null) {
            return true
        }
        val dxPixels = screenX - previousX
        val dyPixels = screenY - previousY
        cityCamera.rotate(dxPixels * ROTATE_DEG_PER_PIXEL, dyPixels * ROTATE_DEG_PER_PIXEL)
        return true
    }

    /*
    {
      "責務": { "scrolled": "ホイールの回転を onScroll に渡す" },
      "引数": {
        "amountX": "横方向のスクロール量。使わない",
        "amountY": "縦方向のスクロール量。正は下回転、負は上回転"
      },
      "戻り値": { "handled": "onScroll の戻り値" },
      "副作用": "onScroll の副作用に従う"
    }
    */
    override fun scrolled(amountX: Float, amountY: Float): Boolean {
        return onScroll(amountY.roundToInt())
    }

    /*
    {
      "責務": { "onScroll": "ホイールの目盛りを距離の倍率に変えて、zoom で反映する" },
      "処理": [
        "目盛りが 0 なら何もせず false を返す",
        "倍率を 1.1 の -amountY 乗にする（上回転は 1.1 倍で遠ざかり、下回転は 1/1.1 倍で近づく）",
        "CityCamera.zoom に倍率を渡し、true を返す"
      ],
      "引数": { "amountY": "縦のスクロール目盛り。正は下回転（拡大）、負は上回転（縮小）" },
      "戻り値": { "handled": "処理したら true、目盛りが 0 なら false" },
      "副作用": "CityCamera の distance を書き換える"
    }
    */
    fun onScroll(amountY: Int): Boolean {
        if (amountY == 0) {
            return false
        }
        // CityCamera.zoom は 1 より大きいと遠ざかるので、上回転（負）で 1.1 倍になる
        val factor = ZOOM_FACTOR_PER_NOTCH.pow(-amountY.toFloat())
        cityCamera.zoom(factor)
        return true
    }

    /*
    {
      "責務": { "keyDown": "押されたキーを onKey に渡す" },
      "引数": { "keycode": "押されたキー（Input.Keys の値）" },
      "戻り値": { "handled": "onKey の戻り値" },
      "副作用": "onKey の副作用に従う"
    }
    */
    override fun keyDown(keycode: Int): Boolean {
        return onKey(keycode)
    }

    /*
    {
      "責務": { "touchCancelled": "ポインタの取り消しは、ドラッグの状態を消して扱わない" },
      "引数": {
        "screenX": "画面の x。使わない",
        "screenY": "画面の y。使わない",
        "pointer": "ポインタの番号。使わない",
        "button": "取り消されたボタン"
      },
      "戻り値": { "handled": "常に false" },
      "副作用": "activeButton と lastX・lastY を消す"
    }
    */
    override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        activeButton = NO_BUTTON
        clearLastPoint()
        return false
    }

    /*
    {
      "責務": { "keyUp": "キーを離した入力は扱わない" },
      "引数": { "keycode": "離したキー。使わない" },
      "戻り値": { "handled": "常に false" }
    }
    */
    override fun keyUp(keycode: Int): Boolean {
        return false
    }

    /*
    {
      "責務": { "keyTyped": "文字入力は扱わない" },
      "引数": { "character": "入力された文字。使わない" },
      "戻り値": { "handled": "常に false" }
    }
    */
    override fun keyTyped(character: Char): Boolean {
        return false
    }

    /*
    {
      "責務": { "mouseMoved": "ボタンを押していない移動は扱わない" },
      "引数": {
        "screenX": "画面の x。使わない",
        "screenY": "画面の y。使わない"
      },
      "戻り値": { "handled": "常に false" }
    }
    */
    override fun mouseMoved(screenX: Int, screenY: Int): Boolean {
        return false
    }

    /*
    {
      "責務": { "onKey": "矢印キーの押下を、画面に固定した向きの注視点の移動に変える" },
      "処理": [
        "上なら画面の奥（dz が +1）、下なら手前（dz が -1）へ PAN_CELLS_PER_KEY 動かす",
        "左は -x、右は +x へ PAN_CELLS_PER_KEY 動かす",
        "矢印以外のキーは何もせず false を返す"
      ],
      "引数": { "keycode": "押されたキー（Input.Keys の値）" },
      "戻り値": { "handled": "矢印キーなら true、それ以外は false" },
      "副作用": "CityCamera の注視点（targetX・targetZ）を書き換える"
    }
    */
    fun onKey(keycode: Int): Boolean {
        val step = PAN_CELLS_PER_KEY
        when (keycode) {
            Input.Keys.UP -> cityCamera.pan(0f, step)
            Input.Keys.DOWN -> cityCamera.pan(0f, -step)
            Input.Keys.LEFT -> cityCamera.pan(-step, 0f)
            Input.Keys.RIGHT -> cityCamera.pan(step, 0f)
            else -> return false
        }
        return true
    }

    /*
    {
      "責務": { "isRotateButton": "ボタンが回転に使うもの（右・中）か判定する" },
      "引数": { "button": "判定するボタン（Input.Buttons の値）" },
      "戻り値": { "result": "右または中なら true" }
    }
    */
    private fun isRotateButton(button: Int): Boolean {
        return button == Input.Buttons.RIGHT || button == Input.Buttons.MIDDLE
    }

    /*
    {
      "責務": { "clearLastPoint": "前回のドラッグ位置を消し、次の点を起点にする" },
      "副作用": "lastX・lastY を null にする"
    }
    */
    private fun clearLastPoint() {
        lastX = null
        lastY = null
    }
}
