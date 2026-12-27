# Hearthwick Lodge in Survival

Use the isolated Paper lab from FULL-BUILD.md with the original Woodland Studio competition gallery. The fourth model is the reviewed joint revision. The importer keeps its block states and infers the 35 excavation cells from gaps in the original site terrain. Those cells are checked separately from the 2,019 designed positions.

```sh
bash lab/homes/setup.sh
LAB=homes-XXXXXX  # use the new directory name
python3 lab/homes/studio.py "$LAB" examples/woodland-studio.html
home_trial() { bash lab/homes/server.sh "$LAB" "$@"; }
home_trial build
bash lab/homes/run-studio.sh "$LAB"
home_trial cmd workshop
```

The lab starts two non-op fake players with supplies provided on demand. A shared Java controller assigns placements and repairs. It runs in accelerated Peaceful Survival on prepared terrain with fixed daylight and random ticks disabled. The ledger uses Alder as the plot name and tracks placements by both builders. Placement counts include repairs. The upper stair and slab group includes copper trim and excludes solid gable infill and the chimney.

Wait for DONE in the trial log before running these commands. An inactive controller or a stopped container alone does not indicate completion.

```sh
home_trial cmd 'tick rate 20' 'save-all flush'
home_trial stop
python3 lab/homes/verify.py "$LAB"
node lab/homes/check-save.cjs "$LAB"
node lab/homes/lodge.mjs "$LAB"
python3 lab/homes/archive.py "$LAB"
```

The viewer compares the original design with the final scan in the 29 by 29 design area. The saved chunk comparison covers a larger 35 by 35 area across 23 layers. The walk estimate assumes open doors. It cannot confirm that a player has used each station or slept in a bed.

## Trial results

The first server ran out of memory during roofing. With the smaller heap, the first completed run matched 1,771 positions, including 220 of 311 upper stairs and slabs. The revised controller allowed temporary beam anchors at future eaves, cleared supports before regrouping, and permitted routes across the upper shell.

The revised run matched 1,874 positions, including 310 upper stairs and slabs and 176 of 201 upstairs interior cells. Both trials cleared all 35 excavation cells. The saved world matched the final scan at 28,175 positions. The revised run left ten exterior dirt blocks and six indoor ones. Clearing just the indoor column at local x=1, z=-4, y=3 through 8 in an offline copy of the route model restored access to the bedroom level. The original save and viewer retain both columns. Upstairs access and finishing regressed even as roof coverage improved.

## Completion checks and recovery

The controller now builds the frame in three lifts, allows temporary anchors under future trim, and supplies Feather Falling IV boots to the two builders. The navigator considers deeper clear drops only with the boots and sufficient health. The reach check on every click remains 4.49 blocks. The finish pass can open wooden doors, prioritizes foliage near the trunk, and defers ground-level doors while indoor jobs are active. The patch pass can reserve an outer block of matching material for removal and replacement when a solid core or leaf is completely sealed. It cannot remove arbitrary terrain.

DONE means that the bounded attempts ended. Run the independent scan comparison, saved chunk comparison and then the following command for a strict acceptance check.

```sh
node lab/homes/lodge.mjs "$LAB" --require-complete
```

The last command still writes inspection.json and trial.html on a partial result. It returns failure if any designed position is unmatched, excavation is blocked, an extra block or registered support remains, a planned fixture is missing or unreachable, or a floor has no reachable standing space. The route model assumes doors can open. The Inspect control shows a cutaway with a magenta marker at each mismatch. The marker only appears in that diagnostic view.

The studio now warns about paths underneath stair blocks. The original plan calls for a dirt path at local (2, -1, 7) beneath the entry stair. The path turns back into dirt once covered. The controller stops spending repair attempts on that covered path. The original score still counts this mismatch.

The first fresh run with staged framing matched 1,999 positions with no temporary supports. The door and canopy revision reached 2,014 with three temporary blocks. Both matched all 311 upper stairs and slabs and had estimated access to all 14 fixtures.

A third fresh trial reached 2,005 with no supports. Twelve copper blocks had different oxidation states and one leaf and the covered path were unmatched. This trial repaired the enclosed chimney brick. Weather progression was still enabled in the fresh trials.

For a separate inspection, copy the stopped lab including its world, plugins, ledger and trial log into a fresh isolated lab directory. Rebuild the plugin, start the copy, and wait for both persistent Survival players. Run the following once, then wait for a new DONE at the end of the log before saving and verifying. The command reads the plan and current world without external work orders.

```sh
home_trial cmd 'weather clear' 'gamerule minecraft:advance_weather false' 'tick rate 500' 'workshop inspect'
```

In a copy of the 2,014 checkpoint, both players resumed at their original locations with the revised inspection controller. They opened and replaced four covering blocks, filled all four enclosed gaps and cleared the last three temporary supports. The stopped world matched the scan at 28,175 positions. It matched 2,018 of 2,019 original targets. All 14 planned fixtures had estimated access. No one tested the interactions in a client.

The studio's survivalPlan function independently proposes dirt under stairs where a covered path would revert. The viewer generator writes survival-plan.json and checks this proposal separately against the same scan. This comparison matched all 2,019 positions. It is a retrospective comparison. The original blueprint and strict failure result remain unchanged.

## Fresh run with a live model comparison

Start with setup.sh and a new LAB as above. Run these commands instead of importing the competition gallery directly. Preflight runs the studio's geometry check before a world exists. It writes target.html and target.json once, replaces covered paths with dirt, and keeps the number and positions of the blocks. The trial disables weather progression to prevent lightning changing the copper.

```sh
node lab/homes/preflight.mjs "$LAB"
python3 lab/homes/studio.py "$LAB" "runtime/$LAB/target.html"
home_trial build
bash lab/homes/run-studio.sh "$LAB"
home_trial cmd 'workshop diff'
```

The controller compares the entire design once per tick when needed by the scheduler. Both players draw from the shared set of mismatches, subject to construction phase, claims, access and safety. Temporary supports and intentional repair openings remain separate work. A roof phase narrows placement orders without narrowing the comparison. Block type and specified states are checked except transient lighting. The repair phase uses the differences to find holes sealed behind other blocks. A remaining excavation or temporary support also triggers another repair and cleanup cycle.

The read-only command returns a summary and the first six differences. In plugins/Workshop, diff.json contains the full comparison every 400 simulation ticks and at the end. Each row lists local coordinates, requested block and properties, observed block data and mismatch category. The progress.jsonl samples include both builders' current target coordinates and separate support and excavation lists. A dash means no active target at the sample instant.

Use the save, stop and comparison commands above, then run lodge.mjs with --require-complete. For a preflighted target it checks the recorded run for a zero-match start, no resumption, both builders receiving assignments, continuous samples, matching target data and agreement between the final difference and the saved scan. The viewer's slider changes the recorded measurements. The rendered house always shows the selected blueprint or saved world.

### Live comparison trials

All fresh trials in this series used the same 2,019-position Survival target, prepared before generating the worlds. They used separate servers without restarts, carried-over stances or operator repairs. Results from different controller revisions should not be interpreted as a reliability estimate.

| Run | Matched | Temporary supports | Remaining issue |
| --- | ---: | ---: | --- |
| 1 | 2,016 | 24 | Cellar floor, hidden plank and beam |
| 2 | 2,018 | 0 | Plank behind a bookshelf |
| 3 | 2,018 | 0 | Misplaced fence replacing short grass |
| 4 | 2,015 | 0 | Hidden plank and three canopy leaves |
| 5 | 2,019 | 9 | Two dirt pillars left during cleanup |

The viewer in examples/hearthwick-live.html shows trial 5 (homes-oS2dv6). All 414 comparisons passed timeline validation. The saved world agreed with the scan at all 28,175 positions. The strict completion check failed because the builders kept rebuilding an access pillar at (9, 5) while trying to reach the three dirt blocks at (5, 7). Cleanup needs to plan a reachable exit and avoid repeating access routes that leave the same supports behind.

### Repeatable cleanup check

Run `bash lab/homes/run-hearthwick.sh` once per fresh attempt. It creates a disposable lab, freezes the target, compiles the controller, starts both players and accelerates simulation to a target of 2,000 ticks per second. It stops the server before checking the saved chunks. Each attempt preserves its own trial.html, inspection.json, target.json, plugin source and world archive. A failed inspection returns a nonzero exit code. Only run one lab at a time.

During final cleanup on a studio build with excavations, workers aim just inside the closest face of temporary dirt. They check the ray against the real world. A new access pillar requires a solid permanent base, clear vertical space and a predicted hit within 4.2 blocks, leaving room for movement within the normal 4.49 limit. Workers remove dirt underfoot only after checking the landing. They protect occupied columns from the other worker.

A failed climb blocks that target and base combination for both workers for 6,000 ticks. The other builder gets first choice for 400 ticks. This memory survives the transition between repair and cleanup. Repeated sets of remaining supports rotate priority. Look for failed_lift, removed_from_lift and repeat_supports in the trial log. A single studio job that exhausts retries with gaps, tracked dirt or blocked excavation ends in STALLED. The offline inspection additionally checks untracked extras and estimated access. A resumed inspection never qualifies as a fresh attempt.

Three consecutive fresh attempts used byte-identical targets and the same Workshop source. Each started at zero, required no resumption and passed the strict inspection. All 28,175 scanned positions agreed with the stopped save in each lab.

| Lab | Final tick | Comparisons | Alder placements | Willow placements | Matched | Temporary or extra blocks |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| homes-r1EjVM | 98,614 | 247 | 1,197 | 831 | 2,019 | 0 |
| homes-0IfVWo | 98,610 | 247 | 1,197 | 831 | 2,019 | 0 |
| homes-wMN3lo | 121,917 | 305 | 1,137 | 896 | 2,019 | 0 |

The first two followed the same placement sequence at phase boundaries. The third entered final cleanup with 153 supports, as in the earlier failed trial. Alder cleared the three troublesome blocks at local x=5, z=7 from columns at (1, 8) and (4, 7). The saved-world viewer in examples/hearthwick-complete.html is from this third run. These trials test one prepared site with supplied materials.

A separate replay in homes-rbIPnV resumed a copy of the old nine-support checkpoint. Cleanup took 160 ticks. Comparing the two scans showed exactly nine removed dirt blocks, no additions and no state changes elsewhere. This replay is excluded from the three fresh attempts.
