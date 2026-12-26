# Physical actions for companions

Opus can combine individual actions with existing goals and errands. Both the
Python worker and the Paper plugin check each plan. Paper decides whether a
step is possible, applies survival costs and records what actually happened.
An attempt can leave real changes behind even if a later step fails.

For example, if the bot stands at [3, 16, -66], sees a level gap along +X,
and has building materials, it can request this detour.

```json
{
  "action": "plan",
  "mode": "insert",
  "goal": "Cross the gap and check the far landing",
  "steps": [
    {"action": "bridge_to", "position": [6, 16, -66]},
    {"action": "place_torch", "position": [7, 16, -66]},
    {"action": "scan_area", "radius": 5}
  ],
  "say": ""
}
```

## Parameters

Use absolute integer [x,y,z] coordinates. Directions are north, south, east
and west. Vertical movement uses up or down. Item and material names use
uppercase Minecraft identifiers. Plans accept 1–8 steps and can hold up to 12
including interrupted work. The exact field names are in `physical.py`.

| Steps | What the companion can do |
|---|---|
| walk_to, approach_block, look_at | Target a loaded position in local walking range, approximately 40 blocks. Walking targets feet. Approach seeks a stance with reach and sight. |
| jump, sneak, climb | Jump from safe ground, set enabled for a crouch lasting up to ten seconds, or travel 1–6 rungs on an existing dry ladder. |
| mine_block, place_block, place_torch | Break a reachable eligible natural block or own seal, place ordinary fill or planks against a support, or put a standing torch on solid ground. |
| bridge_to, scaffold_up | Walk a straight level span up to eight blocks, or jump and build a pillar up to six blocks. Materials come from the pack. Structures remain in the world. |
| dig_staircase, dig_tunnel | Cut 1–8 cardinal steps with headroom and solid footing. Stairs also need a vertical direction. |
| seal_entrance, emergency_shelter | Close a two-high opening from the lower cell, dig into a suitable bank, or enclose the current stance. Reopen own seals with mine_block. |
| enchant | Use a visible enchanting table at position on an eligible item. Spend lapis and levels for the highest affordable offer. Paper rolls enchantments at that power. |
| smith | Upgrade an eligible diamond item at a visible smithing table using a template and a Netherite ingot. |
| equip, drop_item | Equip owned gear or put 1–16 ordinary supplies on the ground. Valuable equipment and modified items cannot be discarded this way. |
| deposit, withdraw, inspect_container | Target the exact marked companion pantry. Single, unlocked, reachable and unoccupied only. Transfers use 1–16 plain items. Personal storage stays private. |
| cook, smelt | Request 1–16 units of raw input. Use the appropriate owned furnace and real fuel. Matching input and output already in the furnace count toward the batch. |
| interact, use_item | Toggle unprotected wooden doors or gates, apply bone meal to crops, or move water into or out of a contained natural basin. |
| attack | Target a visible non-creeper enemy UUID within melee reach. Combat replies must match the current enemyId. Retreat and self-preservation take priority. |
| inspect_block, inspect_direction, scan_area, find_blocks | Check a visible cell, cast a cardinal or vertical ray, sample a radius of 1–8, or look for visible examples of a material. No guaranteed exhaustive scan. |
| find_entities, inspect_route, inspect_inventory | Find nearby visible living entities by type, ALL or HOSTILE, preview local walking distance, or count supplies including equipped items. |

## Replanning

A final inspection gives Opus up to 40 seconds to review the results before
local work resumes. The last three inspection results stay available for
90 seconds. During combat the smaller combat prompt takes precedence.

A failed physical step cancels the rest of its submitted batch. A preexisting
high-level task beneath an insertion can resume. Interruptions and restarts
discard unfinished physical sequences to prevent repeating relative movement,
drops or world edits. Supplies already placed or cooking stay where they are.
Check inventory and surroundings before retrying.

## Verification

Run `python3 -m unittest discover -s bridge` and `sh bridge/build.sh`.
The scripts under lab change test terrain and inventories and must use fresh
network-isolated Paper fixtures. The hill tests use the guard in gear_check.py.
Run physical_check.py, physical_combat_check.py and item_actions_check.py
separately. For physical_restart_check.py run start, restart the lab, then
run verify. motion_check.py uses its separate motion lab fixture.
