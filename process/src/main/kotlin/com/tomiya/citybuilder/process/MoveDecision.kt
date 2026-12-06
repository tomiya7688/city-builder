package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "MoveDecision": "一回の要求の結果を、対象IDの相互排他な四つの集合として表す" },
  "フィールド": {
    "requested": "要求された対象ID集合",
    "allowed": "進入が承認されたID",
    "transition": "Stateを変える必要のあるIDと、その次のState",
    "waiting": "待機するIDと理由",
    "invalid": "存在・所属・版が矛盾するIDと理由"
  },
  "処理": ["四つの集合が互いに重ならず、和が要求IDと一致するか検査する"],
  "エラー": { "IllegalArgumentException": "集合が重なる、または要求IDが欠ける・余分にある" },
  "補足": ["部分承認を正しい結果として扱う。残りは待機かTransitionに振り分ける"]
}
*/
final class MoveDecision(
    val requested: Set<EntityId>,
    val allowed: Set<EntityId>,
    val transition: Map<EntityId, MoveState>,
    val waiting: Map<EntityId, WaitReason>,
    val invalid: Map<EntityId, String>,
) {
    init {
        // 四つの集合の要素数の和が要求数と一致し、かつ和集合が要求と一致すれば互いに重ならない
        val partsSize = allowed.size + transition.size + waiting.size + invalid.size
        val union = HashSet<EntityId>().apply {
            addAll(allowed)
            addAll(transition.keys)
            addAll(waiting.keys)
            addAll(invalid.keys)
        }
        require(partsSize == union.size) { "判定結果の集合が互いに重なっています" }
        require(union == requested) { "判定結果の和が要求IDと一致しません" }
    }
}
