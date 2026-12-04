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
    "integration": {"integration", "process", "data", "shared"},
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


CONTROL_WORDS = re.compile(r"\b(if|else|when|for|while|try)\b")


def strip_comments_and_strings(text: str) -> str:
    """コメントと文字列の中身を空白に置き換える（改行は残す）。波括弧の数え間違いを防ぐ。"""
    out = []
    i, n = 0, len(text)
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if ch == "/" and nxt == "*":
            end = text.find("*/", i + 2)
            end = n if end < 0 else end + 2
            out.append("".join("\n" if c == "\n" else " " for c in text[i:end]))
            i = end
        elif ch == "/" and nxt == "/":
            end = text.find("\n", i)
            end = n if end < 0 else end
            out.append(" " * (end - i))
            i = end
        elif ch == '"':
            j = i + 1
            while j < n and text[j] != '"':
                j += 2 if text[j] == "\\" else 1
            out.append('"' + " " * max(0, j - i - 1) + ('"' if j < n else ""))
            i = j + 1
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def check_nesting(text: str, label: str, limit: int = 2):
    """関数内の制御構造（if/when/for/while/try とそれに続く else）のネストが limit を超える箇所を返す（R7）。

    数え方: 関数の本体の中で、制御構文の波括弧が開いている段数。宣言の括弧は数えない。
    """
    clean = strip_comments_and_strings(text)
    problems = []
    # 各波括弧の種類: ("fun", ...) / ("control", ...) / ("other", ...)
    stack = []
    line_no = 1
    pending_kind = None
    tokens = re.finditer(r"[{}\n]|\b(?:fun|if|else|when|for|while|try)\b", clean)
    last_pos = 0
    line_start_text = ""
    for match in tokens:
        token = match.group(0)
        if token == "\n":
            line_no += 1
            continue
        if token == "{":
            # 直前の語が制御構文なら control、関数宣言なら fun、それ以外は other
            before = clean[last_pos:match.start()]
            words = CONTROL_WORDS.findall(before) + re.findall(r"\bfun\b", before)
            if pending_kind is None:
                pending_kind = "other"
            kind = pending_kind
            stack.append((kind, line_no))
            depth = sum(1 for k, _ in stack if k == "control")
            # 関数の内側だけを数える（最も内側の fun より後の control）
            fun_index = max((i for i, (k, _) in enumerate(stack) if k == "fun"), default=-1)
            inner = sum(1 for k, _ in stack[fun_index + 1:] if k == "control")
            if kind == "control" and inner > limit:
                problems.append(f"{label}:{line_no}: R7 制御構文のネストが {inner} 段（上限 {limit}）")
            pending_kind = None
            last_pos = match.end()
        elif token == "}":
            if stack:
                stack.pop()
            pending_kind = None
            last_pos = match.end()
        else:
            # 制御語・fun の直後の { は、その語の種類を次に開く波括弧へ渡す
            if token == "fun":
                pending_kind = "fun"
            elif token in ("if", "else", "when", "for", "while", "try"):
                pending_kind = "control"
            last_pos = match.end()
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
        problems.extend(check_nesting(text, label))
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
    # Windows の標準出力は cp1252 になることがあるため、日本語の表示のために UTF-8 に固定する
    sys.stdout.reconfigure(encoding="utf-8")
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
