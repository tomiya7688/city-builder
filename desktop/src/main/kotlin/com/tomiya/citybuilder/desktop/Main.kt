package com.tomiya.citybuilder.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.utils.GdxRuntimeException
import com.tomiya.citybuilder.process.CityBalanceReader
import com.tomiya.citybuilder.process.SettingsText
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.SimulationSettings
import com.tomiya.citybuilder.ui.GraphicsSettings
import com.tomiya.citybuilder.ui.CityBuilderApp
import com.tomiya.citybuilder.ui.CityCommandText
import com.tomiya.citybuilder.ui.CommandSession
import com.tomiya.citybuilder.ui.OperationRunner
import com.tomiya.citybuilder.ui.TextFrontEnd
import java.io.BufferedReader
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.io.InputStreamReader
import kotlin.system.exitProcess

// 環境変数 CITY_BUILDER_SMOKE_FRAMES: 起動試験で終了するまでの描画フレーム数（未設定なら終了しない）
private const val SMOKE_FRAMES_ENV = "CITY_BUILDER_SMOKE_FRAMES"
// 環境変数 CITY_BUILDER_UI: "text" なら文字だけの画面で起動する（未設定なら GPU の画面を試す）
private const val UI_MODE_ENV = "CITY_BUILDER_UI"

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
    val smokeFrames = System.getenv(SMOKE_FRAMES_ENV)?.toIntOrNull()
    // 都市の時計と操作の入り口は、GPUの画面と文字の画面で同じものを使う
    val clock = SimulationClock()
    val commands = try {
        cityCommands(clock)
    } catch (error: IllegalArgumentException) {
        System.err.println("バランスの設定が不正です（起動しません）: ${error.message}")
        exitProcess(1)
    }
    // 文字だけの画面を指定された時は、GPUの画面を作らずに起動する
    if (System.getenv(UI_MODE_ENV) == "text") {
        exitProcess(runTextFrontEnd(clock, commands))
    }
    val graphics = loadGraphicsSettings()
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("City Builder")
        setWindowedMode(graphics.width, graphics.height)
        setForegroundFPS(graphics.fpsLimit)
        useVsync(graphics.vsync)
    }
    try {
        Lwjgl3Application(CityBuilderApp(clock, smokeFrames, commands = commands, graphics = graphics), config)
    } catch (error: GdxRuntimeException) {
        // GPU の画面（OpenGL）を作れない環境でも、文字だけの画面で同じ操作ができるようにする
        exitProcess(fallBackToText(error, clock, commands))
    } catch (error: LinkageError) {
        // ネイティブライブラリの読み込みに失敗した時（UnsatisfiedLinkError など）も同じ退避先へ回す
        exitProcess(fallBackToText(error, clock, commands))
    }
}

/*
{
  "責務": { "loadGraphicsSettings": "設定ファイル（環境変数 CITY_BUILDER_SETTINGS、無ければ ./city-builder.settings）から画面の設定を読む" },
  "処理": ["ファイルが無ければ既定値を使う", "読んだ内容を画面の設定として検証する", "未知の接頭辞のキーは拒否する"],
  "戻り値": "画面の設定",
  "エラー": { "IllegalArgumentException": "設定の内容が不正（起動前に止める）" },
  "副作用": { "ファイル": "読むだけ" }
}
*/
private fun loadGraphicsSettings(): GraphicsSettings {
    val path = System.getenv("CITY_BUILDER_SETTINGS") ?: "city-builder.settings"
    val file = java.io.File(path)
    if (!file.isFile) return GraphicsSettings()
    val pairs = SettingsText.parse(file.readText(Charsets.UTF_8))
    val unknown = pairs.keys.filterNot { it.startsWith(GraphicsSettings.PREFIX) || it.startsWith(SimulationSettings.PREFIX) }
    require(unknown.isEmpty()) { "未知の設定があります: ${unknown.sorted().joinToString(", ")}" }
    // 処理の設定は検証のみ（一歩の長さは論理時刻の刻みが入る時に使う）
    SimulationSettings.from(pairs)
    return GraphicsSettings.from(pairs)
}

/*
{
  "責務": { "fallBackToText": "GPUの画面を作れない理由を標準エラーに出し、文字だけの画面で動かす" },
  "処理": ["理由を標準エラーに出す", "文字だけの画面を終端まで動かす"],
  "引数": { "error": "GPUの画面を作れなかった原因" },
  "戻り値": "終了の値（0は正常終了）",
  "副作用": { "標準エラー": "理由を書く" }
}
*/
private fun fallBackToText(error: Throwable, clock: SimulationClock, commands: CommandSession): Int {
    System.err.println("GPU の画面を作れないため、文字だけの画面で起動します: ${error.message}")
    return runTextFrontEnd(clock, commands)
}

/*
{
  "責務": { "runTextFrontEnd": "文字だけの画面を標準入出力に接続して動かす" },
  "処理": ["標準入力を一行ずつ読む文字の入力を作る", "文字だけの画面を終端まで動かす"],
  "戻り値": "終了の値（0は正常終了）",
  "副作用": { "標準入出力": "画面の文字を書き、入力を読む" }
}
*/
private fun runTextFrontEnd(clock: SimulationClock, commands: CommandSession): Int {
    val input = BufferedReader(InputStreamReader(System.`in`, Charsets.UTF_8))
    // 出力は UTF-8 に固定する（環境の既定の文字コードに頼らない）
    val output = PrintStream(FileOutputStream(FileDescriptor.out), true, Charsets.UTF_8)
    return TextFrontEnd(clock, commands, input, output).run()
}

/*
{
  "責務": { "cityCommands": "バランスの設定（環境変数 CITY_BUILDER_BALANCE、無ければ ./city-builder.balance）から都市を組み立て、操作の入り口を作る" },
  "処理": [
    "設定が無ければ、都市は未接続の応答を返す入り口を作る",
    "設定があれば読み、この時計を持つ都市を組み立てる",
    "一行の操作は CityCommandText（解析と実行）へ渡す"
  ],
  "引数": { "clock": "都市の時計（画面と操作で共有する）" },
  "戻り値": { "commands": "一行の入力を処理する入り口" },
  "エラー": { "IllegalArgumentException": "設定の内容が不正（起動前に止める）" },
  "副作用": { "ファイル": "読むだけ" }
}
*/
private fun cityCommands(clock: SimulationClock): CommandSession {
    val path = System.getenv("CITY_BUILDER_BALANCE") ?: "city-builder.balance"
    val file = java.io.File(path)
    if (!file.isFile) {
        return CommandSession { "都市は未接続です（バランスの設定 $path がありません）: $it" }
    }
    val balance = CityBalanceReader.parse(file.readText(Charsets.UTF_8))
    val text = CityCommandText(OperationRunner(balance.newWorld(clock)))
    return CommandSession { text.run(it) }
}
