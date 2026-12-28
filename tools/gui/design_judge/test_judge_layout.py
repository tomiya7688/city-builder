"""区画情報の形を確かめる validate_layout（judge_layout.py）の試験。

正しい形の受理と、plots が無い・要素が辞書でない・w が 0 以下・x が整数でない、の各不正を拒否することを確かめる。
"""

import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import judge_layout  # noqa: E402


class ValidateLayoutTest(unittest.TestCase):
    """validate_layout の受理と拒否を確かめる。"""

    # {"責務": {"test_valid_layout": "正しい形の区画情報が、区画のタプルの list になることを確かめる"},
    #  "処理": ["正しい形の区画情報を渡す", "返り値が (x, y, w, h) のタプルの list であることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "返り値が期待と違う"}}
    def test_valid_layout(self):
        layout = {"plots": [{"x": 0, "y": 1, "w": 2, "h": 3}, {"x": -4, "y": 5, "w": 1, "h": 1}]}
        result = judge_layout.validate_layout(layout)
        self.assertEqual(result, [(0, 1, 2, 3), (-4, 5, 1, 1)])
        self.assertIsInstance(result, list)
        for plot in result:
            self.assertIsInstance(plot, tuple)

    # {"責務": {"test_empty_plots_is_valid": "plots が空のリストなら、空の list を返すことを確かめる"},
    #  "処理": ["plots が空の区画情報を渡す", "空の list が返ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "空の list が返らなかった"}}
    def test_empty_plots_is_valid(self):
        self.assertEqual(judge_layout.validate_layout({"plots": []}), [])

    # {"責務": {"test_missing_plots_raises": "plots キーが無いと ValueError になることを確かめる"},
    #  "処理": ["plots の無い辞書を渡す", "ValueError が出ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "ValueError が出なかった"}}
    def test_missing_plots_raises(self):
        with self.assertRaises(ValueError):
            judge_layout.validate_layout({"items": []})

    # {"責務": {"test_non_dict_element_raises": "要素が辞書でないと ValueError になることを確かめる"},
    #  "処理": ["要素が文字列の区画情報を渡す", "ValueError が出ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "ValueError が出なかった"}}
    def test_non_dict_element_raises(self):
        with self.assertRaises(ValueError):
            judge_layout.validate_layout({"plots": ["x=0"]})

    # {"責務": {"test_zero_width_raises": "w が 0 だと ValueError になることを確かめる"},
    #  "処理": ["w が 0 の区画情報を渡す", "ValueError が出ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "ValueError が出なかった"}}
    def test_zero_width_raises(self):
        with self.assertRaises(ValueError):
            judge_layout.validate_layout({"plots": [{"x": 0, "y": 0, "w": 0, "h": 1}]})

    # {"責務": {"test_non_int_x_raises": "x が整数でないと ValueError になることを確かめる"},
    #  "処理": ["x が小数の区画情報を渡す", "ValueError が出ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "ValueError が出なかった"}}
    def test_non_int_x_raises(self):
        with self.assertRaises(ValueError):
            judge_layout.validate_layout({"plots": [{"x": 1.5, "y": 0, "w": 1, "h": 1}]})

    # {"責務": {"test_bool_x_raises": "x が bool だと整数として通さず ValueError になることを確かめる"},
    #  "処理": ["x が True の区画情報を渡す", "ValueError が出ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "ValueError が出なかった"}}
    def test_bool_x_raises(self):
        with self.assertRaises(ValueError):
            judge_layout.validate_layout({"plots": [{"x": True, "y": 0, "w": 1, "h": 1}]})

    # {"責務": {"test_non_dict_layout_raises": "layout 自体が辞書でないと ValueError になることを確かめる"},
    #  "処理": ["リストの layout を渡す", "ValueError が出ることを確かめる"],
    #  "引数": {},
    #  "戻り値": [],
    #  "エラー": {"AssertionError": "ValueError が出なかった"}}
    def test_non_dict_layout_raises(self):
        with self.assertRaises(ValueError):
            judge_layout.validate_layout([])


if __name__ == "__main__":
    unittest.main()
