# Mineions

A private survival world for Mac and Xbox, with two Opus companions who mine, farm, build a shelter and scout together.

## Live companions

See the [companion guide](bridge/README.md) for installation and controls.
Press T in Java Edition, type `Alder, follow me` and press Return.
Alder and Willow can gather materials and work toward full iron armor with `/mineions mine`. The live code uses server-side players. Mineflayer is only an offline prototype.

## Camp journal and map

Open [Mineions on this Mac](http://127.0.0.1:4317) once the dashboard is running.
The read-only service binds to loopback. Keep it local since it shows chat,
coordinates and inventory without a sign-in. It adds no Claude requests.

With Node 22.13 or newer, installed dependencies (`npm ci`) and the Mineions
0.9.0 plugin running, use `npm run dashboard` from the checkout. Or run
`python3 dashboard/start.py` for the current macOS login session. Stop the
background copy with `python3 dashboard/start.py --stop`. The service
log and SQLite history live in the ignored runtime directory.

- Item icons come from your locally installed Java 26.4.1 client. For another
  installation path, set `MINEIONS_CLIENT_JAR` to the full path of the client
  JAR before starting the dashboard. Textures stay on this machine. The server
  reads sprites in memory and renders block icons using their model textures.
  Unsupported items fall back to text. The grid groups all stacks of each item
  and highlights the held item. Expand **Plan & inventory** to see both hands
  and all four armor slots. Hover, tap or focus an item to read its name.
- Select a portrait or map pin to locate a companion and filter the journal.
  Expand a card to see the remaining plan, obstacles, equipment and inventory.
- The Three.js view opens by default with WebGL 2. Drag to rotate, Shift-drag
  or right-drag to pan and scroll to zoom. Use the fullscreen button for a
  wider view. The 2D button returns to the flat map with drag-to-pan.
- Pick a companion, yourself or a nearby mob in **Free camera**. **Orbit** circles
  the current target. Selecting a companion card also filters the journal.
  The camera switches between surface and cave views as the target moves.
- **Watch Alder** and **Watch Willow** open the live eye-level view directly
  from each companion card. Alternatively select a target and press **First
  person**. Drag to look around, double-click to reset, scroll to zoom and use
  **Exit view** to return. The dashboard reconstructs the scene from saved
  blocks and live positions, gaze and eye height. Move the pointer or tap
  to reveal the camera controls. The survival HUD for you and the companions
  shows the nine real hotbar slots, selection, counts, durability, offhand,
  health, hunger, armor, air and XP. Lighting, hand motion and block outlines
  are estimated by the viewer.
- **Layers → Block textures** defaults on in first person. It reads common
  block faces from the same local Java client as the inventory icons. Other
  blocks use representative materials. Without the client, the viewer falls
  back to generated pixel patterns. The overview keeps its own texture toggle.
- **Caves** shows stacked passages in 3D. Zooming out widens the vertical
  range from 32 to 144 blocks around Y, bounded by world height. Use **Side view**
  for a low-angle 3D overview. Drag to rotate, Shift-drag to pan vertically,
  or follow a companion to keep their level in view. Y labels show heights at
  the center of the camera view. Drag the Y slider to change levels, or type
  a value and use **− / +** for fine adjustment.
  Translucent blue walls and ceilings outline the open space above cave floors.
  Distant rock fades into shadow while torchlight highlights nearby paths.
  The cutaway and tree shapes are approximations. Ores look like stone.
  **Layers** toggles wildlife, hostiles, trees, trails, bases and death markers.
- Models track real Overworld entities with interpolated motion and simplified
  designs. Less common species reuse a model. Actors are drawn above foreground
  terrain so you can see them through trees and walls. The server samples loaded
  mobs within 48 blocks per axis of a player or companion, up to 160 total actors.
  Offline companions leave last-seen markers. No mobs are simulated for display.
- The plugin publishes a snapshot once per second. Terrain is read from saved
  Overworld chunks every 30 seconds and may lag until Paper saves. The 3D view
  overlays up to 384 recent block breaks and placements between saves. No chunks
  are generated. Offline cards show the last known state.
- The journal includes the latest 180 companion chat, work and decision events.
  Pause freezes this feed only. History is local, with 30 days of journal events
  and one day of sampled movement retained. The map shows the last 120 samples.
  The Opus counter summarizes local CLI calls for the past hour.

## Start on a Mac

Install Docker with Compose and run these commands from the repository root.

```sh
sh fetch.sh
cp -n .env.example .env
```

Enter your Java Edition profile name in `.env` as `JAVA_PLAYER`. Review the
[Minecraft EULA](https://aka.ms/MinecraftEULA) and set `EULA=TRUE` only if you agree.
Leave the Bedrock address on loopback for the first launch.

```sh
docker compose up -d
docker compose logs -f server
```

Wait for Paper to report Done and Geyser to start listening. Ctrl-C exits the
log view. Join from Minecraft Java 26.4.1 on the Mac at `localhost:25565`.
Run `docker compose down` to stop. The world persists in `data/`.

## Join from Xbox on the same home network

1. For one shared inventory, [link your Java and Bedrock profiles](https://geysermc.org/wiki/floodgate/linking/)
   before playing on Xbox. Global linking affects other participating servers too.
   The Java profile supplies inventory and position. Existing inventories do not merge.
2. Confirm the generated Geyser config under `data/plugins/Geyser-Spigot/`
   uses Floodgate authentication. If needed, stop the server and set
   `auth-type: floodgate` in its Java connection settings.
3. Set `BEDROCK_HOST` in `.env` to the Mac's private Wi-Fi IPv4 address from
   System Settings → Wi-Fi → Details → TCP/IP. Run `docker compose up -d`.
   Keep the Mac awake. No router port forwarding is needed.
4. Use a [LAN helper](https://geysermc.org/wiki/geyser/using-geyser-with-consoles/)
   such as MCCompanion on a phone on the same network. Enter the Mac's IP and port
   19132, start advertising, then look for the LAN world on Xbox.
   Sign out on Mac before joining as the same player.
5. Check that your inventory and coordinates match. If login fails, check
   the logs, account link and [supported versions](https://geysermc.org/wiki/geyser/supported-versions/)
   before changing access controls.

## Operations

- Paper 26.4.1 build 90 is a beta. Geyser 2.13.0 build 1355 and Floodgate
  2.2.5 build 143 are pinned with SHA-256 checks in `fetch.sh`. Xbox updates
  may require newer plugins. Update version and checksum together.
- Stop the server before copying the entire `data/` directory to a separate
  backup location. Back up before upgrading. Keep the world, credentials and
  Floodgate keys private. Git does not back them up.
- Java listens on Mac loopback. Only Bedrock TCP and UDP are published to
  the selected interface for Xbox. The console port stays inside Docker.

## Next milestones

- Verify Mac → Xbox → Mac with a shared inventory and a server restart.
- Improve long-distance navigation and recovery after death.
- Start with a small fenced plot. Build a shelter from a blueprint, verify
  each block and stop on player edits. Add persistent jobs after that works.

## Health checks

Run `sh check.sh` to query the Java and Bedrock listeners inside Docker
and print the current allowlist. This does not test Xbox discovery or account
linking. The local defaults use a 512 MiB initial heap, a 1536 MiB maximum
and short view and simulation distances to share Docker memory with other apps.

## First night with Alder and Willow

Use Node 22.12+ and run `npm ci`, then `npm test`. Open Claude Code from
this checkout and type `/first-night` to ask two Opus subagents to plan
one simulated outing. This uses Claude Code usage. The agents have read-only
tools. The parent saves the plan under ignored runtime/ and runs the exercise.
For a deterministic run without Claude, use `npm run rehearse`.

Alder picks a prepared shelter and daylight deadline. Willow budgets food and
travel. Both plan for **one** companion. Local rules interrupt following to
eat, flee or return. The scenarios are independent examples, not a world
simulation. The body adapter has only been tested against a fake bot. It cannot
yet build a shelter, find food, defend itself or guarantee a route to safety.

### Optional Mineflayer client experiment

1. Verify a compatible client in an isolated test world. Mineflayer 4.39.1
   lists 26.1 as its latest tested version and lacks 26.4.1 data. Keep the
   existing world on its current version with online authentication enabled.
2. For a standard separate Java bot, use its own licensed profile and
   allowlist it without operator privileges. Never reuse a connected player.
3. Connect a test runner to real observations, verify the shelter entrance and
   prepare food in Survival. Recheck the plan at the start of each shift.
   Never feed the example coordinates into a real session.
4. Test navigation, failed paths, low health, food depletion, water, night,
   disconnects and a manual stop before bringing a companion into the main world.

## Server-side companions without extra player accounts

Run `python3 lab/pair.py` on the initialized Mac checkout with the Mineions
Docker context active, GitHub CLI, Python 3.11 and the cached server image.
The lab copies only Paper runtime files and existing EULA acceptance. It uses
a new flat world, online mode, a whitelist, Normal Survival and an isolated
container with no external network. Version and skin lookups can fail there.
Each run leaves a disposable directory under runtime/pair-* for inspection.
The live server and its plugin directory are never mounted.

The test downloads and verifies [CommandAPI 12.1.0](https://github.com/CommandAPI/CommandAPI/releases/tag/12.1.0)
and [Fakeplayer 0.4.4](https://github.com/CraftAmethyst/fakeplayer-QM/releases/tag/0.4.4).
On Paper 26.4.1 build 90 the stock persistence codec fails during spawn.
The lab changes the reflected provider name in the local plugin copy to
match Paper's tag factories. No plugin binaries are committed.

The test spawns two server-side players, applies damage to Alder, records a
dimension and last known block, sends two scripted /say messages around
Alder's death and spawns him again. These are unsigned server announcements.
Neither chat interpretation nor item recovery is automated. Before live use,
verify permissions, stable identities, inventory persistence, death drops,
pathfinding and Xbox visibility. Keep spawn and control restricted to the
server. This approach needs no Mineflayer login or shared player credentials.

The emergency rehearsal considers an enclosed hillside or a covered stepped
excavation with a checked floor. It only prints plans and never digs.
