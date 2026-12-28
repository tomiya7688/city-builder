package com.tomiya.citybuilder.ui

import java.util.concurrent.ConcurrentLinkedQueue

/*
{
  "責務": { "ViewCommandQueue": "視点の命令を、出された順に溜め、描画の時にまとめて取り出す" },
  "処理": [
    "offer で命令を末尾へ足す",
    "drain で溜まっている命令を先頭から全部取り出し、キューを空にする"
  ],
  "補足": [
    "OperationRunner（入力の側）と CityBuilderApp（描画の側）の間をつなぐ",
    "取り出しは描画の一回ごとに行うため、一フレームで取り出された命令は次のフレームへ残らない",
    "ConcurrentLinkedQueue を使い、入力と描画が別の所から触っても壊れないようにする"
  ]
}
*/
final class ViewCommandQueue {
    // 溜めている視点の命令（出された順）
    private val pending = ConcurrentLinkedQueue<ViewCommand>()

    /*
    {
      "責務": { "offer": "視点の命令を末尾へ溜める" },
      "引数": { "command": "溜める視点の命令" },
      "戻り値": {},
      "副作用": { "キュー": "命令を一つ足す" }
    }
    */
    fun offer(command: ViewCommand) {
        pending.add(command)
    }

    /*
    {
      "責務": { "drain": "溜まっている視点の命令を、出された順に全部取り出してキューを空にする" },
      "処理": ["先頭から取り出せなくなるまで取り出す"],
      "戻り値": { "commands": "取り出した命令のリスト（溜まっていなければ空）" },
      "副作用": { "キュー": "取り出した命令を消す" }
    }
    */
    fun drain(): List<ViewCommand> {
        val drained = mutableListOf<ViewCommand>()
        while (true) {
            drained.add(pending.poll() ?: break)
        }
        return drained
    }
}
