#!/usr/bin/env python3
"""「次」の報告に貼る表を、既存の検査の結果から作る。

基準のコミット・計画の JSON・サブエージェントの記録フォルダを受け取り、
次の項目を Markdown の表にして標準出力に書く。
- 並列に起動した数（記録から数える。--parallel は任意の照合用）と、依存の無い候補の数（計画の JSON の independent）
- haiku の割合（tools/agent_model_usage.py と同じ数え方）
- 変更行数（追加・削除・合計。tools/work_unit_check.py と同じ数え方）
- 目安（既定 5000 行）に届いたか、と理由（--reason）

既存のスクリプトは変えず、その関数を読むだけにする。
使い方: python3 tools/work_unit_report.py --base <コミット> --plan <計画の JSON> --tasks-dir <記録のフォルダ> [--parallel N] [--target 5000] [--reason "理由"]
"""
import argparse
import json
import sys
from pathlib import Path

# 既存の検査と使用割合の数え方を再利用する（同じ tools フォルダに置く）
sys.path.insert(0, str(Path(__file__).resolve().parent))

import agent_model_usage  # noqa: E402
import work_unit_check  # noqa: E402


def independent_count(plan_path: str) -> int:
    """計画の JSON から、依存の無い候補の数を返す。

    引数:
        plan_path: tools/work_unit_start.py が書いた計画の JSON のパス。
    戻り値:
        independent の件数。
    副作用:
        ファイルを読むだけ。
    エラー:
        ファイルが無い・形が違う時は ValueError にする（呼び出し側で終了させる）。
    """
    try:
        with open(plan_path, encoding="utf-8") as fh:
            plan = json.load(fh)
        return len(plan["independent"])
    except (OSError, ValueError, KeyError, TypeError) as exc:
        raise ValueError(f"計画の JSON を読めません: {plan_path}") from exc


def build_rows(base: str, plan_path: str, tasks_dir: str, parallel: int,
               target: int, reason: str) -> list:
    """報告の表の行（項目と値の組）を作る。

    引数:
        base: 比べる基準のコミット。
        plan_path: 計画の JSON のパス。
        tasks_dir: サブエージェントの記録フォルダ。
        parallel: 記録から数えた並列に起動した数（呼び出し側で求めたもの）。
        target: 目安の行数（追加＋削除）。
        reason: 目安に届かない時の理由（空でもよい）。
    戻り値:
        (項目, 値) の組の一覧。
    副作用:
        git diff を子プロセスで実行し、記録フォルダと計画の JSON を読む。
    エラー:
        計画の JSON が読めない時は ValueError。
    """
    candidates = independent_count(plan_path)
    counts = agent_model_usage.count_models(tasks_dir)
    total_records = sum(counts.values())
    share = agent_model_usage.haiku_share(counts)
    added, deleted, files = work_unit_check.changed_lines(base)
    total = added + deleted
    if total >= target:
        verdict = f"届いた（超過 {total - target} 行）"
    else:
        verdict = f"届かない（不足 {target - total} 行）"
        if reason.strip():
            verdict += f"。理由: {reason.strip()}"
    return [
        ("並列に起動した数", f"{parallel} 件（目安 8〜12 件）"),
        ("依存の無い候補の数", f"{candidates} 件"),
        ("haiku の割合", f"{share:.1%}（記録 {total_records} 件）"),
        ("変更ファイル数", f"{files} 件"),
        ("追加行数", f"{added} 行"),
        ("削除行数", f"{deleted} 行"),
        ("合計行数（追加＋削除）", f"{total} 行（目安 {target} 行）"),
        ("目安に届いたか", verdict),
    ]


def render_table(rows: list) -> str:
    """(項目, 値) の組を Markdown の表の文字列にする。

    引数:
        rows: build_rows が返した組の一覧。
    戻り値:
        ヘッダー付きの Markdown の表（改行区切り）。
    副作用:
        なし。
    補足:
        値の中の「|」は、表が崩れないように全角の「｜」に置き換える。
    """
    lines = ["| 項目 | 値 |", "| --- | --- |"]
    for item, value in rows:
        safe = str(value).replace("|", "｜")
        lines.append(f"| {item} | {safe} |")
    return "\n".join(lines)


def measure_parallel(tasks_dir: str, plan_path: str, given: int | None) -> int:
    """記録から並列に起動した数を求め、任意で渡された申告と照らす。

    引数:
        tasks_dir: サブエージェントの記録のフォルダ。
        plan_path: 計画の JSON のパス（計画の更新時刻より後の記録だけを数える）。
        given: 利用者が --parallel で渡した数。None なら照合しない。
    戻り値:
        記録から数えた並列に起動した数。
    副作用:
        記録フォルダと計画の JSON の更新時刻を読むだけ。
    エラー:
        計画が読めない時（measured_parallel が None）と、申告と記録の数が違う時は ValueError。
    """
    measured = work_unit_check.measured_parallel(tasks_dir, plan_path)
    if measured is None:
        raise ValueError(f"計画が要ります（計画の JSON を読めません: {plan_path}）")
    if given is not None and given != measured:
        raise ValueError(f"--parallel {given} は記録の数 {measured} と違います")
    return measured


def main() -> int:
    """引数を読み、報告の表を標準出力に書く。

    戻り値:
        0（表を書いた）、2（計画が読めない・--parallel が記録と違う・目安の数が不正）。
    副作用:
        標準出力に表を書く。
    """
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True, help="比べる基準のコミット")
    parser.add_argument("--plan", required=True, help="tools/work_unit_start.py で書いた計画の JSON")
    parser.add_argument("--tasks-dir", required=True, help="サブエージェントの記録のフォルダ")
    parser.add_argument("--parallel", type=int, default=None,
                        help="並列の数の照合用（任意。記録の数と違えば終了コード 2）")
    parser.add_argument("--target", type=int, default=5000, help="目安の行数（追加＋削除）")
    parser.add_argument("--reason", default="", help="目安に届かない時の理由")
    args = parser.parse_args()

    if args.parallel is not None and args.parallel < 0:
        print("並列の数は 0 以上で指定してください", file=sys.stderr)
        return 2
    try:
        parallel = measure_parallel(args.tasks_dir, args.plan, args.parallel)
        rows = build_rows(args.base, args.plan, args.tasks_dir,
                          parallel, args.target, args.reason)
    except ValueError as exc:
        print(str(exc), file=sys.stderr)
        return 2
    print(render_table(rows))
    return 0


if __name__ == "__main__":
    sys.exit(main())
