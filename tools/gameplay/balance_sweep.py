#!/usr/bin/env python3
"""遊びの設定を変えて遊びを回し、結果を一覧にする掃引ツール。

標準ライブラリのみを使う。設定は config/city-builder.balance.example を元に、
city.housing.capacity と city.jobs.perBuilding の行だけを置き換えた一時ファイルにする。
遊びの実行は ./gradlew :process:test（PlaythroughRecordTest の記録の試験だけ。固定の定員の試験は除く）に任せ、
記録の JSON を stop_cause（止まりの原因）と design_score（評価）で読んで表にする。
"""

# 標準ライブラリのみ使う。
import argparse
import itertools
import json
import os
import re
import subprocess
import sys
import tempfile

# 同じフォルダの stop_cause と design_score を読めるようにする。
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import design_score  # noqa: E402
import stall_check  # noqa: E402
import stop_cause  # noqa: E402

# リポジトリの根（tools/gameplay の二つ上）。
REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))

# 元になる設定ファイル。
EXAMPLE_BALANCE = os.path.join(REPO_ROOT, "config", "city-builder.balance.example")

# 置き換える設定のキー。
CAPACITY_KEY = "city.housing.capacity"
JOBS_KEY = "city.jobs.perBuilding"
# 開始資金（金庫の初期値）の設定の名前。--funds を指定した時だけ置き換える。
TREASURY_KEY = "city.treasury.start"

# 既定の住宅の定員の並びと、表示用の期の数。
DEFAULT_CAPACITY = "4,6"
DEFAULT_PERIODS = 30

# 開始手順の建物の数の既定（住宅・商業）。どちらかの引数を指定した時だけ使う。
DEFAULT_RESIDENTIAL = "2"
DEFAULT_COMMERCIAL = "1"

# 開始手順の建物の数を Gradle に渡す環境変数の名前。
RESIDENTIAL_ENV = "CITY_OPENING_RESIDENTIAL"
COMMERCIAL_ENV = "CITY_OPENING_COMMERCIAL"

# 遊びの実行に使う Gradle のタスクと試験の指定。
GRADLE_ARGS = [":process:cleanTest", ":process:test", "--tests", "*PlaythroughRecordTest.playthroughRecordIsWrittenWithFundsAndResidents", "-q"]

# 表の列名。
TABLE_COLUMNS = ["組", "定員", "雇用", "期の数", "止まりの期数", "主な原因", "最後の住民", "design_score"]

# 建物の数を指定した時に、雇用の次へ足す列名。
OPENING_COLUMNS = ["住宅", "商業"]

# 値が無い時の表示。
MISSING = "未記録"

# 評価できない時の表示。
UNSCORED = "判定できない"


def parse_int_list(text):
    """
    {
      "責務": "カンマ区切りの整数の並びを読む",
      "処理": "カンマで分け、空白を除いて整数にし、1 以上であることを確かめる",
      "引数": {"text": "例 '4,6'（str）"},
      "戻り値": "整数のリスト（list[int]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "空・整数でない・1 未満の要素があれば ValueError",
      "補足": "重複は取り除かない（指定どおりに試す）"
    }
    """
    # 要素を一つずつ整数にし、範囲を確かめる。
    values = []
    for part in text.split(","):
        part = part.strip()
        if not part:
            raise ValueError("空の値があります: %r" % text)
        try:
            number = int(part)
        except ValueError:
            raise ValueError("整数ではありません: %r" % part)
        if number < 1:
            raise ValueError("1 以上の値を指定してください: %d" % number)
        values.append(number)
    return values


def read_setting(text, key):
    """
    {
      "責務": "設定の文字列から、指定のキーの値を読む",
      "処理": "行頭が 'キー=' の行を探し、'=' の右側の値を前後の空白を除いて返す",
      "引数": {"text": "設定ファイルの全文（str）", "key": "キー名（str）"},
      "戻り値": "値の文字列（str）。キーが無ければ None",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "コメント行（# で始まる行）は対象にしない"
    }
    """
    # 行ごとに、キーで始まる設定行を探す。
    for line in text.splitlines():
        if line.startswith("#") or "=" not in line:
            continue
        name, value = line.split("=", 1)
        if name.strip() == key:
            return value.strip()
    return None


def replace_settings(text, capacity, jobs, funds=None):
    """
    {
      "責務": "設定の全文のうち、定員・雇用・開始資金の行だけを新しい値にする",
      "処理": "行ごとに、キーが city.housing.capacity・city.jobs.perBuilding・city.treasury.start の行の値を置き換え、他の行はそのまま残す",
      "引数": {
        "text": "元の設定ファイルの全文（str）",
        "capacity": "住宅の定員（int）",
        "jobs": "建物一棟あたりの雇用（int）。None なら雇用の行は変えない",
        "funds": "開始資金（int）。None なら開始資金の行は変えない"
      },
      "戻り値": "置き換え後の設定の全文（str）",
      "フィールド": null,
      "副作用": "なし（引数の文字列は変えない）",
      "エラー": "定員の行が無ければ ValueError。雇用・開始資金は指定した時に行が無ければ ValueError（黙って足さない）",
      "補足": "改行の形（行末の改行）は元のまま残す"
    }
    """
    # 置き換える行を見つけ、見つかったキーを記録する。
    found = set()
    out = []
    for line in text.splitlines(keepends=True):
        stripped = line.rstrip("\r\n")
        newline = line[len(stripped):]
        if "=" in stripped and not stripped.startswith("#"):
            name, _ = stripped.split("=", 1)
            key = name.strip()
            if key == CAPACITY_KEY:
                line = "%s=%d%s" % (name, capacity, newline)
                found.add(key)
            elif key == JOBS_KEY and jobs is not None:
                line = "%s=%d%s" % (name, jobs, newline)
                found.add(key)
            elif key == TREASURY_KEY and funds is not None:
                line = "%s=%d%s" % (name, funds, newline)
                found.add(key)
        out.append(line)
    # 定員の行は必ず必要。無ければ元の設定が想定と違うので止める。
    if CAPACITY_KEY not in found:
        raise ValueError("設定に %s の行がありません" % CAPACITY_KEY)
    if jobs is not None and JOBS_KEY not in found:
        raise ValueError("設定に %s の行がありません" % JOBS_KEY)
    if funds is not None and TREASURY_KEY not in found:
        raise ValueError("設定に %s の行がありません" % TREASURY_KEY)
    return "".join(out)


def make_combos(capacities, jobs_list, residentials=None, commercials=None, funds_list=None):
    """
    {
      "責務": "試す組（定員・雇用・住宅・商業・開始資金の組み合わせ）の一覧を作る",
      "処理": "定員・雇用・住宅・商業・開始資金の並びの直積を、定員を一番外側にして並べる",
      "引数": {
        "capacities": "定員の整数リスト",
        "jobs_list": "雇用の整数リスト。指定無しなら [None]",
        "residentials": "開始手順の住宅の棟数のリスト。指定無しなら [None]",
        "commercials": "開始手順の商業の棟数のリスト。指定無しなら [None]",
        "funds_list": "開始資金の整数リスト。指定無しなら [None]"
      },
      "戻り値": "組の辞書の一覧。各要素は {capacity, jobs, residential, commercial, funds}（list[dict]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "jobs・residential・commercial・funds が None の組は、設定ファイルや既定の値をそのまま使う（環境変数は足さない）"
    }
    """
    if residentials is None:
        residentials = [None]
    if commercials is None:
        commercials = [None]
    if funds_list is None:
        funds_list = [None]
    return [
        {"capacity": c, "jobs": j, "residential": r, "commercial": m, "funds": f}
        for c, j, r, m, f in itertools.product(capacities, jobs_list, residentials, commercials, funds_list)
    ]


def opening_lists(residential_text, commercial_text):
    """
    {
      "責務": "開始手順の住宅・商業の並びを、引数の指定から作る",
      "処理": "どちらも None なら [None] の組を返す。どちらかの指定があれば、指定の無い方は既定（住宅 2・商業 1）を使って並びにする",
      "引数": {
        "residential_text": "--residential の値（str）。指定無しなら None",
        "commercial_text": "--commercial の値（str）。指定無しなら None"
      },
      "戻り値": "(住宅の整数リスト, 商業の整数リスト) のタプル。建物の数を指定しない時は ([None], [None])",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "並びの読み取りに失敗すれば ValueError（parse_int_list と同じ）",
      "補足": "住宅と商業は片方だけの指定でも、両方の値を Gradle に渡す"
    }
    """
    if residential_text is None and commercial_text is None:
        return [None], [None]
    residential = DEFAULT_RESIDENTIAL if residential_text is None else residential_text
    commercial = DEFAULT_COMMERCIAL if commercial_text is None else commercial_text
    return parse_int_list(residential), parse_int_list(commercial)


def opening_env(combo):
    """
    {
      "責務": "組の開始手順の建物の数を、Gradle に渡す環境変数の辞書にする",
      "処理": "組の住宅が None なら空の辞書を返す。None でなければ CITY_OPENING_RESIDENTIAL と CITY_OPENING_COMMERCIAL を文字列の値で入れる",
      "引数": {"combo": "組の辞書（capacity, jobs, residential, commercial）"},
      "戻り値": "環境変数の名前から値への辞書（dict）。建物の数の指定が無ければ空",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "引数を省いた組は空の辞書になり、環境変数は足されない"
    }
    """
    if combo.get("residential") is None:
        return {}
    return {RESIDENTIAL_ENV: str(combo["residential"]), COMMERCIAL_ENV: str(combo["commercial"])}


def table_columns(opening):
    """
    {
      "責務": "表の列名の一覧を、建物の数を出すかどうかで決める",
      "処理": "opening が真なら、雇用の次に住宅と商業を入れた列名の一覧を返す。偽なら TABLE_COLUMNS の複製を返す",
      "引数": {"opening": "建物の数を指定した掃引かどうか（bool）"},
      "戻り値": "列名のリスト（list[str]）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "偽の時は既存の表と同じ列になる"
    }
    """
    if not opening:
        return list(TABLE_COLUMNS)
    index = TABLE_COLUMNS.index("雇用") + 1
    return TABLE_COLUMNS[:index] + OPENING_COLUMNS + TABLE_COLUMNS[index:]


def write_balance(example_text, combo, folder):
    """
    {
      "責務": "一組分の一時の設定ファイルを作り、書き換えた値を読み直して確かめる",
      "処理": "置き換えた設定を folder/balance.properties に書き、定員と雇用の値を読み直して組と一致するかを見る",
      "引数": {
        "example_text": "元の設定の全文（str）",
        "combo": "組の辞書（capacity, jobs）",
        "folder": "一時ファイルを置くフォルダ（str）。無ければ作る"
      },
      "戻り値": "書いた設定ファイルのパス（str）",
      "フィールド": null,
      "副作用": "folder にファイルを書く",
      "エラー": "置き換えに失敗、または読み直しの値が組と違えば ValueError",
      "補足": "雇用が None の組は、読み直しの雇用の確認を元の設定の値と比べる"
    }
    """
    os.makedirs(folder, exist_ok=True)
    text = replace_settings(example_text, combo["capacity"], combo["jobs"], combo.get("funds"))
    # 書き換え後の値を読み直して、組と一致するかを確かめる。
    if read_setting(text, CAPACITY_KEY) != str(combo["capacity"]):
        raise ValueError("定員の書き換えが一致しません")
    expected_jobs = str(combo["jobs"]) if combo["jobs"] is not None else read_setting(example_text, JOBS_KEY)
    if read_setting(text, JOBS_KEY) != expected_jobs:
        raise ValueError("雇用の書き換えが一致しません")
    # 開始資金を指定した組だけ、開始資金の書き換えも読み直して確かめる。
    if combo.get("funds") is not None and read_setting(text, TREASURY_KEY) != str(combo["funds"]):
        raise ValueError("開始資金の書き換えが一致しません")
    path = os.path.join(folder, "balance.properties")
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    return path


def run_gradle(balance_path, out_path, extra_env=None):
    """
    {
      "責務": "遊びの記録を取る Gradle の試験を一度だけ実行する（この関数だけが外部の実行を呼ぶ）",
      "処理": "環境変数 CITY_BALANCE_FILE と CITY_PLAYTHROUGH_OUT（と extra_env の値）を付けて、リポジトリの根で ./gradlew :process:test を実行する",
      "引数": {
        "balance_path": "一時の設定ファイルのパス（str）",
        "out_path": "記録の JSON を書く先のパス（str）",
        "extra_env": "追加で渡す環境変数の辞書（dict）。省略時は足さない"
      },
      "戻り値": "なし",
      "フィールド": null,
      "副作用": "Gradle を起動し、out_path に記録を書かせる",
      "エラー": "終了コードが 0 以外なら RuntimeError（標準エラーの末尾を含める）",
      "補足": "試験では、この関数を偽物に置き換えて実行しない"
    }
    """
    env = dict(os.environ)
    env["CITY_BALANCE_FILE"] = balance_path
    env["CITY_PLAYTHROUGH_OUT"] = out_path
    # 開始手順の建物の数など、組ごとの追加の環境変数を足す。
    if extra_env:
        env.update(extra_env)
    result = subprocess.run(
        ["./gradlew"] + GRADLE_ARGS,
        cwd=REPO_ROOT, env=env, capture_output=True, text=True,
    )
    if result.returncode != 0:
        tail = "\n".join(result.stderr.splitlines()[-20:])
        raise RuntimeError("遊びの実行に失敗しました（終了コード %d）:\n%s" % (result.returncode, tail))


def combo_index_text(combo, index):
    """
    {
      "責務": "表の「組」の列に出す、組の番号と開始資金の文字列を作る",
      "処理": "組の番号を文字列にし、資金を指定した組だけ後ろに ' 資金=値' を付ける",
      "引数": {
        "combo": "組の辞書（funds を含む）",
        "index": "組の番号（1 始まり）"
      },
      "戻り値": "表示用の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "資金の列は足さず、組の表示の中に入れる"
    }
    """
    # 組の番号を基にし、資金を指定した組だけ後ろに足す。
    text = str(index)
    if combo.get("funds") is not None:
        text += " 資金=%d" % combo["funds"]
    return text


def combo_jobs_text(combo, example_text):
    """
    {
      "責務": "表の「雇用」の列に出す、組の雇用の文字列を作る",
      "処理": "組の雇用が None なら、設定ファイルの雇用の値を '設定の値(値)' の形にして返す。そうでなければ組の値を返す",
      "引数": {
        "combo": "組の辞書（jobs を含む）",
        "example_text": "元の設定の全文（str）"
      },
      "戻り値": "表示用の文字列（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "設定に雇用の行が無ければ、read_setting が None を返し、その値をそのまま表示する"
    }
    """
    # 組の雇用が無ければ、設定ファイルの値を書く。
    if combo["jobs"] is not None:
        return str(combo["jobs"])
    return "設定の値(%s)" % read_setting(example_text, JOBS_KEY)


def add_opening_cells(row, combo):
    """
    {
      "責務": "建物の数を指定した組だけ、表の行に住宅と商業の値を足す",
      "処理": "組の住宅が None でなければ、row に '住宅' と '商業' の値を文字列で入れる",
      "引数": {
        "row": "表の行（列名から文字列への辞書）。直接書き換える",
        "combo": "組の辞書（residential, commercial）"
      },
      "戻り値": "行の辞書（引数と同じ物）",
      "フィールド": null,
      "副作用": "row を書き換える",
      "エラー": "なし",
      "補足": "建物の数の指定が無い組は、何も足さない"
    }
    """
    # 建物の数を指定した組だけ、住宅と商業の列を足す。
    if combo.get("residential") is not None:
        row["住宅"] = str(combo["residential"])
        row["商業"] = str(combo["commercial"])
    return row


def failed_row(combo, index, example_text):
    """
    {
      "責務": "遊びの実行に失敗した組を、表の「実行失敗」の行にする",
      "処理": "組の列は '番号 実行失敗' にし、定員と雇用は組の値、期の数・止まり・原因・最後の住民・design_score は '-' にする。建物の数の指定があれば住宅と商業も入れる",
      "引数": {
        "combo": "組の辞書（capacity, jobs, funds, residential, commercial）",
        "index": "組の番号（1 始まり）",
        "example_text": "元の設定の全文（雇用の表示に使う）"
      },
      "戻り値": "表の列名から表示用の文字列への辞書（dict）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし（記録が無いので値は作らない）",
      "補足": "失敗の原因（終了コードと標準エラーの末尾）は表に出さず、main が標準エラーに出す"
    }
    """
    row = {
        "組": combo_index_text(combo, index) + " 実行失敗",
        "定員": str(combo["capacity"]),
        "雇用": combo_jobs_text(combo, example_text),
        "期の数": "-",
        "止まりの期数": "-",
        "主な原因": "-",
        "最後の住民": "-",
        "design_score": "-",
    }
    return add_opening_cells(row, combo)


def summarize(periods, combo, index, example_text):
    """
    {
      "責務": "一組分の記録から、表の一行を作る",
      "処理": "期の数、止まりの期の数、主な原因、最後の住民数、design_score を求め、行の辞書にする",
      "引数": {
        "periods": "記録の期の一覧（list[dict]）",
        "combo": "組の辞書（capacity, jobs）",
        "index": "組の番号（1 始まり）",
        "example_text": "元の設定の全文（雇用の表示に使う）"
      },
      "戻り値": "表の列名から表示用の文字列への辞書（dict）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "design_score で評価できない時は、点を判定できないと表示する（例外にしない）",
      "補足": "止まりは stop_cause.build_stalls の既定の連続期数で求める。主な原因は止まりの全期をまとめた stop_cause.stall_cause の値"
    }
    """
    # 止まりを求め、止まりの全期の行をまとめる。
    stalls = stop_cause.build_stalls(periods, stall_check.DEFAULT_PERIODS)
    rows = [row for stall in stalls for row in stall["行"]]
    stalled = len(rows)
    cause = stop_cause.stall_cause(rows) if rows else "止まりなし"
    # 最後の住民数。記録に無ければ未記録。
    last_residents = periods[-1].get("residents") if periods else None
    # 評価。評価できない時は判定できないと書く。
    try:
        _, total = design_score.evaluate({"periods": periods})
        score = "%.1f" % total
    except ValueError:
        score = UNSCORED
    row = {
        "組": combo_index_text(combo, index),
        "定員": str(combo["capacity"]),
        "雇用": combo_jobs_text(combo, example_text),
        "期の数": str(len(periods)),
        "止まりの期数": str(stalled),
        "主な原因": cause,
        "最後の住民": MISSING if last_residents is None else str(last_residents),
        "design_score": score,
    }
    return add_opening_cells(row, combo)


def run_combo(combo, index, example_text, scratch, runner):
    """
    {
      "責務": "一組分について、設定の作成・遊びの実行・記録の読み取り・表の行の作成を順に行う",
      "処理": "組のフォルダを作って設定を書き、runner で遊びを実行し、記録を読んで summarize で行にする",
      "引数": {
        "combo": "組の辞書（capacity, jobs）",
        "index": "組の番号（1 始まり）",
        "example_text": "元の設定の全文（str）",
        "scratch": "一時ファイルを置くフォルダ（str）",
        "runner": "遊びを実行する関数 runner(balance_path, out_path[, extra_env])。既定は run_gradle"
      },
      "戻り値": "表の一行（dict）",
      "フィールド": null,
      "副作用": "scratch 配下にファイルを書き、runner を呼ぶ",
      "エラー": "設定の書き換え・記録の読み取りの失敗は ValueError、実行の失敗は RuntimeError をそのまま送る",
      "補足": "記録のパスは組のフォルダ内の playthrough.json。建物の数の指定が無い組は、runner に extra_env を渡さない"
    }
    """
    folder = os.path.join(scratch, "combo_%02d" % index)
    balance_path = write_balance(example_text, combo, folder)
    out_path = os.path.join(folder, "playthrough.json")
    extra = opening_env(combo)
    if extra:
        runner(balance_path, out_path, extra_env=extra)
    else:
        runner(balance_path, out_path)
    periods = stop_cause.load_periods(out_path)
    return summarize(periods, combo, index, example_text)


def format_table(rows, columns=None):
    """
    {
      "責務": "表の行の一覧を、列を揃えた表の文字列にする",
      "処理": "列名と各行の値から列の幅を求め、縦線で区切った表にする",
      "引数": {
        "rows": "表の行（列名から文字列への辞書）の一覧",
        "columns": "表示する列名の一覧（list[str]）。省略時は TABLE_COLUMNS"
      },
      "戻り値": "表の全文（str）",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし（行が無ければ列名だけの表にする）",
      "補足": "幅は全角文字を二つ分として数える。列の順は columns のとおり"
    }
    """
    cols = list(TABLE_COLUMNS) if columns is None else columns

    # 列ごとの表示幅を求める（全角は二つ分）。
    def width(text):
        return sum(2 if ord(ch) > 0x7F else 1 for ch in text)

    widths = {c: width(c) for c in cols}
    for row in rows:
        for c in cols:
            widths[c] = max(widths[c], width(row[c]))

    def line(cells):
        parts = []
        for c in cols:
            text = cells[c]
            parts.append(text + " " * (widths[c] - width(text)))
        return "| " + " | ".join(parts) + " |"

    separator = "|" + "|".join("-" * (widths[c] + 2) for c in cols) + "|"
    lines = [line({c: c for c in cols}), separator]
    lines.extend(line(row) for row in rows)
    return "\n".join(lines)


def build_parser():
    """
    {
      "責務": "コマンドライン引数の定義を作る",
      "処理": "--capacity（既定 4,6）、--jobs（既定は指定無し）、--residential（既定 2、指定時のみ）、--commercial（既定 1、指定時のみ）、--funds（既定は指定無し）、--periods（既定 30、表示用）、--dry-run、--scratch を受け付ける解析器を作る",
      "引数": null,
      "戻り値": "argparse.ArgumentParser",
      "フィールド": null,
      "副作用": "なし",
      "エラー": "なし",
      "補足": "--scratch の既定は環境変数 SCRATCHPAD_DIR、無ければ一時フォルダ直下の city-balance-sweep。--residential と --commercial は既定が None で、どちらも省くと建物の数の掃引はしない"
    }
    """
    parser = argparse.ArgumentParser(description="遊びの設定を変えて遊びを回し、結果を一覧にします。")
    parser.add_argument("--capacity", default=DEFAULT_CAPACITY, help="住宅の定員の並び（既定 %s）" % DEFAULT_CAPACITY)
    parser.add_argument("--jobs", default=None, help="建物あたりの雇用の並び（省略時は設定の値のまま）")
    parser.add_argument(
        "--residential",
        default=None,
        help="開始手順の住宅の棟数の並び（既定 %s。--residential か --commercial を指定した時だけ使う）" % DEFAULT_RESIDENTIAL,
    )
    parser.add_argument(
        "--commercial",
        default=None,
        help="開始手順の商業の棟数の並び（既定 %s。--residential か --commercial を指定した時だけ使う）" % DEFAULT_COMMERCIAL,
    )
    parser.add_argument("--funds", default=None, help="開始資金の並び（省略時は設定の値のまま。指定時は組の表示と --dry-run に資金を出す）")
    parser.add_argument("--periods", type=int, default=DEFAULT_PERIODS, help="表示用の期の数（既定 %d。記録には使わない）" % DEFAULT_PERIODS)
    parser.add_argument("--dry-run", action="store_true", help="遊びを実行せず、試す組と作るファイルの場所だけを表示する")
    parser.add_argument(
        "--scratch",
        default=os.environ.get("SCRATCHPAD_DIR") or os.path.join(tempfile.gettempdir(), "city-balance-sweep"),
        help="一時の設定と記録を置くフォルダ",
    )
    return parser


def main(argv=None, runner=None):
    """
    {
      "責務": "掃引を実行し、結果の表を標準出力に出す入口",
      "処理": "引数を解析して組を作り、--dry-run なら組を表示して終わる。そうでなければ組ごとに run_combo を呼び、遊びの実行が失敗した組は標準エラーに原因を出して「実行失敗」の行にし、残りの組を続ける。最後に表を表示し、失敗があれば件数を標準エラーに出す",
      "引数": {
        "argv": "引数のリスト（省略時は sys.argv）",
        "runner": "遊びを実行する関数。省略時は run_gradle（試験では偽物を渡す）"
      },
      "戻り値": "終了コード（int）。全組が成功すれば 0、入力の誤り・記録の読み取りの失敗・実行に失敗した組が一つでもあれば 1",
      "フィールド": null,
      "副作用": "--dry-run 以外では一時フォルダに設定と記録を書き、遊びを実行する。標準出力に表を出す。失敗があれば標準エラーに原因と件数を出す",
      "エラー": "入力・設定・記録の読み取りの誤りは説明を標準エラーに出して 1 を返す（掃引は止める）。遊びの実行の失敗（RuntimeError）は組ごとに記録し、掃引を続けて最後に 1 を返す",
      "補足": "--dry-run の時は runner を呼ばず、ファイルも書かない。全組が成功した時の出力は失敗の前と同じ"
    }
    """
    args = build_parser().parse_args(argv)
    run = runner if runner is not None else run_gradle
    # 建物の数を指定したかどうか（指定時だけ住宅・商業の列と環境変数を使う）。
    opening = args.residential is not None or args.commercial is not None
    try:
        capacities = parse_int_list(args.capacity)
        jobs_list = parse_int_list(args.jobs) if args.jobs is not None else [None]
        residentials, commercials = opening_lists(args.residential, args.commercial)
        funds_list = parse_int_list(args.funds) if args.funds is not None else [None]
        combos = make_combos(capacities, jobs_list, residentials, commercials, funds_list)
        with open(EXAMPLE_BALANCE, encoding="utf-8") as f:
            example_text = f.read()
    except (ValueError, OSError) as error:
        print("エラー: %s" % error, file=sys.stderr)
        return 1

    # 試す組を見せるだけの指定なら、ここで終わる。
    if args.dry_run:
        print("試す組: %d 件（表示用の期の数 %d）" % (len(combos), args.periods))
        for index, combo in enumerate(combos, start=1):
            jobs = combo["jobs"] if combo["jobs"] is not None else "設定の値"
            opening_text = " 住宅=%d 商業=%d" % (combo["residential"], combo["commercial"]) if opening else ""
            funds_text = " 資金=%d" % combo["funds"] if combo["funds"] is not None else ""
            print("%d: 定員=%d 雇用=%s%s%s → %s" % (index, combo["capacity"], jobs, opening_text, funds_text, os.path.join(args.scratch, "combo_%02d" % index)))
        return 0

    # 組ごとに遊びを回し、行を集める。一組の実行の失敗は記録して、残りの組を続ける。
    rows = []
    failures = 0
    try:
        for index, combo in enumerate(combos, start=1):
            try:
                rows.append(run_combo(combo, index, example_text, args.scratch, run))
            except RuntimeError as error:
                # 実行の失敗は原因を標準エラーに出し、表には「実行失敗」の行を入れる。
                failures += 1
                print("エラー: 組 %d の遊びの実行に失敗しました: %s" % (index, error), file=sys.stderr)
                rows.append(failed_row(combo, index, example_text))
    except (ValueError, OSError, json.JSONDecodeError) as error:
        print("エラー: %s" % error, file=sys.stderr)
        return 1
    print("期の数の表示値: %d" % args.periods)
    print(format_table(rows, table_columns(opening)))
    # 一つでも実行に失敗した組があれば、件数を出して 1 で終わる。
    if failures:
        print("実行失敗の組: %d 件" % failures, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
