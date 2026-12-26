# Two-player roof drills and repairs

This is an isolated Paper 26.4.1 Workshop controller. No change to the live Mineions plugin, planner, memories, server or world is required. It uses the existing Survival fake players and placement controller. Their earlier designs drive the targets. There are no model calls during construction.

## What changed

I reviewed the pushed task queue, verified outcome memory and route invalidation in Planner, FieldNotes, Footpaths and NavigationGraph (origin/main through 5665cfb). The lab has separate dependencies and uses its own implementation of those ideas. Each actor claims one reachable task, drops failed standing positions for the current phase, and checks the block after interacting. The team saves successful foot positions in local coordinates per design. A saved position is only a hint. The current path, reach and visible support face must still work. The replay count records choices of a remembered stance, including attempts that may later fail.

Alder prioritizes tower caps. Willow prioritizes slopes. Both can claim any remaining job. The crew places lower courses before their covers, checks which half a side click will hit, avoids low pockets between intersecting roofs and descends interior pillars before walking away. They alternate construction and removal for at most four passes. The repair command may remove matching stairs or slabs above a missing support and queues their replacement. The repair check must still pass after these operations.

## Measured results

The two archived plans supply 279 Lodge and 302 Hollow positions. The filter in roofs.py includes the elevated stair and slab trim, ridges, tower cores, caps and finials. This definition is specific to these two designs. A match requires the right material at the right coordinate and all explicitly requested states. Unspecified properties such as Minecraft's computed stair connections are outside the score.

The final repeated series used one controller revision and five resets per design. Both actors contributed on every run. The lab retained learned positions from development. An earlier version got stuck inside both buildings. Removing doors from the fixture and permitting temporary indoor lifts were tested together, so individual effects are unknown.

| Pair | Lodge | Hollow | Extra blocks, Lodge / Hollow | Shell type changes |
| --- | ---: | ---: | ---: | ---: |
| c1 | 279/279 | 302/302 | 0 / 0 | 0 |
| c2 | 279/279 | 302/302 | 0 / 0 | 0 |
| c3 | 279/279 | 302/302 | 0 / 0 | 0 |
| c4 | 279/279 | 302/302 | 0 / 0 | 0 |
| c5 | 279/279 | 302/302 | 11 / 5 | 0 |

An additional fresh lab used no saved positions. Both roofs passed with zero extras and zero shell type changes. Across these twelve drills, all 3,486 roof positions matched and ten builds passed cleanup. The two failures under the stricter clean-pass definition were dirt columns inside the footprint. Roof counts alone miss them. DONE means scheduling stopped. The independent checker returns nonzero for a cleanup failure. The test does not score player egress or safe occupancy.

On a separate copy of the earlier hands-off world (run two in AUTONOMY.md), the first repair pass took the Lodge from 238 to 275 and the Hollow from 263 to 300. The second revision opened existing covers over the last six missing blocks and restored them. Both finished at full roof count. An offline comparison of both 35 × 35 × 23 scans against the older world found no changed block data outside the targets. This preserves the old non-roof gaps and any old scaffold debris. This was a two-pass repair with a controller update between passes. It does not establish a complete house build from scratch.

## Reproduce in a fresh lab

Use the local Paper and Docker prerequisites from TRIAL.md. Keep this separate from any other lab. The marker for destructive plot resets can only be created before the lab world exists. Set LAB to the name printed by setup.sh. The fixture is an unfinished house with open doorways and no ladders, farmland, water, foliage or loose plants. Only the shell is prebuilt. The harness moves the players to the starting apron and clears the disposable plot between drills. No teleport or manual work order is used during a scored run. Difficulty is Peaceful with supplied tools and materials, fixed daylight, disabled random ticks, a 500 TPS target and server-side movement, aiming and digging.

```bash
bash lab/homes/setup.sh
LAB=homes-XXXXXX
home_trial() { bash lab/homes/server.sh "$LAB" "$@"; }
python3 lab/homes/roofs.py "$LAB" --fixtures
home_trial build
home_trial start
bash lab/homes/prepare.sh "$LAB"
home_trial cmd 'list' 'tick rate 500'
bash lab/homes/series.sh "$LAB" Willow-c1 Alder-c1 Willow-c2 Alder-c2 Alder-c3 Willow-c3 Willow-c4 Alder-c4 Alder-c5 Willow-c5
home_trial cmd 'tick rate 20' 'save-all flush'
home_trial stop
python3 lab/homes/roof_check.py "$LAB" {Alder,Willow}-c{1..5}
node lab/homes/check-save.cjs "$LAB" c5
python3 lab/homes/report.py "$LAB" c1
```

Only the final pair remains in the world. Each run retains a separate .scan, .missing and .ledger file. The optional report renders the chosen pair in examples/roof-trial.html. For repair, copy a stopped test world's world directory into a fresh lab with the same plot origins, generate targets without --fixtures and skip prepare.sh and drill.sh. Spawn the two actors on the corresponding clear apron before issuing workshop repairroof Alder restore or workshop repairroof Willow restore via the lab console. Wait for DONE before moving between plots. Choose a new suffix for each attempt. The repair command reads the surrounding blocks from the world and never pastes a shell. To compare a fully repaired pair against the original, run python3 lab/homes/repairs.py OLD_LAB NEW_LAB SUFFIX.
