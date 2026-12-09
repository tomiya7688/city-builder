package com.tomiya.citybuilder.ui

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.GL20
import com.tomiya.citybuilder.process.SimulationClock

/*
{
  "責務": { "CityBuilderApp": "libGDXの画面ループを受け持ち、Processの論理時刻を表示する最小のUI" },
  "フィールド": {
    "clock": "表示元の論理時刻（UIからは進めない）",
    "overlay": "時刻の表示文字列を作る部品",
    "exitAfterFrames": "指定フレーム数の描画後に終了する。nullなら終了しない（起動試験用）",
    "renderedFrames": "描画済みフレーム数"
  },
  "処理": ["描画前に背景をクリアする", "表示文字列を描画用に取得する", "指定フレーム数に達したら終了する"],
  "副作用": { "Gdx.app": "終了指示を出すことがある" },
  "補足": ["UIはProcessの状態を直接変更しない", "Dataへは直接依存しない"]
}
*/
final class CityBuilderApp(
    private val clock: SimulationClock,
    private val exitAfterFrames: Int?,
    private val commands: CommandSession = CommandSession { "操作は未接続です: $it" },
) : ApplicationListener {

    private val overlay = ClockOverlayText(clock)
    private var renderedFrames = 0
    private var font: BitmapFont? = null
    private var batch: SpriteBatch? = null

    /*
    {
      "責務": { "create": "描画リソースの初期化を行う（現時点では必要なし）" },
      "処理": ["何もしない"]
    }
    */
    override fun create() {
        // 日本語の文字を描くフォントと描画の箱を用意する
        val loaded = JapaneseFontLoader().load()
        // 描く箱の生成に失敗した時は、読み込んだフォントを残さない
        try {
            batch = SpriteBatch()
        } catch (error: Throwable) {
            loaded.dispose()
            throw error
        }
        font = loaded
        // 打った文字と削除・確定を一行の入力へ渡す（結果は標準出力へ出す）
        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun keyTyped(character: Char): Boolean {
                commands.typed(character)
                return true
            }

            override fun keyDown(keycode: Int): Boolean {
                when (keycode) {
                    Input.Keys.BACKSPACE -> commands.backspace()
                    Input.Keys.ENTER -> commands.enter()?.let { println(it) }
                    else -> return false
                }
                return true
            }
        }
    }

    /*
    {
      "責務": { "resize": "画面サイズ変更を受け付ける" },
      "処理": ["何もしない"],
      "引数": { "width": "新しい幅", "height": "新しい高さ" }
    }
    */
    override fun resize(width: Int, height: Int) {
        // 最小構成では描画範囲を保持しない
    }

    /*
    {
      "責務": { "render": "1フレーム分の画面を描画し、必要なら終了を指示する" },
      "処理": ["背景を塗りつぶす", "時刻の表示文字列を取得して標準出力へ出す", "描画数を増やす", "指定数に達したら終了する"],
      "副作用": { "Gdx.app": "指定フレーム数に達した時に終了指示を出す", "標準出力": "起動試験用に時刻を出力する" }
    }
    */
    override fun render() {
        // 背景を黒でクリアする
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        drawScreenText()
        // 起動試験で描画が進んだことを確認できるよう時刻を出力する
        println(overlay.label())
        renderedFrames++
        // 起動試験で指定数に達したら正常終了する
        if (exitAfterFrames != null && renderedFrames >= exitAfterFrames) {
            Gdx.app.exit()
        }
    }

    /*
    {
      "責務": { "drawScreenText": "時刻・操作の案内・入力中の一行・直前の結果を画面の上から順に描く" },
      "処理": ["時刻の表示を一行目に描く", "操作の案内を二行目に描く", "入力中の一行を三行目に描く", "直前の結果を四行目に描く"],
      "副作用": { "GPU": "文字を描画する（描く箱とフォントは create で用意済み）" },
      "補足": ["都市は未接続のため、案内の文字は操作の方法だけを示す"]
    }
    */
    private fun drawScreenText() {
        val spriteBatch = batch ?: return
        val bitmapFont = font ?: return
        // 上の端から一行目を置き、行ごとに同じ間隔で下へ並べる
        // 画面の大きさが変わっても文字が見切れないよう、毎回現在の大きさで座標を作る
        spriteBatch.projectionMatrix.setToOrtho2D(0f, 0f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        val top = Gdx.graphics.height.toFloat() - TOP_MARGIN
        // 入力行は必ず残し、結果は改行と桁数で区切って残りの行数の分だけ置く
        val head = ScreenTextLayout.wrapAll(overlay.label(), COLUMNS) + ScreenTextLayout.wrapAll(GUIDE, COLUMNS)
        val input = ScreenTextLayout.wrapAll("> " + commands.currentLine(), COLUMNS)
        val result = ScreenTextLayout.wrapAll(commands.lastMessage(), COLUMNS)
        val lines = ScreenTextLayout.fit(head, input, result, MAX_LINES)
        spriteBatch.begin()
        lines.forEachIndexed { index, text -> bitmapFont.draw(spriteBatch, text, LEFT, top - LINE_GAP * index) }
        spriteBatch.end()
    }

    /*
    {
      "責務": { "pause": "アプリ一時停止時の処理を行う（現時点では必要なし）" },
      "処理": ["何もしない"]
    }
    */
    override fun pause() {
        // 最小構成では一時停止時に保存する状態がない
    }

    /*
    {
      "責務": { "resume": "再開時の処理を行う（現時点では必要なし）" },
      "処理": ["何もしない"]
    }
    */
    override fun resume() {
        // 最小構成では再開時に復元する状態がない
    }

    /*
    {
      "責務": { "dispose": "終了時の後始末を行う（現時点では必要なし）" },
      "処理": ["何もしない"]
    }
    */
    override fun dispose() {
        // 描画の箱とフォントを解放する（テクスチャを残さない）
        batch?.dispose()
        font?.dispose()
    }

    private companion object {
        // 画面の文字の左端と行の間隔（ピクセル）
        const val LEFT = 16f
        const val TOP_MARGIN = 24f
        const val LINE_GAP = 32f
        // 操作の案内（都市は未接続。撤去の入力の形を示す）
        const val GUIDE = "操作: 撤去 <建物番号> と入力して Enter（都市は未接続）"
        // 一行に置く桁数と、画面に出す行数の上限（全角一文字を一桁として数える）
        const val COLUMNS = 40
        const val MAX_LINES = 12
    }
}
