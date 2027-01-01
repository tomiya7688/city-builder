#!/usr/bin/env python3
"""入力のたびにキャッシュ読み取りの累計を測り、肥大化したら引き継ぎを促す（UserPromptSubmit）。

累計は、記録にある本体の応答の cache_read_input_tokens の合計（同じ応答は一度だけ数える）。
会話の大きさそのものでは判定しない。測れない時は何も出さない。
"""
import json
import sys

LIMIT = 20_000_000


def cache_read_tokens(path):
    per_response = {}
    with open(path, encoding="utf-8") as file:
        for number, line in enumerate(file):
            try:
                record = json.loads(line)
            except ValueError:
                continue
            message = record.get("message")
            usage = message.get("usage") if isinstance(message, dict) else None
            if usage and not record.get("isSidechain"):
                per_response[message.get("id") or number] = usage.get("cache_read_input_tokens") or 0
    return sum(per_response.values())


def main():
    try:
        total = cache_read_tokens(json.load(sys.stdin)["transcript_path"])
    except (OSError, ValueError, KeyError):
        return
    if total > LIMIT:
        print(f"キャッシュ読み取りの累計が約{total // 1_000_000}Mトークンです（上限{LIMIT // 1_000_000}M）。区切りの良い所で "
              ".claude/cloud-rules/HANDOFF.md の手順に従い、新しいセッションへ引き継いでください。")


if __name__ == "__main__":
    main()
