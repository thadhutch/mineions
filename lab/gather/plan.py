"""Translate the verified target items into a Survival shopping list using local server recipes."""
from collections import Counter
from pathlib import Path
import json, zipfile, math

ROOT = Path(__file__).resolve().parents[2]
TAGS = {
    "#spruce_logs": "spruce_log",
    "#dark_oak_logs": "dark_oak_log",
    "#oak_logs": "oak_log",
    "#birch_logs": "birch_log",
    "#acacia_logs": "acacia_log",
    "#planks": "spruce_planks",
    "#logs": "spruce_log",
    "#wooden_slabs": "spruce_slab",
    "#coals": "coal",
    "#stone_crafting_materials": "cobblestone",
}
SMELT = {
    "stone": "cobblestone",
    "glass": "sand",
    "iron_ingot": "raw_iron",
    "copper_ingot": "raw_copper",
    "brick": "clay_ball",
}
RAW = set(
    "spruce_log dark_oak_log birch_log acacia_log oak_log cobblestone mossy_cobblestone calcite coal raw_iron raw_copper sand clay_ball spruce_leaves oak_leaves short_grass fern allium red_tulip poppy oxeye_daisy wheat_seeds sugar_cane string leather water_bucket".split()
)


def recipe(archive, item):
    r = json.loads(archive.read("data/minecraft/recipe/" + item + ".json"))
    assert r["result"]["id"] == "minecraft:" + item
    parts = (
        r["ingredients"]
        if "ingredients" in r
        else [r["key"][k] for k in "".join(r["pattern"]) if k != " "]
    )
    ingredients = Counter()
    for part in parts:
        if isinstance(part, list):
            part = part[0]
        key = part.replace("minecraft:", "")
        ingredients[TAGS.get(key, key)] += 1
    return r["result"].get("count", 1), ingredients


def budget(archive, model):
    items = Counter(
        b["id"]
        for b in model["cells"]
        if not b.get("natural")
        and b["state"].get("part") != "head"
        and b["state"].get("half") != "upper"
    )
    assert items == Counter(model["items"])
    raw, spares, batches, smelts = Counter(), Counter(), Counter(), Counter()

    def need(item, count):
        used = min(count, spares[item])
        count -= used
        spares[item] -= used
        if not count:
            return
        if item in RAW or item.endswith("_wool"):
            raw[item] += count
        elif item in SMELT:
            smelts[item] += count
            need(SMELT[item], count)
        else:
            produced, parts = recipe(archive, item)
            n = math.ceil(count / produced)
            spares[item] += n * produced - count
            batches[item] += n
            for ingredient, qty in parts.items():
                need(ingredient, n * qty)

    terrain = {}
    for item, n in items.items():
        if item in ("grass_block", "farmland", "dirt_path"):
            terrain[item] = n
        elif item.startswith("potted_"):
            need("flower_pot", n)
            need(item[7:], n)
        else:
            need({"wheat": "wheat_seeds", "water": "water_bucket"}.get(item, item), n)
    fuel = sum(math.ceil(n / 8) for n in smelts.values())
    raw["coal"] += fuel
    return dict(
        name=model["meta"]["name"],
        raw=raw,
        terrain=terrain,
        smelts=smelts,
        fuel=fuel,
        batches=batches,
        spares=+spares,
    )


def plan():
    with zipfile.ZipFile(next((ROOT / "runtime/hill/versions/26.4.1").glob("*.jar"))) as z:
        homes = [
            budget(
                z,
                json.loads(
                    (ROOT / "examples/room-sequence" / (h + ".json")).read_text()
                ),
            )
            for h in ["croft", "inn"]
        ]
    targets = sum((h["raw"] for h in homes), Counter())
    timber = {
        "spruce_log",
        "dark_oak_log",
        "oak_log",
        "acacia_log",
        "birch_log",
        "sugar_cane",
        "poppy",
        "oxeye_daisy",
        "allium",
        "red_tulip",
        "spruce_leaves",
        "fern",
        "short_grass",
        "wheat_seeds",
    }
    jobs = {"Alder": {}, "Willow": {}}
    for item, n in targets.items():
        if item == "water_bucket":
            for job in jobs.values():
                job[item] = 1
        else:
            jobs["Alder" if item in timber else "Willow"][item] = n
    assert sum(map(Counter, jobs.values()), Counter()) == targets
    return dict(homes=homes, targets=targets, jobs=jobs)


if __name__ == "__main__":
    print(json.dumps(plan(), indent=2))
