"""Summarize sampled activity and distinct failure events without scoring travel as failure."""
from collections import Counter
import json
import re
import sys
from pathlib import Path


def observe(rows, log, name):
    samples = [row for row in rows if row["name"] == name]
    if not samples:
        return {}
    events = re.findall(r"Mineions\] " + name + r" blocked (.+)", log)
    repeated = Counter(events)
    last = samples[-1]
    return {
        "lastTick": last["tick"],
        "lastPosition": last["position"],
        "lastActivity": last["progress"],
        "sampledActivities": dict(Counter(s["activity"] for s in samples)),
        "minimumSampledHealth": min(s["health"] for s in samples),
        "minimumSampledFood": min(s["food"] for s in samples),
        "bestRemainingIronCost": min(s["progression"]["ironNeeded"] for s in samples),
        "blockedEvents": len(events),
        "repeatFailures": {k: v for k, v in repeated.most_common() if v > 1},
        "dryMiningReviews": sum("48 cuts without more" in e for e in events),
    }


def read_trace(folder):
    path = folder / "plugins/Mineions/trace.jsonl"
    if not path.exists():
        return []
    with path.open() as stream:
        return [json.loads(line) for line in stream if line.endswith("\n")]


if __name__ == "__main__":
    folder = Path(sys.argv[1])
    rows = read_trace(folder)
    log = (folder / "logs/latest.log").read_text()
    print(json.dumps({name: observe(rows, log, name) for name in ("Alder", "Willow")}, indent=2))
