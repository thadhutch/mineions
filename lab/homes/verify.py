"""Verify both autonomous checkpoints against the source gallery and trial log."""
from collections import Counter
from pathlib import Path
import json
import re
import sys

repo = Path(__file__).resolve().parents[2]
data = repo / "runtime" / sys.argv[1] / "plugins/Workshop"
gallery = (repo / "examples/companion-homes.html").read_text()
artists = json.loads(re.search(r"const artists=(.*)\n", gallery)[1])
log = (data / "trial.log").read_text().splitlines()
assert log[-1].endswith("Willow DONE jobs=0"), "Trial did not finish"
ticks = [int(s.split()[0]) for s in log]
assert ticks == sorted(ticks)
assert not list(data.glob("*.orders")), "Unexpected external work orders"
for artist in artists:
    name = artist["name"]
    def read(ext):
        return json.loads((data / f"{name}.{ext}").read_text())

    stages = [s.split()[2] for s in log if f" {name} " in s and " jobs=" in s]
    integrated = "SHELL" in stages
    if integrated:
        assert not (data/"drill.enabled").exists()
        if "REGROUP" in stages:
            assert stages.index("REGROUP")==5
            stages.remove("REGROUP")
        assert stages[:6] == "EXCAVATE FOOTINGS GROUND FRAME SHELL STRIP".split()
        garden = stages.index("GARDEN")
        assert stages[6: garden] in [["ROOF", "CLEAN"]*n for n in range(1,5)]
        assert stages[garden:garden+4] == "GARDEN FINISH PATCH CLEAN".split()
        assert sum(f" {name} CLEAN roof_remaining=" in line for line in log) in (1,2)
    else:
        assert stages[:9] == "EXCAVATE FOOTINGS GROUND FRAME ROOF STRIP FINISH PATCH CLEAN".split()
    assert stages[-1] == ("CROSS" if name == "Alder" else "DONE")
    plan = {}
    for bid, state, natural, coords in artist["review"]["rows"]:
        if natural:
            continue
        for i in range(0, len(coords), 3):
            site = tuple(coords[i:i+3])
            assert site not in plan
            plan[site] = (bid, state)
    assert plan == {(b["x"], b["y"], b["z"]): (b["id"], b["state"]) for b in read("json")}
    scan = {(x,y,z): block for x,y,z,block in read("scan")}
    gaps = []
    for site, (bid,state) in plan.items():
        block = scan.get(site, "minecraft:air")
        props = dict(re.findall(r"(\w+)=([\w-]+)", block))
        if block.partition("[")[0] != "minecraft:"+bid or any(
            props.get(k) != str(v).lower() for k,v in state.items() if k != "lit"
        ):
            gaps.append([*site, bid, block])
    assert sorted(gaps) == sorted(read("missing"))
    matches = len(plan)-len(gaps)
    checkpoint = [s for s in log if f" {name} " in s and " matched=" in s][-1]
    assert f"matched={matches}/{len(plan)} " in checkpoint
    ledger = read("ledger")
    assert all(ledger["placed"].get(actor,0)>0 for actor in ("Alder","Willow"))
    for x,y,z in ledger["temporary"]:
        assert scan[(x-(0 if name=="Alder" else 48),y-180,z)] == "minecraft:dirt"
    if integrated:
        from roofs import roof
        targets = {(b["x"],b["y"],b["z"]) for b in read("json") if roof(name,b)}
        assert targets == {(b["x"],b["y"],b["z"]) for b in read("roof")}
        missing = {tuple(row[:3]) for row in gaps}
        print("Final roof",len(targets-missing),"of",len(targets))
    print(checkpoint)
    print(dict(Counter(row[3] for row in gaps)))
