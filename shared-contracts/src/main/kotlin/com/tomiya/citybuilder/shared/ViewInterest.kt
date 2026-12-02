package com.tomiya.citybuilder.shared

/*
{
  "責務": { "ViewInterest": "表示範囲（カメラが見ている区間）の関心情報を表す読み取り専用の値" },
  "フィールド": { "segmentRaws": "表示対象の区間番号の集合（防御的に複製して保持する）" },
  "処理": ["区間番号の集合を複製して保持する"],
  "副作用": {},
  "補足": ["論理状態を変える情報ではない", "表示の範囲だけを決める"]
}
*/
final data class ViewInterest(val segmentRaws: Set<Long>) {
    // 外部から渡された集合を変更されても影響が出ないように複製する
    val copiedSegments: Set<Long> = segmentRaws.toSet()
}
