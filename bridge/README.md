# In-game companions

On this Mac, run `source .env.local.sh` from the checkout before Docker commands.
The live server uses the dedicated Colima profile. Keep online mode and allowlisting on.
After login run `python3 bridge/start.py` once per macOS login session.
It runs a local worker under launchd. Stop it with
`launchctl remove local.mineions.brain`. Its log is `runtime/brain.log`.
It uses the signed-in Claude Code CLI. Never put credentials in the server folder.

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
Each worker gets up to eight automated decisions per shift, at least 20
seconds apart, while the owner is online. Direct messages count separately.
A new mining order or server restart starts a fresh budget.
Use `/mineions stop` to suspend both workers until a new order or restart.

Use `/mineions mine` to start a new shift for both, or ask one by name.
Each companion seeks a reachable natural tree, collects logs, crafts boards
and sticks and uses or places a crafting table to make a wooden pickaxe.
A shift targets up to 12 exposed stone or coal blocks per worker. They use
nearby terrain within 18 blocks of their starting point. They pause work
at night, at low health, when very hungry, or while the owner is offline.
They avoid known construction and nearby liquids. The optional
`camp: [x, y, z]` in the Mineions config excludes a 7 by 9 by 7 box
centered at those coordinates from harvesting and workbench placement.
Placed blocks tracked since installation are also excluded. Earlier player-placed
natural blocks can look like terrain. Keep them away from delicate builds.
They eat supported foods from their inventory. Toss them bread or apples.
They ignore sleep votes and can hit a hostile mob targeting them at close
range. Combat, falls and moving hazards still pose risks.
They can die, drop items, and attract mobs. Death messages save exact
coordinates locally. Use summon to bring back fallen bots.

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
