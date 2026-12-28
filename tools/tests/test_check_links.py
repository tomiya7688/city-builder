#!/usr/bin/env python3
"""tools/check_links.py の check_document を試験する。

試験の対象: (1) 存在するリンクは missing に入らない、(2) 存在しないリンクは missing に検出される、
(3) http:// や https:// の外部 URL は確認の対象にならない（checked に数えず、missing にも入らない）。
一時の Markdown と一時のフォルダは tempfile で作り、試験の終了時に削除する（リポジトリの中には作らない）。
実行: python3 tools/tests/test_check_links.py
"""
import os
import sys
import tempfile
import unittest
from pathlib import Path

# 検査するスクリプトの場所（この試験ファイルから見た相対位置）
SCRIPT_PATH = Path(__file__).resolve().parents[1] / "check_links.py"
# tools ディレクトリを import 経路に入れて、スクリプトの関数を直接呼ぶ
sys.path.insert(0, str(SCRIPT_PATH.parent))

import check_links  # noqa: E402


def write_document(folder: str, name: str, text: str) -> Path:
    """{"責務": "一時フォルダに Markdown の文書を書き、そのパスを返す"}

    引数:
        folder: 文書を書くフォルダのパス。
        name: 文書のファイル名（例: "doc.md"）。
        text: 文書の本文（Markdown）。
    戻り値:
        書いた文書のパス（Path）。
    副作用:
        folder の中に name の文書を作る。
    """
    path = Path(folder) / name
    path.write_text(text, encoding="utf-8")
    return path


class ExistingLinkTest(unittest.TestCase):
    """{"責務": "存在するリンクが問題として検出されないことを確かめる"}"""

    def test_existing_relative_link_is_not_missing(self):
        """{"処理": "同じフォルダにある target.md へのリンクが missing に入らず、checked に 1 件数えられることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_document(folder, "target.md", "# 対象\n")
            doc = write_document(folder, "doc.md", "see [対象](target.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertNotIn("error", result)
            self.assertEqual(result["checked"], 1)

    def test_existing_link_in_subfolder_is_not_missing(self):
        """{"処理": "サブフォルダにある存在するファイルへのリンクが missing に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            sub = Path(folder) / "docs"
            sub.mkdir()
            write_document(str(sub), "guide.md", "# 手引き\n")
            doc = write_document(folder, "index.md", "[手引き](docs/guide.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)


class MissingLinkTest(unittest.TestCase):
    """{"責務": "存在しないリンクが missing として検出されることを確かめる"}"""

    def test_missing_relative_link_is_detected(self):
        """{"処理": "存在しない nope.md へのリンクが missing に 1 件入り、行番号と対象が記録されることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_document(folder, "doc.md", "first line\nsee [無い](nope.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [{"line": 2, "target": "nope.md"}], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_only_missing_link_among_existing_ones_is_reported(self):
        """{"処理": "存在するリンクと存在しないリンクが混在する時、存在しない方だけが missing に入ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_document(folder, "ok.md", "# ok\n")
            doc = write_document(
                folder, "doc.md", "[ok](ok.md) and [ng](ng.md)\n"
            )

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [{"line": 1, "target": "ng.md"}], msg=result)
            self.assertEqual(result["checked"], 2)


class ExternalUrlTest(unittest.TestCase):
    """{"責務": "http:// や https:// の外部 URL が確認の対象にならないことを確かめる"}"""

    def test_https_and_http_urls_are_not_checked(self):
        """{"処理": "https:// と http:// のリンクが checked にも missing にも skipped にも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_document(
                folder,
                "doc.md",
                "[a](https://example.com/page)\n[b](http://example.com/old)\n",
            )

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["skipped"], [], msg=result)

    def test_external_url_does_not_hide_local_missing_link(self):
        """{"処理": "外部 URL と存在しない相対リンクが同じ文書にある時、外部 URL を無視して相対リンクだけが missing に入ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_document(
                folder,
                "doc.md",
                "[外部](https://example.com/)\n[内部](gone.md)\n",
            )

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [{"line": 2, "target": "gone.md"}], msg=result)
            self.assertEqual(result["checked"], 1)


if __name__ == "__main__":
    unittest.main()
