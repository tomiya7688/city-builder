package com.tomiya.citybuilder.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.ui.CityBuilderApp

// 環境変数 CITY_BUILDER_SMOKE_FRAMES: 起動試験で終了するまでの描画フレーム数（未設定なら終了しない）
private const val SMOKE_FRAMES_ENV = "CITY_BUILDER_SMOKE_FRAMES"

/*
{
  "責務": { "main": "デスクトップ起動と依存の組み立てだけを行う（ゲームルールは持たない）" },
  "処理": ["起動試験用のフレーム数を環境変数から読む", "Processの時計を生成する", "UIを生成してLWJGL3で起動する"],
  "引数": { "args": "未使用" },
  "副作用": { "ウィンドウ": "デスクトップのウィンドウを開く" },
  "エラー": { "NumberFormatException": "環境変数が整数でない" }
}
*/
fun main(args: Array<String>) {
    // 起動試験用の終了フレーム数。未設定なら null のままにして通常どおり動かし続ける
    val smokeFrames = System.getenv(SMOKE_FRAMES_ENV)?.toInt()
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("City Builder")
        setWindowedMode(960, 540)
    }
    Lwjgl3Application(CityBuilderApp(SimulationClock(), smokeFrames), config)
}
