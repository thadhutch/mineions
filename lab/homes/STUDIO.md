# A shared studio design in the Survival lab

Use a fresh lab as described in FULL-BUILD.md. The single-plot importer reads the approved review rows from a local gallery and copies the gallery into the lab. It does not run the design generator. Both players work on the first plot, called Alder in the ledger for compatibility. No other plot is built. The importer maps the old chain ID to iron_chain on Paper 26.4.1.

```sh
bash lab/homes/setup.sh
LAB=homes-XXXXXX  # replace with the new lab name
python3 lab/homes/studio.py "$LAB" examples/rootlight-renovated.html
home_trial() { bash lab/homes/server.sh "$LAB" "$@"; }
home_trial build
bash lab/homes/run-studio.sh "$LAB"
```

The launcher is specific to this design. It waits for both Survival players, starts the build and enables ordinary random ticks after detecting water in the raised irrigation channel. It freezes random ticks again before planting the courtyard sapling. The workers use supplied bone meal for mature wheat and carrots. Do not run the launcher against an existing world.

Wait for DONE in the Workshop trial log. Save, stop, verify the original design against the scan, then compare the scan to the stopped world's chunks. The room check requires the room bounds provided by the renovation gallery. The upper stair and slab group includes the freestanding entry arch. It excludes vertical gable walls and solid ridge infill. Check the full mismatch list as well.

```sh
home_trial cmd 'tick rate 20' 'save-all flush'
home_trial stop
python3 lab/homes/verify.py "$LAB"
node lab/homes/check-save.cjs "$LAB"
node lab/homes/room-check.mjs "$LAB"
python3 lab/homes/report.py "$LAB"
python3 lab/homes/archive.py "$LAB"
```

## Rootlight Hollow results

Three fresh runs with successive changes to scaffolding, leaf placement order and wall access matched 1,380, 1,450 and 1,448 of 1,456 planned positions. These are different revisions. The second save has one extra grass block beside the garden. The third save has no additional above-ground blocks outside the plan and no temporary supports. The third run is the example in examples/studio-trial.html.

The final scan matched every one of the 159 interior positions and all 187 upper stairs and slabs. The room check found a route between both doors and clear space beside all 12 targets. Four gaps remain in the wall by the chimney, along with two missing leaf blocks, a wheat plant and a path that reverted to dirt. No in-game tests of sleeping, opening containers or walking through the finished home were performed.
