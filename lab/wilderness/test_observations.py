import gzip
import tempfile
import unittest
from pathlib import Path
from observations import observe, proximity, read_log, read_trace


class ObservationsTest(unittest.TestCase):
    def test_distance_requires_matching_ticks_and_world(self):
        rows = [dict(tick=t, name="Alder", position="world 1 2 3") for t in range(4)]
        rows.extend(dict(tick=t, name="Willow", position=pos) for t, pos in enumerate(
            ["world 1 14 3", "world 1 15 3", "nether 1 2 3"]))
        self.assertEqual(proximity(rows), {"pairedSamples": 3, "within12Blocks": 1})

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

    def test_expedition(self):
        row = dict(name="Willow", tick=0, activity="work", position="world 3 70 0",
                   progress="mine", health=20, food=20, progression={"ironNeeded":33})
        low = dict(row, tick=200, position="world 2 53 0", health=8,
                   pack={"TORCH":4, "COOKED_MUTTON":1})
        rows = [row, low, dict(low, tick=400), dict(row, tick=600)]
        result = observe(rows, "Willow fell at world 2 53 0. Death location saved.", "Willow")["expedition"]
        self.assertEqual(result["longestSamePositionTicks"], 200)
        self.assertEqual(result["deathReports"], 1)
        self.assertEqual(result["firstSampleTicks"], {
            "food":200, "fourTorches":200, "twelveBelowStart":200, "hurt":200,
            "movedAfterInjury":600, "healthyAfterInjury":600, "backNearStartingElevation":600})

    def test_exit_attempt_is_not_a_return(self):
        row = dict(name="Alder", tick=200, activity="work", position="world 2 53 0",
                   progress="leaving", health=20, food=20, progression={"ironNeeded":33})
        log = "Alder leaving dry cave at world 2 53 0\nWillow exited dry cave at world 1 70 1"
        activity = observe([row], log, "Alder")["expedition"]
        self.assertEqual(activity["dryCaveDepartures"], 1)
        self.assertEqual(activity["confirmedDryCaveExits"], 0)

    def test_midnight_rotation(self):
        with tempfile.TemporaryDirectory() as root:
            logs = Path(root) / "logs"
            logs.mkdir()
            for n in (10, 2):
                with gzip.open(logs / f"2026-12-27-{n}.log.gz", "wt") as stream:
                    stream.write(str(n))
            (logs / "latest.log").write_text("current")
            self.assertEqual(read_log(Path(root)), "2\n10\ncurrent")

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
