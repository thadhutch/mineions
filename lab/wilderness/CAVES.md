# Cave exploration trials

Run `bash lab/wilderness/opus-run.sh 42` or substitute seed 12345. These runs use the signed-in Opus bridge, an isolated Paper world on Normal difficulty, empty inventories, and one mining order for the pair. Each world ran for 30,000 active ticks, equivalent to 25 minutes at normal speed. The excavation limit stayed at 320 cuts per miner. The camp locations matched the previous survey trials on each seed.

## Strategy

After making stone tools, the crew looks for a meal, a spare pick, six planks and four torches. The local iron and coal search follows reachable exposed blocks and looks for walkable cave openings. It can keep scouting without breaking blocks. The crew can light an approach, explore different levels in the same horizontal sector, and retrace safe upper landings. The automatic planner rejects downward staircase orders and limits horizontal tunnel orders to three blocks. Starter stone, emergency exits, specific player orders, construction and later diamond work retain separate rules.

Alder prioritizes tools and smelting. Willow has a longer food patrol. Both can hunt, gather fuel and share spare supplies. Direct help requires a physical handoff. A safe route to an injured partner is still necessary.

## Wilderness results

| Trial | Seed | Logged stone | Iron ore | Workers seen with food | Reported deaths | Verified gear at shutdown |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| [Previous survey](opus-survey-42.json) | 42 | 394 | 7 | 0 | 0 | Alder had a shield, iron sword and iron pick |
| [Previous survey](opus-survey-12345.json) | 12345 | 371 | 2 | 0 | 1 | No iron gear |
| [First revision](opus-expedition-42.json) | 42 | 269 | 0 | 0 | 0 | No iron gear |
| [First revision](opus-expedition-12345.json) | 12345 | 185 | 8 | 0 | 1 | Both had shields and iron swords |
| [Cave exploration](opus-caves-42.json) | 42 | 60 | 0 | 2 | 1 | No iron gear |
| [Cave exploration](opus-caves-12345.json) | 12345 | 70 | 2 | 1 | 1 | Alder had a shield |
| [Torch restocking replay](opus-restock-42.json) | 42 | 70 | 0 | 1 | 0 | No iron gear |

The first revision kept cutting horizontal galleries when the crew lacked supplies for a deeper staircase. The next revision removed that fallback for iron and coal. On seed 42 Alder carried a carrot and Willow eventually cooked pork. Willow died and returned during the night. On seed 12345 Alder had cooked beef and a spare pick, made a shield and spent two torches on night shelter. Willow died and respawned above the trees. Neither cave trial logged an arrival at a selected cave waypoint. A direct ore approach or an unmarked opening does not produce that event.

The two cave trials used successive builds. Seed 12345 added the ability to cook in a personal smith furnace if the worker lacks a kitchen. An active nonfood batch, another worker's station or a locked furnace is ineligible. Both builds could run out of light for the next trip despite still carrying one to three torches. The subsequent revision starts restocking below four.

Stone counts use the local controller's exact `harvested STONE` log entries. They exclude dirt, other rock types and separate physical actions. Iron counts include both regular and deepslate iron ore. Food requires a ready-to-eat item in a sampled pack. Raw meat does not qualify. Samples occur every 200 ticks and can miss brief events. Death reports count logged falls even after automatic revival. A return to full health or camp elevation can be a respawn. Shelter work can also produce long stretches in one position. The stopped-world verifier compares inventory, armor and offhand with saved player files. These single trials cannot isolate the effect of an individual change.

## Torch restocking replay

Both workers survived with 20 health and 20 hunger at every sample. Willow reached stone tools at tick 3,200. The trace showed torches at 6,200, cooked mutton at 6,800 and a spare pick at 7,400. She reached five cave waypoints, placed four torches locally, harvested four coal ore and finished with two cooked mutton, 16 torches and three charcoal. Five waypoints can belong to the same cave. Alder made stone tools and lit a passage but repeatedly failed to return to daylight. The last attempted exit faced a drop. No armor was equipped.

Willow's automatic plans repeatedly called for eight coal before general mining. As coal became torches, the stock target stayed unmet. After this replay the planner began removing coal prerequisites immediately before general mining, including when separated by stone or iron gathering. Explicit user orders, standalone coal jobs and recipes or deliveries that require coal are preserved. `lab/CavePlanCheck.java` tests these cases. The next two wilderness runs included this change.

## Controlled check

Run `bash lab/wilderness/check-cave.sh` separately with no other housing lab running. It provisions a single agent on Peaceful in a constructed gallery. In the final check Alder started with two torches, made charcoal, reached a selected cave waypoint, placed four torches along the route, and mined exposed iron without breaking ordinary stone. The second phase cleared his pack and verified that he could cook a porkchop with planks at the original smith furnace without a second furnace. This test isolates execution once supplies and a walkable entrance are available.

## Cave selection and return routes

The next build ranked reachable caves by exposed iron, rock faces, unexplored floor and walking distance. After three distinct nearby landings without iron, a worker marks the area unproductive and looks for daylight. The log distinguishes choosing an exit from reaching one.

* [Seed 42](opus-frontier-42.json) recorded 52 stone, no iron and one death (Willow). Alder kept backtracking underground. The log recorded 11 attempts to retrace a route.
* [Seed 12345](opus-frontier-12345.json) recorded 68 stone, two iron ore harvested by Willow, a shield for Alder and no deaths.
* Neither run recorded a selected cave arrival. These runs give no evidence of a natural dry cave exit.

The follow-up keeps a route anchored at daylight, removes loops and avoids retrying the same return point. It rechecks the path on current terrain. A worker trapped under a canopy can clear soil to reach a verified walk back to daylight. Workers can also approach known iron from another nearby vantage point. Automatic mining plans can let local torch production replace a coal quota followed by torch crafting.

### Controlled regressions

Run the checks individually on an idle lab. These are provisioned Peaceful tests. They do not measure discovery rates or survival on Normal.

* `bash lab/wilderness/check-return.sh homes-D9Y3n9` needs the original local seed 42 save. It copies the world and removes two scaffold blocks placed after the stall. Alder started at (-42, 64, 25), cleared three soil blocks near the top and walked five steps to daylight at (-45, 68, 22).
* `bash lab/wilderness/check-cave.sh --dry` removes the iron target from the gallery and verifies three or more arrivals followed by a confirmed exit, with no ordinary stone harvested.

### Wilderness follow-up

[Seed 42 with the return changes](opus-return-42.json) logged 60 stone, no iron, no selected cave arrivals and one death (Willow). Alder requested two backtracking legs and Willow four. Both made stone tools and carried torches. Neither had ready-to-eat food at any sample. The logs show repeated coal attempts before food. At tick 29,800 Alder was hunting a pig outdoors and Willow was looking for a route to him. The return replay demonstrates recovery from one particular trap. The wilderness results still show delays getting fed and regrouping, with no gain in iron or survival on this seed.

### Nighttime cave checks

Run these on an idle lab. Both use a disposable Peaceful world with time frozen at midnight.

* `bash lab/wilderness/check-cave.sh --night` starts a provisioned Alder at a roofed cave entrance. He must move under cover, place a torch and harvest the iron ore on the far wall.
* `bash lab/wilderness/check-cave.sh --replay` requires the local `runtime/homes-D9Y3n9` save. It copies the stopped world, removes the remaining planks from Willow's old shelter and restores her dusk position, supply counts and coal queue. It checks that she reaches a cave waypoint. The saved world includes later terrain changes. Agent memory, tool wear and the original mob encounters are not replayed.

At dusk, an equipped miner can cross a short stretch of indirect skylight under rock to reach darker cover. An exposed surface, an owned shelter seal, missing supplies or visible hostiles prevent this maneuver. The normal terrain, combat and recovery checks still apply. A full wilderness run can reach night before either miner has supplies or finds an entrance, so record whether the cave behavior was exercised.

## Preparation and travel on seed 42

The default shift prioritizes a stone pick and sword, then food, then light. Willow leads the hunt and Alder leads exploration. Catch-up trips use a walkable route and time out so an inaccessible partner cannot block the entire shift. Combat, shelter, recovery and specific orders can interrupt the sequence.

| Build | Within 12 blocks | First 12,000 ticks only | Workers seen with food | Workers seen with four torches | Cave arrivals | Deaths |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| [Earlier return trial](opus-return-42.json) | 41/150 | 3/60 | 0 | 2 | 0 | 1 |
| [Food first](opus-paired-42.json) | 17/150 | 5/60 | 2 | 2 | 2 | 1 |
| [Earlier regrouping](opus-together-42.json) | 17/150 | 17/60 | 0 | 0 | 0 | 2 |
| [Furnace reserve](opus-provisions-42.json) | 131/150 | 54/60 | 1 | 0 | 0 | 0 |

Each trial used empty inventories and ran 30,000 active ticks on Normal. None produced iron. Proximity uses straight-line distances between block positions sampled at the same tick. It includes shelter time and cannot establish a walkable connection. The earlier regrouping trial also picked up concurrent night navigation changes. These single runs cannot isolate causes.

In the first revision Alder reached two cave waypoints. In the second he repeatedly lacked furnace stone after hunting. The final revision gives a healthy miner a bounded opportunity to gather eight cobblestone before a hunt and expands the search if raw food still needs cooking. Alder had cooked mutton by tick 4,400. Willow was hurt late in the run and repeatedly needed food. Both survived, but neither reached the light or cave milestones.

Run `bash lab/wilderness/check-provisions.sh` on an idle lab to isolate the furnace step. On Peaceful with supplied starter tools, planks and a bench, Alder mined eight cobblestone and then cooked supplied beef. This check does not exercise hunting or sharing.

### Reusing furnaces and returning from hunts

[The preparation trial](opus-prepare-42.json) and [the prior furnace reserve trial](opus-provisions-42.json) both started empty on seed 42, Normal, for 30,000 active ticks. Each build has one run here. Model decisions, mob encounters and routes varied.

| Measure | Furnace reserve | Return and furnace reuse |
| --- | ---: | ---: |
| Stone blocks harvested by Alder / Willow | 13 / 6 | 33 / 42 |
| Workers carrying cooked food at shutdown | 1 | 2 |
| Torches carried by Alder / Willow at shutdown | 0 / 0 | 6 / 0 |
| Recorded cave arrivals | 0 | 0 |
| Iron ore harvested | 0 | 0 |
| Deaths | 0 | 0 |

Count stone from the server's harvested STONE events. Use saved inventories for final supplies. Willow finished cooking after the last 200-tick sample. Alder first had a cooked meal, two working picks, at least six planks and four torches together at tick 28,800. His first stone pick and first cooked food both came later than in the earlier run. Only the last 1,200 ticks remained for a fully supplied search.

The controlled check in `bash lab/wilderness/check-provisions.sh` supplies beef and a log after the miner gathers furnace material. It checks that one furnace handles food and charcoal, verifies torch production and moves the miner outside the work area to test walking back. This isolates the return leg from hunting and does not change the wilderness trial.
