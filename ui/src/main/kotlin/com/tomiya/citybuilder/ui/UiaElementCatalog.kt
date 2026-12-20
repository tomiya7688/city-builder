package com.tomiya.citybuilder.ui

import java.util.Locale

/*
{
  "責務": { "UiaRect": "要素一つの画面上の位置と大きさ（px）を表す" },
  "フィールド": {
    "x": "左端の x（px）",
    "y": "y（px）",
    "width": "幅（px）",
    "height": "高さ（px）"
  },
  "補足": ["クラスは final で、値の比較ができるように data class にする"]
}
*/
final data class UiaRect(val x: Int, val y: Int, val width: Int, val height: Int)

/*
{
  "責務": { "UiaCamera": "3D の視点の状態（向き・傾き・距離）を、UIA の要素にする前の値として表す" },
  "フィールド": {
    "yawDegrees": "視点の向き（度）",
    "tiltDegrees": "視点の傾き（度）",
    "distance": "視点から注視点までの距離"
  },
  "補足": ["クラスは final で、値の比較ができるように data class にする", "カメラ本体は持たず、値だけを渡す"]
}
*/
final data class UiaCamera(val yawDegrees: Int, val tiltDegrees: Int, val distance: Double)

/*
{
  "責務": {
    "UiaElementCatalog": "画面の行から、UIA に公開する要素の一覧を作る"
  },
  "処理": ["上部バー・統計パネル・文字の帯の行を text、入力欄を edit の要素にする", "空の行は要素にしない"],
  "補足": ["入力中の文字は name に入れない（値は UiaState の input で渡す）"]
}
*/
final class UiaElementCatalog {

    /*
    {
      "責務": { "elements": "画面の行と視点の状態を、UIA に公開する要素の一覧にする" },
      "処理": ["上部バーの一行、統計パネルの行（順番どおり）、文字の帯の行（順番どおり）、視点の状態、入力欄の順に並べる", "空（空白だけを含む）の行は飛ばす", "視点の状態は camera が null でなければ、帯の後・入力欄の前に一つ足す"],
      "引数": {
        "hudLine": "上部バーの一行",
        "panelLines": "統計パネルに出す行（上から順）",
        "bandLines": "文字の帯に出す行（上から順）",
        "inputLine": "入力欄の一行（入力中の文字）",
        "geometry": "要素と同じ順番の位置と大きさ（省略可）。i 番目の要素に i 番目の矩形を入れる。足りない分は 0、余った分は無視する",
        "camera": "視点の状態（省略可）。null なら視点の要素は作らない"
      },
      "戻り値": "UIA に公開する要素の一覧（入力欄は、行があれば最後）",
      "補足": ["入力欄の name は固定の文字にし、入力中の文字は入れない", "同じ引数なら、同じ一覧になる", "geometry を省くと、位置と大きさは 0 のまま", "camera の既定値は null なので、従来の呼び出しは変わらない"]
    }
    */
    fun elements(
        hudLine: String,
        panelLines: List<String>,
        bandLines: List<String>,
        inputLine: String,
        geometry: List<UiaRect>? = null,
        camera: UiaCamera? = null,
    ): List<UiaElement> {
        val out = mutableListOf<UiaElement>()
        // 上部バーは一行だけなので、空でなければ要素にする
        if (hudLine.isNotBlank()) out.add(UiaElement(ROLE_TEXT, hudLine))
        // 統計パネルと文字の帯は、画面と同じ上から下の順に要素にする
        panelLines.filter { it.isNotBlank() }.forEach { out.add(UiaElement(ROLE_TEXT, it)) }
        bandLines.filter { it.isNotBlank() }.forEach { out.add(UiaElement(ROLE_TEXT, it)) }
        // 視点の状態は、渡された時だけ帯の後ろに読むだけの要素として入れる
        if (camera != null) {
            out.add(cameraStateElement(camera.yawDegrees, camera.tiltDegrees, camera.distance))
        }
        // 入力欄は、入力が空でも編集できる要素として常に出す。名前は固定にする（入力中の文字は UiaState の input で渡す）
        out.add(UiaElement(ROLE_EDIT, INPUT_NAME))
        // 位置が渡された時は、要素の順番どおりに矩形を付ける（足りない分は 0 のまま）
        if (geometry == null) return out
        return out.mapIndexed { index, element ->
            val rect = geometry.getOrNull(index) ?: return@mapIndexed element
            element.copy(x = rect.x, y = rect.y, width = rect.width, height = rect.height)
        }
    }

    /*
    {
      "責務": {
        "cameraStateElement": "3D の視点の状態（向き・傾き・距離）を文字で示す、読むだけの要素を作る"
      },
      "処理": [
        "向きと傾きは度の整数、距離は小数第一位までで文字にする",
        "数の書式は Locale.ROOT で固定し、環境の言語に左右されないようにする",
        "カメラ本体には触れず、渡された値だけを使う"
      ],
      "引数": {
        "yawDegrees": "視点の向き（度）",
        "tiltDegrees": "視点の傾き（度）",
        "distance": "視点から注視点までの距離"
      },
      "戻り値": "役割が text、名前が視点の状態の文字の要素（位置と大きさは 0 のまま）",
      "補足": ["同じ引数なら、同じ要素になる", "名前は「視点 向き ○度 傾き ○度 距離 ○.○」の形になる"]
    }
    */
    fun cameraStateElement(yawDegrees: Int, tiltDegrees: Int, distance: Double): UiaElement {
        // 距離は小数第一位までの文字にする（書式は Locale.ROOT で固定する）
        val distanceText = String.format(Locale.ROOT, "%.1f", distance)
        return UiaElement(ROLE_TEXT, "視点 向き ${yawDegrees}度 傾き ${tiltDegrees}度 距離 $distanceText")
    }

    companion object {
        /*
        {
          "責務": { "ROLE_TEXT": "読むだけの文字の要素の役割" }
        }
        */
        const val ROLE_TEXT = "text"

        /*
        {
          "責務": { "ROLE_EDIT": "入力できる欄の要素の役割" }
        }
        */
        const val ROLE_EDIT = "edit"

        /*
        {
          "責務": { "INPUT_NAME": "入力欄の要素の名前（固定）" }
        }
        */
        const val INPUT_NAME = "入力欄"
    }
}
