# 作業の進め方（簡潔版）

> 旧版（7 カテゴリ棚卸し・8〜12 件並列の起動数カウント）は冗長なため廃止しました。

現在の効率的な開発手順は [.claude/skills/efficient-dev/SKILL.md](../skills/efficient-dev/SKILL.md) を参照してください。

- 優先度・依存関係が満たされた不足機能（`WORK_BACKLOG.json` / `docs/IMPLEMENTATION_ROADMAP.md` / Issue）から進める。
- 検証は `python tools/verify.py --fast` / `--module <name>` / `--full`（または `.\gradlew.bat check`）を使う。
- 勝手なソフトへの制限や、行数・件数のための水増しは行わない。
