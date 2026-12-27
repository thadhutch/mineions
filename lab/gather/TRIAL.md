# Gathering for Lanternwatch Croft and The Hearthwatch Inn

Run `bash lab/gather/run.sh` from the repository with the housing lab's cached Paper 26.4.1 installation, Docker images, Python 3 and npm dependencies. It makes a new disposable offline world and prints its path. No game ports are published. Run `python3 lab/gather/plan.py` for just the shopping list.

The planner checks each room-sequence model against its item summary, counts one item for a door or bed, and separates potted plants. It budgets each house independently with crafting batches, leftover outputs, ordinary furnace smelting and coal rounded up per furnace input. Generic wood uses spruce. Grass, paths and farmland assume suitable ground. Planted wheat costs one seed each. Tools, buckets, workstations for processing, storage, temporary construction supports and food are outside the bill.

A lab-only controller drives two Survival fake players simultaneously on fixed paths. Each starts with a diamond axe, pickaxe, shovel and sword, three pairs of shears and an empty bucket. Prepared rows include exposed ores, logs, planted crops, dyed wool blocks, cobwebs and stationary adult cows. The server is Peaceful with random ticks disabled. The controller steers via velocity, checks sight, accumulates server break speed, uses player block breaks, attacks and bucket use, and waits for normal pickup. It transfers carried stacks to nearby barrels via the inventory API. Each row has a finite supply. Remaining rows for an ingredient are skipped once its quota is stored.

After shutdown, `node lab/gather/verify.cjs homes-XXXXXX` reads barrel stacks directly from the save, compares them with the workers' ledgers, then debits each house in sequence. A shortfall fails the run. Only banked items count. The server tick rate is accelerated, so divide ticks by 20 for equivalent seconds at normal speed.

This isolates harvesting and hauling. Finding natural deposits, reaching them safely, breeding or dyeing, crafting, smelting and building from the haul remain separate tests. The fixed routes and prepared quantities make the elapsed time unsuitable as a wilderness estimate.

## Validation notes

The first fixture failed when sand under the cane fell through the elevated platform. The corrected fixture uses dirt and supports the irrigation water. Only completed trials on the corrected fixture are in `results/`. The saved plan includes recipe batches and expected leftovers for future crafting tests. To check shortage detection, I increased the Inn's spruce requirement by one in a temporary copy of the plan and verified against the first save. The checker exited with a one-log deficit for the Inn.
