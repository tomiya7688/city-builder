#!/usr/bin/env python3
"""「次」の開始時に、並列に動かす候補の記録（計画）を作る。

候補の一覧（JSON の配列）を読み、次の順に確かめる。
1. 候補の形（name・category・同じ name の重複）。
2. 七つの作業の種類（CATEGORY_KEYS）のすべてに、候補が一件以上あるか、理由（--empty）があるか。
3. 依存の無い候補（depends_on が空）が 8 件未満なら、理由（--reason）が無い限り止まる。
通った時は、基準のコミット・候補・理由・カテゴリごとの件数を --out の JSON に書く。
`tools/work_unit_check.py --plan <このファイル>` が、この記録と突き合わせる。

候補の JSON の形: [{"name": "作業名", "category": "作業の種類のキー", "files": ["変えるファイル"], "depends_on": []}, ...]
使い方: python3 tools/work_unit_start.py --candidates <JSON> --out <計画の JSON> [--reason "理由"] [--empty "キー=理由"]
"""
import argparse
import json
import subprocess
import sys

# 並列の目安の下限（この件数に届かないと理由が要る）
MIN_PARALLEL = 8

# 作業の種類のキーと表示名（この順で固定）
CATEGORY_KEYS = {
    "pr_handling": "PR の処理",
    "pr_creation": "PR の作成",
    "design_deepen": "設計を深める",
    "implementation": "実装",
    "evaluate_docs_issue": "評価・分析・設計書更新・Issue 化",
    "issue_review": "Issue の確認",
    "learning": "学習",
}


def validate_candidates(candidates: list) -> list:
    """候補の一覧の形を確かめ、依存の無い候補だけを返す。

    引数:
        candidates: 読み込んだ JSON の配列。各要素は name・category・files・depends_on を持つ。
    戻り値:
        依存の無い候補（depends_on が空の辞書）の一覧。
    エラー:
        形が違う、name が無い、category が作業の種類のキーでない、同じ name が二度ある時は ValueError。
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
        category = item.get("category")
        if not isinstance(category, str) or category not in CATEGORY_KEYS:
            raise ValueError(
                f"候補 {item['name']} の category が作業の種類のキーではありません: {category!r}"
                f"（使えるキー: {', '.join(CATEGORY_KEYS)}）")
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


def count_by_category(candidates: list) -> dict:
    """候補を作業の種類ごとに数える。

    引数:
        candidates: category を持つ候補の辞書の一覧（依存の有無を問わず全件）。
    戻り値:
        キーから件数への辞書。CATEGORY_KEYS の全キーを含み、候補が無ければ 0。
    副作用:
        なし。
    """
    counts = {key: 0 for key in CATEGORY_KEYS}
    for item in candidates:
        counts[item["category"]] += 1
    return counts


def parse_empties(values: list) -> dict:
    """--empty の値（「キー=理由」）を、キーから理由への辞書にする。

    引数:
        values: コマンドラインの --empty の値の一覧。
    戻り値:
        {キー: 理由} の辞書。理由は前後の空白を除いたもの。
    エラー:
        = が無い、キーが作業の種類のキーでない、理由が空白だけの時は ValueError。
    副作用:
        なし。
    補足:
        = は最初の一つで分ける。理由の中に = があっても、そのまま理由になる。
    """
    result = {}
    for raw in values:
        if "=" not in raw:
            raise ValueError(f"--empty は「キー=理由」の形で書いてください: {raw}")
        key, reason = raw.split("=", 1)
        key = key.strip()
        if key not in CATEGORY_KEYS:
            raise ValueError(f"--empty のキーが作業の種類のキーではありません: {key}")
        if not reason.strip():
            raise ValueError(f"--empty の理由が空白だけです: {key}")
        result[key] = reason.strip()
    return result


def check_categories(candidates: list, empties: dict) -> list:
    """候補も理由も無い作業の種類を返す。

    引数:
        candidates: category を持つ候補の辞書の一覧（依存の有無を問わず全件）。
        empties: {キー: 理由} の辞書（parse_empties の戻り値）。
    戻り値:
        候補が一つも無く、かつ理由（空白でない文字列）も無いキーの一覧。CATEGORY_KEYS の順。
    エラー:
        empties に未知のキーがある、または理由が空白だけの時は ValueError。
    副作用:
        なし。
    """
    for key, reason in empties.items():
        if key not in CATEGORY_KEYS:
            raise ValueError(f"未知の作業の種類のキーです: {key}")
        if not str(reason).strip():
            raise ValueError(f"理由が空白だけです: {key}")
    counts = count_by_category(candidates)
    return [key for key in CATEGORY_KEYS
            if counts[key] == 0 and not str(empties.get(key, "")).strip()]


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
        0（計画を書いた）、2（候補の形が違う、カテゴリが足りない、--empty が違う、
        または依存の無い候補が足りず理由も無い）。
    副作用:
        --out の JSON ファイルを書く（通った時だけ）。
    """
    parser = argparse.ArgumentParser()
    parser.add_argument("--candidates", required=True, help="候補の JSON 配列のファイル")
    parser.add_argument("--out", required=True, help="計画の JSON の書き出し先")
    parser.add_argument("--reason", default="", help="依存の無い候補が 8 件未満の時の理由")
    parser.add_argument("--empty", action="append", default=[],
                        help="候補が無い作業の種類の理由（「キー=理由」。繰り返し可）")
    args = parser.parse_args()

    with open(args.candidates, encoding="utf-8") as fh:
        candidates = json.load(fh)
    try:
        independent = validate_candidates(candidates)
    except ValueError as exc:
        print(f"候補の形が違います: {exc}")
        return 2

    try:
        empties = parse_empties(args.empty)
        missing = check_categories(candidates, empties)
    except ValueError as exc:
        print(f"--empty の指定が違います: {exc}")
        return 2
    if missing:
        names = "、".join(CATEGORY_KEYS[key] for key in missing)
        print(f"候補も理由（--empty）も無い作業の種類があります: {names}")
        return 2

    if len(independent) < MIN_PARALLEL and not args.reason.strip():
        print(f"依存の無い候補が {len(independent)} 件です（目安 {MIN_PARALLEL} 件以上）。"
              "候補を足すか、--reason に理由を書いてください。")
        return 2

    counts = count_by_category(candidates)
    plan = {
        "base": current_base(),
        "independent": [item["name"] for item in independent],
        "reason": args.reason.strip(),
        "categories": {
            key: {"candidates": counts[key], "empty": empties.get(key, "")}
            for key in CATEGORY_KEYS
        },
    }
    with open(args.out, "w", encoding="utf-8") as fh:
        json.dump(plan, fh, ensure_ascii=False, indent=2)
    print(f"計画を書きました: {args.out}（依存の無い候補 {len(independent)} 件）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
