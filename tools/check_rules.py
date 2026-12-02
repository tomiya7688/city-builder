#!/usr/bin/env python3
"""コーディング規約（docs/CODING_RULES.md）のうち、字句解析で確認できる規則を検査する。

検査する規則:
- R1: 具象クラスを親にしない（親クラスのコンストラクタ呼び出しを禁止）
- R2: 自作の関数名をファイル内で重複させない（オーバーロード禁止）
- R3: 具象クラスに final を明記する（値クラス・抽象・インターフェース等は対象外）
- R8: 公開の宣言が可変のコレクションや配列を返さない・公開しない（起動関数 main の引数は例外）
- UPD: パッケージ間の import が境界を越えない（shared → 他 禁止、process → ui/data 禁止、data → process/ui 禁止、ui → data 禁止）

検査しない（レビューで確認する）: R4 移譲の選択、R5 1クラス1責務、R6 1関数1処理、R7 ネストの深さ。

使い方: python3 tools/check_rules.py [--self-test]
終了コード: 違反なしは 0、違反ありは 1。
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent

# モジュールの所属パッケージと、import してよいパッケージ（shared は依存先なし）
ALLOWED_IMPORTS = {
    "shared": {"shared"},
    "process": {"process", "shared"},
    "data": {"data", "shared"},
    "ui": {"ui", "process", "shared"},
    "desktop": {"desktop", "ui", "process", "data", "shared"},
    "benchmark": {"benchmark", "process", "shared"},
}

CLASS_DECL = re.compile(r"^(?P<indent>\s*)(?P<mods>(?:(?:private|internal|public|protected)\s+)?)(?P<data>data\s+)?class\s+(?P<name>\w+)", re.M)
CLASS_HEADER = re.compile(r"^\s*(?:(?:private|internal|public|final|data|open|abstract|sealed)\s+)*class\s+\w+[^{\n]*", re.M)
SUPER_CALL = re.compile(r":\s*[A-Z]\w*(?:<[^>\n]*>)?\s*\(")
FUN_DECL = re.compile(r"^\s*(?:(?:private|internal|public|protected|override|inline|suspend|operator|infix|tailrec)\s+)*fun\s+(?:<[^>]*>\s+)?(?P<name>\w+)\s*\((?P<params>[^)]*)\)", re.M)
MUTABLE_PUBLIC = re.compile(r"^\s*(?:(?:public|internal|override)\s+)?(?:val|var|fun)\s+[^=\n]*:\s*(?:Mutable(?:List|Map|Set)|Array)<?", re.M)
IMPORT = re.compile(r"^import\s+com\.tomiya\.citybuilder\.(\w+)", re.M)


def module_of(path: pathlib.Path):
    """ファイルのモジュール名（ディレクトリの先頭）を返す。対象外なら None。"""
    parts = path.relative_to(ROOT).parts
    if not parts or parts[0] not in ALLOWED_IMPORTS:
        return None
    return parts[0]


def kotlin_files(base: pathlib.Path):
    """build 配下を除く Kotlin ファイルを列挙する。"""
    return [p for p in base.rglob("*.kt") if "build" not in p.relative_to(ROOT).parts]


def check_source(text: str, module: str, label: str):
    """一つのファイルの内容を検査し、違反の一覧を返す。"""
    problems = []
    # R3: 具象クラスは final を明記する
    for match in CLASS_HEADER.finditer(text):
        header = match.group(0)
        if re.match(r"^\s*(?:(?:private|internal|public|protected|final|data|open|abstract|sealed)\s+)*class", header) is None:
            continue
        if re.search(r"\b(abstract|open|sealed|interface|enum)\b", header):
            continue
        if not re.search(r"\bfinal\b", header):
            problems.append(f"{label}: R3 final が明記されていないクラス: {header.strip()[:80]}")
    # R1: 親クラスのコンストラクタ呼び出し（具象クラスの継承）を禁止する
    for match in CLASS_HEADER.finditer(text):
        header = match.group(0)
        if SUPER_CALL.search(header):
            problems.append(f"{label}: R1 具象クラスを親にしている可能性: {header.strip()[:80]}")
    # R2: 同じファイル内で、同名の関数が別のシグネチャで重複しない（override は対象外）
    seen = {}
    for match in FUN_DECL.finditer(text):
        if "override" in match.group(0):
            continue
        name = match.group("name")
        signature = re.sub(r"\s+", "", match.group("params"))
        seen.setdefault(name, set()).add(signature)
    for name, signatures in seen.items():
        if len(signatures) > 1:
            problems.append(f"{label}: R2 関数 {name} がオーバーロードされています: {sorted(signatures)}")
    # R8: 公開の宣言が可変のコレクション・配列を露出しない
    for match in MUTABLE_PUBLIC.finditer(text):
        line = match.group(0).strip()
        if line.startswith("private"):
            continue
        # 起動関数の引数は言語が決める形式なので例外にする（内部状態の露出ではない）
        if line.startswith("fun main("):
            continue
        problems.append(f"{label}: R8 公開の宣言が可変の型を露出: {line[:80]}")
    # UPD: import が許可された境界の中に限る
    for match in IMPORT.finditer(text):
        target = match.group(1)
        if target not in ALLOWED_IMPORTS.get(module, set()) and target in ALLOWED_IMPORTS:
            problems.append(f"{label}: UPD 境界違反（{module} が {target} を import）")
    return problems


def run_checks():
    """リポジトリ全体を検査し、違反の一覧を返す。"""
    problems = []
    for path in kotlin_files(ROOT):
        module = module_of(path)
        if module is None:
            continue
        label = str(path.relative_to(ROOT))
        text = path.read_text(encoding="utf-8")
        problems.extend(check_source(text, module, label))
    return problems


def self_test():
    """違反の例を与え、検出できることを確かめる（検査の検査）。"""
    bad = (
        "class Bad : Base() {\n"
        "    fun f(a: Int) = a\n"
        "    fun f(a: String) = a\n"
        "    val items: MutableList<Int> = mutableListOf()\n"
        "}\n"
    )
    cases = {
        "R1": check_source(bad, "process", "sample"),
        "R2": check_source(bad, "process", "sample"),
        "R3": check_source(bad, "process", "sample"),
        "R8": check_source(bad, "process", "sample"),
        "UPD": check_source("import com.tomiya.citybuilder.ui.Foo\n", "process", "sample"),
    }
    for rule, found in cases.items():
        if not any(rule in p for p in found):
            print(f"self-test 失敗: {rule} を検出できません")
            return 1
    print("self-test: 全規則が違反を検出できます")
    return 0


def main(argv):
    if "--self-test" in argv:
        return self_test()
    problems = run_checks()
    if problems:
        print("規約違反:")
        for problem in problems:
            print("  " + problem)
        return 1
    print("規約検査: 違反なし")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
