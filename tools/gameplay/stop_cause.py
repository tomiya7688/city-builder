#!/usr/bin/env python3
"""遊びの記録から、住民が止まった期の原因（住宅の空き・雇用の空き・到着・資金）を切り分ける検査スクリプト。

標準ライブラリのみを使う。止まりの検出は stall_check.find_stalls を使う。
止まりの各期で、住宅の空き・雇用の空き・到着数・資金のどれが 0 かを表にする。
記録に無い値は「未記録」とし、原因は判定できない（判定できない）として扱う。
雇用の空きは記録に無いため、jobs から（residents − unemployed）を引いて求める（無職 0 の前提で、就業者は住民全員とみなす）。
"""

# 標準ライブラリのみ使う。
import argparse
import json
import os
import sys

# 同じフォルダの stall_check を読めるようにする。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import stall_check  # noqa: E402

# 原因の候補の名前（表示と判定に使う）。
CAUSE_HOUSING = "住宅の空き"
CAUSE_JOBS = "雇用の空き"
CAUSE_ARRIVALS = "到着"
CAUSE_FUNDS = "資金"
CAUSE_NAMES = (CAUSE_HOUSING, CAUSE_JOBS, CAUSE_ARRIVALS, CAUSE_FUNDS)

# 到着数の記録キー。現在の記録には無いため、無い時は未記録になる。
ARRIVALS_KEY = "arrivals"

# 判定できない時の表示の頭。
UNKNOWN = "判定できない"

# 値が記録に無い時の表示。
MISSING = "未記録"


def load_periods(path):
    """
    {
      "責務": "遊びの記録 JSON から、期の一覧を読む",
      "処理": "ファイルを開いて JSON を読み、periods が配列であることと各期が residents を持つことを確かめる",
      "引数": {"path": "記録 JSON のパス（str）"},
      "戻り値": "期ごとの辞書の一覧（list[dict]）",
      "フィールド": null,
      "副作用": "ファイルを読む（書き込みはしない）",
      "エラー": "ファイルが無ければ FileNotFoundError、形が違えば ValueError",
      "補足": "residents が無い期があれば、どの期かを示して ValueError にする"
    }
    """
    # 記録ファイルを読む。
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    # periods の形を確かめる。
    if not isinstance(data, dict) or not isinstance(data.get("periods"), list):
        raise ValueError("記録に periods（期の配列）がありません: " + path)
    # 各期が辞書で residents を持つかを確かめる。
    for index, period in enumerate(data["periods"], start=1):
        if not isinstance(period, dict) or "residents" not in period:
            raise ValueError("第%d期に residents がありません" % index)
    return data["periods"]


def period_values(period):
    """
    {
      "責務": "1 期の記録から、原因の候補ごとの値を取り出す",
      "処理": "住宅の空き（vacancies）、雇用の空き（jobs − (residents − unemployed)）、到着（arrivals）、資金（treasury）を取り出す",
      "引数": {"period": "1 期の記録（dict）"},
      "戻り値": "候補名から値への辞書（値が無い候補は None）",
      "フィールド": null,
      "副作用": "なし（入力を変えない）",
      "エラー": "なし（必要な値が無い候補は None にする）",
      "補足": "雇用の空きは jobs、unemployed、residents の三つが揃う時だけ求める"
    }
    """
    # 住宅の空きは記録の vacancies をそのまま使う。
    housing = period.get("vacancies")
    # 雇用の空きは、就業者（residents − unemployed）を引いた求人の残り。
    jobs_vacancy = None
    if all(key in period for key in ("jobs", "residents", "unemployed")):
        employed = period["residents"] - period["unemployed"]
        jobs_vacancy = period["jobs"] - employed
    return {
        CAUSE_HOUSING: housing,
        CAUSE_JOBS: jobs_vacancy,
        CAUSE_ARRIVALS: period.get(ARRIVALS_KEY),
        CAUSE_FUNDS: period.get("treasury"),
    }


def judge_cause(values):
    """
    {
      "責務": "1 期の候補の値から、止まりの原因を一つに決める",
      "処理": "値が 0 以下の候補を集め、0 が一つだけで、全候補が記録されている時だけ、その候補を原因とする",
      "引数": {"values": "候補名から値への辞書（period_values の戻り値）"},
      "戻り値": "原因の名前、または「判定できない（理由）」の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "0 が複数、0 が無い、未記録がある、のいずれでも判定できないとする。推測で一つに絞らない"
    }
    """
    # 0 以下の候補と、未記録の候補を分けて集める。
    zeros = [name for name in CAUSE_NAMES if values.get(name) is not None and values[name] <= 0]
    missing = [name for name in CAUSE_NAMES if values.get(name) is None]
    # 0 が一つだけで、全候補が記録されている時だけ原因とする。
    if len(zeros) == 1 and not missing:
        return zeros[0]
    # 判定できない理由を並べる。
    reasons = []
    if len(zeros) > 1:
        reasons.append("0 が複数: " + "、".join(zeros))
    elif not zeros:
        reasons.append("0 の候補が無い")
    if missing:
        reasons.append("未記録: " + "、".join(missing))
    return "%s（%s）" % (UNKNOWN, "、".join(reasons))


def build_rows(periods, n):
    """
    {
      "責務": "止まりの各期について、候補の値と判定を表の行にする",
      "処理": "residents から止まりを検出し、止まりに含まれる各期の候補値と判定を一行にする",
      "引数": {
        "periods": "期ごとの辞書の一覧（list[dict]）",
        "n": "止まりとみなす連続期数（int、1 以上）"
      },
      "戻り値": "期ごとの行の一覧（list[dict]）。各行は 期・住宅の空き・雇用の空き・到着・資金・原因 を持つ",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "n が 1 未満なら ValueError（stall_check.find_stalls の例外）",
      "補足": "止まりが無ければ空の一覧を返す。期は 1 始まり"
    }
    """
    # 止まりを stall_check の検出で求める。
    stalls = stall_check.find_stalls([p["residents"] for p in periods], n)
    rows = []
    # 止まりに含まれる各期の値を行にする。
    for start, end, _value in stalls:
        for index in range(start, end + 1):
            values = period_values(periods[index - 1])
            rows.append({
                "期": index,
                CAUSE_HOUSING: values[CAUSE_HOUSING],
                CAUSE_JOBS: values[CAUSE_JOBS],
                CAUSE_ARRIVALS: values[CAUSE_ARRIVALS],
                CAUSE_FUNDS: values[CAUSE_FUNDS],
                "原因": judge_cause(values),
            })
    return rows


def _cell(value):
    """
    {
      "責務": "表の一つの値を表示用の文字にする",
      "処理": "None を未記録の文字にし、それ以外は文字にする",
      "引数": {"value": "候補の値（int か None）"},
      "戻り値": "表示用の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "表の中で値が無い時に、0 と混同しないよう未記録と書く"
    }
    """
    # 値が無い時は未記録と書き、0 と区別する。
    if value is None:
        return MISSING
    return str(value)


def format_table(rows, n):
    """
    {
      "責務": "止まりの行を Markdown の表の文字にする",
      "処理": "行が無ければその旨を返し、有れば見出しと行を組み立てる",
      "引数": {
        "rows": "期ごとの行の一覧（list[dict]、build_rows の戻り値）",
        "n": "使った連続期数（int）"
      },
      "戻り値": "表示用の複数行の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "列は 期・住宅の空き・雇用の空き・到着・資金・原因 の順"
    }
    """
    # 止まりが無い時は、その旨だけを返す。
    if not rows:
        return "止まりは検出されませんでした（連続 %d 期の基準）" % n
    headers = ["期", CAUSE_HOUSING, CAUSE_JOBS, CAUSE_ARRIVALS, CAUSE_FUNDS, "原因"]
    lines = ["| " + " | ".join(headers) + " |", "|" + "---|" * len(headers)]
    # 各期を一行ずつ書く。
    for row in rows:
        cells = [str(row["期"])] + [_cell(row[name]) for name in headers[1:5]] + [row["原因"]]
        lines.append("| " + " | ".join(cells) + " |")
    return "\n".join(lines)


def build_parser():
    """
    {
      "責務": "コマンドライン引数の定義を作る",
      "処理": "記録のパスと連続期数（-n）を受け付ける引数解析器を作る",
      "引数": null,
      "戻り値": "argparse.ArgumentParser",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "-n の既定値は stall_check.DEFAULT_PERIODS（5）"
    }
    """
    parser = argparse.ArgumentParser(description="止まった期の原因（住宅・雇用・到着・資金）を表にします。")
    parser.add_argument("path", help="遊びの記録 JSON のパス")
    parser.add_argument(
        "-n", "--periods", type=int, default=stall_check.DEFAULT_PERIODS,
        help="止まりとみなす連続期数（既定 %d）" % stall_check.DEFAULT_PERIODS,
    )
    return parser


def main(argv=None):
    """
    {
      "責務": "記録を読み、止まりの原因の表を標準出力に出す入口",
      "処理": "引数を解析し、期を読んで行を作り、表を表示する",
      "引数": {"argv": "引数のリスト（省略時は sys.argv）"},
      "戻り値": "終了コード（int）。正常は 0、入力の誤りは 1",
      "フィールド": null,
      "副作用": "標準出力・標準エラーへ表示する",
      "エラー": "記録が無い、形が違う、N が不正な時は説明を標準エラーに出し 1 を返す",
      "補足": "原因が判定できない期があっても終了コードは 0（判定できない旨を表に書く）"
    }
    """
    args = build_parser().parse_args(argv)
    # 記録を読み、止まりの行を作る。入力の誤りは分かりやすく報告する。
    try:
        periods = load_periods(args.path)
        rows = build_rows(periods, args.periods)
    except FileNotFoundError:
        print("エラー: 記録ファイルが見つかりません: %s" % args.path, file=sys.stderr)
        return 1
    except (ValueError, json.JSONDecodeError) as error:
        print("エラー: %s" % error, file=sys.stderr)
        return 1
    print(format_table(rows, args.periods))
    return 0


if __name__ == "__main__":
    sys.exit(main())
