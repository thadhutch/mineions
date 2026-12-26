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
No automatic polling of Opus or bot-to-bot model loop is enabled.

They follow on nearby level ground, guard by warning and retreating, and
can collect dropped food and logs. Toss bread at their feet. They eat
supported food from hotbar slots when hungry. They ignore sleep votes.
They cannot navigate complex terrain, mine, craft, fight or build yet.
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
