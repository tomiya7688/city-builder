#!/usr/bin/env python3
"""tools/check_docs.py の境界を試験する（test_check_docs.py が触れていない分）。

既存の試験（test_check_docs.py）は、正しい文書、要約の項目の不足、H1 の不足、対象外ファイル・除外フォルダを見る。
この試験は次の境界を見る: (1) 空の文書・空のフォルダ・目次(README.md)の有無と大文字小文字、
(2) 冒頭40行の範囲と H1 の書式（「# 」の後の空白など）、(3) 目次からの到達性（連鎖・docs外へのリンク）、
(4) リンク切れ・画像・Windows 絶対パスのリンク、(5) links_of のリンク規則（アンカー・外部・画像・コード・エスケープ）、
(6) main の終了コードと未知のオプション・存在しないフォルダ。
見出しの順序は check_docs の仕様に無いため試験の対象にしない。
期待値は check_docs.py の規則から手で計算したもの。一時の文書と一時のフォルダは tempfile で作り、試験の終了時に削除する。
実行: python3 -m unittest tools/tests/test_check_docs_extra.py -v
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

# 要約を備えた目次の本文（リンク先を書き足して使う）
INDEX_HEAD = "# 目次\n\n- 目的: 目次\n- 状態: 採用\n- 最終確認日: 2026-01-01\n\n"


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


class SummaryBoundaryTest(unittest.TestCase):
    """{"責務": "冒頭の要約と H1 の境界（空の文書、40行目の位置、H1の書式）を確かめる"}"""

    def test_empty_document_lacks_h1_and_all_summary_keys(self):
        """{"処理": "空の本文では H1 と要約の3項目の両方が不足として返ることを確かめる"}"""
        problems = check_docs.check_summary("")

        self.assertEqual(len(problems), 2, msg=problems)
        self.assertTrue(any("H1見出し" in p for p in problems), msg=problems)
        self.assertTrue(
            any(p.endswith("目的・状態・最終確認日") for p in problems), msg=problems
        )

    def test_only_key_outside_first_40_lines_is_reported(self):
        """{"処理": "40行目までに目的と最終確認日があり、41行目にだけ状態がある時、不足は「状態」だけになることを確かめる"}"""
        lines = ["# 機能D"] + ["本文です。"] * 37 + [
            "- 目的: 説明",          # 39行目
            "- 最終確認日: 2026-01-01",  # 40行目
            "- 状態: 採用",          # 41行目（範囲の外）
        ]
        text = "\n".join(lines) + "\n"

        problems = check_docs.check_summary(text)

        self.assertEqual(problems, ["冒頭40行に要約の項目がありません: 状態"])

    def test_keys_on_fortieth_line_are_counted(self):
        """{"処理": "3項目が40行目の1行にまとめて書かれていれば、範囲の内側として不足が出ないことを確かめる"}"""
        lines = ["# 機能C"] + ["本文です。"] * 38 + [
            "- 目的: 説明 状態: 採用 最終確認日: 2026-01-01",  # 40行目
            "本文",  # 41行目
        ]
        text = "\n".join(lines) + "\n"

        self.assertEqual(check_docs.check_summary(text), [])

    def test_key_word_anywhere_in_head_counts_as_present(self):
        """{"処理": "「- 目的:」の形でなく本文中に語があっても、冒頭40行にあれば項目ありとして数えられる（部分一致）ことを確かめる"}"""
        text = "# 機能E\n\nこの文書の状態は採用です。\n目的と最終確認日を書く。\n"

        self.assertEqual(check_docs.check_summary(text), [])

    def test_h1_requires_single_space_and_text(self):
        """{"処理": "「#  」（空白2つ）と「#タイトル」（空白なし）は H1 と認めず、「# 」の後に文字がある時だけ認めることを確かめる"}"""
        keys = "- 目的: a\n- 状態: b\n- 最終確認日: c\n"
        double_space = check_docs.check_summary("#  二つ空白\n\n" + keys)
        no_space = check_docs.check_summary("#タイトル\n\n" + keys)
        proper = check_docs.check_summary("# 正しい\n\n" + keys)

        self.assertTrue(any("H1見出し" in p for p in double_space), msg=double_space)
        self.assertTrue(any("H1見出し" in p for p in no_space), msg=no_space)
        self.assertEqual(proper, [])

    def test_h1_on_later_line_satisfies_the_check(self):
        """{"処理": "H1 が先頭でなく途中の行にあっても（^ は改行の後も一致するため）H1 不足にならないことを確かめる"}"""
        text = "本文の前置きです。\n\n# 後のH1\n\n- 目的: a\n- 状態: b\n- 最終確認日: c\n"

        self.assertEqual(check_docs.check_summary(text), [])

    def test_bom_before_h1_is_removed_when_read_by_check_dir(self):
        """{"処理": "UTF-8 の BOM 付きの文書でも check_dir が BOM を除いて読み、H1 不足の警告が出ないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [機能F](feature-f.md)\n")
            write_file(folder, "feature-f.md", "\ufeff" + VALID_DOC)

            errors, warnings, n = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)
            self.assertEqual(n, 2)


class DocumentSetBoundaryTest(unittest.TestCase):
    """{"責務": "文書の集まりの境界（空のフォルダ・空の文書・目次の有無・到達性・リンク切れ）を確かめる"}"""

    def test_empty_folder_passes_check_dir(self):
        """{"処理": "文書が1つもないフォルダは、目次の警告も出さず文書数0で通ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual(check_docs.check_dir(folder), ([], [], 0))

    def test_empty_folder_main_reports_zero_documents_and_passes(self):
        """{"処理": "文書が0のフォルダを --strict で検査した時、文書数0と「問題なし」で終了コードが 0 になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            with contextlib.redirect_stdout(io.StringIO()) as out:
                code = check_docs.main([folder, "--strict"])

            self.assertEqual(code, 0, msg=out.getvalue())
            self.assertIn("(0 文書)", out.getvalue())
            self.assertIn("問題なし", out.getvalue())

    def test_zero_byte_document_warns_for_h1_and_summary_but_no_error(self):
        """{"処理": "空ファイルの文書は、H1 と要約の3項目の不足を警告し、エラーにはならないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [空](empty.md)\n")
            write_file(folder, "empty.md", "")

            errors, warnings, n = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(n, 2)
            self.assertIn("empty.md: H1見出し(# )がありません", warnings)
            self.assertIn(
                "empty.md: 冒頭40行に要約の項目がありません: 目的・状態・最終確認日",
                warnings,
            )
            self.assertEqual(len(warnings), 2, msg=warnings)

    def test_missing_readme_is_warned_once(self):
        """{"処理": "README.md が無く文書だけあるフォルダでは、目次の警告が1件だけ出て到達性の警告は出ないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "feature-a.md", VALID_DOC)

            errors, warnings, n = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(n, 1)
            self.assertEqual(warnings, ["目次(README.md)がありません: " + folder])

    def test_readme_name_is_matched_case_insensitively(self):
        """{"処理": "Readme.md のように大文字小文字が違う目次でも目次として扱われ、そこから辿れる文書は警告にならないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "Readme.md", INDEX_HEAD + "- [機能A](feature-a.md)\n")
            write_file(folder, "feature-a.md", VALID_DOC)

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)

    def test_readme_without_summary_keys_is_not_warned(self):
        """{"処理": "目次は要約の項目が無くても警告されず（H1 だけ判定される）、H1 があれば指摘が出ないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", "# 目次\n\n- [機能A](feature-a.md)\n")
            write_file(folder, "feature-a.md", VALID_DOC)

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)

    def test_readme_without_h1_is_warned(self):
        """{"処理": "目次に H1 が無いと、目次の H1 不足だけが警告されることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(
                folder,
                "README.md",
                "- [機能A](feature-a.md)\n\n- 目的: x\n- 状態: y\n- 最終確認日: z\n",
            )
            write_file(folder, "feature-a.md", VALID_DOC)

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, ["README.md: H1見出し(# )がありません"])

    def test_unlinked_document_is_reported_as_unreachable(self):
        """{"処理": "目次からリンクされていない文書は「目次から辿れません」の警告になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [A](a.md)\n")
            write_file(folder, "a.md", VALID_DOC)
            write_file(folder, "c.md", VALID_DOC)

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, ["c.md: 目次から辿れません"])

    def test_reachability_follows_a_chain_of_links(self):
        """{"処理": "目次→a→b の連鎖で b は到達できて、c から b へリンクしていても c 自体は到達できないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [A](a.md)\n")
            write_file(folder, "a.md", VALID_DOC + "\n[B](b.md)\n")
            write_file(folder, "b.md", VALID_DOC)
            write_file(folder, "c.md", VALID_DOC + "\n[B](b.md)\n")

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, ["c.md: 目次から辿れません"], msg=warnings)

    def test_link_out_of_docs_folder_is_not_an_error_or_reachability_target(self):
        """{"処理": "docs の外にある実在の .md へのリンクはエラーにも警告にもならず、文書数にも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "outside.md", VALID_DOC)
            write_file(folder, "docs/README.md", INDEX_HEAD + "- [外](../outside.md)\n")

            errors, warnings, n = check_docs.check_dir(os.path.join(folder, "docs"))

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)
            self.assertEqual(n, 1)

    def test_broken_link_is_error_and_fails_main_without_strict(self):
        """{"処理": "存在しないファイルへのリンクはエラーになり、--strict なしでも終了コードが 1 になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [無](missing.md)\n")

            errors, _, _ = check_docs.check_dir(folder)
            self.assertEqual(errors, ["README.md: リンク切れ -> missing.md"])

            with contextlib.redirect_stdout(io.StringIO()) as out:
                code = check_docs.main([folder])
            self.assertEqual(code, 1, msg=out.getvalue())
            self.assertIn("指摘あり", out.getvalue())

    def test_existing_non_markdown_link_is_not_an_error(self):
        """{"処理": "実在する画像など .md 以外へのリンクは、エラーにも到達性の対象にもならないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [絵](pic.png)\n")
            write_file(folder, "pic.png", "not really a png\n")

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(warnings, [], msg=warnings)

    def test_windows_absolute_link_is_warned_not_error(self):
        """{"処理": "C:/ で始まるローカル絶対パスのリンクは、エラーではなく「クラウドで辿れません」の警告になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [絶対](C:/docs/a.md)\n")

            errors, warnings, _ = check_docs.check_dir(folder)

            self.assertEqual(errors, [], msg=errors)
            self.assertEqual(
                warnings,
                ["README.md: ローカル絶対パスのリンクはクラウドで辿れません -> C:/docs/a.md"],
            )

    def test_warnings_alone_do_not_fail_main_without_strict(self):
        """{"処理": "要約の不足だけの文書は、--strict なしの main で終了コード 0 と「問題なし」になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "README.md", INDEX_HEAD + "- [B](feature-b.md)\n")
            write_file(folder, "feature-b.md", "# 機能B\n\n要約なし。\n")

            with contextlib.redirect_stdout(io.StringIO()) as out:
                code = check_docs.main([folder])

            self.assertEqual(code, 0, msg=out.getvalue())
            self.assertIn("問題なし", out.getvalue())
            self.assertNotIn("指摘あり", out.getvalue())


class MainArgumentTest(unittest.TestCase):
    """{"責務": "main の引数の境界（存在しないフォルダ・未知のオプション）を確かめる"}"""

    def test_nonexistent_directory_is_error_and_fails(self):
        """{"処理": "存在しないフォルダを渡すと「ディレクトリがありません」のエラーになり、終了コードが 1 になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            missing = os.path.join(folder, "no_such_dir")
            with contextlib.redirect_stdout(io.StringIO()) as out:
                code = check_docs.main([missing])

            self.assertEqual(code, 1, msg=out.getvalue())
            self.assertIn("エラー: ディレクトリがありません: " + missing, out.getvalue())

    def test_unknown_option_returns_two(self):
        """{"処理": "未知のオプションを渡すと検査せずに終了コード 2 を返すことを確かめる"}"""
        with contextlib.redirect_stdout(io.StringIO()) as out:
            code = check_docs.main(["--verbose"])

        self.assertEqual(code, 2)
        self.assertIn("未知のオプション: --verbose", out.getvalue())


class LinksOfBoundaryTest(unittest.TestCase):
    """{"責務": "links_of のリンク規則（アンカー・外部・画像・コード・エスケープ）の境界を確かめる"}"""

    def test_anchor_external_mail_and_query_only_links_are_skipped(self):
        """{"処理": "#アンカー、https:、mailto:、パスが空になる ?query だけのリンクは取り出されないことを確かめる"}"""
        text = "[a](#top) [b](https://example.com/x) [c](mailto:x@example.com) [d](?q=1)"

        self.assertEqual(check_docs.links_of(text), [])

    def test_anchor_and_query_are_dropped_and_percent_is_decoded(self):
        """{"処理": "#以降と?以降を落とし、%20 を空白に戻し、リンクのタイトル部分を無視することを確かめる"}"""
        text = '[d](sub/e.md#sec?x=1) [f](g%20h.md "題名")'

        self.assertEqual(check_docs.links_of(text), ["sub/e.md", "g h.md"])

    def test_image_fence_and_inline_code_links_are_ignored(self):
        """{"処理": "画像・フェンス内・インラインコードのリンクを除き、通常のリンクだけ残ることを確かめる"}"""
        text = "![m](m.png)\n```\n[k](k.md)\n```\n`[l](l.md)`\n[n](n.md)\n"

        self.assertEqual(check_docs.links_of(text), ["n.md"])

    def test_windows_absolute_path_is_kept_for_the_warning(self):
        """{"処理": "C:/ で始まるリンクは外部スキームとして捨てられず、そのまま取り出されることを確かめる"}"""
        self.assertEqual(check_docs.links_of("[x](C:/docs/a.md)"), ["C:/docs/a.md"])


if __name__ == "__main__":
    unittest.main()
