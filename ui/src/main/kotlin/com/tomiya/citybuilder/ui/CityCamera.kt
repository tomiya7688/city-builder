package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.PerspectiveCamera
import kotlin.math.cos
import kotlin.math.sin

/*
{
  "責務": { "CityCamera": "斜め俯瞰3Dの都市を見るカメラの状態（回転・見下ろす角・距離・注視点）を持ち、PerspectiveCamera に位置と向きを設定する" },
  "処理": [
    "yaw・pitch・distance・注視点を保持し、操作ごとに範囲へ収める",
    "update で注視点の周りの球面上にカメラを置き、注視点へ向ける"
  ],
  "フィールド": {
    "camera": "描画に渡す PerspectiveCamera（視野角 50 度、近い面 0.1、遠い面 500）",
    "yawDeg": "水平の回転（度）。0 のとき、カメラは +z 側から -z 向きに見る。0〜360 に折り返す",
    "pitchDeg": "見下ろす角（度）。20〜85 に収める",
    "distance": "注視点からカメラまでの距離。8〜120 に収める",
    "targetX": "注視点の x（地面上）",
    "targetZ": "注視点の z（地面上）"
  },
  "補足": [
    "1 セル＝1.0 単位、地面は y＝0",
    "描画の配線はしない。update を呼んだ後に camera を使う"
  ]
}
*/
final class CityCamera(viewportWidth: Float, viewportHeight: Float) {
    /*
    {
      "責務": { "companion": "カメラの既定値と範囲を一か所にまとめる" }
    }
    */
    private companion object {
        const val FIELD_OF_VIEW_DEG = 50f
        const val NEAR_PLANE = 0.1f
        const val FAR_PLANE = 500f
        const val MIN_PITCH_DEG = 20f
        const val MAX_PITCH_DEG = 85f
        const val MIN_DISTANCE = 8f
        /** 道路や区画の範囲に合わせる時の、セル 1 つあたりの距離の増やし方。 */
        const val AREA_DISTANCE_PER_CELL = 1.0f
        /** 範囲に合わせる時の、範囲の外側に残す余白（距離の足し分）。 */
        const val AREA_DISTANCE_MARGIN = 4.0f
        const val MAX_DISTANCE = 120f
        const val INITIAL_YAW_DEG = 0f
        const val INITIAL_PITCH_DEG = 45f
        const val INITIAL_DISTANCE = 40f
    }

    /*
    {
      "責務": { "camera": "描画に渡す透視投影のカメラ" },
      "補足": ["update を呼ぶまで位置と向きは更新されない"]
    }
    */
    val camera: PerspectiveCamera = PerspectiveCamera(FIELD_OF_VIEW_DEG, viewportWidth, viewportHeight).apply {
        near = NEAR_PLANE
        far = FAR_PLANE
    }

    /*
    {
      "責務": { "yawDeg": "水平の回転（度、0〜360）" }
    }
    */
    var yawDeg: Float = INITIAL_YAW_DEG
        private set

    /*
    {
      "責務": { "pitchDeg": "見下ろす角（度、20〜85）" }
    }
    */
    var pitchDeg: Float = INITIAL_PITCH_DEG
        private set

    /*
    {
      "責務": { "distance": "注視点からの距離（8〜120）" }
    }
    */
    var distance: Float = INITIAL_DISTANCE
        private set

    /*
    {
      "責務": { "targetX": "地面上の注視点の x" }
    }
    */
    var targetX: Float = 0f
        private set

    /*
    {
      "責務": { "targetZ": "地面上の注視点の z" }
    }
    */
    var targetZ: Float = 0f
        private set

    init {
        resize(viewportWidth, viewportHeight)
        update()
    }

    /*
    {
      "責務": { "rotate": "水平の回転と見下ろす角を変える" },
      "処理": [
        "yaw は加えて 0〜360 に折り返す",
        "pitch は 20〜85 の範囲に収める"
      ],
      "引数": {
        "dyawDeg": "水平の回転の増分（度）",
        "dpitchDeg": "見下ろす角の増分（度）"
      },
      "副作用": "yawDeg と pitchDeg を書き換える。camera は update まで変わらない"
    }
    */
    fun rotate(dyawDeg: Float, dpitchDeg: Float) {
        yawDeg = wrapDegrees(yawDeg + dyawDeg)
        pitchDeg = (pitchDeg + dpitchDeg).coerceIn(MIN_PITCH_DEG, MAX_PITCH_DEG)
    }

    /*
    {
      "責務": { "zoom": "注視点からの距離を倍率で変える" },
      "処理": [
        "factor が 0 以下（または NaN）なら何もしない",
        "distance に factor を掛け、8〜120 に収める"
      ],
      "引数": { "factor": "掛ける倍率。1 より小さいと近づく" },
      "副作用": "distance を書き換える。camera は update まで変わらない"
    }
    */
    fun zoom(factor: Float) {
        if (!(factor > 0f)) return
        distance = (distance * factor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    /*
    {
      "責務": { "reset": "見下ろす角・水平の回転・距離を既定の値へ戻す（注視点は動かさない）" },
      "処理": [
        "yaw を既定の水平の回転（INITIAL_YAW_DEG）、pitch を既定の見下ろす角（INITIAL_PITCH_DEG）へ戻す",
        "距離を既定の距離（INITIAL_DISTANCE）へ戻す"
      ],
      "副作用": "yawDeg・pitchDeg・distance を書き換える。camera は update まで変わらない",
      "補足": ["注視点は盤面の枠合わせ（focusBoard・focusArea）の結果を残す。利用者が動かした注視点も変えない"]
    }
    */
    fun reset() {
        yawDeg = INITIAL_YAW_DEG
        pitchDeg = INITIAL_PITCH_DEG
        distance = INITIAL_DISTANCE
    }

    /*
    {
      "責務": { "pan": "注視点を地面上で動かす" },
      "処理": [
        "dx は画面の右、dz は画面の奥（カメラから遠ざかる向き）へ動かす",
        "向きは yaw に合わせて回す"
      ],
      "引数": {
        "dx": "画面の右への移動量（セル）",
        "dz": "画面の奥への移動量（セル）"
      },
      "副作用": "targetX と targetZ を書き換える。camera は update まで変わらない"
    }
    */
    /*
    {
      "責務": { "focusBoard": "盤面の中心を注視点にし、盤面の大きさに合わせて距離を決める" },
      "処理": [
        "注視点を（cols / 2, rows / 2）にする",
        "距離を最大の辺の 1.2 倍にし、最小と最大の範囲に収める"
      ],
      "引数": { "cols": "盤面の列数", "rows": "盤面の行数" },
      "副作用": "targetX・targetZ・distance を書き換える。camera は update まで変わらない",
      "補足": ["盤面が変わった時だけ呼ぶ。利用者が動かした視点を、描き直しのたびに戻さないため"]
    }
    */
    fun focusBoard(cols: Int, rows: Int) {
        targetX = cols / 2f
        targetZ = rows / 2f
        distance = (maxOf(cols, rows) * 0.8f).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    /*
    {
      "責務": { "focusArea": "注視点を、道路や区画がある範囲（セルの範囲）の中心に合わせ、範囲の大きさに合わせて距離を決める" },
      "処理": [
        "範囲の中心を注視点にする（セルの右端・下端は 1 を足して境界で求める）",
        "範囲の一番長い辺に合わせて距離を決め、最小・最大の範囲に収める"
      ],
      "引数": {
        "minCol": "範囲の左端の列", "minRow": "範囲の上端の行",
        "maxCol": "範囲の右端の列", "maxRow": "範囲の下端の行（どれも含む）"
      },
      "戻り値": {},
      "副作用": "注視点と距離を書き換える",
      "補足": "範囲が無い時は呼び出し側が focusBoard を使う"
    }
    */
    fun focusArea(minCol: Int, minRow: Int, maxCol: Int, maxRow: Int) {
        targetX = (minCol + maxCol + 1) / 2f
        targetZ = (minRow + maxRow + 1) / 2f
        val span = maxOf(maxCol - minCol + 1, maxRow - minRow + 1)
        distance = (span * AREA_DISTANCE_PER_CELL + AREA_DISTANCE_MARGIN).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    }

    fun pan(dx: Float, dz: Float) {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        // 画面の奥（水平）と画面の右（水平）。yaw 0 のとき奥は -z、右は +x
        val forwardX = -sin(yawRad).toFloat()
        val forwardZ = -cos(yawRad).toFloat()
        val rightX = cos(yawRad).toFloat()
        val rightZ = -sin(yawRad).toFloat()
        targetX += rightX * dx + forwardX * dz
        targetZ += rightZ * dx + forwardZ * dz
    }

    /*
    {
      "責務": { "resize": "画面の大きさを変え、投影の縦横比を合わせる" },
      "引数": {
        "width": "画面の幅（ピクセル）",
        "height": "画面の高さ（ピクセル）"
      },
      "副作用": "camera の viewport と投影を書き換える"
    }
    */
    fun resize(width: Float, height: Float) {
        camera.viewportWidth = width
        camera.viewportHeight = height
        camera.update()
    }

    /*
    {
      "責務": { "update": "現在の状態からカメラの位置と向きを求め、camera を更新する" },
      "処理": [
        "注視点の周りの球面上に、pitch と distance からカメラの位置を置く",
        "注視点（地面上）へ向け、上方向を y 軸にして camera.update を呼ぶ"
      ],
      "副作用": "camera の position・direction・up・行列を書き換える"
    }
    */
    fun update() {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val horizontal = distance * cos(pitchRad).toFloat()
        val height = distance * sin(pitchRad).toFloat()
        // yaw 0 のとき、カメラは注視点の +z 側に来る
        val offsetX = sin(yawRad).toFloat() * horizontal
        val offsetZ = cos(yawRad).toFloat() * horizontal
        camera.position.set(targetX + offsetX, height, targetZ + offsetZ)
        camera.lookAt(targetX, 0f, targetZ)
        camera.up.set(0f, 1f, 0f)
        camera.update()
    }

    /*
    {
      "責務": { "wrapDegrees": "角度を 0 以上 360 未満に折り返す" },
      "引数": { "degrees": "折り返す前の角度（度）" },
      "戻り値": { "wrapped": "0 以上 360 未満の角度" }
    }
    */
    private fun wrapDegrees(degrees: Float): Float {
        val wrapped = degrees % 360f
        return if (wrapped < 0f) wrapped + 360f else wrapped
    }
}
