package com.tomiya.citybuilder.ui

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.graphics.GL20
import com.tomiya.citybuilder.process.CityBoardSnapshot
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
    private val graphics: GraphicsSettings = GraphicsSettings(),
    private val board: () -> CityBoardSnapshot? = { null },
    private val uiaState: UiaStateFile? = null,
    // 毎フレームの経過時間（ミリ秒）を受ける。自動の時刻の進みを有効にした時だけ指定する
    private val onFrame: ((Long) -> Unit)? = null,
    // 上部バーに出す残高。文字だけの画面や未接続の時は 0
    private val balance: () -> Long = { 0L },
    // 右側の統計パネルの文字。都市が無い時は null（パネルを出さない）
    private val statistics: (() -> String)? = null,
) : ApplicationListener {

    private val overlay = ClockOverlayText(clock)
    // Tab で切り替える道路モード（true の時は、ドラッグの始点と終点で道路を引く）
    private var roadMode = false
    // 道路モードでドラッグを始めたセル
    private var roadStart: BoardCell? = null
    private var renderedFrames = 0
    private var font: BitmapFont? = null
    private var batch: SpriteBatch? = null
    private var shape: ShapeRenderer? = null
    private var boardRenderer: CityBoardRenderer? = null
    // 直前に描いた盤面の配置と写し（マウス操作を盤面のセルに直すため）
    private var lastGeometry: BoardGeometry? = null
    private var lastBoard: CityBoardSnapshot? = null
    private val plotDrag = PlotDrag()

    /*
    {
      "責務": { "create": "描画リソースの初期化を行う（現時点では必要なし）" },
      "処理": ["何もしない"]
    }
    */
    override fun create() {
        // 日本語の文字を描くフォントと描画の箱を用意する
        val loaded = JapaneseFontLoader().load(graphics.fontSize)
        // 描く箱の生成に失敗した時は、読み込んだフォントを残さない
        try {
            batch = SpriteBatch()
            val boxes = ShapeRenderer()
            shape = boxes
            boardRenderer = CityBoardRenderer(boxes)
        } catch (error: Throwable) {
            batch?.dispose()
            shape?.dispose()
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
                    // Tab で、ドラッグを区画から道路に切り替える
                    Input.Keys.TAB -> roadMode = !roadMode
                    else -> return false
                }
                return true
            }

            /*
            {
              "責務": {
                "touchDown": "マウスの押下で、道路の始点か区画の範囲の始点を記録する"
              },
              "引数": {
                "screenX": "画面の横の位置",
                "screenY": "画面の縦の位置",
                "pointer": "指の番号",
                "button": "押されたボタン"
              },
              "戻り値": {
                "handled": "常に真（扱った）"
              }
            }
            */
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                val cell = cellAt(screenX, screenY) ?: return true
                if (roadMode) roadStart = cell else plotDrag.begin(cell)
                return true
            }

            /*
            {
              "責務": {
                "touchDragged": "ドラッグ中の位置を、区画の範囲の途中経過として記録する"
              },
              "引数": {
                "screenX": "画面の横の位置",
                "screenY": "画面の縦の位置",
                "pointer": "指の番号"
              },
              "戻り値": {
                "handled": "常に真（扱った）"
              }
            }
            */
            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (!roadMode) cellAt(screenX, screenY)?.let { plotDrag.drag(it) }
                return true
            }

            /*
            {
              "責務": {
                "touchUp": "マウスの解放で、道路か区画の操作を入力欄に送って確定する"
              },
              "引数": {
                "screenX": "画面の横の位置",
                "screenY": "画面の縦の位置",
                "pointer": "指の番号",
                "button": "離されたボタン"
              },
              "戻り値": {
                "handled": "常に真（扱った）"
              }
            }
            */
            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (roadMode) {
                    val from = roadStart ?: return true
                    val to = cellAt(screenX, screenY) ?: return true
                    roadStart = null
                    submitLine("道路 ${from.x} ${from.y} ${to.x} ${to.y}")
                    // 道路を引いたら区画モードに戻す（続けて区画を置けるように）
                    roadMode = false
                    return true
                }
                val line = plotDrag.finish(nextPlotId()) ?: return true
                submitLine(line)
                return true
            }
        }
    }

    /*
    {
      "責務": { "submitLine": "操作の文字を、入力欄を通して確定する（マウス操作の結果を Enter なしで実行する）" },
      "引数": { "line": "実行する操作の文字" },
      "副作用": "操作を実行し、結果を直前の結果として残す",
      "補足": ["入力欄に打ちかけの文字がある時は、上書きしないため何もしない"]
    }
    */
    private fun submitLine(line: String) {
        // 入力欄に文字が残っていると、マウスの操作は実行されない。黙って捨てず、結果の行で知らせる
        if (commands.currentLine().isNotEmpty()) {
            commands.notice("入力欄に文字があるため、マウスの操作は行いません。Enter で確定するか、消してから操作してください")
            return
        }
        line.forEach { commands.typed(it) }
        commands.enter()
    }

    /*
    {
      "責務": { "cellAt": "画面の点が、いま描いている盤面のどのセルかを求める" },
      "引数": { "screenX": "画面の x", "screenY": "画面の y（上が 0）" },
      "戻り値": { "cell": "セル。盤面の外や未描画なら null" }
    }
    */
    private fun cellAt(screenX: Int, screenY: Int): BoardCell? {
        val geometry = lastGeometry ?: return null
        // libGDX の y は上が 0 なので、盤面の座標（上向き）へ直す
        return BoardPointer.cellAt(geometry, screenX.toFloat(), (Gdx.graphics.height - screenY).toFloat())
    }

    /*
    {
      "責務": { "nextPlotId": "新しい区画に使う番号（今の盤面の最大 + 1）" },
      "戻り値": { "id": "区画の番号（1 以上）" }
    }
    */
    private fun nextPlotId(): Long = (lastBoard?.plots?.maxOfOrNull { it.id.raw } ?: 0L) + 1L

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
        // 自動の時刻の進みが有効なら、経過時間を渡して時刻を進める
        onFrame?.invoke((Gdx.graphics.deltaTime * 1000f).toLong())
        // 背景を黒でクリアする
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        // 盤面を下の領域に描き、文字の帯を上に敷いてから文字を重ねる
        projectScreen()
        // 文字の行は一度だけ組み立て、帯の高さと描画の両方に同じ行数を使う
        val lines = screenLines()
        val blockHeight = textBlockHeight(lines.size)
        drawBoard(bottomReserved = blockHeight, topReserved = HUD_HEIGHT)
        drawStatisticsPanel(bottomReserved = blockHeight, topReserved = HUD_HEIGHT)
        drawTextBackdrop(blockHeight)
        drawHud()
        drawScreenText(lines, blockHeight)
        publishUiaState()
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
      "責務": { "screenLines": "時刻・操作の案内・入力中の一行・直前の結果を、画面に出す行のリストにする" },
      "処理": ["ScreenTextFrame で行を組み立てる"],
      "戻り値": "上から順に並べた文字の行（行数の上限は ScreenTextFrame.MAX_LINES）",
      "補足": ["帯の高さと描画が同じ行数を使うよう、フレームごとに一度だけ呼ぶ"]
    }
    */
    private fun screenLines(): List<String> =
        // 時刻は上部バーに出しているため、文字の行には入れない
        ScreenTextFrame.lines("", commands.currentLine(), commands.lastMessage())

    /*
    {
      "責務": { "publishUiaState": "UIA が読む状態ファイルへ、画面の内容と盤面の数を書く（状態ファイルが設定されている時だけ）" },
      "処理": ["設定が無ければ何もしない", "時刻・案内・入力・結果と、盤面の道路・区画・建物の数を一つにまとめて書く", "画面に出している行（上部バー・統計パネル・文字の帯・入力欄）を UiaElementCatalog で要素の一覧にして書く"],
      "副作用": { "ファイル": "状態ファイルを書く（内容が変わった時だけ）" },
      "補足": ["盤面の数は、盤面の写しがある時だけ数える", "統計パネルの行は drawStatisticsPanel と同じ行数の上限で切る（パネルが描けない高さなら空）", "要素の位置は TextPlacements から作るが、幅と高さは描画と同じフォントで測る（フォントが無い時は 0）"]
    }
    */
    private fun publishUiaState() {
        val file = uiaState ?: return
        val snapshot = board()
        // 文字の帯の行は描画と同じ関数で作る（描画の直後なので同じ内容になる）
        val bandLines = screenLines()
        // 統計パネルの行数の上限は drawStatisticsPanel と同じ式で求める
        val panelTop = Gdx.graphics.height.toFloat() - HUD_HEIGHT
        val panelHeight = panelTop - textBlockHeight(bandLines.size)
        val fitting = ((panelHeight - TOP_MARGIN - LINE_GAP) / LINE_GAP).toInt() + 1
        val panelLines = if (panelHeight <= 0f || fitting < 1) {
            emptyList()
        } else {
            statistics?.invoke()?.lines()?.let { ScreenTextLayout.limitLines(it, fitting) }.orEmpty()
        }
        val hudLine = HudText.line(overlay.label(), balance(), if (roadMode) "道路" else "区画")
        val inputLine = commands.currentLine()
        val width = Gdx.graphics.width.toFloat()
        // 位置は描画と同じ TextPlacements から作る。要素の一覧と同じ順番・同じ空行の除外で並べる
        // 幅と高さは、まだ測っていないので 0 のまま（描画の文字の大きさを測る処理は後で足す）
        val windowHeight = Gdx.graphics.height.toFloat()
        // 描画の y は画面の下が原点なので、UIA が使う左上の原点へ直す（文字の高さは未計測のため、基線の位置）
        // 文字の幅と高さは、描画と同じフォントで測る。フォントが無い時は 0 のまま
        val measureFont = font
        val layout = GlyphLayout()
        fun placed(placement: TextPlacements.TextPlacement): UiaRect {
            val x = placement.x.toInt()
            val top = TextPlacements.screenTop(windowHeight, placement).toInt()
            if (measureFont == null) return UiaRect(x, top, 0, 0)
            layout.setText(measureFont, placement.text)
            // 上端は描画の文字の上端と同じにする（TextPlacements.screenTop が、描画の y を上端として扱う）
            return UiaRect(x, top, layout.width.toInt(), layout.height.toInt())
        }
        val geometry = buildList {
            if (hudLine.isNotBlank()) add(placed(TextPlacements.hud(Gdx.graphics.height.toFloat(), hudLine)))
            TextPlacements.panel(width, panelTop, panelLines).filter { it.text.isNotBlank() }.forEach { add(placed(it)) }
            TextPlacements.band(textBlockHeight(bandLines.size), bandLines).filter { it.text.isNotBlank() }.forEach { add(placed(it)) }
            // 入力欄は文字の位置を持たないので、位置は 0 にする
            if (inputLine.isNotBlank()) add(UiaRect(0, 0, 0, 0))
        }
        val elements = UiaElementCatalog().elements(
            hudLine = hudLine,
            panelLines = panelLines,
            bandLines = bandLines,
            inputLine = inputLine,
            geometry = geometry,
        )
        file.publish(
            UiaState(
                clock = overlay.label(),
                guide = ScreenTextFrame.GUIDE,
                input = commands.currentLine(),
                result = commands.lastMessage(),
                roads = snapshot?.roads?.size ?: 0,
                plots = snapshot?.plots?.size ?: 0,
                buildings = snapshot?.buildings?.size ?: 0,
                elements = elements,
            ),
        )
    }

    /*
    {
      "責務": { "drawScreenText": "渡された行を画面の上から順に描く" },
      "処理": ["行ごとに同じ間隔で下へ並べて描く"],
      "引数": { "lines": "画面に出す文字の行（上から順）" },
      "副作用": { "GPU": "文字を描画する（描く箱とフォントは create で用意済み）" },
      "補足": ["都市は未接続のため、案内の文字は操作の方法だけを示す"]
    }
    */
    private fun drawScreenText(lines: List<String>, blockHeight: Float) {
        val spriteBatch = batch ?: return
        val bitmapFont = font ?: return
        // 下の入力欄の上端から一行目を置き、行ごとに同じ間隔で上へ並べる（毎回現在の大きさで座標を作る）
        spriteBatch.begin()
        TextPlacements.band(blockHeight, lines).forEach { bitmapFont.draw(spriteBatch, it.text, it.x, it.y) }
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
        shape?.dispose()
        font?.dispose()
    }

    /*
    {
      "責務": { "projectScreen": "文字と図形の両方を、現在の画面の大きさに合わせて投影する" },
      "処理": ["画面の大きさを読み、文字の投影と図形の投影を同じ座標系にする"],
      "副作用": { "GPU": "投影行列を設定する" }
    }
    */
    private fun projectScreen() {
        val width = Gdx.graphics.width.toFloat()
        val height = Gdx.graphics.height.toFloat()
        val spriteBatch = batch ?: return
        spriteBatch.projectionMatrix.setToOrtho2D(0f, 0f, width, height)
        shape?.projectionMatrix = spriteBatch.projectionMatrix
    }

    /*
    {
      "責務": { "drawBoard": "都市の盤面を、文字の帯の下の領域に収めて描く" },
      "処理": [
        "盤面の写しを読む（無ければ何もしない）",
        "文字の帯の下の領域に、盤面を整数倍のセルで収める",
        "盤面を描く"
      ],
      "引数": { "blockHeight": "上の文字の帯の高さ（ピクセル）。この下の領域に盤面を描く" },
      "副作用": { "GPU": "図形を描画する" },
      "補足": ["盤面は都市の状態を変えない写しを描く"]
    }
    */
    private fun drawBoard(bottomReserved: Float, topReserved: Float) {
        // 描いていない間は、マウスの操作を受けないように記録を消す
        lastGeometry = null
        lastBoard = null
        val snapshot = board() ?: return
        val renderer = boardRenderer ?: return
        // 盤面は右の統計パネルの左側に描く
        val width = Gdx.graphics.width.toFloat() - statisticsWidth()
        val areaHeight = Gdx.graphics.height.toFloat() - topReserved - bottomReserved
        if (areaHeight <= 0f || width <= 0f) return
        val geometry = BoardFit.fit(snapshot.width, snapshot.height, 0f, bottomReserved, width, areaHeight)
        // 画面が小さすぎて一辺 1 ピクセルでも収まらない時は、文字の帯へはみ出さないよう盤面を描かない
        if (geometry.cell * snapshot.width > width || geometry.cell * snapshot.height > areaHeight) return
        renderer.draw(snapshot, geometry)
        lastGeometry = geometry
        lastBoard = snapshot
    }

    /*
    {
      "責務": { "drawTextBackdrop": "文字の帯の領域を半透明の黒で覆い、盤面の上でも文字を読めるようにする" },
      "処理": ["画面の上端から文字の帯の高さまでを、半透明の黒で塗る"],
      "引数": { "blockHeight": "文字の帯の高さ（ピクセル）" },
      "副作用": { "GPU": "図形を描画する" }
    }
    */
    private fun drawTextBackdrop(blockHeight: Float) {
        val boxes = shape ?: return
        val width = Gdx.graphics.width.toFloat()
        boxes.begin(ShapeRenderer.ShapeType.Filled)
        boxes.color = BACKDROP
        boxes.rect(0f, 0f, width, blockHeight)
        boxes.end()
    }

    /*
    {
      "責務": { "statisticsWidth": "右の統計パネルの幅を求める（統計が無ければ 0）" },
      "戻り値": "パネルの幅（ピクセル）"
    }
    */
    private fun statisticsWidth(): Float = if (statistics == null) 0f else PANEL_WIDTH

    /*
    {
      "責務": { "drawStatisticsPanel": "右側に統計パネルを敷き、集計した統計の行を上から並べる" },
      "処理": ["統計が無ければ何もしない", "帯の下の領域の右端に背景を塗る", "統計の文字を行ごとに描く"],
      "引数": { "topReserved": "上に予約した高さ（上部バーと文字の帯）" },
      "副作用": { "画面": "右側に統計パネルを描く" },
      "補足": ["統計の文字は、呼び出すたびに都市の状態から作る"]
    }
    */
    private fun drawStatisticsPanel(bottomReserved: Float, topReserved: Float) {
        val provider = statistics ?: return
        val boxes = shape ?: return
        val spriteBatch = batch ?: return
        val bitmapFont = font ?: return
        val width = Gdx.graphics.width.toFloat()
        val panelTop = Gdx.graphics.height.toFloat() - topReserved
        val panelHeight = panelTop - bottomReserved
        val left = width - PANEL_WIDTH
        if (panelHeight <= 0f) return
        boxes.begin(ShapeRenderer.ShapeType.Filled)
        boxes.color = PANEL_BACKGROUND
        boxes.rect(left, bottomReserved, PANEL_WIDTH, panelHeight)
        boxes.end()
        // 下端より下（基準線が下端から一行分未満）に入る行は描かない
        val fitting = ((panelHeight - TOP_MARGIN - LINE_GAP) / LINE_GAP).toInt() + 1
        // 入る行が一つも無い時は文字を描かない（limitLines は 1 以上を要求するため）
        if (fitting < 1) return
        val rows = ScreenTextLayout.limitLines(provider().lines(), fitting)
        spriteBatch.begin()
        TextPlacements.panel(width, panelTop, rows).forEach { bitmapFont.draw(spriteBatch, it.text, it.x, it.y) }
        spriteBatch.end()
    }

    /*
    {
      "責務": { "drawHud": "画面の一番上に上部バーを敷き、時刻・残高・操作モードを一行で出す" },
      "処理": ["上端に HUD_HEIGHT の帯を塗る", "HudText で作った一行を帯の中に描く"],
      "副作用": { "画面": "上端に上部バーを描く" },
      "補足": ["残高は balance から、操作モードは道路モードの状態から求める"]
    }
    */
    private fun drawHud() {
        val boxes = shape ?: return
        val spriteBatch = batch ?: return
        val bitmapFont = font ?: return
        val width = Gdx.graphics.width.toFloat()
        val top = Gdx.graphics.height.toFloat()
        boxes.begin(ShapeRenderer.ShapeType.Filled)
        boxes.color = HUD_BAR
        boxes.rect(0f, top - HUD_HEIGHT, width, HUD_HEIGHT)
        boxes.end()
        val mode = if (roadMode) "道路" else "区画"
        val text = HudText.line(overlay.label(), balance(), mode)
        spriteBatch.begin()
        TextPlacements.hud(top, text).let { bitmapFont.draw(spriteBatch, it.text, it.x, it.y) }
        spriteBatch.end()
    }

    // テストから余白と帯の色を確かめられるよう、同じモジュールの中だけに公開する
    internal companion object {

    /*
    {
      "責務": { "textBlockHeight": "行数から文字の帯の高さ（ピクセル）を求める" },
      "処理": ["上の余白と行の間隔と下の余白で高さを合わせる"],
      "引数": { "lineCount": "帯に描く行数（0以上）" },
      "戻り値": "帯の高さ（ピクセル）",
      "補足": ["行数が増えても、帯は行を全部含む高さになるため、盤面の上に文字がはみ出さない"]
    }
    */
    internal fun textBlockHeight(lineCount: Int): Float {
        // 文字の行がなければ帯を描かない（高さ 0）
        if (lineCount <= 0) return 0f
        return TOP_MARGIN + LINE_GAP * (lineCount - 1) + BLOCK_PADDING
    }
        // 画面の文字の左端と行の間隔（ピクセル）
        internal const val LEFT = 16f
        const val TOP_MARGIN = 24f
        const val LINE_GAP = 32f
        // 文字の帯の下の余白（ピクセル）。帯の高さに足す
        const val BLOCK_PADDING = 28f

        // 文字の帯に出せる最大の行数（帯が窓の高さの半分を超えないための上限）
        const val MAX_BAND_LINES = 8
        // 文字の帯の後ろの半透明の黒
        internal val BACKDROP = Color(0f, 0f, 0f, 0.6f)

        // 画面の上部バーの高さ（ピクセル）と、その背景の色
        const val HUD_HEIGHT = 36f

        // 右の統計パネルの幅と余白（ピクセル）、その背景の色
        const val PANEL_WIDTH = 440f
        const val PANEL_PADDING = 12f
        internal val PANEL_BACKGROUND = Color(0.08f, 0.09f, 0.11f, 1f)
        internal val HUD_BAR = Color(0.05f, 0.05f, 0.08f, 0.95f)
    }
}
