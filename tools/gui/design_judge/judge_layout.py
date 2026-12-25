"""判定器に渡す区画情報（layout）の形を確かめる。

区画情報は {"plots": [{"x": 整数, "y": 整数, "w": 正の整数, "h": 正の整数}, ...]} の形とする。
形が正しければ区画の一覧（タプル (x, y, w, h) の list）を返し、違えば ValueError を投げる。
"""


# {"責務": {"validate_layout": "区画情報の形を確かめ、正しければ区画の一覧を返す"},
#  "処理": ["layout が辞書で plots キーを持つか確かめる", "plots がリストか確かめる", "各要素が辞書で x, y, w, h を持つか確かめる", "x, y が整数、w, h が正の整数か確かめる", "各区画を (x, y, w, h) のタプルにして list で返す"],
#  "引数": {"layout": "区画情報の辞書（plots キーに区画の辞書のリストを持つ）"},
#  "戻り値": {"plots": "区画の (x, y, w, h) タプルの list"},
#  "エラー": {"ValueError": "layout が辞書でない、plots が無い、plots がリストでない、区画が辞書でない、キーが無い、x または y が整数でない、w または h が正の整数でない"}}
def validate_layout(layout):
    # 最上位は辞書で、plots キーを持つ必要がある
    if not isinstance(layout, dict):
        raise ValueError("layout は辞書である必要があります")
    if "plots" not in layout:
        raise ValueError("layout に plots キーがありません")
    plots = layout["plots"]
    if not isinstance(plots, list):
        raise ValueError("plots はリストである必要があります")

    result = []
    for index, plot in enumerate(plots):
        # 各区画は辞書で、四つの値を持つ必要がある
        if not isinstance(plot, dict):
            raise ValueError(f"plots[{index}] は辞書である必要があります")
        for key in ("x", "y", "w", "h"):
            if key not in plot:
                raise ValueError(f"plots[{index}] に {key} キーがありません")

        x, y, w, h = plot["x"], plot["y"], plot["w"], plot["h"]
        # bool は int の一種なので、整数の判定から外す
        if not _is_int(x) or not _is_int(y):
            raise ValueError(f"plots[{index}] の x と y は整数である必要があります")
        if not _is_int(w) or w <= 0:
            raise ValueError(f"plots[{index}] の w は正の整数である必要があります")
        if not _is_int(h) or h <= 0:
            raise ValueError(f"plots[{index}] の h は正の整数である必要があります")

        result.append((x, y, w, h))
    return result


# {"責務": {"_is_int": "値が整数（bool を除く）かを判定する"},
#  "処理": ["値が bool でないか確かめる", "値が int の一種か確かめる"],
#  "引数": {"value": "判定する値"},
#  "戻り値": {"is_int": "整数なら True、そうでなければ False"},
#  "補足": "bool は int の下位型なので、True を整数として通さないために除外する"}
def _is_int(value):
    # True や False は整数として扱わない
    if isinstance(value, bool):
        return False
    return isinstance(value, int)
