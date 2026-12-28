"""Summarize an already verified FarmTrial bare run, including offhand shield."""
import json
from observations import observe, proximity, read_log, read_trace
import sys
import math
import re
from pathlib import Path

folder = Path(sys.argv[1])
data = json.loads((folder / "plugins/Mineions/result.json").read_text())
assert data["startingArmor"] == "none" and data["auto"]
log = read_log(folder)
summary = {key: data[key] for key in ("seed", "site", "ticks")}
summary["run"] = folder.name
if "timing" in data:
    timing = data["timing"]
    total = timing["normalTicks"] + timing["fastTicks"]
    assert total >= data["ticks"] - 6 and timing["elapsedSeconds"] > 0
    summary["timing"] = dict(timing, effectiveTPS=round(total/timing["elapsedSeconds"], 1))
usage = folder / "mind/runtime/usage.jsonl"
if (folder / "mind").exists():
    calls = [json.loads(line) for line in usage.read_text().splitlines()]
    assert data["difficulty"] == "NORMAL"
    summary["difficulty"] = data["difficulty"]
    summary["stopReason"] = data["stopReason"]
    summary["opus"] = {}
    for name in ("Alder", "Willow"):
        valid = [c for c in calls if c["name"] == name and not c["error"] and
                 any("opus" in model for model in c["models"])]
        assert valid, f"No confirmed Opus call for {name}"
        summary["opus"][name] = {
            "models": sorted({m for c in valid for m in c["models"] if "opus" in m}),
            "confirmedResponses": len(valid),
            "acceptedPlans": log.count(name+" planned ") - log.count(name+" planned night work "),
            "errors": sum(c["name"] == name and c["error"] for c in calls),
            "sharedLegs": log.count(name+" following shared route via "),
        }

summary["rockLimit"] = int(re.search(r"MAX_ROCK=(\d+)", (folder / "src/Work.java").read_text())[1])
rows = read_trace(folder)
summary["proximity"] = proximity(rows)
summary["milestones"] = data.get("milestones", {})
_, home_x, _, home_z = data["site"].split()
for name in ("Alder", "Willow"):
    samples = re.findall(r"Mineions\] (\d+) " + name + r" \w+ Location.*?,x=(-?[\d.]+),y=(-?[\d.]+),z=(-?[\d.]+)", log)
    distances = [(int(t), math.hypot(float(x)-int(home_x), float(z)-int(home_z))) for t,x,y,z in samples]
    away = next((t for t,d in distances if d>=24), None)
    back = next((t for t,d in distances if away is not None and t>away and d<=8), None)
    inventory = data[name]
    armor = data[name + "Armor"]
    summary[name] = {
        "armor": armor,
        "hitLimit": any(name+" blocked mine" in line and "Reached the work limit" in line for line in log.splitlines()),
        "maxSampledDistance": round(max((d for t,d in distances), default=0), 1),
        "minSampledY": min((int(float(y)) for _,_,y,_ in samples), default=None),
        "sampledReturnTick": back,
        "tablesCrafted": log.count(name+" crafted CRAFTING_TABLE"),
        "tablesBroken": log.count(name+" harvested CRAFTING_TABLE"),
        "fullIron": armor == ["IRON_BOOTS", "IRON_LEGGINGS", "IRON_CHESTPLATE", "IRON_HELMET"],
        "inventory": inventory,
        "offhand": data.get(name + "Offhand"),
        "stoneHarvests": log.count(name + " harvested STONE"),
        "ironOreBroken": log.count(name + " harvested IRON_ORE") + log.count(name + " harvested DEEPSLATE_IRON_ORE"),
        "scouting": [line.split(name + " scouting ")[1] for line in log.splitlines() if name + " scouting " in line],
    }
    if rows:
        summary[name]["observations"] = observe(rows, log, name)
print(json.dumps(summary, indent=2))
