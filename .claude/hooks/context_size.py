#!/usr/bin/env python3
"""入力のたびに会話の大きさを測り、上限を超えたら引き継ぎを促す（UserPromptSubmit）。

大きさは、記録の最後の本体の応答の input + cache_read + cache_creation。測れない時は何も出さない。
"""
import json
import sys

LIMIT = 120_000


def context_tokens(path):
    size = 0
    with open(path, encoding="utf-8") as file:
        for line in file:
            try:
                record = json.loads(line)
            except ValueError:
                continue
            message = record.get("message")
            usage = message.get("usage") if isinstance(message, dict) else None
            if usage and not record.get("isSidechain"):
                size = sum(usage.get(key) or 0 for key in
                           ("input_tokens", "cache_read_input_tokens", "cache_creation_input_tokens"))
    return size


def main():
    try:
        size = context_tokens(json.load(sys.stdin)["transcript_path"])
    except (OSError, ValueError, KeyError):
        return
    if size > LIMIT:
        print(f"会話が約{size // 1000}kトークンです（上限{LIMIT // 1000}k）。区切りの良い所で "
              ".claude/cloud-rules/HANDOFF.md の手順に従い、新しいセッションへ引き継いでください。")


if __name__ == "__main__":
    main()
