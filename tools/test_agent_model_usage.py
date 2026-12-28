"""agent_model_usage.py の数え方と判定を確かめる試験。"""
import os
import tempfile
import unittest

from agent_model_usage import count_models, haiku_share


class AgentModelUsageTest(unittest.TestCase):
    """記録の数え方と、目安の判定を確かめる。"""

    def write(self, directory: str, name: str, models: list[str]) -> None:
        """記録ファイルに requestedModel を並べて書く。"""
        body = "".join(f'{{"requestedModel":"{m}"}}\n' for m in models)
        with open(os.path.join(directory, name), "w", encoding="utf-8") as handle:
            handle.write(body)

    def test_counts_each_model_across_files(self) -> None:
        """複数の記録の模型を合計して数える。"""
        with tempfile.TemporaryDirectory() as tmp:
            self.write(tmp, "a.output", ["claude-haiku-5-5", "claude-haiku-5-5"])
            self.write(tmp, "b.output", ["claude-sonnet-5-5"])
            counts = count_models(tmp)
            self.assertEqual(3, sum(counts.values()))
            self.assertEqual(2, counts["claude-haiku-5-5"])

    def test_share_is_below_target_when_other_models_dominate(self) -> None:
        """haiku が少ない時は、割合が目安を下回る。"""
        self.assertAlmostEqual(0.25, haiku_share({"claude-haiku-5-5": 1, "claude-opus-5-5": 3}))

    def test_no_records_is_not_judged(self) -> None:
        """記録が無い時は割合を 1 とし、判定しない。"""
        self.assertEqual(1.0, haiku_share({}))


if __name__ == "__main__":
    unittest.main()
