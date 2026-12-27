# Woodland room studies

Each agent submits a ground floor and an upstairs treatment for each house. The cameras in room-views.mjs are specific to the two woodland models. Both designers see the original, then both proposals in opposite orders, with authors withheld. Each awards up to ten points per floor for the combined visual and practical result. A tie selects the first profile in NAMES. The floor merge uses the evaluated cells at heights 1–4 and 6–8. The final stylist receives both critiques and the merged views. There is no second vote after polishing.

Use the signed-in Studio CLI and Docker from the project root. The first three commands use model calls. Keep a new output directory per experiment. The source directory must have successful window repairs for designs 2 and 4.

```sh
python3 studio/atelier/rooms.py runtime/window-trial runtime/room-trial
python3 studio/atelier/room_review.py runtime/room-trial
python3 studio/atelier/room_polish.py runtime/room-trial
python3 studio/atelier/room-gallery.py runtime/room-trial
node lab/homes/check-rooms.mjs
```

The gallery uses the Studio renderer. Its illumination and camera views are approximations. The checks compare the final window positions and fixture access to the prior models and reject edits outside the designated floor bands. Inspect actual circulation and gameplay separately.

## Survival lab

After the room checks, freeze one model per trial and run the existing lab in a fresh world. Use croft or inn. Run the worlds sequentially. The runner creates an isolated prepared taiga with materials supplied. The controller drives two Survival players through the game APIs. No model inference occurs during placement.

```sh
node lab/homes/window-plan.mjs examples/room-studies/croft.json > runtime/croft.html
bash lab/homes/run-hearthwick.sh runtime/croft.html taiga
node lab/homes/verify-panes.mjs homes-XXXXXX
```

Use the printed lab name for the pane check. It compares directional connections from the scan to the Studio's inferred pane arms. The separate saved-world verifier checks the scan against disk.

## Sequenced Survival trials

The multi-storey workshop detects a bedroom at height five or above on biome plots. The crew works through courses up to height eleven, including upstairs doors, railings, carpets and lower roof intersections. It can seed beam runs from either end with temporary dirt. A failed standing position gets a cooldown. The roof and cleanup phases still inspect the whole build.

The original Croft has a lantern above a chest and below a top slab. Neither presents a supporting face. The atelier now flags this arrangement. Alder revised the slab to the bottom half and set the lantern to hanging. The two changed states are recorded in the new model. No coordinates, block IDs or material counts changed. The Inn uses the original furnished target.

For reproducible runs, freeze each file under examples/room-sequence with lab/homes/window-plan.mjs and pass the output to run-hearthwick.sh as above. Run one world at a time. Check the stops and prepare the separate gallery with the printed Croft and Inn lab names.

```sh
node lab/homes/verify-panes.mjs "$croft"
node lab/homes/verify-panes.mjs "$inn"
node lab/homes/room-diff.mjs "$croft" croft --sequence
node lab/homes/room-diff.mjs "$inn" inn --sequence
node lab/homes/room-results.mjs --sequence "$croft" "$inn"
```

The checker compares the material and requested block properties at each position. It excludes transient lit state. It also checks for unplanned blocks, temporary supports, accessible fixtures and the continuity of the work log. Results are specific to the isolated prepared plots with supplies, peaceful difficulty and accelerated ticks.

### Recorded runs

The Croft passed on attempt 2 in homes-oZWpL7 with 1,519 matches and 202 live inspections. The Inn passed on attempt 4 in homes-F8PczQ with 1,805 matches and 274 inspections, including 77 original grass cells. The Inn ran with additional guards against sealing enclosed ridge planks, gable masonry and temporary attic supports. The earlier Inn attempts ended with 1,605, 1,804 and 1,804 matches respectively. The first Croft attempt had 1,388 matches against the original unsupported lamp design.

Each successful run used a fresh world and no external work orders. Neither success required manual placement or a resumed checkpoint. The archived evidence for each house includes the specific workshop source used for that run. Each stopped-world scan agreed with all 28,175 checked positions. The two successes do not establish a repeat success rate for the final controller.

### Fixed-controller repeatability

Run `python3 lab/homes/room-series.py` to start three alternating pairs in new isolated worlds. Pass the printed directory to `python3 lab/homes/series-report.py` to regenerate examples/room-consistency. The report retains failures, including the world archives, placement logs and target comparisons. The script checks the same controller and blueprint inputs before and after every trial. A failed infrastructure check stops the series.

The first six-run series passed all three Crofts and no Inns. The Inns each had 1,800 of 1,805 positions correct. Spruce fence sections and lanterns were absent at x=-5 z=9 (y=0..2) and x=-3 z=-12 (y=1..2). Status samples during run six showed assignments for these positions with both players repeatedly navigating around the seating beside the hearth. The observations suggest a routing problem but do not establish the exact collision. All six cleared temporary supports, completed the roofs, matched the interior revisions and passed the pane checks. No external placement orders or checkpoint resumes were used.

### Outdoor lamp retest

The workshop detects low lanterns on fence posts rooted at terrain level, includes their supports during landscaping, and tries a path across the yard before using ordinary routes through the house. The fallback still requires a reachable stance and valid in-game click. No blueprint coordinates or materials changed.

The next six-run series completed every position in three Crofts and three Inns. Every run used a fresh prepared taiga world, supplied materials, and the same frozen workshop sources. Three runs lasted at least 80,000 ticks. Their monotonic elapsed times over those ticks were 47.656, 47.701 and 48.331 seconds. These timings exclude startup and verification. The remaining three finished sooner than 80,000 ticks.

Use the same series command above, then pass the printed directory and `examples/room-lamp-trials` to `python3 lab/homes/series-report.py` to keep the report separate from the baseline. Each numbered folder in the evidence archive contains the stopped world, inspection results and progress log.
