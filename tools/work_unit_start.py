#!/usr/bin/env python3
"""「次」の開始時に、並列に動かす候補の記録（計画）を作る。

候補の一覧（JSON の配列）を読み、依存の無い候補（depends_on が空）を数える。
依存の無い候補が 8 件未満なら、理由（--reason）が無い限り止まる。
通った時は、基準のコミット・候補・理由を --out の JSON に書く。
`tools/work_unit_check.py --plan <このファイル>` が、この記録と突き合わせる。

候補の JSON の形: [{"name": "作業名", "files": ["変えるファイル"], "depends_on": []}, ...]
使い方: python3 tools/work_unit_start.py --candidates <JSON> --out <計画の JSON> [--reason "理由"]
"""
import argparse
import json
import subprocess
import sys

# 並列の目安の下限（この件数に届かないと理由が要る）
MIN_PARALLEL = 8


def validate_candidates(candidates: list) -> list:
    """候補の一覧の形を確かめ、依存の無い候補だけを返す。

    引数:
        candidates: 読み込んだ JSON の配列。各要素は name・files・depends_on を持つ。
    戻り値:
        依存の無い候補（depends_on が空の辞書）の一覧。
    エラー:
        形が違う、name が無い、同じ name が二度ある時は ValueError。
    補足:
        同じファイルを複数の候補が書く場合は、並列にしないため依存の無い候補から外す。
    """
    if not isinstance(candidates, list):
        raise ValueError("候補は JSON の配列で書いてください")
    names = set()
    independent = []
    claimed_files = set()
    for item in candidates:
        if not isinstance(item, dict) or not str(item.get("name", "")).strip():
            raise ValueError("各候補には name が必要です")
        if item["name"] in names:
            raise ValueError("同じ name の候補が二度あります: " + item["name"])
        names.add(item["name"])
        if item.get("depends_on"):
            continue
        files = set(item.get("files", []))
        # 同じファイルを書く候補は並列にしない（先の候補を残す）
        if files & claimed_files:
            continue
        claimed_files |= files
        independent.append(item)
    return independent


def current_base() -> str:
    """今の HEAD のコミットを返す。

    戻り値:
        HEAD のコミットの文字列。
    副作用:
        git rev-parse を子プロセスで実行する。
    エラー:
        git が失敗すると subprocess.CalledProcessError。
    """
    return subprocess.run(
        ["git", "rev-parse", "HEAD"], check=True, capture_output=True, text=True,
    ).stdout.strip()


def main() -> int:
    """引数を読み、候補を検査して計画の JSON を書く。

    戻り値:
        0（計画を書いた）、2（候補が足りず理由も無い、または形が違う）。
    副作用:
        --out の JSON ファイルを書く。
    """
    parser = argparse.ArgumentParser()
    parser.add_argument("--candidates", required=True, help="候補の JSON 配列のファイル")
    parser.add_argument("--out", required=True, help="計画の JSON の書き出し先")
    parser.add_argument("--reason", default="", help="依存の無い候補が 8 件未満の時の理由")
    args = parser.parse_args()

    with open(args.candidates, encoding="utf-8") as fh:
        candidates = json.load(fh)
    try:
        independent = validate_candidates(candidates)
    except ValueError as exc:
        print(f"候補の形が違います: {exc}")
        return 2

    if len(independent) < MIN_PARALLEL and not args.reason.strip():
        print(f"依存の無い候補が {len(independent)} 件です（目安 {MIN_PARALLEL} 件以上）。"
              "候補を足すか、--reason に理由を書いてください。")
        return 2

    plan = {
        "base": current_base(),
        "independent": [item["name"] for item in independent],
        "reason": args.reason.strip(),
    }
    with open(args.out, "w", encoding="utf-8") as fh:
        json.dump(plan, fh, ensure_ascii=False, indent=2)
    print(f"計画を書きました: {args.out}（依存の無い候補 {len(independent)} 件）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
