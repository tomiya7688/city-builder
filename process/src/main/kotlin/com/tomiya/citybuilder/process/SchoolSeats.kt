package com.tomiya.citybuilder.process

/*
{
  "責務": { "SchoolSeats": "稼働中の学校の建物の定員を、在学の枠の数として数える" },
  "処理": ["稼働中で学校の用途の建物の定員を合計する", "建設中・改修中・空室・放棄・撤去中の学校は数えない"],
  "フィールド": { "lifecycle": "建物の状態を読む元（読み取りのみ）" },
  "副作用": "なし",
  "補足": ["在学の枠は EducationLedger の schoolSeats に渡す。枠の変化（建設・撤去）への接続は後続の作業で行う"]
}
*/
final class SchoolSeats(private val lifecycle: BuildingLifecycle) {

    /*
    {
      "責務": { "count": "稼働中の学校の定員の合計を返す" },
      "処理": ["建物を読み、稼働中の学校の定員を足す"],
      "戻り値": { "seats": "在学の枠の数（0以上）" }
    }
    */
    fun count(): Long {
        // 稼働中の学校だけを数える（建設中の学校は枠にしない）
        return lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.SCHOOL && it.state == BuildingState.OPERATING }
            .sumOf { it.capacity.toLong() }
    }
}
