# Early farm shifts

When a worker wears full iron or better and returns within 20 blocks of a marked home, ordinary gear work can yield to farm duties. Willow tends crops and animals. Alder tends timber. The crew checks at most once every 6,000 game ticks (five minutes at 20 TPS) while eligible. Active plans, recovery, food requests, another farmer, unsafe conditions and direct orders take priority. Returning to gear work lets crops grow without a worker waiting beside them. Set `starterFarm: false` to disable the automatic shift. Either companion can still run `/mineions task Willow farm` or its Alder equivalent.

## Expansion

The crew shares harvest counts in the plugin configuration across shifts and restarts. A successful mature wheat harvest or a trimmed upper cane block advances its own counter. These track harvesting, not collected inventory. Carried stock separately determines what can be planted.

| Resource | Starter | First expansion | Second expansion |
| --- | --- | --- | --- |
| Wheat | 8 plots | 16 after 4 harvests | 32 after 16 harvests |
| Sugar cane | 12 roots | 24 after 6 cuttings | 48 after 24 cuttings |
| Cattle | 6 animals | 10 with 16 standing wheat and 4 harvests | 16 with 24 standing wheat and 16 harvests |

New plots beyond starter size leave four seeds and two cane in the pack. Empty wheat plots are replanted before expanding. Additional cattle beyond six require five wheat so there is enough left for a loaf. Pairs already in love count toward the limit. The cap guides feeding, not animal movement. The crew never removes animals when capacity falls.

- Wheat starts with eight plots. Bring seeds and a hoe or have wild grass, suitable soil near water and wood for tools. A reachable bench is needed to bake bread.
- Cane needs a starter item or a nearby stalk at least two blocks tall. The farmer looks within 14 blocks horizontally and four vertically, leaves roots intact, and plants cuttings on valid banks up to the unlocked target. Untracked wild roots count. The bridge excludes tracked player plantings. A dropped cutting can drift out of reach.
- Cows need two eligible adults close together near home and two wheat. Feeding consumes one wheat per successful interaction. The server handles mating, birth, growth and cooldown. The farmer stops feeding when the herd reaches its current target, including calves. Named or leashed animals are excluded. This is an open herd. Unnamed cows in the home area may be fed regardless of who brought them there. The meal routine already exempts livestock within 24 blocks of home.
- The existing store errand shares wheat, cane and leather through the marked pantry. It retains two wheat and two cane in the worker's inventory when available. The planner sees local cane roots, planting availability, harvest readiness and nearby cattle alongside wheat plot counts.

The current mission needs an established home. It does not scout distant shores, construct a pen, lead cattle home, butcher surplus animals or deliver materials to the separate wilderness construction controller.

## Isolated regression

Run `bash lab/farm_check.sh` with the local Paper lab files and Docker available. The test starts a fresh, network-isolated Peaceful world with a prepared shoreline, a home marker, one two-block cane stalk, a bench, two cows, and an iron-armored Willow with a hoe, 12 seeds, five wheat and two cane items. Only the ordinary mining shift is started. The test checks automatic entry and resumption, wheat plots, a surviving cane base, a trimmed top, expansion, bread, the local herd count and a negative age on the calf. These inputs test allocation and planting, not a complete seed-to-harvest cycle.


Run `bash lab/farm_check.sh growth` for the larger fixture. It starts with four ripe wheat plots, twelve cane roots with six upper blocks, spare seeds, cuttings, tools and bench supplies. The test checks that production unlocks larger fields and that the farmer returns to gear work. It does not accelerate natural crop growth or test an entire season.

The threshold tests run with a local JDK from the repository root.

```sh
out=$(mktemp -d)
javac -d "$out" bridge/FarmGrowth.java lab/FarmGrowthCheck.java
java -ea -cp "$out" world.mineions.FarmGrowthCheck
```

## Other renewable supplies

- With more than two carrots or potatoes on hand, the farmer can plant up to eight of each after eight wheat plants are growing or when no seeds are available. Only mature crops are harvested. Vacant soil can rotate between crops depending on available stock.
- Nearby adult sheep can breed when five wheat are available. Chickens need six seeds on hand. Each pair costs two items and the local target is eight animals of each kind. These are open herds with the same ownership limitations as cattle.
- The woodlot errand gathers local timber and plants a single suitable sapling per successful shift. It can collect sapling drops from oak, birch, spruce, acacia, cherry and jungle trees. It needs open, sunny ground. The last 128 plantings are recorded separately from surviving trees.
- Run `bash lab/farm_check.sh mixed` to test with supplied crops and animal pairs. Run `bash lab/wilderness/farms.sh 42` for a normal generated world with empty packs, armor, and automatic camp selection. The lab issues farm and woodlot orders and retries completed shifts, with no model service or imported building materials.
