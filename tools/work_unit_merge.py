#!/usr/bin/env python3
"""PR の CI 結果を判定し、全て成功していれば main へマージする。

判定（ci_verdict）:
  全チェックが completed かつ success なら success（skipped・neutral は成功扱いしない）。
  未完了が一つでもあれば pending。失敗（failure・cancelled・timed_out など）が一つでもあれば failure。
  チェックが一つも無い、または --require で指定した必須の名前が一つでも無ければ pending（まだ登録されていない）。
マージは完全な 40 文字の SHA を指定する（短い SHA は GitHub が 422 で拒否する）。

終了コード: 0 はマージ済み、1 は失敗・無し・エラー、2 は未完了（待って再実行する）。
使い方: python3 tools/work_unit_merge.py --pr <番号> --sha <40文字> [--require <チェック名>]...
"""
import argparse
import json
import re
import subprocess
import sys

REPO = "tomiya7688/city-builder"
SHA_PATTERN = re.compile(r"^[0-9a-f]{40}$")
PASSING = {"success"}


def ci_verdict(check_runs: list[dict], required: tuple[str, ...] = ()) -> str:
    """チェックの一覧から、マージしてよいかの判定を返す。

    処理:
      完了済みで成功以外（失敗）が一つでもあれば failure。
      未完了が一つでもあれば pending。全て成功なら success。
    引数:
      check_runs: GitHub の check-runs 応答の check_runs（status と conclusion を持つ辞書の一覧）。
      required: 必ず成功している必要があるチェックの名前（登録されていなければ pending）。
    戻り値:
      "success"・"pending"・"failure"・"none" のいずれか。
    """
    if not check_runs:
        return "none"
    completed = [run for run in check_runs if run.get("status") == "completed"]
    if any(run.get("conclusion") not in PASSING for run in completed):
        return "failure"
    names = {run.get("name") for run in check_runs}
    if len(completed) < len(check_runs) or any(name not in names for name in required):
        return "pending"
    return "success"


def validate_sha(sha: str) -> None:
    """SHA が完全な 40 文字の小文字の 16 進数かを確かめる。

    引数:
      sha: 検査する SHA。
    エラー:
      ValueError: 40 文字の 16 進数でない時。
    """
    if not SHA_PATTERN.match(sha):
        raise ValueError(f"完全な 40 文字の SHA を指定してください: {sha!r}")


def fetch_check_runs(sha: str) -> list[dict]:
    """gh api で、SHA のチェックの一覧を取る。

    処理:
      --jq で各チェックを一行の JSON にし、行ごとに読む（ページをまたいでも崩れない）。
    引数:
      sha: 対象のコミットの SHA（検査済み）。
    戻り値:
      check_runs の一覧。
    エラー:
      subprocess.CalledProcessError: gh api が失敗した時。
    """
    out = subprocess.run(
        ["gh", "api", f"repos/{REPO}/commits/{sha}/check-runs", "--paginate",
         "--jq", ".check_runs[] | {status, conclusion, name}"],
        check=True, capture_output=True, text=True,
    ).stdout
    return [json.loads(line) for line in out.splitlines() if line.strip()]


def merge_pull(pr: int, sha: str) -> None:
    """PR を、指定した SHA でマージする（通常のマージ）。

    引数:
      pr: PR の番号。
      sha: マージするヘッドの完全な SHA（検査済み）。
    エラー:
      subprocess.CalledProcessError: マージ API が失敗した時。
    """
    subprocess.run(
        ["gh", "api", "-X", "PUT", f"repos/{REPO}/pulls/{pr}/merge",
         "-f", "merge_method=merge", "-f", f"sha={sha}"],
        check=True, capture_output=True, text=True,
    )


def main() -> int:
    """引数を読み、CI を判定して、成功ならマージする。

    戻り値:
      終了コード（0 マージ済み、1 失敗・無し・エラー、2 未完了）。
    """
    parser = argparse.ArgumentParser()
    parser.add_argument("--pr", type=int, required=True, help="PR の番号")
    parser.add_argument("--sha", required=True, help="ヘッドの完全な 40 文字の SHA")
    parser.add_argument("--require", action="append", default=[], help="必ず成功すべきチェックの名前（複数可）")
    args = parser.parse_args()
    try:
        validate_sha(args.sha)
        verdict = ci_verdict(fetch_check_runs(args.sha), tuple(args.require))
    except (ValueError, subprocess.CalledProcessError, json.JSONDecodeError) as error:
        print(f"判定できませんでした: {error}", file=sys.stderr)
        return 1
    print(f"CI の判定: {verdict}")
    if verdict == "pending":
        return 2
    if verdict != "success":
        return 1
    try:
        merge_pull(args.pr, args.sha)
    except subprocess.CalledProcessError as error:
        print(f"マージに失敗しました: {error.stderr}", file=sys.stderr)
        return 1
    print(f"PR #{args.pr} を {args.sha} でマージしました。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
