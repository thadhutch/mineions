# In-game companions

## Install on macOS

[Start the server](../docs/server.md) and join once with the allowlisted Java
profile. Use the same Docker context throughout. You also need Python 3.11,
an authenticated GitHub CLI and a signed-in Claude Code CLI.

1. Stop Paper with `docker compose down` and back up the entire `data/` directory.
2. Run `sh bridge/build.sh` to compile against the initialized server libraries.
3. Run `python3 lab/pair.py` to [test the pinned plugins](../docs/experiments.md#server-side-companions-without-extra-player-accounts)
   in an isolated world. Use the resulting `runtime/pair-*` directory below.
4. Run `python3 bridge/install.py runtime/pair-XXXX/plugins JavaName`, replacing
   the example directory and profile name. Keep the generated owner config private.
5. Start Paper with `docker compose up -d`. Run `python3 bridge/start.py` once
   per macOS login session to start the local worker. Keep credentials outside
   the server folder.

The worker logs to `runtime/brain.log`. Stop it with
`launchctl remove local.mineions.brain`. Read the usage notes below before
issuing orders.

## Play

On the first owner login the plugin looks for clear ground nearby. If needed,
stand on flat ground in the Overworld and run `/mineions summon` to bring
in missing players. Use `/mineions status` for location, health, hunger,
orders and last deaths. `/mineions stop` cancels queued responses and sets
both to stay. They can still evade danger.

Address one companion at the start of chat, for example `Alder, follow me`
or `Willow, guard this spot`. The private command form is
`/mineions willow gather dropped food`. Replies are public in-game.
Only the configured owner's UUID and console can place requests. Each
addressed message sends that message, bot positions, selected survival stats
and last death coordinates to Claude Code, consuming plan usage. The worker
has no game console interface. The in-game model session has no tools.
In mining mode, the plugin also asks Opus to choose a priority when the
work phase, health or food changes. Observations include the bot inventory,
coordinates, time, a sample of nearby terrain, threats, last reports and
work progress. A decision can favor coal or stone, pause, retry a blocked
route, or continue. The local controller handles the individual actions.
Routine decisions are at least five seconds apart, with up to 16 per
companion in five minutes. Combat has eight additional decisions per
companion in that window, spaced at least 3.5 seconds apart. The two workers
can run concurrently. Local movement, mining and defense run every five
game ticks. Direct messages count separately. Use `/mineions usage` for
local CLI counters including cache tokens. These are separate from the
account-wide plan percentage. Use `/mineions stop` to suspend both workers
until a new order or restart.

Use `/mineions mine` to start a new shift for both, or ask one by name.
They gather logs, craft wooden and stone picks, seek fuel and iron, run their
own furnaces and equip armor. They check nearby faces first, including
adjacent floor blocks with safe footing underneath. If no iron is exposed,
they can cut steps toward Y16 and explore branches. With an iron kit, they
can target diamonds near Y−53. A diamond step needs an iron or better pick.
Blocked paths time out.
A shift allows up to 320 rock blocks and 32 logs per companion within a
40-block horizontal radius. A complete suit takes 24 ingots each. Ore,
reachable trees and food can run out. Check `/mineions status` for the
resource or safety condition each companion is working on.

The fallback gear order favors a shield, iron sword and iron pick before a full
suit and bucket. Opus can choose different priorities. The planner sees remaining
tool uses, spare gear, the partner’s equipment and the next unmet goal. Automatic
equipment gifts reserve the best working item and a backup pick. Diamond gear
leads to enchanting and smithing when station materials are available. The
companions still need a source of templates and Netherite materials.

Starting at tick 11000, exposed companions assess their health, food, equipment,
lighting and nearby hostiles. A healthy, fed companion with 15 armor points,
a weapon, shield and packed food may keep travelling. Seven armor points and
a weapon can suffice for work in a lit area without hostiles. Creepers take
priority over normal work and other enemies. Companions try to move away on
solid ground and face the blast with a shield if one is available.

When conditions are unsafe the daytime plan pauses. Opus can insert up to
eight nearby tasks, including crafting, cooking, smelting and inspections.
A short move to a checked shelter site is allowed. If Opus does not act, the
companion looks for cover locally and can build a temporary enclosure. Daylight
restores the daytime queue. Unfinished night steps expire at dawn or restart.
Items already put in furnaces stay there. Low health, severe hunger and an
offline owner also pause ordinary work.

A healthy, fed companion with a serviceable stone sword or better may face
a lone creeper on clear ground. They wait for sword reach, hit once, then
back away. Charged, ignited or short-fuse creepers, an obstructed escape lane,
nearby players and other enemies trigger retreat. Opus can request a retreat
but cannot bypass these checks. Drops are random.

After killing a mob, a companion can spend up to 11 seconds retrieving its
nearby drops, including bones, arrows, gunpowder, meat and rare loot. This
works while guarding too. Combat, eating and recovery take priority, and
stay orders prevent pursuit. They only approach safe ground with space in
their pack. They skip duplicate bows and crossbows, limit rotten flesh and
spider eyes to one stack each, and avoid starting those stacks or picking up
bows when only two slots remain. Ordinary walk-by pickup rules still apply
separately.

Companions track incoming enemy arrows each tick and turn shields toward
projected hits. They still need a usable shield and enough time to raise it.
Against ranged enemies, companions look for nearby cover. If needed, they can
spend two blocks from inventory on a protective wall, then eat while sheltered.
The dashboard and `/mineions status` show the current activity. Opus can see
both companions’ verified furnace inputs, outputs and fuel separately from
carried supplies. The dashboard lists those details under each companion.

They avoid known construction and nearby liquids. The optional
`camp: [x, y, z]` in the Mineions config excludes a 7 by 9 by 7 box
centered at those coordinates from harvesting and workbench placement.
Placed blocks tracked since installation are also excluded. Earlier player-placed
natural blocks can look like terrain. Keep them away from delicate builds.
They eat from inventory, share food and forage for ripe sweet berries. Toss them bread or apples.
They ignore sleep votes and can hit a hostile mob targeting them at close
range. Combat, falls and moving hazards still pose risks.
They can die, drop items, and attract mobs. Death messages save exact
coordinates locally. Automatic respawns are limited to two per companion in five minutes. Use summon if needed.

## Navigation and resupply

Opus sets priorities and discusses plans. Work handles gathering, crafting
and travel locally. Trail searches loaded terrain for a path to a teammate,
a remembered landing or daylight. It ranks ordinary steps ahead of two-block
drops. Torches are passable. During an ascent for supplies the miner may
spend up to six cobblestone or cobbled deepslate per work controller to
repair missing steps over solid stone. The controller checks each step again before moving.
Route searches use loaded chunks, with up to 2,400 nodes for a destination
or 4,800 for daylight. The 40-block excavation boundary still applies to
digging. A miner can walk beyond it, follow a remembered route in short legs,
or climb to a higher landing and search again. A shaft of daylight alone
does not count as a walkable surface. Mobs and broken passages can still
interrupt travel.

The plugin records a shared mine landing and an individual return point
when starting a timber trip. A miner aims for 12 spare planks before going back and can return with eight after harvesting timber. If no route to the old position remains, the miner
can resume prospecting elsewhere. A companion looking for iron checks
for a usable route to a deeper teammate or a known landing before cutting
another branch.

### Mining and recovery

The worker records its last outdoor approach, underground landing and branch
direction in the plugin config. At Y16 and below the normal pattern is a
24-block gallery and a three-block crosscut before turning back. Hazards,
protected builds and the work boundary can shorten a gallery. Miners favor
exposed ore next to the last iron block and can cut calcite, packed ice and
dripstone blocks. They still require line of sight and a suitable tool.

At the surface miners look for food, spare wood and materials for two picks
and 16 torches. These targets are best effort so a missing resource does
not strand a healthy miner at the entrance. Explicit iron steps use the
same preparations and tool replacement as ordinary mining.

After repeated underground failures the worker looks for a route out,
including repairable stairs. It can reclaim a nearby table or idle empty
furnace recorded as its own. Exit stairs have a separate allowance of 96
cuts per work controller, so the 320-block mining limit cannot strand a miner
by itself. Wooden picks work on regular stone. Iron needs a stone pick or
better. Miners can clear unprotected dirt near the top of a staircase. Older stations without a recorded owner stay
protected. Workstations avoid narrow passages and jump clearance.
Recovery can still stop at hazards, protected construction, missing tools
or the excavation limit. The movement field in planner observations reports
tool capability and remaining excavation allowances.

A walking route can ascend or descend dry ladders. During escape a miner
can install up to 16 carried ladders up a continuous natural wall beside
their feet, provided the entire run is affordable and has a safe landing.
Each placement checks support, reach, visibility, occupancy and inventory.
Mining does not treat a ladder as a solid floor. Use the surface plan step
for this behavior. There is no separate ladder command.

Run `python3 lab/movement_check.py` on the isolated hill lab with a fresh
plugin config for ladder travel, ladder placement, long exits and wooden
pick recovery. Each run changes lab terrain and inventory.

Run `python3 lab/mining_check.py` on a fresh, isolated hill lab with the
two NPCs online. It changes terrain and inventory only in that lab.

## Conversation and teamwork

While the owner is online, Alder and Willow can initiate a conversation and
reply to each other. They share the existing decision budget with regular
planning. Combat takes priority. A conversation can have an opening and
two follow-ups. Use `/mineions quiet` to pause casual conversation or
`/mineions chat` to enable it. Use `/mineions stop` to suspend work.

The plugin retains the last 14 messages and events, including owner chat
addressed to a companion, in the private Mineions configuration. Up to ten
recent lines, basic information about the other companion, and the shared
home and project state go to the signed-in model. Unaddressed player
chat is ignored. The local worker stores up to eight remembered facts per
companion and current plans in `runtime/companions.json`. These notes may
be mistaken. Server observations govern what actions actually happen.

Ask for a task in chat or use a direct order. Each errand temporarily
suspends the previous job. If a courier fails two route searches or stops making
progress for 15 seconds, they keep the supplies and resume work. Automatic
retries wait three minutes or until either companion moves ten blocks.

| Command | Result |
| --- | --- |
| `/mineions task Willow share bread 2` | Walk to Alder and hand over two available loaves within sight. |
| `/mineions task Alder meet` | Walk to Willow if a safe path exists. |
| `/mineions task Alder build` | Find a level site and build a 4×4 open-entry shelter with 38 cobblestone or cobbled deepslate. |
| `/mineions sethome` | Mark the owner's current safe position as home. A completed shelter also sets home. |
| `/mineions task Willow home` | Return to the home marker. |
| `/mineions task Willow store` | Create or use a dedicated shared chest near home, leaving player chests alone. |
| `/mineions task Willow farm` | Sow up to eight wheat plots near water, tend ripe crops, replant and make bread as supplies permit. |
| `/mineions task Alder explore` | Scout up to three nearby waypoints, report visible resources and attempt to return. |

The shelter has no door. Long journeys, steep drops, crowded plots and
unavailable supplies can prevent completion. A later order can resume a
partial shelter or another harvest. Mining and autonomous decisions run
only with the owner online. The production fakeplayer configuration saves
inventory on disconnect. Surviving Overworld NPCs log out when the owner
leaves and return at their saved positions. Fallen companions can return
near the owner without their dropped inventory.

## Crafting and equipment

Try `Alder, craft a stone sword` or `Willow, what do you need for a shield?`.
Each noncombat observation includes inventory slots, available recipes, table
access, common survival ingredients and relevant layouts. Opus can look up
other recipes by ID. Paper supplies shaped and shapeless recipes at startup.
Special recipes with dynamic inputs use an explicit grid. A recipe lookup
does not start a gathering job for missing ingredients.

The server checks the live inventory and crafting grid before each batch.
Larger arrangements need a visible table. For a named recipe the companion
can place one from inventory or make one from spare boards. The server
calculates the output and leftovers. Both must fit in storage. This covers
hand and crafting-table recipes. Other stations have separate rules, including
the existing iron furnace routine.

Local controls equip armor and shields, select weapons in combat, switch back
to picks for stone and use axes for logs. Miners can craft torches from
sticks and coal or charcoal, then place them on suitable dark tunnel floors.
They may lack fuel or safe floor space. They avoid damaging the camp.

## Rebuild

Use `sh bridge/build.sh` with Docker, eclipse-temurin:25-jdk, and the
initialized server libraries. Run `python3 lab/pair.py` to make an isolated
lab and verify the two pinned plugins. After saving, stopping and backing
up the main server, run `python3 bridge/install.py runtime/pair-XXXX/plugins JavaName`
using the actual lab path and the owner's allowlisted Java name.
Start with `docker compose up -d`. The installer preserves existing configs.
Keep data/plugins/Mineions/config.yml private. To disable the companions,
stop the worker and Paper, then move Mineions, fakeplayer and CommandAPI
jars out of both runtime/plugins and data/plugins before starting Paper.

## Survival checks

The gear fixture requires a disposable Paper container named `mineions-hill`
with network mode `none`, a `runtime/hill` data mount, lab-only RCON
credentials, the matching plugins and `lab: true` in its Mineions config.
Keep that flag off the live server. Start each run with a clean copy of
the lab config. The fixture clears NPC inventories and replaces the test
platforms. No Claude worker is required.

Run `python3 lab/gear_check.py start` and check progress with
`python3 lab/gear_check.py status`. Once both finish, `python3 lab/gear_check.py verify`
checks every equipped slot. The separate `floor` scenario puts stone below
foot level only. Run `verify-floor` once they upgrade their picks.

Use `python3 lab/craft_check.py` to exercise the request queue with test
decisions. Add `--opus` to use the signed-in CLI for the sword decision,
which consumes plan usage. Run `python3 lab/equipment_check.py` for a
controlled zombie encounter and a dark mining tunnel. Both scripts replace
terrain and inventories inside the same isolated lab.

In the isolated hill lab, `python3 lab/hunt_check.py` checks natural
creeper kills and pickup. It allows six attempts for random drops. Use
`python3 lab/hunt_check.py --skeleton` to verify damage to the shield and
health after a live skeleton shot. Both tests replace a disposable arena.

Run `python3 lab/combat_check.py` to check a moving zombie kill on Normal.
Add `--opus` to let the signed-in model choose the tactic in the lab.

For survival regressions, use a fresh disposable hill lab. Run
`python3 lab/station_check.py`, then `python3 lab/night_check.py` and
`python3 lab/defense_check.py`. Wait at least 21 seconds after building cover
before running `python3 lab/defense_check.py --tactic` to test a shield and a
scripted cover decision outside the building cooldown.

Run `python3 lab/crew_check.py` on a fresh hill lab with no saved project
to check item delivery, construction, the pantry, farming and a patrol.
Then run `python3 lab/conversation_check.py` to test an unscripted dialogue.
This second test uses the signed-in Claude subscription. Model decisions
and the exact wording vary between runs.

Run `python3 lab/trail_check.py` on a fresh isolated hill lab to test a
torch-lit descent, step repair and a round trip for timber.

## Task planning

Ask in chat, for example `Alder, make a plan to get a stone pick and gather eight coal`.
Use `/mineions plan` to see each objective, remaining steps and latest obstacle.
Use `/mineions task Willow meet` for an interruption. The previous queue resumes
afterward. Both `/mineions stop` and `/mineions mine` clear both queues.
Stop also persists the hold through restart.

Opus can propose up to eight steps at once. It can insert prerequisites
before a blocked step or replace the remaining approach. The queue holds up
to twelve steps, persists locally and resumes after combat, respawn or restart.
Resource counts are inventory targets. A craft is one server recipe batch.
Steps can also reach daylight or a bench, run existing crew errands or work
toward better survival gear. Once a queue ends, ordinary mining resumes.

A failed recipe or route reports its obstacle to Opus. About 15 active seconds
without a new position, inventory change or harvest also triggers reassessment.
Ordinary mining can continue during recovery. The existing decision budget
still applies, so an Opus response may take longer. Hazard handling and
eating take priority. A companion without food may need help to heal.

Run `python3 lab/planner_check.py` in the isolated hillside lab to exercise
a missing recipe ingredient, queue insertion, duplicate prevention, cutting
a bench recess and cancellation. This replaces lab terrain and inventory.

## Automatic inventory management

Working companions check their packs every two seconds when safe to do so.
They merge matching plain stacks and bring their best sword, pickaxe, shovel,
axe, torches, building blocks and food into available hotbar slots. They keep
the selected slot, armor and offhand intact. A crafting grid from Opus is
rejected if the pack changed while the response was pending.

During routine mining, each companion keeps up to two stacks of cobblestone
and cobbled deepslate combined, plus 32 dirt, before treating extras as
surplus. They stop collecting more loose building stone once carrying 192.
When the marked shared pantry is visible and within reach, they deposit excess
stone, dirt, gravel, andesite, diorite, granite and tuff. Automatic deposits
use at most 384 common blocks of pantry capacity. They skip occupied, locked,
blocked and unmarked containers.

With two or fewer slots free after consolidation, they can drop whole surplus
stacks of those materials until four slots are available. Both companions
ignore these ground drops. They can despawn. Gear, food, ores, wood, fuel and
modified stacks are never automatic discard candidates. The bots leave stored
and carried supplies alone during construction, deliveries, night shifts and
other plans that may need them. If there is nothing safe to unload, they can
still run out of room. The dashboard shows free slots and the last cleanup.

Run `python3 lab/pack_check.py` on a fresh isolated hill lab to verify hotbar
organization, protection of valuables, pickup behavior and pantry storage.

## Food runs

While working, companions look for food at 17 hunger or below. Opus can also
queue a `food` step to get a meal before a trip. Available meals, berries,
shared food and nearby drops come first. In daylight they can climb out and
hunt nearby adult cows, pigs, chickens and white sheep. They avoid named,
leashed, saddled and breeding animals, young animals, other nearby creatures,
home, camp and signs of a pen within six blocks. These checks are heuristic.
Name free-ranging livestock you want to keep.

They collect actual drops and use their own separate kitchen furnaces.
A new furnace requires eight cobblestone or cobbled deepslate, access to a
crafting table and fuel. The bot can still need help when injured without
supplies, when no safe route exists or when no wild game is nearby. Check
`/mineions status` for progress. Run `python3 lab/meal_check.py` on a fresh
isolated hillside lab to test hunting, a protected pen, fuel and eating.
Use `--auto` to test the hunger trigger during ordinary mining.
