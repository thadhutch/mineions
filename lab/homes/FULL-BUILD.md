# Full Survival builds with the roof planner

Use the isolated lab described in AUTONOMY.md. The optional command `workshop trial roofs` runs the builders from terrain through both homes without loading any prebuilt house blocks. The older `workshop trial` command remains available. The roof drill marker is incompatible with this test.

The setup script extracts both complete archived designs. Run roofs.py without --fixtures to identify the roof subset. Only the target lists and optional .stances files from prior drills are inputs. The roof controller checks its target list against the house and reads the current structure from the running world. It preserves player positions, placement counts and temporary supports when switching plans. Only the active roof tasks use remembered stances. The controller checks reach and the route again before using them.

The crew excavates and builds the foundations, frame and walls. They try to walk to a clear staging area before removing supports. They roof the structure, plant and furnish, close doors and fences, then alternate inspections, repairs and cleanup. A final roof pass runs if needed. Both players must walk to the next site. No terrain resets, command placement of house blocks, teleports or manual work orders are part of the trial.

## Reproduction

Use an unused lab name printed by setup.sh. The optional stance files may be copied from a previous roof lab before launching. Do not copy a world or ledger. Check that both players are connected before the single launch command.

```bash
bash lab/homes/setup.sh
LAB=homes-XXXXXX
home_trial() { bash lab/homes/server.sh "$LAB" "$@"; }
python3 lab/homes/roofs.py "$LAB"
# Optional with a completed drill lab in DRILL
# cp runtime/"$DRILL"/plugins/Workshop/*.stances runtime/"$LAB"/plugins/Workshop/
home_trial build
home_trial start
bash lab/homes/prepare.sh "$LAB"
home_trial cmd 'list'
home_trial cmd 'setworldspawn 24 180 10 115 0' 'gamerule minecraft:respawn_radius 0' 'tick rate 500' 'workshop trial roofs'
home_trial cmd 'workshop'
```

Wait for Willow DONE in the trial log. This only signals the scheduler has stopped. The following checks measure what remains, including the final roof state after cleanup and exit. The report writes examples/full-house-trial.html.

```bash
home_trial cmd 'tick rate 20' 'save-all flush'
home_trial stop
python3 lab/homes/verify.py "$LAB"
node lab/homes/check-save.cjs "$LAB"
python3 lab/homes/report.py "$LAB"
python3 lab/homes/archive.py "$LAB"
```

The builds use two Survival fake players, supplied tools and materials, Peaceful difficulty, daylight and frozen random ticks. Server-side movement, aiming, mining and item use are controlled by Workshop. The result measures position and specified block states except transient furnace lighting. Extra supports are counted separately. It does not verify every interior route or gameplay function. The saved spawn is on the raised platform between the homes. The edges drop to the terrain below.

## Results from two fresh starts

The first run matched 2,866 of 2,945 planned positions (97.3%) and left six supports. After changes to regrouping, greenhouse water placement and roof checks, the second run matched 2,906 (98.7%) and cleared all supports. These were different controller revisions, so repeatability remains untested.

The second save matched 1,502 of 1,533 positions at Lanternhead Lodge and 1,404 of 1,412 at Hearthseed Hollow. Both roofs had every piece in place. Ten copper pieces at the lodge changed oxidation state after roofing. The other discrepancies were 20 leaves, three paths, three ladders, both halves of one door and a lantern.
