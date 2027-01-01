package com.tomiya.citybuilder.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.utils.GdxRuntimeException
import com.tomiya.citybuilder.ui.RealtimeStepper
import com.tomiya.citybuilder.ui.UiaStateFile
import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.CityBalanceReader
import com.tomiya.citybuilder.process.CityBoard
import com.tomiya.citybuilder.process.CityBoardSnapshot
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.SettingsText
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.SimulationSettings
import com.tomiya.citybuilder.ui.GraphicsSettings
import com.tomiya.citybuilder.ui.CityBuilderApp
import com.tomiya.citybuilder.ui.CityCommandText
import com.tomiya.citybuilder.ui.CommandSession
import com.tomiya.citybuilder.ui.ViewCommandQueue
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
    val smokeFrames = System.getenv(SMOKE_FRAMES_ENV)?.let { text ->
        text.toIntOrNull() ?: throw NumberFormatException("環境変数 $SMOKE_FRAMES_ENV は整数で指定してください: $text")
    }
    // 都市の時計と操作の入り口は、GPUの画面と文字の画面で同じものを使う
    val clock = SimulationClock()
    // 視点の命令の受け口。操作の入り口（OperationRunner）と画面（CityBuilderApp）で同じキューを共有する
    val viewQueue = ViewCommandQueue()
    val city = try {
        cityRuntime(clock, viewQueue)
    } catch (error: IllegalArgumentException) {
        System.err.println("バランスの設定が不正です（起動しません）: ${error.message}")
        exitProcess(1)
    }
    val commands = city.commands
    // 盤面は、都市がある時だけ写しを作って描く（未接続の時は盤面を出さない）
    val board: () -> CityBoardSnapshot? = { city.world()?.let { CityBoard.snapshot(it) } }
    // 文字だけの画面を指定された時は、GPUの画面を作らずに起動する
    if (System.getenv(UI_MODE_ENV) == "text") {
        exitProcess(runTextFrontEnd(city.tick, commands))
    }
    val graphics = loadGraphicsSettings()
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("City Builder")
        setWindowedMode(graphics.width, graphics.height)
        setForegroundFPS(graphics.fpsLimit)
        useVsync(graphics.vsync)
        // 描画の細かさを窓の多重サンプリング（アンチエイリアス）の数に反映する（色 8・8・8・8、深度 24、ステンシル 8）
        setBackBufferConfig(8, 8, 8, 8, 24, 8, graphics.renderQuality.samples)
        // UIA の座標（窓の中の座標）と撮った画面の座標を一致させるため、状態ファイルを使う時は窓を左上に置く
        if (System.getenv("CITY_BUILDER_UIA_STATE")?.isNotBlank() == true) setWindowPosition(0, 0)
    }
    // 3D の盤面を既定で使う（環境変数 CITY_BUILDER_THREE_D が "0" の時だけ 2D に切り替える）
    val threeD = threeDRequested()
    try {
        // UIA が読む状態ファイル（環境変数で場所を指定した時だけ書く）
        val uiaState = System.getenv("CITY_BUILDER_UIA_STATE")?.takeIf { it.isNotBlank() }?.let { UiaStateFile(java.nio.file.Paths.get(it)) }
        Lwjgl3Application(CityBuilderApp(city.tick, smokeFrames, commands = commands, graphics = graphics, board = board, uiaState = uiaState, onFrame = city.onFrame, balance = { city.world()?.parts?.treasury?.balance() ?: 0L }, statistics = city.statistics, viewQueue = viewQueue, threeD = threeD), config)
    } catch (error: GdxRuntimeException) {
        // GPU の画面（OpenGL）を作れない環境でも、文字だけの画面で同じ操作ができるようにする
        exitProcess(fallBackToText(error, city.tick, commands))
    } catch (error: LinkageError) {
        // ネイティブライブラリの読み込みに失敗した時（UnsatisfiedLinkError など）も同じ退避先へ回す
        exitProcess(fallBackToText(error, city.tick, commands))
    }
}

/*
{
  "責務": { "threeDRequested": "環境変数 CITY_BUILDER_THREE_D から、3D の盤面で起動するかを決める" },
  "処理": ["値が \"0\" の時だけ false（2D）を返す", "未設定・空・その他の値は true（3D）とする"],
  "戻り値": "3D で起動するなら true、2D なら false",
  "副作用": { "環境変数": "読むだけ" }
}
*/
private fun threeDRequested(): Boolean = System.getenv("CITY_BUILDER_THREE_D") != "0"

/*
{
  "責務": { "loadGraphicsSettings":"設定ファイル（環境変数 CITY_BUILDER_SETTINGS、無ければ ./city-builder.settings）から画面の設定を読む" },
  "処理": ["ファイルが無ければ既定値を使う", "読んだ内容を画面の設定として検証する", "未知の接頭辞のキーは拒否する"],
  "戻り値": "画面の設定",
  "エラー": { "IllegalArgumentException": "設定の内容が不正（起動前に止める）" },
  "副作用": { "ファイル": "読むだけ" }
}
*/
private fun loadGraphicsSettings(): GraphicsSettings {
    val pairs = settingsPairs()
    // 処理の設定の検証（一歩の長さは cityRuntime で都市の操作に渡す）
    SimulationSettings.from(pairs)
    return GraphicsSettings.from(pairs)
}

/*
{
  "責務": { "settingsPairs": "設定ファイルの組（キーと値）を読み、未知のキーを拒否する" },
  "処理": ["環境変数 CITY_BUILDER_SETTINGS（無ければ ./city-builder.settings）を読む", "未知のキーがあれば起動前に拒否する"],
  "戻り値": { "pairs": "設定の組。ファイルが無ければ空" },
  "エラー": { "IllegalArgumentException": "未知の設定がある" }
}
*/
private fun settingsPairs(): Map<String, String> {
    val path = System.getenv("CITY_BUILDER_SETTINGS") ?: "city-builder.settings"
    val file = java.io.File(path)
    if (!file.isFile) return emptyMap()
    val pairs = SettingsText.parse(file.readText(Charsets.UTF_8))
    val unknown = pairs.keys.filterNot { it.startsWith(GraphicsSettings.PREFIX) || it.startsWith(SimulationSettings.PREFIX) }
    require(unknown.isEmpty()) { "未知の設定があります: ${unknown.sorted().joinToString(", ")}" }
    return pairs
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
private fun fallBackToText(error: Throwable, tick: () -> Long, commands: CommandSession): Int {
    System.err.println("GPU の画面を作れないため、文字だけの画面で起動します: ${error.message}")
    return runTextFrontEnd(tick, commands)
}

/*
{
  "責務": { "runTextFrontEnd": "文字だけの画面を標準入出力に接続して動かす" },
  "処理": ["標準入力を一行ずつ読む文字の入力を作る", "文字だけの画面を終端まで動かす"],
  "戻り値": "終了の値（0は正常終了）",
  "副作用": { "標準入出力": "画面の文字を書き、入力を読む" }
}
*/
private fun runTextFrontEnd(tick: () -> Long, commands: CommandSession): Int {
    val input = BufferedReader(InputStreamReader(System.`in`, Charsets.UTF_8))
    // 出力は UTF-8 に固定する（環境の既定の文字コードに頼らない）
    val output = PrintStream(FileOutputStream(FileDescriptor.out), true, Charsets.UTF_8)
    return TextFrontEnd(tick, commands, input, output).run()
}

/*
{
  "責務": { "CityRuntime": "起動時に組み立てた都市の入り口と、盤面の供給元を一組にして渡す" },
  "フィールド": {
    "commands": "一行の入力を処理する入り口",
    "world": "現在の都市を読む口（未接続の時は null。読込で入れ替わる）",
    "tick": "現在の論理時刻を読む口"
  },
  "補足": ["画面と文字の画面は、この一組を共有する"]
}
*/
private final class CityRuntime(
    val commands: CommandSession,
    val world: () -> CityWorld?,
    val tick: () -> Long,
    val onFrame: ((Long) -> Unit)? = null,
    // 右側の統計パネルの文字。都市が無い時は null
    val statistics: (() -> String)? = null,
)

/*
{
  "責務": { "balanceText": "バランスの設定の文字を返す。ファイルが無ければ同梱の見本を使い、その旨を表示する" },
  "引数": { "file": "利用者の設定ファイル" },
  "戻り値": { "text": "設定の文字" }
}
*/
private fun balanceText(file: java.io.File): String {
    if (file.isFile) return file.readText(Charsets.UTF_8)
    System.err.println("${file.path} が無いため、同梱の見本の設定で始めます")
    val bundled = checkNotNull(object {}.javaClass.getResourceAsStream("/city-builder.balance.example")) { "同梱の設定がありません" }
    return bundled.use { it.readBytes().toString(Charsets.UTF_8) }
}

/*
{
  "責務": { "cityRuntime": "バランスの設定（環境変数 CITY_BUILDER_BALANCE、無ければ ./city-builder.balance）から都市を組み立て、操作の入り口と盤面の供給元を作る" },
  "処理": [
    "CITY_BUILDER_BALANCE で指定した設定が無ければ未接続の応答を返し、指定も ./city-builder.balance も無ければ同梱の見本を使う",
    "設定があれば読み、この時計を持つ都市を組み立てる",
    "一行の操作は CityCommandText（解析と実行）へ渡す"
  ],
  "引数": { "clock": "都市の時計（画面と操作で共有する）", "viewQueue": "視点の命令の受け口（操作の入り口と画面で共有する）" },
  "戻り値": { "runtime": "入り口と都市の組" },
  "エラー": { "IllegalArgumentException": "設定の内容が不正（起動前に止める）" },
  "副作用": { "ファイル": "読むだけ" }
}
*/
private fun cityRuntime(clock: SimulationClock, viewQueue: ViewCommandQueue): CityRuntime {
    val named = System.getenv("CITY_BUILDER_BALANCE")
    val path = named ?: "city-builder.balance"
    val file = java.io.File(path)
    // 指定した設定が無い時は黙って別の値にしない。指定も置き場のファイルも無い初回は、同梱の見本で始める
    if (named != null && !file.isFile) {
        return CityRuntime(CommandSession { "都市は未接続です（バランスの設定 $path がありません）: $it" }, { null }, { clock.tick })
    }
    val balance = CityBalanceReader.parse(balanceText(file))
    // 一歩の長さは設定の simulation.step_ms から決める
    val simulation = SimulationSettings.from(settingsPairs())
    val saveStore = SaveFileStore(java.nio.file.Paths.get(System.getenv("CITY_BUILDER_SAVES") ?: "saves"))
    val session = CitySession(balance, clock, simulation, loadGraphicsSettings(), viewQueue, saveStore)
    // 自動の時刻の進みは設定で有効にした時だけ、毎フレームの経過時間で一歩ずつ進める
    val onFrame: ((Long) -> Unit)? = if (simulation.realtime) {
        val stepper = RealtimeStepper(simulation.stepMillis)
        val advance: (Long) -> Unit = { elapsed ->
            val steps = stepper.add(elapsed)
            if (steps > 0) session.advanceSteps(steps)
        }
        advance
    } else {
        null
    }
    // 起動時に、設定された操作の文を順に実行する（撮影と検査の準備に使う）
    startupScriptLines().forEach { line -> System.err.println("起動時の操作: ${session.run(line)}") }
    return CityRuntime(
        CommandSession { session.run(it) },
        world = { session.world },
        tick = { session.world.parts.clock.tick },
        onFrame = onFrame,
        statistics = { session.statistics() },
    )
}

/*
{
  "責務": { "startupScriptLines": "環境変数 CITY_BUILDER_SCRIPT の文書から、起動時に実行する操作の文を読む" },
  "処理": [
    "環境変数が無ければ何もしない",
    "空行と # で始まる行を飛ばし、残りを上から順に返す"
  ],
  "戻り値": { "lines": "実行する操作の文" },
  "エラー": { "IllegalStateException": "環境変数で指された文書が読めない" }
}
*/
private fun startupScriptLines(): List<String> {
    val path = System.getenv("CITY_BUILDER_SCRIPT") ?: return emptyList()
    val file = java.io.File(path)
    check(file.isFile) { "起動時の操作の文書が見つかりません: $path" }
    return file.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
}
