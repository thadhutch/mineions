"""Summarize sampled activity and distinct failure events without scoring travel as failure."""
from collections import Counter
import gzip
import json
import re
import sys
from pathlib import Path


def proximity(rows):
    """Compare co-sampled block positions, including stationary night watches."""
    positions = {(r["tick"], r["name"]): r["position"].split() for r in rows}
    total = close = 0
    for (tick, name), a in positions.items():
        b = positions.get((tick, "Willow"))
        if name != "Alder" or not b:
            continue
        total += 1
        if a[0] == b[0] and sum((int(x)-int(y))**2 for x, y in zip(a[1:], b[1:])) <= 12**2:
            close += 1
    return {"pairedSamples": total, "within12Blocks": close}


def expedition(samples, log, name):
    """Sampled milestones and event counts. A respawn can mimic a successful return."""
    first = {}
    start_y = int(samples[0]["position"].split()[-2])
    injured = None
    previous = None
    stationary_since = longest = 0
    for row in samples:
        tick = row["tick"]
        pack = row.get("pack", {})
        y = int(row["position"].split()[-2])
        if row["position"] != previous:
            stationary_since = tick
            previous = row["position"]
        longest = max(longest, tick - stationary_since)
        if row["progression"].get("workingPicks", 0) >= 2:
            first.setdefault("sparePick", tick)
        if pack.get("TORCH", 0) >= 4:
            first.setdefault("fourTorches", tick)
        if any(k.startswith("COOKED_") or k in {"APPLE", "BREAD", "SWEET_BERRIES",
                "BAKED_POTATO", "CARROT", "GLOW_BERRIES", "DRIED_KELP", "MELON_SLICE",
                "BEETROOT", "POTATO"} for k in pack):
            first.setdefault("food", tick)
        if y <= start_y - 12:
            first.setdefault("twelveBelowStart", tick)
        if "twelveBelowStart" in first and y >= start_y - 3:
            first.setdefault("backNearStartingElevation", tick)
        if row["health"] < 14 and injured is None:
            injured = row["position"]
            first["hurt"] = tick
        if injured is not None and injured != row["position"]:
            first.setdefault("movedAfterInjury", tick)
        if injured is not None and row["health"] >= 14:
            first.setdefault("healthyAfterInjury", tick)
    return {
        "firstSampleTicks": first,
        "longestSamePositionTicks": longest,
        "dryCaveDepartures": log.count(name + " leaving dry cave at "),
        "confirmedDryCaveExits": log.count(name + " exited dry cave at "),
        "retracedLegs": log.count(name + " retracing walk to "),
        "caveArrivals": log.count(name + " reached cave candidate "),
        "localTorchPlacements": log.count(name + " placed torch "),
        "nightTorchPlacements": log.count(name + " night place_torch completed — Placed TORCH at "),
        "deathReports": log.count(name + " fell at "),
        "routeChanges": sum(name + " blocked " in line and "changing route" in line for line in log.splitlines()),
    }


def observe(rows, log, name):
    samples = [row for row in rows if row["name"] == name]
    if not samples:
        return {}
    events = re.findall(r"Mineions\] " + name + r" blocked (.+)", log)
    repeated = Counter(events)
    last = samples[-1]
    return {
        "expedition": expedition(samples, log, name),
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


def read_log(folder):
    """Paper rotates the log at UTC midnight, including mid-trial."""
    logs = folder / "logs"
    def order(path):
        day, index = path.name.removesuffix(".log.gz").rsplit("-", 1)
        return day, int(index)
    parts = []
    for path in sorted(logs.glob("????-??-??-*.log.gz"), key=order):
        with gzip.open(path, "rt") as stream:
            parts.append(stream.read())
    parts.append((logs / "latest.log").read_text())
    return "\n".join(parts)


def read_trace(folder):
    path = folder / "plugins/Mineions/trace.jsonl"
    if not path.exists():
        return []
    with path.open() as stream:
        return [json.loads(line) for line in stream if line.endswith("\n")]


if __name__ == "__main__":
    folder = Path(sys.argv[1])
    rows = read_trace(folder)
    log = read_log(folder)
    print(json.dumps({name: observe(rows, log, name) for name in ("Alder", "Willow")}, indent=2))
