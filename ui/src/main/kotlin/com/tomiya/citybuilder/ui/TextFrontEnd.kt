package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SimulationClock
import java.io.BufferedReader
import java.io.PrintStream

/*
{
  "責務": { "TextFrontEnd": "GPUが使えない環境で、同じ操作と表示を文字だけの画面で行う" },
  "フィールド": {
    "clock": "表示元の論理時刻（UIからは進めない）",
    "commands": "一行の入力を処理へ渡す入力の組み立て",
    "input": "操作を読む入力（一行ずつ読み、終端で終了する）",
    "out": "画面の文字を書く先"
  },
  "処理": ["画面の行を出す", "一行を読み、文字を一つずつ入力へ渡して確定する", "入力の終端で終了する"],
  "副作用": { "標準入出力": "読んだ行を入力へ渡し、画面の文字を書く" },
  "補足": ["GPUの画面と同じ文言・並べ方（ScreenTextFrame）を使う", "GPUが無くても、終端までは動く"]
}
*/
final class TextFrontEnd(
    private val clock: SimulationClock,
    private val commands: CommandSession,
    private val input: BufferedReader,
    private val out: PrintStream,
) {
    private val overlay = ClockOverlayText(clock)

    /*
    {
      "責務": { "run": "入力の終端まで、画面を出して一行ずつ操作を受け付ける" },
      "処理": ["画面を出す", "一行読む", "終端なら終える", "文字を入力へ渡して確定する"],
      "戻り値": "終了の値（0は正常終了）",
      "副作用": { "標準入出力": "画面の文字の出力と、入力の読み取り" }
    }
    */
    fun run(): Int {
        render()
        while (true) {
            val line = input.readLine() ?: return 0
            line.forEach { commands.typed(it) }
            commands.enter()
            render()
        }
    }

    /*
    {
      "責務": { "render": "現在の時刻・入力・直前の結果を、行の上限に収めて書く" },
      "処理": ["行を組み立てる", "一行ずつ書く"],
      "副作用": { "標準出力": "行を書く" }
    }
    */
    private fun render() {
        val lines = ScreenTextFrame.lines(overlay.label(), commands.currentLine(), commands.lastMessage())
        lines.forEach { out.println(it) }
        out.println()
    }
}
