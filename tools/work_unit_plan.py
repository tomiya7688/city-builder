#!/usr/bin/env python3
"""「次」の一回分の作業を、作業候補の一覧から選ぶ。

作業候補（.claude/cloud-rules/WORK_BACKLOG.json）の見積もり行数を足し、
目安（既定 5000 行、±10% の範囲）に近づく組を、依存の順を守って選ぶ。
選んだ組と不足を表示する。--check は候補の検査（id・依存・循環・見積もり）だけを行う。

使い方:
  python3 tools/work_unit_plan.py                    # 計画を表示
  python3 tools/work_unit_plan.py --check            # 候補の検査だけ
  python3 tools/work_unit_plan.py --target 5000 --tolerance 0.1 --json
"""
import argparse
import json
import sys
from pathlib import Path

DEFAULT_BACKLOG = Path(".claude/cloud-rules/WORK_BACKLOG.json")
ITEMS_KEY = "項目"


def load_items(path: Path) -> list[dict]:
    """候補ファイルを読み、項目の一覧を返す。

    引数:
      path: 候補の JSON ファイル。
    戻り値:
      項目の辞書の一覧（候補の順のまま）。
    エラー:
      ValueError: 項目キーが無い、または JSON として読めない時。
    """
    data = json.loads(path.read_text(encoding="utf-8"))
    items = data.get(ITEMS_KEY)
    if not isinstance(items, list):
        raise ValueError(f"「{ITEMS_KEY}」の一覧がありません")
    return items


def validate(items: list[dict]) -> None:
    """候補の整合（id の一意、依存の存在、循環、見積もりの正の整数）を検査する。

    引数:
      items: 項目の辞書の一覧。
    エラー:
      ValueError: 不整合が一つでもある時。違反の内容を一行ずつ含める。
    """
    problems: list[str] = []
    ids = [item.get("id") for item in items]
    seen: set[str] = set()
    for item_id in ids:
        if not isinstance(item_id, str) or not item_id:
            problems.append(f"id が空または文字列ではありません: {item_id!r}")
        elif item_id in seen:
            problems.append(f"id が重複しています: {item_id}")
        seen.add(str(item_id))
    known = set(str(i) for i in ids)
    for item in items:
        item_id = item.get("id")
        est = item.get("est_lines")
        if not isinstance(est, int) or isinstance(est, bool) or est <= 0:
            problems.append(f"est_lines は正の整数にしてください: {item_id}")
        if not isinstance(item.get("done", False), bool):
            problems.append(f"done は true/false にしてください: {item_id}")
        for dep in item.get("deps", []):
            if dep not in known:
                problems.append(f"存在しない依存です: {item_id} -> {dep}")
    problems.extend(find_cycles(items))
    if problems:
        raise ValueError("\n".join(problems))


def find_cycles(items: list[dict]) -> list[str]:
    """依存の循環を探し、見つけた循環ごとに一行の説明を返す。

    引数:
      items: 項目の辞書の一覧（依存は deps）。
    戻り値:
      循環の説明の一覧。循環が無ければ空。
    """
    graph = {str(i.get("id")): [str(d) for d in i.get("deps", [])] for i in items}
    state: dict[str, int] = {}  # 0: 未訪問 / 1: 探索中 / 2: 完了
    found: list[str] = []

    def visit(node: str, stack: list[str]) -> None:
        """一つの項目から依存をたどり、探索中に戻ったら循環として記録する。

        引数:
          node: 今見ている項目の id。
          stack: ここまでたどった id の経路。
        """
        state[node] = 1
        for dep in graph.get(node, []):
            if state.get(dep, 0) == 1:
                cycle = stack[stack.index(dep):] + [dep] if dep in stack else [node, dep]
                found.append("依存が循環しています: " + " -> ".join(cycle))
            elif state.get(dep, 0) == 0 and dep in graph:
                visit(dep, stack + [dep])
        state[node] = 2

    for node in graph:
        if state.get(node, 0) == 0:
            visit(node, [node])
    return found


def plan(items: list[dict], target: int, tolerance: float) -> dict:
    """目安に近づく組を、依存の順を守って選ぶ。

    処理:
      未完了の項目から、依存（完了済みか、先に選んだもの）を満たし、
      上限（目安の 1+tolerance 倍）を超えず、合計を目安に近づける項目を一つずつ足す。
      近づかなくなった時点で止める。目安を超える単独の項目は選ばず「大きすぎる」として報告する。
    引数:
      items: 検査済みの項目の一覧。
      target: 目安の行数。
      tolerance: 許容する割合（0.1 なら ±10%）。
    戻り値:
      selected（選んだ項目の id の順）、total（合計行数）、shortfall（目安までの不足。超過は 0）、
      within（許容の範囲に入るか）、oversized（単独で上限を超える id）。
    """
    upper = int(target * (1 + tolerance))
    lower = int(target * (1 - tolerance))
    by_id = {str(i["id"]): i for i in items}
    done = {str(i["id"]) for i in items if i.get("done")}
    oversized = [str(i["id"]) for i in items
                 if not i.get("done") and int(i["est_lines"]) > upper]
    selected: list[str] = []
    total = 0
    while True:
        best: str | None = None
        best_gap = abs(total - target)
        for item in items:  # 候補の順に見て、同じ差なら先の項目を選ぶ
            item_id = str(item["id"])
            if item_id in done or item_id in selected or item_id in oversized:
                continue
            if not all(d in done or d in selected for d in item.get("deps", [])):
                continue
            new_total = total + int(item["est_lines"])
            if new_total > upper:
                continue
            gap = abs(new_total - target)
            if gap < best_gap:
                best, best_gap = item_id, gap
        if best is None:
            break
        selected.append(best)
        total += int(by_id[best]["est_lines"])
    return {
        "selected": selected,
        "total": total,
        "shortfall": max(0, target - total),
        "within": lower <= total <= upper,
        "oversized": oversized,
    }


def main() -> int:
    """引数を読み、候補を検査して計画を表示する。

    戻り値:
      終了コード。候補の検査に失敗した時は 1、それ以外は 0（範囲外は注意として表示のみ）。
    """
    parser = argparse.ArgumentParser()
    parser.add_argument("--backlog", type=Path, default=DEFAULT_BACKLOG, help="候補の JSON")
    parser.add_argument("--target", type=int, default=5000, help="目安の行数")
    parser.add_argument("--tolerance", type=float, default=0.1, help="許容する割合")
    parser.add_argument("--check", action="store_true", help="候補の検査だけを行う")
    parser.add_argument("--json", action="store_true", help="結果を JSON で出す")
    args = parser.parse_args()

    try:
        items = load_items(args.backlog)
        validate(items)
    except (ValueError, OSError, json.JSONDecodeError) as error:
        print(f"候補の検査に失敗しました:\n{error}", file=sys.stderr)
        return 1
    if args.check:
        print(f"候補 {len(items)} 件の検査に成功しました。")
        return 0

    result = plan(items, args.target, args.tolerance)
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        titles = {str(i["id"]): i.get("題名", "") for i in items}
        print(f"目安 {args.target} 行（±{int(args.tolerance * 100)}%）の計画")
        for item_id in result["selected"]:
            est = next(i["est_lines"] for i in items if str(i["id"]) == item_id)
            print(f"  - {item_id}（{est} 行）{titles[item_id]}")
        print(f"合計見積もり {result['total']} 行 / 不足 {result['shortfall']} 行")
        if result["oversized"]:
            print("目安の上限を超えるため分割が必要: " + ", ".join(result["oversized"]))
    if not result["within"]:
        print("注意: 合計が目安の範囲に入りません。候補を増やすか、報告に理由を書いてください。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
