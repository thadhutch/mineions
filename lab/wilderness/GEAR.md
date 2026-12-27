# Wilderness gear benchmark

Run `bash lab/wilderness/gear-benchmark.sh 42 832541 12345` from the repository root. The runner creates a new network-isolated Paper world per seed, selects a walkable camp near the origin (falling back to world spawn), checks both inventories are empty, and issues one mining order. Site scoring favors water, trees, grass and cane. It does not inspect ore. Terrain generation and the exact camp can vary between runs. The companions have 60,000 game ticks, equivalent to 50 minutes at 20 TPS. Peaceful difficulty isolates resource acquisition from hostile mobs. Accelerated ticks shorten the real time available to wall-clock cooldowns. The offline controller runs without Opus.

A successful armor trial requires all four iron pieces equipped on each companion at shutdown. The stricter iron kit milestone additionally tracks a shield, iron sword, iron pick and bucket through Progression. Saved player NBT must match inventory counts, armor and offhand. The first-iron milestone samples each pack every 20 ticks and can miss an item immediately smelted or spent. Ore broken counts mining log entries. Scouting entries are intended destinations. A cave candidate means a walkable, dark, downhill rock landing. It does not guarantee a large cave or iron. Positions are sampled every 1,000 ticks. A sampled return means traveling at least 24 blocks horizontally from the site and later coming within eight blocks. Brief returns between samples can be missed.

The lab enables `prospectingRadius: 112`. Without configuration the normal excavation radius stays at 40 blocks. The radius expands only after an initial local search. The construction quarry retains its original radius. Surface scouting uses opposite initial headings, scores safe reachable landings, records visited waypoints for both companions, skips previously selected sectors and eventually falls back to the staircase. Soil excavation is bounded separately. The crew can share cobblestone with another miner short of furnace materials. The existing work limit remains 320 rock cuts per companion.

For the longer allowance experiment, run `GEAR_EXTENDED=1 bash lab/wilderness/gear-benchmark.sh 42`. This changes only the disposable copy's rock allowance to 1,600. The tick budget, timber limit and survival checks stay the same. No materials, gear or teleports are provided after spawning.

## Observations

The three main trials used the same compiled Work source. Five of the six miners reached 320 cuts. The exception was Alder on seed 12345, who was trying to return to his furnace. Both agents had shields in all three saves. No armor slot was occupied.

| Seed | Iron ore broken by Alder | Iron ore broken by Willow | Other iron gear in packs |
| --- | ---: | ---: | --- |
| 42 | 4 | 9 | Two swords and Willow's pickaxe |
| 832541 | 1 | 2 | None |
| 12345 | 2 | 2 | None |

The initial seed 832541 pilot had stopped at stone for Alder and no pick for Willow. That pilot preceded the field table recovery and return sweep. Both then found iron in the benchmark at the same starting camp. The sample is too small to assign the difference to either change individually.

On the extended seed 42 run, the camp differed by a few blocks. Neither agent hit the higher cap. Alder struggled to place a furnace after 157 cuts and Willow struggled to return to hers after 361. Their combined ore count was four. A larger budget alone did not make gearing reliable. I then added furnace placement in supported wall recesses, a saved approach position and a route fallback for the final seed 12345 experiment.

The extended seed 12345 replay with the furnace changes produced 6 and 18 logged iron ore breaks. Willow equipped iron boots and a shield and carried an iron sword, pick and bucket. Both still reported difficulty returning to a furnace. No full suit was verified. See `gear-results.json` for all three standard and two extended runs, in that order. These are separate starts, not continuations.

## Navigation audit

In the standard seed 12345 save, Alder's graph contained 312 directed links. Breadth-first traversal from the logged stall at (128,119,22) reached 92 positions, including (146,135,20), within three coordinate steps of the remembered viewpoint (147,136,21). That viewpoint existed in the graph but was unreachable from the stall. The furnace block itself was at (148,135,23). Proximity alone does not prove safe access. In the later replay the graph had 202 links, but only two positions were reachable from (156,151,-8), with no connection to the recorded furnace approach (123,135,-31).

The local gear routine tries live pathfinding and the saved approach. Landmark visits use Footpaths, which follows up to 12 steps at a time. A next experiment should route to the best connected approach, check for a safe final local path and record which gap prevented the return. Test recovery from outside the connected region separately. Opus was offline for every run here.
