# 画面の文字を日本語の OCR（Tesseract、jpn）で読み、期待する語が読めるかを確かめる。
# 使い方: python3 tools/gui/ocr_check.py <画面の画像>
# 合格: 期待する語のどれも、読めた文字列の中に 0.8 以上の一致度で現れること。失敗なら終了コード 1。
import difflib
import subprocess
import sys

# 操作の案内・時刻など、起動直後の画面で必ず出る語
EXPECTED = ["時刻", "操作", "ヘルプ"]
THRESHOLD = 0.8


def read_text(image: str) -> str:
    # Tesseract を日本語の設定で呼ぶ。読めない時は空の文字列にする
    result = subprocess.run(
        ["tesseract", image, "-", "-l", "jpn", "--psm", "6"],
        capture_output=True, text=True, check=False,
    )
    return result.stdout.replace(" ", "")


def best_match(word: str, text: str) -> float:
    # 語の長さに合わせて、文字列の中のどの位置が最も近いかを一致度で求める
    best = 0.0
    n = len(word)
    for start in range(0, max(1, len(text) - n + 1)):
        window = text[start:start + n]
        best = max(best, difflib.SequenceMatcher(None, word, window).ratio())
    return best


def main() -> int:
    text = read_text(sys.argv[1])
    if not text:
        print("OCR: 文字を読めませんでした")
        return 1
    failed = []
    for word in EXPECTED:
        score = best_match(word, text)
        print(f"{word}: {score:.2f}")
        if score < THRESHOLD:
            failed.append(word)
    if failed:
        print("OCR 失敗: " + ", ".join(failed))
        return 1
    print("OCR 合格")
    return 0


if __name__ == "__main__":
    sys.exit(main())
