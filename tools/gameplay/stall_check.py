#!/usr/bin/env python3
"""遊びの記録から、住民数が増えずに止まった期間を検出する検査スクリプト。

標準ライブラリのみを使う。記録は {"periods": [{"residents": 数, ...}, ...]} の形の JSON を読む。
住民数が連続 N 期（既定 5）同じ値なら止まりとみなし、その期間と値を表示する。
"""

# 標準ライブラリのみ使う。
import argparse
import json
import sys

# 止まりとみなす既定の連続期数。
DEFAULT_PERIODS = 5


def load_residents(path):
    """
    {
      "責務": "遊びの記録 JSON から、期ごとの住民数の一覧を読む",
      "処理": "ファイルを開いて JSON を読み、periods の各期から residents を取り出す",
      "引数": {"path": "記録 JSON のパス（str）"},
      "戻り値": "期の順に並んだ住民数のリスト（list[int]）",
      "フィールド": null,
      "副作用": "ファイルを読む（書き込みはしない）",
      "エラー": "ファイルが無ければ FileNotFoundError、形が違えば ValueError",
      "補足": "residents が無い期があれば ValueError にして、どの期かを示す"
    }
    """
    # 記録ファイルを読む。無ければ呼び出し側に分かりやすいエラーを返す。
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    # periods の形を確かめる。
    if not isinstance(data, dict) or not isinstance(data.get("periods"), list):
        raise ValueError("記録に periods（期の配列）がありません: " + path)
    residents = []
    # 各期の residents を順に取り出す。
    for index, period in enumerate(data["periods"], start=1):
        if not isinstance(period, dict) or "residents" not in period:
            raise ValueError("第%d期に residents がありません" % index)
        residents.append(period["residents"])
    return residents


def find_stalls(residents, n):
    """
    {
      "責務": "住民数の列から、同じ値が n 期以上続く止まりを見つける",
      "処理": "値が変わるたびに連続の区間を区切り、長さが n 以上の区間を返す",
      "引数": {
        "residents": "期の順の住民数（list）",
        "n": "止まりとみなす連続期数（int、1 以上）"
      },
      "戻り値": "(開始期, 終了期, 値) の一覧。期は 1 始まり（list[tuple]）",
      "フィールド": null,
      "副作用": "なし（入力を変えない）",
      "エラー": "n が 1 未満なら ValueError",
      "補足": "列が空なら空の一覧を返す。区間は長さが n 以上のものだけを含む"
    }
    """
    # 期数の指定が正しいかを確かめる。
    if n < 1:
        raise ValueError("連続期数 N は 1 以上にしてください: %d" % n)
    stalls = []
    start = 0
    # 値が変わるまで区間を伸ばし、区切りごとに長さを判定する。
    for i in range(1, len(residents) + 1):
        if i == len(residents) or residents[i] != residents[start]:
            length = i - start
            if length >= n:
                stalls.append((start + 1, i, residents[start]))
            start = i
    return stalls


def format_stalls(stalls, n):
    """
    {
      "責務": "止まりの一覧を人が読む文字列にする",
      "処理": "止まりが無ければその旨、有れば期間ごとに 1 行ずつ作る",
      "引数": {
        "stalls": "(開始期, 終了期, 値) の一覧（list）",
        "n": "使った連続期数（int）"
      },
      "戻り値": "表示用の複数行の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "期は 1 始まりで表示する"
    }
    """
    # 止まりが無い時は、その旨だけを返す。
    if not stalls:
        return "止まりは検出されませんでした（連続 %d 期の基準）" % n
    lines = []
    # 止まりを期間ごとに 1 行にする。
    for start, end, value in stalls:
        lines.append(
            "止まり: 第%d期〜第%d期（%d期連続） 住民 %s人"
            % (start, end, end - start + 1, value)
        )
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
      "補足": "-n の既定値は DEFAULT_PERIODS（5）"
    }
    """
    parser = argparse.ArgumentParser(description="住民数が連続して止まった期間を検出します。")
    parser.add_argument("path", help="遊びの記録 JSON のパス")
    parser.add_argument(
        "-n", "--periods", type=int, default=DEFAULT_PERIODS,
        help="止まりとみなす連続期数（既定 %d）" % DEFAULT_PERIODS,
    )
    return parser


def main(argv=None):
    """
    {
      "責務": "記録を読み、止まりを検出して表示する入口",
      "処理": "引数を解析し、記録を読んで止まりを検出し、結果を標準出力に出す",
      "引数": {"argv": "引数のリスト（省略時は sys.argv）"},
      "戻り値": "終了コード（int）。正常は 0、入力の誤りは 1",
      "フィールド": null,
      "副作用": "標準出力・標準エラーへ表示する",
      "エラー": "記録が無い、形が違う、N が不正な時は説明を標準エラーに出し 1 を返す",
      "補足": "止まりが見つかっても終了コードは 0（検出結果は出力で伝える）"
    }
    """
    args = build_parser().parse_args(argv)
    # 記録を読み、止まりを検出する。入力の誤りは分かりやすく報告する。
    try:
        residents = load_residents(args.path)
        stalls = find_stalls(residents, args.periods)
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
