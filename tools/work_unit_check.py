#!/usr/bin/env python3
"""「次」の作業量を検査する。

基準のコミットから今の作業ツリーまでの変更行数（新規・変更・削除の合計）を数え、
目安（既定 5000 行）に届いているかを表示する。届いていない時は終了コードを 1 にする。
届かない理由を書いて報告する場合は --reason を付ける（理由が無いと通さない）。
使い方: python3 tools/work_unit_check.py --base <コミット> [--target 5000] [--reason "理由"]
"""
import argparse
import subprocess
import sys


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


def main() -> int:
    """引数を読み、作業量を表示して目安に届いたかを返す。"""
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True, help="比べる基準のコミット")
    parser.add_argument("--target", type=int, default=5000, help="目安の行数（追加＋削除）")
    parser.add_argument("--reason", default="", help="目安に届かない理由（届かない時に必須）")
    parser.add_argument("--tasks-dir", required=True, help="サブエージェントの記録のフォルダ（使用割合の検査に使う）")
    parser.add_argument("--min-haiku-share", type=float, default=0.9, help="haiku の下限の割合")
    parser.add_argument("--parallel", type=int, default=None, help="この「次」で並列に起動したサブエージェントの数（目安 8〜12）")
    parser.add_argument("--reason-parallel", default="", help="並列の数が 8 未満または 12 を超える時の理由（その時に必須）")
    args = parser.parse_args()

    # 並列の数を先に検査する。未指定、または 8〜12 の外で理由が無ければ止める。
    if args.parallel is None:
        print("並列の数が未指定です（--parallel N を付けてください）")
        return 2
    if not (8 <= args.parallel <= 12) and not args.reason_parallel.strip():
        print("並列が 8〜12 の外です。8〜12 件に合わせるか、理由を --reason-parallel に書いてください")
        return 2
    print(f"並列に起動した数: {args.parallel}（目安 8〜12 件）")
    if not (8 <= args.parallel <= 12):
        print(f"並列の理由: {args.reason_parallel}")

    # 使用割合を先に検査する。下回れば作業量に関係なく止める。
    import agent_model_usage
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
