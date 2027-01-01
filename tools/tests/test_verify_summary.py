import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from verify import failure_summary  # noqa: E402


class FailureSummaryTest(unittest.TestCase):
    def test_drops_noise_and_names_failed_tests(self):
        with tempfile.TemporaryDirectory() as temp:
            results = Path(temp) / "ui" / "build" / "test-results" / "test"
            results.mkdir(parents=True)
            (results / "TEST-a.xml").write_text(
                '<testsuite><testcase classname="a.B" name="c()"><failure message="expected 1"/></testcase>'
                '<testcase classname="a.B" name="ok()"/></testsuite>', encoding="utf-8")
            summary = failure_summary("Picked up _JAVA_OPTIONS: x\nBUILD FAILED\n\tat a.B.c(B.kt:1)", Path(temp))
            self.assertEqual(["BUILD FAILED", "a.B.c(): expected 1"], summary)


if __name__ == "__main__":
    unittest.main()
