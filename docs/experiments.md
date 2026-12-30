# Offline experiments and isolated server tests

Run these from the repository root. For live play, see the [companion guide](../bridge/README.md).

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

Run `python3 lab/pair.py` on the initialized Mac checkout with the same
Docker context as the server active, GitHub CLI, Python 3.11 and the cached server image.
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
Neither chat interpretation nor item recovery is automated. When testing a new plugin version,
verify permissions, stable identities, inventory persistence, death drops,
pathfinding and Xbox visibility. Keep spawn and control restricted to the
server. This approach needs no Mineflayer login or shared player credentials.

The emergency rehearsal considers an enclosed hillside or a covered stepped
excavation with a checked floor. It only prints plans and never digs.
