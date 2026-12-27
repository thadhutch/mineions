import tempfile
import unittest
from pathlib import Path
from observations import observe, read_trace


class ObservationsTest(unittest.TestCase):
    def test_retries_count_events_not_time_samples(self):
        row = dict(name="Alder", tick=200, activity="blocked", position="world 1 2 3",
                   progress="waiting", health=19, food=18, progression={"ironNeeded":32})
        rows = [row, dict(row, tick=400), dict(row, tick=600, activity="work"),
                dict(row, name="Willow", health=5)]
        reason = "mine at world 1 2 3: 48 cuts without more iron"
        event = "[Mineions] Alder blocked " + reason + "\n"
        log = event * 2 + event.replace("Alder", "Willow") + event.replace("1 2 3", "1 2 4")
        result = observe(rows, log, "Alder")
        self.assertEqual(result["repeatFailures"], {reason:2})
        self.assertEqual(result["dryMiningReviews"], 3)
        self.assertEqual(result["minimumSampledHealth"], 19)
        self.assertEqual(result["sampledActivities"], {"blocked":2, "work":1})

    def test_partial_last_sample(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root)
            path = folder / "plugins/Mineions/trace.jsonl"
            path.parent.mkdir(parents=True)
            self.assertEqual(read_trace(folder), [])
            path.write_text('{"tick":200}\n{"tick":')
            self.assertEqual(read_trace(folder), [{"tick":200}])


if __name__ == "__main__":
    unittest.main()
