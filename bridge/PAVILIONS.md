# Building a garden pavilion together

[Kingfisher](../examples/pavilion.json) uses 15 cobblestone, 8 spruce logs and 16 spruce planks.
[Sunburst](../examples/sunburst.json) uses 19 cobblestone, 8 birch logs and 12 birch planks.
Open the [interactive models](../examples/pavilions.html) locally to rotate either design or hide the roof. The grass platform illustrates the existing ground and costs no blocks.

## Asking the pair

Ask Alder to plan an open spruce pavilion near home with a cobblestone cross and corner accents. Ask Willow to join the saved design. Each companion needs a matching `pavilion` step in its own Opus plan. The first survey fixes the design. Joining leaves other queued work under the individual planner's control. The ordinary `build` errand still makes its original shelter.

The step accepts only `action`, `wood` and `roof`. Choose oak, spruce, birch, dark_oak, acacia, jungle, mangrove or cherry. Each of five slash-separated rows runs left to right, starting at the back and ending at the entrance. Use P for matching planks and S for cobblestone. Four stone feet support two logs apiece. Two stone seats flank the back of the aisle. The roof sits three blocks above grade.

## What the server does

- Looks for a clear level 5×5 plot with a three-wide approach up to six blocks per axis from home, or the first builder when home is unset. Checks three elevations, four rotations, natural ground, daylight, hazards, existing reservations and protected blocks. Prefers an entrance near home. No excavation, filling or forced chunk loads during survey.
- Saves world UUID, center, rotation and design in `pavilion.v1`. Reserves the area for the builders. Recounts the loaded blocks on each construction tick. Opus sees the saved design, local assignments, total bill and outstanding bill or obstruction in `pavilion`. Compare against both inventories to plan gathering, crafting or sharing.
- Alder prefers the left half and Willow the right. Both can take unclaimed supported blocks anywhere if carrying the material. The pair caps all four posts before filling the canopy to preserve sight lines. Claims expire after 40 server ticks without renewal. A builder waits briefly for its partner to place supports before requesting supplies.
- Uses normal survival readiness, ground and route checks, adjacent supports and the plugin's inventory-backed placement, reach, line of sight, collision and placement event checks. A conflicting block stops work. Verification checks the specified materials, foundations and traversable central aisle. After a stop, submit the same step to resume. A saved planner queue survives a restart.

## Scope

One saved pavilion per plugin configuration. No demolition, automatic replacement of previously protected placements, arbitrary coordinates, multi-site management, scaffolding, terrain reshaping or independent supply production. A safe plot can still be unreachable. The plan can block and report what is missing. Opus can insert prerequisites. The project does not change home.

## Offline checks

Run `python3 -m unittest bridge.test_brain` from the repository root. Compile with Java 25 against the Paper libraries as in `build.sh`.

Compile `lab/PavilionCheck.java` with `bridge/Pavilion.java` and Gson, then run `world.mineions.PavilionCheck` to exercise 500 randomized roof schedules with split inventories.

For Paper integration use a **fresh disposable** lab with network mode none, container name `mineions-pavilion-<suffix>`, and the corresponding `runtime/pavilion-<suffix>` mounted at /data. Use the existing lab's Paper, fakeplayer and CommandAPI dependencies, a test build of the plugin, lab-only RCON, `lab: true`, quiet mode and no brain process. The test creates a platform at Y=179 and changes inventories in that lab.

Run `python3 lab/pavilion_check.py mineions-pavilion-<suffix>` or add `--birch` in a separate fresh lab. Restart the same disposable server and append `--recheck` to verify persistence. The script supplies deterministic planner replies and split inventories, interrupts after the stone bases, inserts an obstruction, verifies no overwrite, resumes and checks each coordinate and the item costs. It does not call a live model.
