#!/usr/bin/env python3
"""画面のスクリーンショットを、オープンな視覚言語モデル（VLM）で採点する。

APIキーは使わない。モデルは Hugging Face の公開重みを、CI の CPU 上で読み込む。
モデルの種類は決め打ちせず、バックエンドを差し替えられる形にしている。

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

# 採点の観点。どの観点も 0〜10 の整数で答えさせる。
RUBRIC = [
    ("visibility", "画面の要素（盤面・統計パネル・入力欄）が見やすく配置されているか"),
    ("text", "文字が読めるか。欠けたり、重なったり、はみ出したりしていないか"),
    ("buildings", "建物が道路や区画と区別できるか。立体（箱）に見えるか"),
    ("information", "統計や残高などの情報が、何を表すか分かるか"),
]

SCORE_PATTERN = re.compile(r"(?<![0-9])(10|[0-9])(?![0-9])")


def parse_score(answer):
    """モデルの回答から 0〜10 の点数を取り出す。見つからなければ None を返す。

    引数:
        answer: モデルの回答文。
    戻り値:
        0〜10 の整数。範囲外・数字なしは None。
    """
    match = SCORE_PATTERN.search(answer)
    if match is None:
        return None
    return int(match.group(1))


def judge(image_path, backend, threshold, rubric=RUBRIC):
    """1 枚の画像を観点ごとに採点し、平均点と合否を返す。

    引数:
        image_path: 採点する画像のパス。
        backend: `answer(image_path, question) -> str` を持つ採点器。
        threshold: 合格とする平均点の下限（0〜10）。
        rubric: 観点の (キー, 問い) の並び。
    戻り値:
        観点ごとの点数、平均点、閾値、合否を入れた辞書。
    副作用:
        バックエンドへの問い合わせ（モデルの推論）を行う。
    エラー:
        閾値が 0〜10 の範囲外なら ValueError。
    """
    if not 0 <= threshold <= 10:
        raise ValueError("threshold は 0〜10 で指定してください")
    scores = {}
    failures = []
    for key, question in rubric:
        answer = backend.answer(image_path, question)
        score = parse_score(answer)
        if score is None:
            # 採点できない項目は失敗として扱い、0 点にする（安全側）。
            failures.append(key)
            score = 0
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
        answers: 観点の順に返す回答文のリスト。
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

    def answer(self, image_path, question):
        """画像と問いをモデルに渡し、生成された回答を返す。

        引数:
            image_path: 採点する画像のパス。
            question: 観点の問い。点数（0〜10）だけを答えるよう指示を添える。
        戻り値:
            モデルの回答文。
        """
        prompt = question + " 0から10までの整数で、点数だけを答えてください。"
        messages = [
            {"role": "user", "content": [{"type": "image"}, {"type": "text", "text": prompt}]}
        ]
        text = self._processor.apply_chat_template(messages, add_generation_prompt=True)
        image = self._image_cls.open(image_path).convert("RGB")
        inputs = self._processor(text=text, images=[image], return_tensors="pt")
        with self._torch.no_grad():
            output = self._model.generate(**inputs, max_new_tokens=8, do_sample=False)
        new_tokens = output[:, inputs["input_ids"].shape[1]:]
        return self._processor.batch_decode(new_tokens, skip_special_tokens=True)[0]


def build_backend(args):
    """引数に従って採点器を作る。

    引数:
        args: argparse の結果。backend と model を使う。
    戻り値:
        採点器。
    エラー:
        未知のバックエンド名は ValueError。
    """
    if args.backend == "stub":
        # 決め打ちの回答は、点数だけの並びにする（配線の確認用）。
        return StubBackend(["7", "7", "7", "7"])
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
