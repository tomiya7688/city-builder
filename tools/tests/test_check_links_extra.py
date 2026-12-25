#!/usr/bin/env python3
"""tools/check_links.py の check_document の境界を試験する（test_check_links.py と重ならない部分）。

試験の対象: アンカーだけのリンク、アンカーや問い合わせ付きのリンク、パーセント符号化、
空や動的なパス、コードの中のリンク（インラインとフェンス）、画像リンク、file:・mailto:・
ネットワークパス、絶対パス、フォルダ指定、親フォルダ参照、読めない文書。
一時の Markdown と一時のフォルダは tempfile で作り、試験の終了時に削除する（リポジトリの中には作らない）。
実行: python3 -m unittest tools/tests/test_check_links_extra.py
"""
import sys
import tempfile
import unittest
from pathlib import Path

# 検査するスクリプトの場所（この試験ファイルから見た相対位置）
SCRIPT_PATH = Path(__file__).resolve().parents[1] / "check_links.py"
# tools ディレクトリを import 経路に入れて、スクリプトの関数を直接呼ぶ
sys.path.insert(0, str(SCRIPT_PATH.parent))

import check_links  # noqa: E402


def write_file(folder, name: str, text: str = "# 本文\n") -> Path:
    """{"責務": "一時フォルダにファイルを書き、そのパスを返す"}

    引数:
        folder: 書くフォルダ（str または Path）。
        name: ファイル名（フォルダからの相対パスでもよい）。
        text: 書く本文。
    戻り値:
        書いたファイルのパス（Path）。
    副作用:
        folder の中に name のファイルを作る。
    """
    path = Path(folder) / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    return path


class AnchorAndQueryTest(unittest.TestCase):
    """{"責務": "アンカーと問い合わせ文字列を含むリンクの扱いを確かめる"}"""

    def test_anchor_only_link_is_ignored(self):
        """{"処理": "[x](#intro) のような同じ文書内のアンカーだけのリンクが、checked にも missing にも skipped にも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[節](#intro)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["skipped"], [], msg=result)

    def test_missing_file_with_anchor_is_reported_with_raw_target(self):
        """{"処理": "存在しない nope.md#sec が missing に入り、target に #sec を含む元の文字列が記録されることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[x](nope.md#sec)\n")

            result = check_links.check_document(doc)

            self.assertEqual(
                result["missing"], [{"line": 1, "target": "nope.md#sec"}], msg=result
            )
            self.assertEqual(result["checked"], 1)

    def test_existing_file_with_anchor_is_not_missing(self):
        """{"処理": "存在する ok.md#sec は、ファイルの部分だけで存在を確かめ、missing に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "ok.md")
            doc = write_file(folder, "doc.md", "[x](ok.md#sec)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_query_string_is_removed_before_existence_check(self):
        """{"処理": "ok.md?x=1 の問い合わせ文字列が除かれ、ok.md の存在だけで判定されることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "ok.md")
            doc = write_file(folder, "doc.md", "[x](ok.md?x=1)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_query_only_link_is_skipped_as_empty_path(self):
        """{"処理": "パスの無い [x](?q=1) が dynamic or empty path として skipped に入り、checked に数えられないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[x](?q=1)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(
                result["skipped"],
                [{"line": 1, "target": "?q=1", "reason": "dynamic or empty path"}],
                msg=result,
            )


class EncodingAndPathTest(unittest.TestCase):
    """{"責務": "パーセント符号化・角括弧・タイトル・フォルダ・親フォルダ参照の解決を確かめる"}"""

    def test_percent_encoded_existing_name_is_decoded(self):
        """{"処理": "my%20doc.md が my doc.md に復号されて存在が確かめられ、missing に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "my doc.md")
            doc = write_file(folder, "doc.md", "[x](my%20doc.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_percent_encoded_missing_name_keeps_raw_target(self):
        """{"処理": "存在しない my%20gone.md が missing に入り、target には復号前の文字列が記録されることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[x](my%20gone.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(
                result["missing"], [{"line": 1, "target": "my%20gone.md"}], msg=result
            )

    def test_angle_bracket_target_with_space_is_checked(self):
        """{"処理": "[x](<my doc.md>) の山括弧が外され、空白を含む my doc.md の存在が確かめられることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "my doc.md")
            doc = write_file(folder, "doc.md", "[x](<my doc.md>)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_link_title_is_not_part_of_target(self):
        """{"処理": "[x](ok.md \"題\") のタイトルが対象に含まれず、ok.md だけで判定されることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "ok.md")
            doc = write_file(folder, "doc.md", '[x](ok.md "題")\n')

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_directory_target_counts_as_existing(self):
        """{"処理": "末尾が / のフォルダ指定 [d](docs/) が、フォルダとして存在するなら missing に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            (Path(folder) / "docs").mkdir()
            doc = write_file(folder, "doc.md", "[d](docs/)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_parent_relative_link_is_resolved_from_document_folder(self):
        """{"処理": "sub/doc.md の ../top.md は sub の親を基準に解決され、top.md は存在、../gone.md は missing になることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            write_file(folder, "top.md")
            sub_doc = write_file(folder, "sub/doc.md", "[a](../top.md) [b](../gone.md)\n")

            result = check_links.check_document(sub_doc)

            self.assertEqual(result["checked"], 2, msg=result)
            self.assertEqual(result["missing"], [{"line": 1, "target": "../gone.md"}], msg=result)

    def test_absolute_existing_path_is_checked(self):
        """{"処理": "絶対パスで書かれた存在するファイルが、文書のフォルダに依らず checked に数えられることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            target = write_file(folder, "abs.md")
            doc = write_file(folder, "doc.md", f"[x]({target.as_posix()})\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 1)

    def test_empty_link_target_is_not_matched(self):
        """{"処理": "[x]() のように対象が空のリンクは LINK に一致せず、checked にも missing にも skipped にも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[x]()\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["skipped"], [], msg=result)


class SchemeAndSkipTest(unittest.TestCase):
    """{"責務": "スキームやネットワークパスなど、確認の対象外になるリンクの扱いを確かめる"}"""

    def test_mailto_is_ignored_like_external_url(self):
        """{"処理": "mailto: のリンクが外部 URL と同じく checked・missing・skipped のどれにも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[mail](mailto:a@example.com)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["skipped"], [], msg=result)

    def test_file_uri_is_skipped_as_unsupported(self):
        """{"処理": "file:///tmp/x.md が unsupported file URI として skipped に入り、missing に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[f](file:///tmp/x.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["checked"], 0)
            self.assertEqual(
                result["skipped"],
                [{"line": 1, "target": "file:///tmp/x.md", "reason": "unsupported file URI"}],
                msg=result,
            )

    def test_network_path_is_skipped(self):
        """{"処理": "//server/share/a.md のネットワークパスが network path として skipped に入ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[n](//server/share/a.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(
                result["skipped"],
                [{"line": 1, "target": "//server/share/a.md", "reason": "network path"}],
                msg=result,
            )

    def test_drive_relative_path_is_skipped(self):
        """{"処理": "C:foo.md のドライブ相対パスが drive-relative path として skipped に入ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[d](C:foo.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(
                result["skipped"],
                [{"line": 1, "target": "C:foo.md", "reason": "drive-relative path"}],
                msg=result,
            )

    def test_glob_characters_make_path_dynamic(self):
        """{"処理": "*.md のようなグロブ文字を含むパスが dynamic or empty path として skipped に入り、checked に数えられないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[g](*.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(
                result["skipped"],
                [{"line": 1, "target": "*.md", "reason": "dynamic or empty path"}],
                msg=result,
            )


class CodeContextTest(unittest.TestCase):
    """{"責務": "コードの中のリンクと画像リンクが確認の対象にならないことを確かめる"}"""

    def test_link_inside_inline_code_is_ignored(self):
        """{"処理": "`[x](nope.md)` のようにインラインコードの中にあるリンクが無視され、missing に入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "書式: `[x](nope.md)` の例\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["skipped"], [], msg=result)

    def test_link_inside_backtick_fence_is_ignored_and_line_numbers_continue(self):
        """{"処理": "``` で囲んだ中の nope.md は無視され、閉じた後の同じリンクだけが正しい行番号 5 で missing に入ることを確かめる"}"""
        text = "a\n```\n[x](nope.md)\n```\n[y](nope.md)\n"
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", text)

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 1, msg=result)
            self.assertEqual(result["missing"], [{"line": 5, "target": "nope.md"}], msg=result)

    def test_link_inside_tilde_fence_is_ignored(self):
        """{"処理": "~~~ で囲んだ中のリンクも無視され、checked にも missing にも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "~~~\n[x](nope.md)\n~~~\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)

    def test_image_link_is_not_checked(self):
        """{"処理": "![a](nope.md) の画像リンクは LINK の先頭条件で除外され、checked にも missing にも入らないことを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "![画像](nope.png)\n")

            result = check_links.check_document(doc)

            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)
            self.assertEqual(result["skipped"], [], msg=result)

    def test_two_missing_links_on_one_line_are_both_reported(self):
        """{"処理": "同じ行にある 2 つの存在しないリンクが、両方とも同じ行番号 1 で missing に入ることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            doc = write_file(folder, "doc.md", "[a](nope1.md) と [b](nope2.md)\n")

            result = check_links.check_document(doc)

            self.assertEqual(
                result["missing"],
                [{"line": 1, "target": "nope1.md"}, {"line": 1, "target": "nope2.md"}],
                msg=result,
            )
            self.assertEqual(result["checked"], 2)


class UnreadableDocumentTest(unittest.TestCase):
    """{"責務": "読めない文書が error として報告され、リンクの検査に進まないことを確かめる"}"""

    def test_missing_document_reports_error_and_checks_nothing(self):
        """{"処理": "存在しない文書を渡すと error が入り、checked と missing が 0 と空のままであることを確かめる"}"""
        with tempfile.TemporaryDirectory() as folder:
            absent = Path(folder) / "absent.md"

            result = check_links.check_document(absent)

            self.assertIn("error", result, msg=result)
            self.assertEqual(result["checked"], 0, msg=result)
            self.assertEqual(result["missing"], [], msg=result)


if __name__ == "__main__":
    unittest.main()
