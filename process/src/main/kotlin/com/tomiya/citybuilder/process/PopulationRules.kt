package com.tomiya.citybuilder.process

/*
{
  "責務": { "PopulationRules": "住民の受け入れに使う値（一棟あたりの雇用と、一期間に来る人数）を一つにまとめる" },
  "フィールド": {
    "jobsPerBuilding": "非住宅の建物一棟あたりの雇用の数（1 以上）",
    "arrivalsPerPeriod": "一期間に来る住民の数（0 なら受け入れない）"
  },
  "エラー": { "IllegalArgumentException": "雇用が 1 未満、または来る人数が範囲外" }
}
*/
final data class PopulationRules(
    val jobsPerBuilding: Int = CityBalanceReader.DEFAULT_JOBS_PER_BUILDING,
    val arrivalsPerPeriod: Int = 0,
    val arrivalsPerThousandPeriods: Int = arrivalsPerPeriod * 1_000,
) {
    init {
        // 端数を含む指定も、一期間の上限の範囲にする
        require(arrivalsPerThousandPeriods in 0..ResidentArrivals.MAX_PER_PERIOD * 1_000) {
            "1000期間に来る人数は 0 から ${ResidentArrivals.MAX_PER_PERIOD * 1_000} までです: $arrivalsPerThousandPeriods"
        }
        // 雇用は一棟あたり 1 人以上
        require(jobsPerBuilding >= 1) { "一棟あたりの雇用は 1 以上である必要があります: $jobsPerBuilding" }
        // 来る人数は 0 から上限まで
        require(arrivalsPerPeriod in 0..ResidentArrivals.MAX_PER_PERIOD) {
            "一期間に来る人数は 0 から ${ResidentArrivals.MAX_PER_PERIOD} までです: $arrivalsPerPeriod"
        }
    }
}
