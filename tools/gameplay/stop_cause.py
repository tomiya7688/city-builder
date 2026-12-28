#!/usr/bin/env python3
"""遊びの記録から、住民が入居しなくなった期の原因（住宅の空き・雇用の空き・到着）を切り分ける検査スクリプト。

標準ライブラリのみを使う。止まりの検出は stall_check.find_stalls を使う。
止まりは、期ごとの入居の数（admitted）が 0 の期が連続 N 期（既定 5）続く区間とする。
原因は次の順で決める（期ごと）。
  1. 住宅の空き（vacancies）が 0 なら「住宅の空き」。
  2. 住宅の空きが残り、雇用の空き（jobs − (residents − unemployed)）が 0 なら「雇用の空き」。
  3. どちらも残っていれば「到着」（来る人数が無い）。
資金（treasury）は参考として表に出すだけで、原因の候補にしない。
記録に必要な値が無い時は「判定できない（未記録: 項目）」とし、推測で一つに絞らない。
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

# 入居の数の記録キー（その期に受け入れた住民の人数）。
ADMITTED_KEY = "admitted"

# 表の「入居」列の名前。
COLUMN_ADMITTED = "入居"

# 判定できない時の表示の頭。
UNKNOWN = "判定できない"

# 値が記録に無い時の表示。
MISSING = "未記録"

# 止まりの原因が期により違う時の表示。
MIXED = "期により異なる"


def load_periods(path):
    """
    {
      "責務": "遊びの記録 JSON から、期の一覧を読む",
      "処理": "ファイルを開いて JSON を読み、periods が配列であることと各期が admitted（入居の数）を持つことを確かめる",
      "引数": {"path": "記録 JSON のパス（str）"},
      "戻り値": "期ごとの辞書の一覧（list[dict]）",
      "フィールド": null,
      "副作用": "ファイルを読む（書き込みはしない）",
      "エラー": "ファイルが無ければ FileNotFoundError、形が違えば ValueError",
      "補足": "admitted が無い期、または整数でない期があれば、どの期かを示して ValueError にする（止まりを決められないため）"
    }
    """
    # 記録ファイルを読む。
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    # periods の形を確かめる。
    if not isinstance(data, dict) or not isinstance(data.get("periods"), list):
        raise ValueError("記録に periods（期の配列）がありません: " + path)
    # 各期が辞書で admitted の整数を持つかを確かめる。
    for index, period in enumerate(data["periods"], start=1):
        if not isinstance(period, dict) or ADMITTED_KEY not in period:
            raise ValueError("第%d期に admitted（入居の数）がありません" % index)
        if not isinstance(period[ADMITTED_KEY], int) or isinstance(period[ADMITTED_KEY], bool):
            raise ValueError("第%d期の admitted が整数ではありません" % index)
    return data["periods"]


def period_values(period):
    """
    {
      "責務": "1 期の記録から、表と判定に使う値を取り出す",
      "処理": "住宅の空き（vacancies）、雇用の空き（jobs − (residents − unemployed)）、入居（admitted）、資金（treasury）を取り出す",
      "引数": {"period": "1 期の記録（dict）"},
      "戻り値": "表の列名から値への辞書（値が無い項目は None）",
      "フィールド": null,
      "副作用": "なし（入力を変えない）",
      "エラー": "なし（必要な値が無い項目は None にする）",
      "補足": "雇用の空きは jobs、unemployed、residents の三つが揃う時だけ求める。入居の列は admitted をそのまま使う"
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
        COLUMN_ADMITTED: period.get(ADMITTED_KEY),
        CAUSE_FUNDS: period.get("treasury"),
    }


def judge_cause(values):
    """
    {
      "責務": "止まりの 1 期について、候補の値から原因を一つに決める",
      "処理": "入居が 0 であることを確かめ、住宅の空きが 0 なら住宅、雇用の空きが 0 なら雇用、どちらも残れば到着とする",
      "引数": {"values": "表の列名から値への辞書（period_values の戻り値）"},
      "戻り値": "原因の名前、または「判定できない（理由）」の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "入居・住宅の空き・雇用の空きのどれかが未記録なら判定できないとする。資金は原因にしない"
    }
    """
    # 判定に必要な項目が記録されているかを、先に確かめる。
    admitted = values.get(COLUMN_ADMITTED)
    housing = values.get(CAUSE_HOUSING)
    jobs = values.get(CAUSE_JOBS)
    if admitted is None:
        return "%s（%s: %s）" % (UNKNOWN, MISSING, COLUMN_ADMITTED)
    # 止まりの期は入居が 0 のはず。0 でなければ止まりの判定の対象外として扱う。
    if admitted > 0:
        return "%s（入居が 0 ではありません）" % UNKNOWN
    if housing is None:
        return "%s（%s: %s）" % (UNKNOWN, MISSING, CAUSE_HOUSING)
    # 住宅の空きが 0 なら、住宅が原因。
    if housing <= 0:
        return CAUSE_HOUSING
    if jobs is None:
        return "%s（%s: %s）" % (UNKNOWN, MISSING, CAUSE_JOBS)
    # 住宅の空きが残っていて、雇用の空きが 0 なら、雇用が原因。
    if jobs <= 0:
        return CAUSE_JOBS
    # どちらも残っているのに入居が 0 なら、来る人数（到着）が原因。
    return CAUSE_ARRIVALS


def build_stalls(periods, n):
    """
    {
      "責務": "入居が 0 の期が連続 n 期以上続く止まりを、期の範囲ごとに求める",
      "処理": "admitted が 0 の期を 0、それ以外を 1 の列にして stall_check.find_stalls で区間を求め、値が 0 の区間だけを返す",
      "引数": {
        "periods": "期ごとの辞書の一覧（list[dict]）",
        "n": "止まりとみなす連続期数（int、1 以上）"
      },
      "戻り値": "止まりの一覧。各要素は {開始, 終了, 行} の辞書。行は期ごとの表の行（list[dict]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "n が 1 未満なら ValueError（stall_check.find_stalls の例外）",
      "補足": "期は 1 始まり。止まりが無ければ空の一覧を返す"
    }
    """
    # 入居が 0 の期を 0、それ以外を 1 にして、連続する区間を求める。
    flags = [0 if p[ADMITTED_KEY] == 0 else 1 for p in periods]
    stalls = []
    for start, end, value in stall_check.find_stalls(flags, n):
        # 値 0（入居が 0 の期）の区間だけを止まりとする。
        if value != 0:
            continue
        rows = []
        for index in range(start, end + 1):
            values = period_values(periods[index - 1])
            rows.append({
                "期": index,
                CAUSE_HOUSING: values[CAUSE_HOUSING],
                CAUSE_JOBS: values[CAUSE_JOBS],
                COLUMN_ADMITTED: values[COLUMN_ADMITTED],
                CAUSE_FUNDS: values[CAUSE_FUNDS],
                "原因": judge_cause(values),
            })
        stalls.append({"開始": start, "終了": end, "行": rows})
    return stalls


def stall_cause(rows):
    """
    {
      "責務": "一つの止まりの期の原因を、一つの文字にまとめる",
      "処理": "全期の原因が同じならその原因、違えば期により異なると返す",
      "引数": {"rows": "止まりの期の行の一覧（list[dict]）"},
      "戻り値": "原因の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし（行が空なら判定できないとする）",
      "補足": "期ごとに原因が違う時は、推測で一つに絞らず「期により異なる」と書く"
    }
    """
    # 行が無い時は判定できないとする。
    if not rows:
        return UNKNOWN
    causes = {row["原因"] for row in rows}
    # 全期の原因が同じ時だけ、その原因をまとめの原因とする。
    if len(causes) == 1:
        return causes.pop()
    return MIXED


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


def format_stalls(stalls, n):
    """
    {
      "責務": "止まりの一覧を Markdown の文字にする",
      "処理": "止まりが無ければその旨を返し、有れば止まりごとに期の範囲と原因の見出し、続けて表を組み立てる",
      "引数": {
        "stalls": "止まりの一覧（list[dict]、build_stalls の戻り値）",
        "n": "使った連続期数（int）"
      },
      "戻り値": "表示用の複数行の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "見出しは「第A期〜第B期（C 期）: 原因」の形。表の列は 期・住宅の空き・雇用の空き・入居・資金・原因 の順"
    }
    """
    # 止まりが無い時は、その旨だけを返す。
    if not stalls:
        return "止まりは検出されませんでした（入居 0 が連続 %d 期の基準）" % n
    headers = ["期", CAUSE_HOUSING, CAUSE_JOBS, COLUMN_ADMITTED, CAUSE_FUNDS, "原因"]
    blocks = []
    for stall in stalls:
        rows = stall["行"]
        count = stall["終了"] - stall["開始"] + 1
        title = "第%d期〜第%d期（%d 期）: 原因は %s" % (
            stall["開始"], stall["終了"], count, stall_cause(rows))
        lines = [title, "", "| " + " | ".join(headers) + " |", "|" + "---|" * len(headers)]
        # 各期を一行ずつ書く。
        for row in rows:
            cells = [str(row["期"])] + [_cell(row[name]) for name in headers[1:5]] + [row["原因"]]
            lines.append("| " + " | ".join(cells) + " |")
        blocks.append("\n".join(lines))
    return "\n\n".join(blocks)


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
    parser = argparse.ArgumentParser(description="入居が止まった期の原因（住宅・雇用・到着）を表にします。")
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
      "処理": "引数を解析し、期を読んで止まりを求め、期の範囲と原因つきの表を表示する",
      "引数": {"argv": "引数のリスト（省略時は sys.argv）"},
      "戻り値": "終了コード（int）。正常は 0、入力の誤りは 1",
      "フィールド": null,
      "副作用": "標準出力・標準エラーへ表示する",
      "エラー": "記録が無い、形が違う、admitted が無い、N が不正な時は説明を標準エラーに出し 1 を返す",
      "補足": "原因が判定できない期があっても終了コードは 0（判定できない旨を表に書く）"
    }
    """
    args = build_parser().parse_args(argv)
    # 記録を読み、止まりを求める。入力の誤りは分かりやすく報告する。
    try:
        periods = load_periods(args.path)
        stalls = build_stalls(periods, args.periods)
    except FileNotFoundError:
        print("エラー: 記録ファイルが見つかりません: %s" % args.path, file=sys.stderr)
        return 1
    except (ValueError, json.JSONDecodeError) as error:
        print("エラー: %s" % error, file=sys.stderr)
        return 1
    print(format_stalls(stalls, args.periods))
    return 0


if __name__ == "__main__":
    sys.exit(main())
