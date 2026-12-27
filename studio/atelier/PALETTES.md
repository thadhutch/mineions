# Starter homes with Alder & Willow

Run from the repository root. These commands read local JSON and write to standard output. They make no model calls and never connect to Minecraft.

```sh
node studio/atelier/materials.js examples/palettes/taiga.json
node studio/atelier/materials.js examples/palettes/desert.json --brief
node studio/atelier/materials.js examples/palettes/island.json --brief
node studio/atelier/materials.js examples/palettes/taiga.json --check examples/palettes/sample.report.json
node --test test/palette.test.js test/atelier.test.js
```

## Three designs to try

- **Taiga reading room** — Give a 7×9 spruce cabin a cobblestone plinth, bark posts and a deep spruce stair roof with a slab ridge. Set fence windows one block back. The survey rules out sand even with a beach nearby. Scout birch for a pale porch if time allows. Six held wool cover two white beds once the crew has planks.
- **Desert courtyard** — Wrap a shaded porch around a sandstone room. The 72 sand spotted would make only 18 sandstone blocks if collected. Scout the savanna 80 blocks away for acacia posts, a door and warm stair eaves. Oak was ruled out and the taiga is beyond the 96-block limit. Save some sand for panes if a furnace and fuel become available.
- **Island shelter** — Start with twelve sandstone blocks from the 48 sand if collected. Set the two held torches on solid supports. A flat cap can use full blocks, but there is no known route to shaped roofing, a door or a workbench yet. Scout for logs before committing to a furnished house.

## Survey format

Copy [a survey](../../examples/palettes/taiga.json) and use short Java 1.21.4 IDs. The fields can coexist with the studio's terrain and approach data.

| Field | Meaning |
| --- | --- |
| biome | Required registry name of the site biome |
| nearby | Optional array of biome and distance pairs. Distance is a nonnegative whole number of blocks supplied by the scout |
| radius | Inclusive cutoff for nearby estimates, default 128 blocks |
| observed | Counts of raw blocks sighted within the entire search area, excluding held stock. Accepts overworld tree logs, stone, sand, red_sand, terracotta and white_wool. Zero explicitly rules out that source across the area. Omit unknowns |
| inventory | Counts of items actually held by the pair |

The tool prefers inventory, sightings, local hints and then nearby hints in distance order. Inputs point into sources. When a source is held and seen, alsoObserved records the separate sighting. A recipe inherits its least certain required source. A held finished item takes precedence over crafting and needs restocking once depleted. The wood and terrain lists are conservative scouting hints. Stone can require digging. Scarce trees, unsafe routes, ownership and inaccessible resources need a field check. Unlisted sources remain unknown.

Each role gives alternatives with acquisition steps. The roof list covers pitched stair roofs. Use matching slabs for ridges. A missing role means the tool found no supported route. It assumes the crew can hand harvest logs, make planks and sticks, craft a table and wooden tools, and use a furnace once supplied. It skips loot, trading, rare finishes and long production chains. It checks selected gates such as wool and iron nuggets but does no shared recipe budgeting, tool wear, pathfinding or placement simulation.

## Shared studio workflow

Use the output of `--brief` as the owner request for [team.py](team.py). The normal team workflow uses subscription calls and Docker. Only run this next command when starting a separate studio session.

```sh
brief=$(node studio/atelier/materials.js examples/palettes/taiga.json --brief) &&
  python3 studio/atelier/team.py "$brief"
```

Both designers receive the same constraints. The simulation retains its woodland terrain and approximate renderer. Some woods, masonry and torches may display generically. The brief guides design choices without enforcing them.

Pass a saved atelier report or plot containing `items` to `--check`. The [sample report](../../examples/palettes/sample.report.json) needs two more torches and flags ten oxidized copper stairs outside the palette. Only held finished items reduce shortfall. “Verify inputs” means a route exists and its quantities still need checking. “Restock” means held finished stock falls short. The check covers every reported item including landscaping and does not infer roles from coordinates.

## Studio presets

Alder and Willow both carry the six gallery combinations in their named profiles. They can use the wood and masonry roles without file or tool access. The profiles describe possible nearby sources and instruct both designers to check local conditions. The gallery uses biome-looks.json and validates the roof, walls and frame against the palette tool. The profile test checks both copies against this catalog.

For a surveyed commission, pass a local survey when creating the project. The tool resolves it before contacting a model and includes the resulting material options and acquisition notes in the saved brief. Resuming reuses that brief.

```sh
python3 studio/atelier/team.py 'Build a compact shaded home for two' --survey examples/palettes/desert.json
python3 studio/atelier/competition.py --survey examples/palettes/taiga.json
```

The commands above start design turns. For offline checks without model calls, run the following.

```sh
node studio/atelier/biome-views.mjs
(cd studio/atelier && python3 -m unittest test_biome_profiles)
```
