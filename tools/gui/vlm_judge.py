#!/usr/bin/env python3
"""画面のスクリーンショットを、オープンな視覚言語モデル（VLM）で採点する。

APIキーは使わない。モデルは Hugging Face の公開重みを、CI の CPU 上で読み込む。
モデルの種類は決め打ちせず、バックエンドを差し替えられる形にしている。
小さいモデルは「0〜10 の点数」を答えにくいため、観点ごとに「はい／いいえ」で答える問いを並べ、
その答えから点数を組み立てる。

使い方:
  python3 tools/gui/vlm_judge.py --image screen.png --backend stub
  python3 tools/gui/vlm_judge.py --image screen.png --backend transformers \
      --model HuggingFaceTB/SmolVLM-256M-Instruct --threshold 6
終了コード: 平均点が閾値以上で 0、未満または採点できない項目があれば 1。
"""

import argparse
import json
import re
import sys
from pathlib import Path

# 採点の観点。観点ごとに (問い, 「はい」が良い答えか) の並びを持つ。
# 「はい」が良い答えなら True、「いいえ」が良い答えなら False（問いを反転させた項目）。
RUBRIC = [
    ("visibility", [
        ("画面の要素（盤面・統計パネル・入力欄）は見やすく配置されていますか。", True),
        ("画面の要素が重なって、隠れてしまっていませんか。", False),
    ]),
    ("text", [
        ("文字は読めますか。", True),
        ("文字が欠けたり重なったりしていませんか。", False),
    ]),
    ("buildings", [
        ("建物は道路や区画と区別できますか。", True),
        ("建物は立体（箱）に見えますか。", True),
    ]),
    ("information", [
        ("統計や残高は、何を表すか分かりますか。", True),
        ("数字だけで、何を表すか分からない表示がありませんか。", False),
    ]),
]

# 回答の先頭が「はい」か「yes」なら肯定。英単語は後ろに文字が続くもの（yesterday など）を除く。
YES_PATTERN = re.compile(r"^(はい|yes\b)", re.IGNORECASE)
# 回答の先頭が「いいえ」か「no」なら否定。英単語は後ろに文字が続くもの（nothing など）を除く。
NO_PATTERN = re.compile(r"^(いいえ|no\b)", re.IGNORECASE)


# {
#   "責務": {"parse_yes_no": "モデルの回答文を、はい（True）・いいえ（False）・判定不能（None）のどれかに分類する"},
#   "処理": ["前後の空白を取り除く", "先頭が はい または yes なら True を返す", "先頭が いいえ または no なら False を返す", "どちらでもなければ None を返す"],
#   "引数": {"answer": "モデルの回答文"},
#   "戻り値": {"result": "True（はい）、False（いいえ）、None（判定不能）"},
#   "補足": ["文中に はい があっても判定しない（推測しない）", "大文字小文字は区別しない"]
# }
def parse_yes_no(answer):
    """モデルの回答文を はい／いいえ に分類する。どちらとも言えなければ None を返す。

    引数:
        answer: モデルの回答文。
    戻り値:
        はい なら True、いいえ なら False、判定できなければ None。
    """
    # 前後の空白を取り除いてから、先頭だけを見る。
    text = answer.strip()
    if YES_PATTERN.match(text, 0):
        return True
    if NO_PATTERN.match(text, 0):
        return False
    return None


# {
#   "責務": {"judge": "1枚の画像を観点ごとに yes/no の問いで採点し、平均点と合否を返す"},
#   "処理": ["閾値の範囲を確かめる", "観点ごとに、各問いへの回答を parse_yes_no で分類する", "良い答えの数を数えて 0〜10 の点数にする（10 * 良い答え / 問いの数、四捨五入）", "どれか1問でも判定不能なら、その観点を失敗（0点）にする", "観点の点数の平均と閾値から合否を決める"],
#   "引数": {"image_path": "採点する画像のパス", "backend": "answer(image_path, question) -> str を持つ採点器", "threshold": "合格とする平均点の下限（0〜10）", "rubric": "観点の (キー, [(問い, 「はい」が良い答えか), ...]) の並び"},
#   "戻り値": {"result": "観点ごとの点数（scores）、平均点（mean）、閾値、判定不能の観点（unparsed）、合否（passed）を入れた辞書"},
#   "副作用": {"backend": "バックエンドへの問い合わせ（モデルの推論）を行う"},
#   "エラー": {"ValueError": "閾値が 0〜10 の範囲外"},
#   "補足": ["「はい」が悪い答えの問いは、はい を 0 点側として数える（反転）", "判定不能の観点は、残りの問いも最後まで尋ねる"]
# }
def judge(image_path, backend, threshold, rubric=RUBRIC):
    """1 枚の画像を観点ごとに採点し、平均点と合否を返す。"""
    if not 0 <= threshold <= 10:
        raise ValueError("threshold は 0〜10 で指定してください")
    scores = {}
    failures = []
    for key, questions in rubric:
        good = 0
        unparsed = False
        for question, good_when_yes in questions:
            answer = parse_yes_no(backend.answer(image_path, question))
            if answer is None:
                # 判定できない回答があっても、残りの問いは尋ね終える。
                unparsed = True
                continue
            # 良い答えと一致した問いを数える（反転項目は「いいえ」が良い答え）。
            if answer == good_when_yes:
                good += 1
        if unparsed:
            # 採点できない項目は失敗として扱い、0 点にする（安全側）。
            failures.append(key)
            score = 0
        else:
            score = round(10 * good / len(questions))
        scores[key] = score
    mean = sum(scores.values()) / len(scores)
    passed = not failures and mean >= threshold
    return {
        "scores": scores,
        "mean": round(mean, 2),
        "threshold": threshold,
        "unparsed": failures,
        "passed": passed,
    }


class StubBackend:
    """テスト用の決め打ちの採点器。モデルを使わず、与えた回答をそのまま返す。

    引数:
        answers: 問いの順に返す回答文のリスト。
    """

    def __init__(self, answers):
        self._answers = list(answers)
        self._index = 0

    def answer(self, image_path, question):
        """決め打ちの回答を 1 つ返す。

        引数:
            image_path: 使わない（互換のため受け取る）。
            question: 使わない（互換のため受け取る）。
        戻り値:
            与えられた回答文。尽きたら空文字。
        """
        if self._index >= len(self._answers):
            return ""
        value = self._answers[self._index]
        self._index += 1
        return value


def _image_text_model_class():
    """画像と文章を扱う自動読み込みクラスを、利用できるものから返す。

    引数:
        なし。
    戻り値:
        transformers の自動読み込みクラス。
    エラー:
        どの候補も無い場合は ImportError を投げる。
    注意:
        transformers 4 系は AutoModelForVision2Seq、5 系は AutoModelForImageTextToText を使う。
    """
    import transformers

    for name in ("AutoModelForImageTextToText", "AutoModelForVision2Seq"):
        cls = getattr(transformers, name, None)
        if cls is not None:
            return cls
    raise ImportError("画像と文章を扱うモデルクラスが transformers にありません")


class TransformersBackend:
    """Hugging Face の視覚言語モデルで採点する。CPU で動く小さいモデルを想定する。

    引数:
        model_id: Hugging Face のモデル ID。
    副作用:
        モデルの重みをダウンロードし、メモリに読み込む。
    注意:
        torch と transformers が必要。ここでは読み込んでいないため、
        実際の採点は CI で確かめる。
    """

    def __init__(self, model_id):
        # 重いライブラリは、このバックエンドを使う時だけ読み込む。
        import torch
        from PIL import Image
        from transformers import AutoProcessor

        # transformers 5 では AutoModelForVision2Seq が消えたため、画像と文章を扱うクラスを順に試す。
        model_cls = _image_text_model_class()

        self._torch = torch
        self._image_cls = Image
        self._processor = AutoProcessor.from_pretrained(model_id)
        self._model = model_cls.from_pretrained(model_id)
        self._model.eval()

    # {
    #   "責務": {"answer": "画像と問いをモデルに渡し、はい／いいえで答えさせた回答文を返す"},
    #   "処理": ["問いに「はい か いいえ で答えてください。」を添える", "画像と文章をチャット形式にしてモデルへ渡す", "生成は最大 4 トークン、貪欲法で行う", "新しく生成された部分だけをデコードして返す"],
    #   "引数": {"image_path": "採点する画像のパス", "question": "観点の問い（はい／いいえで答えられる文）"},
    #   "戻り値": {"answer": "モデルの回答文"},
    #   "副作用": {"モデル": "推論を行う（重みは変えない）"}
    # }
    def answer(self, image_path, question):
        """画像と問いをモデルに渡し、生成された回答を返す。"""
        prompt = question + " はい か いいえ で答えてください。"
        messages = [
            {"role": "user", "content": [{"type": "image"}, {"type": "text", "text": prompt}]}
        ]
        text = self._processor.apply_chat_template(messages, add_generation_prompt=True)
        image = self._image_cls.open(image_path).convert("RGB")
        inputs = self._processor(text=text, images=[image], return_tensors="pt")
        with self._torch.no_grad():
            # 答えは「はい」「いいえ」だけなので、生成は 4 トークンで止める。
            output = self._model.generate(**inputs, max_new_tokens=4, do_sample=False)
        # 入力の後ろ（生成された部分）だけを文字列にする。
        new_tokens = output[:, inputs["input_ids"].shape[1]:]
        return self._processor.batch_decode(new_tokens, skip_special_tokens=True)[0]


# {
#   "責務": {"build_backend": "引数に従って採点器を作る"},
#   "処理": ["stub なら、はい／いいえの決め打ち回答（配線の確認用）で StubBackend を作る", "transformers なら TransformersBackend を作る", "それ以外は ValueError"],
#   "引数": {"args": "argparse の結果。backend と model を使う"},
#   "戻り値": {"backend": "answer(image_path, question) を持つ採点器"},
#   "エラー": {"ValueError": "未知のバックエンド名"}
# }
def build_backend(args):
    """引数に従って採点器を作る。"""
    if args.backend == "stub":
        # 決め打ちの回答は、RUBRIC の問いの順に「はい／いいえ」で並べる（配線の確認用）。
        return StubBackend(["はい", "いいえ"] * 4)
    if args.backend == "transformers":
        return TransformersBackend(args.model)
    raise ValueError(f"未知のバックエンドです: {args.backend}")


def main(argv=None):
    """コマンドラインから採点し、結果を表示・保存する。

    引数:
        argv: コマンドライン引数（省略時は実行時の引数）。
    戻り値:
        終了コード（合格 0、不合格 1）。
    副作用:
        結果の JSON を標準出力と、--out で指定したファイルに書く。
    """
    parser = argparse.ArgumentParser(description="GUI のスクリーンショットを VLM で採点する")
    parser.add_argument("--image", required=True, help="採点する画像のパス")
    parser.add_argument("--backend", choices=["stub", "transformers"], default="transformers")
    parser.add_argument("--model", default="HuggingFaceTB/SmolVLM-256M-Instruct")
    parser.add_argument("--threshold", type=float, default=6.0, help="合格とする平均点の下限")
    parser.add_argument("--out", help="結果 JSON の保存先")
    args = parser.parse_args(argv)

    if not Path(args.image).is_file():
        print(f"画像がありません: {args.image}", file=sys.stderr)
        return 1
    result = judge(args.image, build_backend(args), args.threshold)
    text = json.dumps(result, ensure_ascii=False, indent=2)
    print(text)
    if args.out:
        Path(args.out).write_text(text + "\n", encoding="utf-8")
    return 0 if result["passed"] else 1


if __name__ == "__main__":
    sys.exit(main())
