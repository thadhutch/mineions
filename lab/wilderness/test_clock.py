"""Guard the speed controls without starting a server or making Opus calls."""
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

LAB = Path(__file__).resolve().parent
ROOT = LAB.parents[1]


class TrialClockTests(unittest.TestCase):
    def run_hook(self, src):
        return subprocess.run([sys.executable, LAB / "clock-instrument.py", src],
                              text=True, capture_output=True)

    def test_only_disposable_copies(self):
        with tempfile.TemporaryDirectory() as folder:
            src = Path(folder) / "src"
            src.mkdir()
            result = self.run_hook(src)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("disposable", result.stderr)

    def test_hooks_gameplay_but_preserves_real_time_measurement(self):
        with tempfile.TemporaryDirectory() as folder:
            src = Path(folder) / "src"
            src.mkdir()
            (src.parent / "workshop.lab").touch()
            for file in [*(ROOT / "bridge").glob("*.java"), LAB / "FarmTrial.java", LAB / "TrialClock.java"]:
                shutil.copy(file, src)
            result = self.run_hook(src)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertIn("!waiting.isEmpty()", (src / "Mineions.java").read_text())
            self.assertIn("TrialClock.millis()", (src / "NightShift.java").read_text())
            self.assertIn("TrialClock::millis", (src / "SpatialMemory.java").read_text())
            self.assertIn("System.nanoTime()", (src / "TrialClock.java").read_text())
            self.assertIn("System.currentTimeMillis()", (src / "Telemetry.java").read_text())

    def test_bad_tick_budgets_rejected_before_setup(self):
        for value in ("999", "1001", "60020", "0", "abc"):
            run = subprocess.run(["bash", LAB / "opus-run.sh", "42"], env={"TRIAL_TICKS":value},
                                 text=True, capture_output=True)
            self.assertEqual(run.returncode, 2, run.stderr)
            self.assertEqual(run.stdout, "")

    def test_bad_rates_rejected_before_setup(self):
        for value in ("19", "501", "0", "1.5", "abc"):
            run = subprocess.run(["bash", LAB / "opus-run.sh", "42"], env={"TRIAL_RATE":value},
                                 text=True, capture_output=True)
            self.assertEqual(run.returncode, 2, run.stderr)
            self.assertEqual(run.stdout, "")


if __name__ == "__main__":
    unittest.main()
