#!/usr/bin/env python3
"""「次」の作業量を検査する。

基準のコミットから今の作業ツリーまでの変更行数（新規・変更・削除の合計）を数え、
目安（既定 5000 行）に届いているかを表示する。届いていない時は終了コードを 1 にする。
届かない理由を書いて報告する場合は --reason を付ける（理由が無いと通さない）。

並列の数は報告者の申告ではなく、計画（--plan）の更新時刻以降に記録（tasks フォルダの *.output）が
作られた数（起動したサブエージェントの数）で決める。--parallel は照合にだけ使う（付ければ記録と一致が要る）。
使い方: python3 tools/work_unit_check.py --base <コミット> --plan <計画の JSON> --tasks-dir <tasks> [--parallel N] [--target 5000] [--reason "理由"]
"""
import argparse
import os
import subprocess
import sys

import agent_model_usage


def changed_lines(base: str) -> tuple[int, int, int]:
    """基準からの追加・削除の行数と、変わったファイル数を返す（生成物は含めない）。"""
    # 作業ツリーの未コミット変更と、基準以降のコミットを両方数える
    out = subprocess.run(
        ["git", "diff", "--numstat", base],
        check=True, capture_output=True, text=True,
    ).stdout
    added = deleted = files = 0
    for line in out.splitlines():
        parts = line.split("\t")
        if len(parts) != 3 or parts[0] == "-":
            continue
        added += int(parts[0])
        deleted += int(parts[1])
        files += 1
    return added, deleted, files


def required_parallel(plan_path: str):
    """計画の JSON から、起動が必要な並列の数を返す。

    引数:
        plan_path: tools/work_unit_start.py が書いた計画の JSON のパス。
    戻り値:
        必要な並列の数（依存の無い候補が 8 件以上なら 8、未満なら候補の数）。読めなければ None。
    副作用:
        ファイルを読むだけ。
    エラー:
        ファイルが無い・JSON でない・形が違う時は None を返す（呼び出し側で止める）。
    """
    import json

    try:
        with open(plan_path, encoding="utf-8") as fh:
            plan = json.load(fh)
        independent = plan["independent"]
    except (OSError, ValueError, KeyError, TypeError):
        return None
    return min(8, len(independent))


def measured_parallel(tasks_dir: str, plan_path: str):
    """計画の更新時刻以降に起動したサブエージェントの数を、記録から数えて返す。

    引数:
        tasks_dir: サブエージェントの記録（*.output）のフォルダのパス。
        plan_path: tools/work_unit_start.py が書いた計画の JSON のパス。その更新時刻を基準にする。
    戻り値:
        起動した数（整数, 0 以上）。計画が読めなければ None。計画の中身（形）は見ない。
    副作用:
        計画と記録のファイルの有無と更新時刻を読むだけ。
    エラー:
        計画が無い・ファイルでない・読めない時は None を返す（呼び出し側で止める）。
    """
    if not os.path.isfile(plan_path) or not os.access(plan_path, os.R_OK):
        return None
    return agent_model_usage.count_launches(tasks_dir, os.path.getmtime(plan_path))


def main() -> int:
    """引数を読み、作業量を表示して目安に届いたかを返す。"""
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True, help="比べる基準のコミット")
    parser.add_argument("--target", type=int, default=5000, help="目安の行数（追加＋削除）")
    parser.add_argument("--reason", default="", help="目安に届かない理由（届かない時に必須）")
    parser.add_argument("--tasks-dir", required=True, help="サブエージェントの記録のフォルダ（起動数と使用割合の検査に使う）")
    parser.add_argument("--min-haiku-share", type=float, default=0.9, help="haiku の下限の割合")
    parser.add_argument("--parallel", type=int, default=None, help="（任意）報告者の申告の並列数。記録から数えた起動数と一致しなければ止める")
    parser.add_argument("--reason-parallel", default="", help="並列の数が 8 未満または 12 を超える時の理由（その時に必須）")
    parser.add_argument("--plan", default="", help="（必須）tools/work_unit_start.py で書いた計画の JSON。その更新時刻以降の記録を起動数として数える")
    args = parser.parse_args()

    # 計画が無い・読めない時は止める（起動数を数える基準の時刻が要る）
    measured = measured_parallel(args.tasks_dir, args.plan) if args.plan else None
    if measured is None:
        print("計画（tools/work_unit_start.py の出力）が要ります。--plan に読める計画の JSON を指定してください")
        return 2
    print(f"起動したサブエージェントの数（記録から数えた）: {measured}")

    # 申告は照合にだけ使う。付けられていて記録と違えば止める
    if args.parallel is not None and args.parallel != measured:
        print(f"申告 {args.parallel} と記録の起動数 {measured} が違います")
        return 2

    # 並列の数（記録から数えた値）を検査する。8〜12 の外で理由が無ければ止める。
    if not (8 <= measured <= 12) and not args.reason_parallel.strip():
        print("並列が 8〜12 の外です。8〜12 件に合わせるか、理由を --reason-parallel に書いてください")
        return 2
    if not (8 <= measured <= 12):
        print(f"並列の理由: {args.reason_parallel}")

    # 計画の依存の無い候補の数（最大 8）まで、並列に起動したかを確かめる。
    needed = required_parallel(args.plan)
    if needed is None:
        print("計画の JSON を読めません。tools/work_unit_start.py で書き直してください")
        return 2
    if measured < needed:
        print(f"計画の依存の無い候補は {needed} 件以上ですが、起動した数は {measured} です。"
              "計画の候補を並列に起動してください")
        return 2

    # 使用割合を先に検査する。下回れば作業量に関係なく止める。
    counts = agent_model_usage.count_models(args.tasks_dir)
    share = agent_model_usage.haiku_share(counts)
    print(f"haiku の割合: {share:.1%}（目安 {args.min_haiku_share:.0%} 以上、件数 {sum(counts.values())}）")
    if sum(counts.values()) and share < args.min_haiku_share:
        print("使用割合の目安を下回っています。サブエージェントを haiku に戻してから報告してください。")
        return 1

    added, deleted, files = changed_lines(args.base)
    total = added + deleted
    print(f"変更ファイル {files} 件 / 追加 {added} 行 / 削除 {deleted} 行 / 合計 {total} 行（目安 {args.target} 行）")
    if total >= args.target:
        print("目安に届いています。")
        return 0
    if args.reason.strip():
        print(f"目安に届きません（不足 {args.target - total} 行）。理由: {args.reason}")
        return 0
    print(f"目安に届きません（不足 {args.target - total} 行）。届かない理由を --reason で書いてください。")
    return 1


if __name__ == "__main__":
    sys.exit(main())
