#!/usr/bin/env python3
"""tools/check_docs.py の check_dir / check_summary / main を試験する。

試験の対象: (1) 正しい設計書（H1と冒頭の要約・目次からのリンクがある）は指摘なしで通る、
(2) 要約の項目が無い、または H1 が無い文書は警告として検出される、
(3) 検査の対象外（.md 以外のファイル、node_modules・.git・generated の中の文書）は無視される。
見出しの順は check_docs の仕様に無いため試験の対象にしない（check_summary は H1 の有無と要約の項目だけを見る）。
一時の Markdown と一時のフォルダは tempfile で作り、試験の終了時に削除する（リポジトリの中には作らない）。
実行: python3 -m unittest tools/tests/test_check_docs.py -v
"""
import contextlib
import io
import os
import sys
import tempfile
import unittest
from pathlib import Path

# 検査するスクリプトの場所（この試験ファイルから見た相対位置）
SCRIPT_PATH = Path(__file__).resolve().parents[1] / "check_docs.py"
# tools ディレクトリを import 経路に入れて、スクリプトの関数を直接呼ぶ
sys.path.insert(0, str(SCRIPT_PATH.parent))

import check_docs  # noqa: E402

# 要約（目的・状態・最終確認日）と H1 を備えた正しい文書の本文
VALID_DOC = (
    "# 機能A\n\n"
    "- 目的: 機能Aを説明する\n"
    "- 状態: 採用\n"
    "- 最終確認日: 2026-01-01\n\n"
    "本文です。\n"
)


def write_file(folder: str, rel: str, text: str) -> Path:
    """{"責務": "一時フォルダの相対パスに文書を書き、そのパスを返す"}

    引数:
        folder: 一時フォルダのパス。
        rel: folder からの相対パス（例: "README.md" や "sub/a.md"）。
        text: ファイルの本文。
    戻り値:
        書いたファイルのパス（Path）。
    副作用:
        folder の中にファイルと必要な親フォルダを作る。
    """
    path = Path(folder) / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    return path


class ValidDocumentTest(unittest.TestCase):
    """{"責務": "正しい設計書が指摘なしで通ることを確かめる"}"""

    def test_valid_document_linked_from_index_passes(self):
        """{"処理": "H1と要約がある文書が目次から辿れる時、errors・warnings が空で文書数が 2 になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- [機能A](feature-a.md)\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n")
            write_file(folder, "feature-a.md", VALID_DOC)

            errors, warnings, n = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=warnings)
            self.assertEqual(warnings, [], msg=errors)
            self.assertEqual(n, 2)

    def test_valid_document_passes_main_in_strict_mode(self):
        """{"処理": "正しい文書だけのフォルダを --strict で検査した時、終了コードが 0 になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- [機能A](feature-a.md)\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n")
            write_file(folder, "feature-a.md", VALID_DOC)

            with contextlib.redirect_stdout(io.StringIO()) as out:
                code = check_docs.main([folder, "--strict"])

            self.assertEqual(code, 0, msg=out.getvalue())
            self.assertIn("問題なし", out.getvalue())


class SummaryProblemTest(unittest.TestCase):
    """{"責務": "要約が無い文書と H1 が無い文書が警告として検出されることを確かめる"}"""

    def test_missing_summary_key_is_reported(self):
        """{"処理": "最終確認日の項目が無い文書で、警告に「最終確認日」が含まれることを確かめる"}"""
        text = "# 機能B\n\n- 目的: 説明\n- 状態: 採用\n\n本文です。\n"

        problems = check_docs.check_summary(text)

        self.assertEqual(len(problems), 1, msg=problems)
        self.assertIn("最終確認日", problems[0])
        self.assertNotIn("目的", problems[0])
        self.assertNotIn("状態", problems[0])

    def test_missing_h1_is_reported(self):
        """{"処理": "H1 が無い文書で、H1 を求める警告が出ることを確かめる"}"""
        text = "## 小見出しだけ\n\n- 目的: 説明\n- 状態: 採用\n- 最終確認日: 2026-01-01\n"

        problems = check_docs.check_summary(text)

        self.assertTrue(any("H1見出し" in p for p in problems), msg=problems)

    def test_document_without_summary_is_warned_by_check_dir(self):
        """{"処理": "要約が無い文書を check_dir で検査した時、その文書の警告が warnings に入りエラーにはならないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- [機能B](feature-b.md)\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n")
            write_file(folder, "feature-b.md", "# 機能B\n\n要約のない本文です。\n")

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=warnings)
            self.assertTrue(
                any(w.startswith("feature-b.md:") and "冒頭40行に要約の項目がありません" in w for w in warnings),
                msg=warnings,
            )

    def test_summary_missing_in_strict_mode_fails_main(self):
        """{"処理": "要約が無い文書を --strict で検査した時、警告がエラーに数えられて終了コードが 1 になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- [機能B](feature-b.md)\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n")
            write_file(folder, "feature-b.md", "# 機能B\n\n要約のない本文です。\n")

            with contextlib.redirect_stdout(io.StringIO()) as out:
                code = check_docs.main([folder, "--strict"])

            self.assertEqual(code, 1, msg=out.getvalue())
            self.assertIn("指摘あり", out.getvalue())


class IgnoredFilesTest(unittest.TestCase):
    """{"責務": "検査の対象外のファイルと除外フォルダの中の文書が無視されることを確かめる"}"""

    def test_non_markdown_files_are_ignored(self):
        """{"処理": ".txt や .py は文書数に入らず、要約が無くても警告を出さないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n")
            write_file(folder, "notes.txt", "要約のないメモです。[壊れ](nope.md)\n")
            write_file(folder, "script.py", "print('hello')\n")

            errors, warnings, n = check_docs.check_dir(folder)

            self.assertEqual(n, 1)
            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)

    def test_documents_in_skipped_folders_are_ignored(self):
        """{"処理": "node_modules・.git・generated の中の文書は、要約がなくリンク切れがあっても文書数にもエラーにも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n")
            for skipped in ("node_modules", ".git", "generated"):
                write_file(folder, skipped + "/bad.md", "要約なし。[壊れ](gone.md)\n")

            errors, warnings, n = check_docs.check_dir(folder)

            self.assertEqual(n, 1)
            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)


if __name__ == "__main__":
    unittest.main()
