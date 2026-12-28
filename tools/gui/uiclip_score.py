"""UIClip の方法で、画面画像のデザインの良さを 0〜1 の数値にする採点器。

モデルは biglab/uiclip_jitteredwebsites-2-224-paraphrased_webpairs_humanpairs を使い、
質問への答え（はい／いいえ）は使わない。
"""

from typing import Optional, final

# 既定のモデル ID（UIClip のモデルカードに従う）。
DEFAULT_MODEL_ID = "biglab/uiclip_jitteredwebsites-2-224-paraphrased_webpairs_humanpairs"
# 既定のプロセッサ ID（UIClip のモデルカードに従う）。
DEFAULT_PROCESSOR_ID = "openai/clip-vit-base-patch32"
# 窓の一辺の大きさ（px）。
WINDOW_SIZE = 224
# コサイン類似度に掛ける温度（UIClip の LOGIT_SCALE）。
LOGIT_SCALE = 100.0
# 「良いデザイン」側の文の前置き。
GOOD_PREFIX = "ui screenshot. well-designed. "
# 「悪いデザイン」側の文の前置き。
POOR_PREFIX = "ui screenshot. poor design. "


# {"責務": {"slide_windows": "画像を正方形の窓に切り出す（モデルを使わない純粋な関数）"},
#  "処理": ["短辺を size に縮めた内部コピーを作る", "長辺方向へ size ずつずらして窓を切る", "端に届かない時は端に合わせた窓を一つ足す"],
#  "引数": {"image": "PIL の画像（変更しない）", "size": "窓の一辺の px（1 以上）"},
#  "戻り値": {"windows": "一辺 size の正方形の PIL 画像のリスト"},
#  "エラー": {"ValueError": "size が 1 未満、または画像の大きさが 0"},
#  "補足": ["モデルも torch も使わない", "横長は左から、縦長は上から切る"]}
def slide_windows(image, size: int) -> list:
    if size < 1:
        raise ValueError("size は 1 以上にしてください")
    width, height = image.size
    if width < 1 or height < 1:
        raise ValueError("画像の大きさが 0 です")
    # 短辺を size に合わせて縮める（モデルカードの pre-resized に当たる処理）。
    scale = size / min(width, height)
    new_width = max(size, round(width * scale))
    new_height = max(size, round(height * scale))
    resized = image.convert("RGB").resize((new_width, new_height))
    windows = []
    if new_width >= new_height:
        # 横長なので、左から窓をずらして切る。
        for x in _window_starts(new_width, size):
            windows.append(resized.crop((x, 0, x + size, size)))
    else:
        # 縦長なので、上から窓をずらして切る。
        for y in _window_starts(new_height, size):
            windows.append(resized.crop((0, y, size, y + size)))
    return windows


# {"責務": {"_window_starts": "長さの軸に沿って窓の開始位置を並べる（slide_windows の補助）"},
#  "処理": ["0 から size ずつ開始位置を並べる", "最後の窓が端に届かない時は length - size を足す"],
#  "引数": {"length": "軸の長さ px", "size": "窓の一辺 px"},
#  "戻り値": {"starts": "窓の開始位置（整数）のリスト"},
#  "補足": ["length は size 以上であることを前提にする（呼び出し元で縮小済み）"]}
def _window_starts(length: int, size: int) -> list:
    starts = list(range(0, length - size + 1, size))
    last = length - size
    # 端まで届いていなければ、端に合わせた窓を足す。
    if starts[-1] != last:
        starts.append(last)
    return starts


# {"責務": {"_embedding_tensor": "get_*_features の戻り値から埋め込みのテンソルを取り出す"},
#  "処理": ["戻り値がテンソルならそのまま返す", "テンソルでなければ pooler_output を返す"],
#  "引数": {"output": "get_image_features か get_text_features の戻り値（テンソルか出力オブジェクト）"},
#  "戻り値": {"embedding": "埋め込みのテンソル"},
#  "補足": ["transformers の版によって戻り値の形が違うため、両方に対応する"]}
def _embedding_tensor(output):
    # 旧い版はテンソルをそのまま返すので、そのまま使う。
    if hasattr(output, "mean") and hasattr(output, "norm"):
        return output
    # 新しい版は出力オブジェクトなので、pooler_output を使う。
    return output.pooler_output


# {"責務": {"UiClipScorer": "UIClip のモデルを読み込み、画面画像と説明文から良いデザインの確率を返す"},
#  "フィールド": {"_torch": "遅延読み込みした torch モジュール", "_model": "CLIPModel（UIClip の重み）", "_processor": "CLIPProcessor", "_device": "使う装置の名前（cuda か cpu）"},
#  "処理": ["初回の生成時に torch と transformers を読み込む", "モデルとプロセッサを読み込み、評価モードにして装置へ移す", "score で窓の埋め込みを平均・正規化し、良い悪いの文との softmax の良い側を返す"],
#  "副作用": {"Hugging Face": "初回の生成でモデルを読み込む（ダウンロードが起きることがある）"},
#  "エラー": {"ImportError": "torch か transformers が無い", "OSError": "モデルかプロセッサを読めない"},
#  "補足": ["テストではモデルを読まない"]}
@final
class UiClipScorer:
    # {"責務": {"__init__": "モデルとプロセッサを読み込み、採点の準備をする"},
    #  "処理": ["torch と transformers を遅延読み込みする", "装置を決める（未指定なら GPU があれば cuda）", "プロセッサとモデルを読み込み、評価モードにして装置へ移す"],
    #  "引数": {"model_id": "モデル ID", "processor_id": "プロセッサ ID", "device": "cuda か cpu。None なら自動"},
    #  "戻り値": [],
    #  "エラー": {"ImportError": "依存が無い", "OSError": "読み込みに失敗"}}
    def __init__(
        self,
        model_id: str = DEFAULT_MODEL_ID,
        processor_id: str = DEFAULT_PROCESSOR_ID,
        device: Optional[str] = None,
    ) -> None:
        # 重い依存は使う時にだけ読み込む（テストで読まないため）。
        import torch
        from transformers import CLIPModel, CLIPProcessor

        self._torch = torch
        # 装置が未指定なら、GPU があれば使う。
        if device is None:
            device = "cuda" if torch.cuda.is_available() else "cpu"
        self._device = device
        self._processor = CLIPProcessor.from_pretrained(processor_id)
        self._model = CLIPModel.from_pretrained(model_id)
        self._model.eval()
        self._model.to(device)

    # {"責務": {"score": "画面画像と説明文から、良いデザインである確率（0〜1）を返す"},
    #  "処理": ["slide_windows で窓を切る", "窓の画像埋め込みを平均して正規化する", "良い悪いの二つの文の埋め込みを正規化する", "100 倍したコサイン類似度の softmax を取り、良い側を返す"],
    #  "引数": {"image": "PIL の画像（RGB に変換して使う）", "description": "画面の説明文"},
    #  "戻り値": {"score": "0 から 1 の良い側の確率（float）"},
    #  "副作用": {"なし": "推論だけを行い、状態は変えない"},
    #  "エラー": {"ValueError": "窓が一つもできない", "RuntimeError": "モデル実行の失敗（そのまま上へ送る）"},
    #  "補足": ["勾配は計算しない"]}
    def score(self, image, description: str) -> float:
        windows = slide_windows(image, WINDOW_SIZE)
        if not windows:
            raise ValueError("窓が一つもできませんでした")
        torch = self._torch
        with torch.no_grad():
            # 窓の画像を CLIP の前処理にかけ、埋め込みを作る。
            pixels = self._processor(images=windows, return_tensors="pt")["pixel_values"]
            image_features = _embedding_tensor(self._model.get_image_features(pixel_values=pixels.to(self._device)))
            # 窓ごとの埋め込みを平均して、もう一度正規化する。
            image_embed = image_features.mean(dim=0, keepdim=True)
            image_embed = image_embed / image_embed.norm(dim=-1, keepdim=True)

            # 良い・悪いの二つの文の埋め込みを作る。
            texts = [GOOD_PREFIX + description, POOR_PREFIX + description]
            text_inputs = self._processor(text=texts, return_tensors="pt", padding=True)
            text_features = _embedding_tensor(self._model.get_text_features(
                input_ids=text_inputs["input_ids"].to(self._device),
                attention_mask=text_inputs["attention_mask"].to(self._device),
            ))
            text_embeds = text_features / text_features.norm(dim=-1, keepdim=True)

            # 100 倍したコサイン類似度を softmax にかけ、良い側の確率を取り出す。
            logits = LOGIT_SCALE * (image_embed @ text_embeds.T)
            probs = torch.softmax(logits, dim=-1)[0]
        return float(probs[0].item())
