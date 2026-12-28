#!/usr/bin/env python3
"""サブエージェントの模型の使用割合を数え、目安（既定: haiku が 90% 以上）を下回ったら失敗にする。

データの元: セッションの作業ディレクトリにある tasks/*.output（各サブエージェントの記録）。
各記録の "requestedModel" を数える。haiku の割合が目安未満なら終了コードを 1 にする。
使い方: python3 tools/agent_model_usage.py --tasks-dir <tasks> [--min-haiku-share 0.9]
"""
import argparse
import glob
import json
import os
import re
import sys
from collections import Counter

MODEL_PATTERN = re.compile(r'"requestedModel"\s*:\s*"([^"]+)"')


def count_models(tasks_dir: str) -> Counter:
    """tasks_dir の各 .output から、要求された模型の数を数える。"""
    counts: Counter = Counter()
    for path in glob.glob(os.path.join(tasks_dir, "*.output")):
        with open(path, encoding="utf-8", errors="replace") as handle:
            for match in MODEL_PATTERN.finditer(handle.read()):
                counts[match.group(1)] += 1
    return counts


def haiku_share(counts: Counter) -> float:
    """haiku の割合（0 から 1）を返す。記録が無い時は 1 を返す（判定しない）。"""
    total = sum(counts.values())
    if total == 0:
        return 1.0
    haiku = sum(v for k, v in counts.items() if "haiku" in k)
    return haiku / total


def count_launches(tasks_dir: str, since: float) -> int:
    """tasks_dir の *.output のうち、更新時刻（st_mtime）が since 以降のものの件数を返す。

    引数:
        tasks_dir: サブエージェントの記録（*.output）のフォルダのパス。
        since: 基準の時刻（エポック秒）。この時刻以降に更新された記録だけを数える。
    戻り値:
        件数（整数）。フォルダが無ければ 0。
    副作用:
        ファイルの更新時刻を読むだけ（書き込みはしない）。
    エラー:
        フォルダが無い時は 0 を返す（例外にしない）。
    """
    if not os.path.isdir(tasks_dir):
        return 0
    return sum(
        1 for path in glob.glob(os.path.join(tasks_dir, "*.output"))
        if os.path.getmtime(path) >= since
    )


def main() -> int:
    """引数を読み、割合を表示して、目安を下回ったら 1 を返す。"""
    parser = argparse.ArgumentParser()
    parser.add_argument("--tasks-dir", required=True)
    parser.add_argument("--min-haiku-share", type=float, default=0.9)
    args = parser.parse_args()
    counts = count_models(args.tasks_dir)
    share = haiku_share(counts)
    for model, n in counts.most_common():
        print(f"{model}: {n}")
    print(f"haiku の割合: {share:.1%}（目安 {args.min_haiku_share:.0%} 以上）")
    if share < args.min_haiku_share:
        print("目安を下回っています。次の実装は haiku に寄せ、高度な作業の理由を報告に書いてください。")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
