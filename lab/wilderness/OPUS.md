# Opus survival gear trials

Run `bash lab/wilderness/opus-run.sh 42` with Docker, the local Paper cache, the repository dependencies and the signed-in Claude CLI available. Each run uses the subscription for real model calls. Run one world at a time. The output starts with the disposable world directory. Inspect its `mind/brain.log`, `mind/runtime/usage.jsonl`, companion journal, experience, and Paper log for decisions and outcomes. Use `node lab/wilderness/verify.cjs homes-XXXXXX` and `python3 lab/wilderness/gear-summary.py runtime/homes-XXXXXX` on a stopped trial.

## Adaptive speed

The Opus runner defaults to 200 TPS for local actions. Set `TRIAL_RATE=20` for a real-time control or choose a target from 20 through 500. When either worker is waiting for an answer, the server targets 20 TPS for both players. This keeps Opus latency in approximately the same number of game ticks. The clock returns to 20 TPS on completion. The achieved speed depends on model latency and server load.

Only the temporary plugin copy gets the clock hooks. Cooldowns, decision budgets, memory ages, retries and night routines use 50 milliseconds per server tick. The Claude CLI, file transfer timeouts, telemetry timestamps and elapsed time measurements use real time. The timing summary counts ticks by requested speed and measures actual throughput from elapsed wall time. These runs are comparable in gameplay settings, but asynchronous replies and tick scheduling can still change decisions.

## Fidelity and limits

The runner compiles the current bridge and uses the same Paper version, fake-player configuration, Normal difficulty, Survival mode, world generation settings, view distance, simulation distance, and spawn protection as the local server. It leaves the default 40-block mining boundary and 320-cut budget in place. Mobs, hunger, weather and night are enabled. There are no item grants. Both agents get a single mine order, with the normal upgrade objective and local movement, crafting, emergency and mining controllers. Opus chooses plans and can change them. An active plan normally suppresses further requests until the planner needs a decision.

The game server is network-isolated. The host runs the regular Claude CLI bridge against that world's private queue, with copies of the project agent definitions and fresh journals. Each receives only in-game observations. No existing memories, builds or player inventory are imported. There is no human player. In the lab, owner-presence gates are bypassed and normal capped companion revivals are enabled. The harness marks the initial camp near natural spawn on safe land and keeps its initial 8×8 chunks loaded. These details and a different seed can affect travel and spawns.

The gear target is simultaneous iron-or-better armor, sword and pick, plus shield and bucket on both workers. The stricter kit test uses Progression. The summary also reports the four exact iron armor slots separately. An Opus run now stops on success or after 30,000 active ticks by default, equivalent to 25 minutes at normal speed. Set TRIAL_TICKS to a multiple of 20 between 1,000 and 60,000. Earlier trials used a five-minute progress timeout that could interrupt exploration, smelting or recovery. Offline or missing actors pause the counter. The runner checks stopped player NBT against recorded packs, armor and offhands, and requires per-agent Opus usage records. Successful model responses can include reports, superseded decisions or rejected requests. Accepted plans are counted separately.

## Navigation

Each companion retains its own file of directed walks. Search combines the two graphs without duplicating all edges on disk. Fresh sightings of timber, fuel, iron, benches and furnaces are shared. Prompts include the count of reachable positions, remembered walking distance when available and the nearest connected point and remaining gap otherwise. Straight-line proximity does not authorize a step. Local routes, visits and furnace approaches recheck terrain. When ordinary routing fails, the trail routine can use up to 12 known steps toward the target, then search again. A blocked stance invalidates the corresponding edge in both graphs. A gap still requires finding a safe physical path.

## Original 20 TPS trials

- Seed 42, first run. 10,740 ticks. Both agents got stone picks. Alder reached a remembered surface waypoint and rerouted his staircase after safety checks rejected an earlier cut. Both committed to an eight-coal prerequisite. They wore through tools without obtaining iron. There were 19 confirmed Opus responses and 15 accepted plans. See `opus-42.json`.
- Seed 12345. 10,360 ticks. I added feedback after 48 unproductive cuts on explicit ore steps and reminded Opus that planks can fuel a furnace. Both reached stone picks. Willow mined and smelted iron and equipped a shield. Their plans ended in the general mine action, which was still missing that feedback. There were seven confirmed responses and four accepted plans. See `opus-12345.json`.
- Seed 42, independent replay. 12,680 ticks. The 48-cut check now covered the general mine action. At 20:31:24 server time it surfaced an iron shortage. Alder broke iron ore three seconds later while the controller was still active. The next accepted plan sought a surface return and delivery. He dug upward, rejected two obsolete bench sightings, reached Willow and handed over five cobblestone. His furnace processed the raw iron and he made a shield. Willow survived a creeper encounter but remained at 7.1 health and 17 food with no meal. The run reached night and ended without armor. There were 35 confirmed Opus responses and 12 accepted daytime plans. See `opus-42-replay.json`.

The first two trials and the replay used successive planner versions, so this is a diagnostic series, not a fixed-version success-rate estimate. All stopped under the five-minute rule. No worker had a single equipped armor piece at shutdown. Across the three runs the bridge recorded 61 confirmed calls and 31 accepted daytime plans. No game log showed the new shared-route fallback activating. The combined path search and missing-link behavior were tested in NavigationGraphCheck. A successful visit or handoff by itself cannot prove use of a partner's edges.

Priorities for another run are getting a meal before departure, routing a healthy partner with food to an injured companion, and comparing productive ore collection with time spent cutting unrelated blocks. A full-day endurance trial should use a longer inactivity window and explicitly track night survival.

## Adaptive speed trials

The two new runs used a 200 TPS ceiling and Normal survival. Both verified saved inventories, armor and offhands. Wall time below covers play only, excluding compilation, world generation and shutdown. The comparison is against the time required for the same tick count at exactly 20 TPS.

| Seed | Game ticks | Play time | Effective TPS | Speedup | Confirmed Opus responses |
| --- | ---: | ---: | ---: | ---: | ---: |
| 42 | 9,520 | 86.6 s | 109.9 | 5.5× | 11 |
| 12345 | 12,680 | 199.6 s | 63.5 | 3.2× | 32 |

On seed 42 both made stone tools and neither collected iron. This run ended before dusk. The separate NightShift timer was converted to game ticks before seed 12345, which reached night. On that seed Alder equipped a shield and carried one raw iron. Willow made stone tools. Neither worker equipped armor in either run. Both stopped on the five-minute game-time progress threshold. See `opus-fast-42.json` and `opus-fast-12345.json`. These are timing and behavior checks, not proof that individual model decisions match a real-time run.

Run `python3 lab/wilderness/test_clock.py` to check the lab-only instrumentation boundary, gameplay clocks and invalid speed handling.

## Investigating slow progress

Every 200 active ticks the trial records both workers in plugins/Mineions/trace.jsonl. Run `python3 lab/wilderness/observations.py runtime/homes-XXXXXX` during play. It separates sampled activity from actual blocked events in the server log. Repeated failures count identical messages including the stance and reason. Inspect steps and targets in the trace before concluding that retries involved the same target. A 48-cut review asks the planner to reconsider a dry dig and does not end the trial.

After shutdown, `node lab/wilderness/verify.cjs homes-XXXXXX --memory` compares recorded resource coordinates against saved overworld blocks. Run the normal verifier separately for inventory checks. The memory audit is diagnostic only. Neither worker receives saved-world data. In the earlier seed 12345 run, 12 sightings across both workers pointed to three already mined iron blocks. The break listener now retires every matching sighting in both workers' notes, preserving adjacent blocks and other dimensions.

## Extended run on seed 12345

The run recorded in `opus-long-12345.json` used the longer horizon and trace collection, before the memory, shelter and staircase changes below. Both survived 30,000 active ticks with stone tools and neither equipped armor. Willow mined one iron ore and equipped a shield. The stopped player files matched both packs, armor and offhands. The bridge recorded 88 confirmed Opus responses without an error, including 44 accepted daytime plans. Each agent triggered two reviews after 48 cuts without additional iron. The longer trial took 585.8 seconds of play.

Five saved sightings still pointed to the mined iron at (101, 128, -64). Both workers attempted mining or exit recovery inside their sealed shelters. At dawn Alder removed two cobblestone blocks from his door and resumed scouting. Willow climbed from Y95 to Y125 by the last sample. The activity text can describe an earlier failure while recovery is moving the player. Compare positions over time.

The updated controller defers nonlocal work in a sealed nighttime shelter with a verified self-built exit. Staircase refusals now include the attempted direction and distance and identify the blocking material only when directly visible. Standalone checks cover the shelter decision and sighting retirement. A fresh end-to-end run with these fixes is still needed to measure their impact on iron yield.

## Shared iron survey trials

Both new trials used the same compiled source inputs, one mining order, 30,000 active ticks and the usual 320 rock blocks per miner. A dry review records the landing for both workers. It discourages automatic returns within 12 horizontal and 8 vertical blocks of that point. It does not prohibit crossing the area, descending past it or collecting ore there. The search evaluates reachable dark stone landings with at least three exits, then favors wider chambers, descent and proximity to Y16. Only normal movement and mining checks authorize actions. Opus receives the recent dry positions. Neither miner sees the saved world audit.

On seed 42, Alder reached Y16, mined seven iron ore, made a shield, iron sword and iron pickaxe, then reached the excavation limit. Willow took combat damage and ended at 8 health without food. Both survived without armor. The saved-world audit found no stale resource sightings in the categories checked. The two agents had 77 confirmed Opus responses. See `opus-survey-42.json`.

Willow enclosed both ends of a corridor at (-20,16,19). At dawn she opened the north side at Z18 and left the southern passage at Z20 sealed. The northern pocket had no climb. The south connected to a much larger passage. The subsequent fix ranks eligible doors using bounded walking searches toward daylight or upper landings. When neither offers a confirmed climb it favors more reachable cells. In the Paper replay the north had 10 and the south had 101. The corrected plan selected the south door. This does not establish a safe route all the way to daylight. Ownership, actual breaking, hazards and the fallback for a single door are unchanged. To check that choice in a copy of the saved trial, use `bash lab/wilderness/check-exit.sh homes-lnuH0u` with no other housing lab running. This replay restores the two northern seal blocks on the copy and checks the generated removal plan. It also tests workstation and torch clearance on a separate synthetic ore fixture. It is a regression check and does not count as an autonomous trial.

On seed 12345, Alder mined two raw iron and died during the night. The fake player returned with the same items despite keep_inventory being false. The live and lab fake-player configurations both use persistent data and kick-on-death. The cause of retention has not been isolated. His respawn point was on dark oak leaves at Y145, where he failed to resume work. Willow placed her bench at (102,92,-63) above exposed iron, then repeatedly tried to mine its support. Both finished without armor. The stopped resource audit again returned no stale sightings. See `opus-survey-12345.json` for the 87 confirmed responses and inventories. Large gaps in host timestamps make elapsed-time comparisons unreliable.

After the two runs, gear placement began rejecting exposed ore supports for benches, furnaces and torches, and ore faces next to workstations. Explicit ore steps can pack an idle owned bench using the existing safety checks. The timber check now applies to explicit gathering plans and shaded tree cover and counts unprocessed logs. The planner also gets direction conventions and a separate diagnosis for an ascent facing a level passage. These changes and the exit ranking require another full survival trial before attributing any gear improvement to them.
