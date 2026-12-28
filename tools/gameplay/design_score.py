#!/usr/bin/env python3
"""遊びのゲームデザイン評価を機械的に出す検査スクリプト。

標準ライブラリのみを使う。AI モデルや外部サービスには接続しない。
"""

# 標準ライブラリのみ使う。
import argparse
import json
import sys

# 既定の閾値（総合点がこれ未満なら終了コード 1）。
DEFAULT_THRESHOLD = 60.0

# 建設の増え方で見る直近の期の数。
CONSTRUCTION_WINDOW = 6
# 直近の期で建物が一度も増えなかった時の点。
CONSTRUCTION_FLAT_SCORE = 40.0


def _periods_with(periods, key):
    """
    {
      "責務": "指定の項目を持つ期だけを抜き出す",
      "処理": "項目が無い期は無視するため、キーを持つ期の一覧を返す",
      "引数": {"periods": "期の辞書のリスト", "key": "項目名"},
      "戻り値": "キーを持つ期の辞書のリスト",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "項目が無い期は集計の対象外になる"
    }
    """
    # キーを持つ期だけを残す。
    return [p for p in periods if key in p]


def score_treasury(periods):
    """
    {
      "責務": "資金の安定を 0〜100 点で評価する",
      "処理": "資金が負になった期の数が 0 なら 100 点、それ以外は 0 点",
      "引数": {"periods": "期の辞書のリスト"},
      "戻り値": "点（float）。資金の項目が無ければ None",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "treasury を持つ期が一つも無ければ項目を無視するため None を返す"
    }
    """
    rows = _periods_with(periods, "treasury")
    if not rows:
        return None
    # 資金が負になった期を数える。
    negative = sum(1 for p in rows if p["treasury"] < 0)
    return 100.0 if negative == 0 else 0.0


def score_growth(periods):
    """
    {
      "責務": "成長を 0〜100 点で評価する",
      "処理": "住民の数が最後の期に最初の期より増えていれば 100 点、増えていなければ 0 点",
      "引数": {"periods": "期の辞書のリスト"},
      "戻り値": "点（float）。住民の項目が無ければ None",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "residents を持つ期の中で最初と最後を比べる。期が 1 つだけなら増えていないとして 0 点"
    }
    """
    rows = _periods_with(periods, "residents")
    if not rows:
        return None
    # 最初の期と最後の期の住民数を比べる。
    first = rows[0]["residents"]
    last = rows[-1]["residents"]
    return 100.0 if last > first else 0.0


def score_vacancy(periods):
    """
    {
      "責務": "空室の少なさを 0〜100 点で評価する",
      "処理": "空室の合計が住宅の席（住民の合計と空室の合計の和）のうち占める割合が大きいほど点を下げる",
      "引数": {"periods": "期の辞書のリスト"},
      "戻り値": "点（float）。住宅の項目が無ければ None",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "住宅の期は households か vacancies を持つ期とする。割合 = 空室の合計 ÷（住民の合計 + 空室の合計）、点は max(0, 100 - 割合 * 100)。住民も空室も 0 の時は 100 点"
    }
    """
    housing = [p for p in periods if "households" in p or "vacancies" in p]
    if not housing:
        return None
    # 住宅の期ごとの住民と空室を合計する。項目が無い期は 0 として数える。
    residents = sum(p.get("residents", 0) for p in housing)
    vacancies = sum(p.get("vacancies", 0) for p in housing)
    seats = residents + vacancies
    # 住民も空室も 0 の時は、空いた席が無いとして 100 点にする。
    if seats == 0:
        return 100.0
    # 住宅の席のうち空いている割合（0〜1）。
    ratio = vacancies / seats
    return max(0.0, 100.0 - ratio * 100.0)


def score_employment(periods):
    """
    {
      "責務": "雇用の充足を 0〜100 点で評価する",
      "処理": "失業の合計が雇用の合計より少なければ 100 点、そうでなければ 0 点",
      "引数": {"periods": "期の辞書のリスト"},
      "戻り値": "点（float）。失業または雇用の項目が無ければ None",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "unemployed と jobs の両方を持つ期が無い場合は項目を無視するため None を返す"
    }
    """
    unemployed_rows = _periods_with(periods, "unemployed")
    jobs_rows = _periods_with(periods, "jobs")
    if not unemployed_rows or not jobs_rows:
        return None
    # 失業と雇用をそれぞれ合計して比べる。
    unemployed_total = sum(p["unemployed"] for p in unemployed_rows)
    jobs_total = sum(p["jobs"] for p in jobs_rows)
    return 100.0 if unemployed_total < jobs_total else 0.0


def score_construction(periods):
    """
    {
      "責務": "建設の増え方を 0〜100 点で評価し、停滞した街を減点する",
      "処理": "直近 6 期のうち一期でも建物の数（houses）が前の期より増えていれば 100 点、一度も増えていなければ 40 点",
      "引数": {"periods": "期の辞書のリスト"},
      "戻り値": "点（float）。建物の項目が無ければ None",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "houses を持つ期だけで比べる。増えた期の判定に使う直前の期は、直近 6 期より前の期も使う。期が 1 つだけなら増えていないとして 40 点"
    }
    """
    rows = _periods_with(periods, "houses")
    if not rows:
        return None
    # 直近の期（最大 6 期）について、前の期より建物が増えたかを見る。
    start = max(1, len(rows) - CONSTRUCTION_WINDOW)
    rose = any(rows[i]["houses"] > rows[i - 1]["houses"] for i in range(start, len(rows)))
    return 100.0 if rose else CONSTRUCTION_FLAT_SCORE


# 項目名と評価関数の対応（出力の順番もこの順）。
SCORERS = [
    ("資金の安定", score_treasury),
    ("成長", score_growth),
    ("空室の少なさ", score_vacancy),
    ("雇用の充足", score_employment),
    ("建設の増え方", score_construction),
]


def evaluate(data):
    """
    {
      "責務": "状態の一覧から項目ごとの点と総合点を求める",
      "処理": "各評価関数を呼び、項目が無い（None）ものを除いて平均を取る",
      "引数": {"data": "読み込んだ JSON の辞書（periods キーを持つ）"},
      "戻り値": "項目名から点への辞書と総合点のタプル（評価できる項目が無ければ ValueError）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "periods が無い、リストでない、または評価できる項目が一つも無い時は ValueError",
      "補足": "総合点は評価できた項目の単純平均"
    }
    """
    # 入力の形を確かめる。
    if not isinstance(data, dict) or not isinstance(data.get("periods"), list):
        raise ValueError("入力に periods のリストがありません")
    periods = data["periods"]
    if not all(isinstance(p, dict) for p in periods):
        raise ValueError("periods の各要素は辞書である必要があります")

    scores = {}
    for name, scorer in SCORERS:
        value = scorer(periods)
        # 項目が無い時は無視する。
        if value is not None:
            scores[name] = value
    if not scores:
        raise ValueError("評価できる項目がありません")
    total = sum(scores.values()) / len(scores)
    return scores, total


def main(argv=None):
    """
    {
      "責務": "コマンドラインから評価を実行し、結果を表示する",
      "処理": "--input を読み、項目ごとの点と総合を表示し、総合が閾値未満なら終了コード 1 を返す",
      "引数": {"argv": "コマンドライン引数のリスト（省略時は sys.argv）"},
      "戻り値": "終了コード（0: 閾値以上、1: 閾値未満、2: 入力の誤り）",
      "フィールド": null,
      "副作用": "--input のファイルを読み、標準出力に結果を書く",
      "エラー": "ファイルが読めない、JSON が壊れている、評価できない時は終了コード 2 で標準エラーに出す",
      "補足": "--threshold の既定は 60"
    }
    """
    parser = argparse.ArgumentParser(description="遊びのゲームデザイン評価を出す")
    parser.add_argument("--input", required=True, help="状態の一覧の JSON ファイル")
    parser.add_argument(
        "--threshold", type=float, default=DEFAULT_THRESHOLD, help="総合点の閾値（既定 60）"
    )
    args = parser.parse_args(argv)

    # 入力を読み、評価する。
    try:
        with open(args.input, encoding="utf-8") as f:
            data = json.load(f)
        scores, total = evaluate(data)
    except (OSError, json.JSONDecodeError, ValueError) as e:
        print(f"エラー: {e}", file=sys.stderr)
        return 2

    # 項目ごとの点と総合を表示する。
    for name, value in scores.items():
        print(f"{name}: {value:.1f}")
    print(f"総合: {total:.1f}（閾値 {args.threshold:.1f}）")
    return 1 if total < args.threshold else 0


if __name__ == "__main__":
    sys.exit(main())
