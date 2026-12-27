# Joint studio homes in Survival

Use a joint design approved through studio/atelier/team.py. A survey is a design input. Nearby biomes and resource counts in these examples are estimates. The test supplies the requested blocks on demand, including wool for beds. It does not test gathering.

Pass the gallery and its biome to the same isolated runner used for Hearthwick. The runner supports taiga, desert and cherry_grove. Run one world at a time.

```sh
bash lab/homes/run-hearthwick.sh runtime/team-EXAMPLE/gallery.html taiga
```

The importer freezes the approved block list before server startup. The server sets the biome across the prepared plot and uses sand for desert topsoil. The grassy studio ground is a modeling aid. The plot is flat except for the raised back edge. These tests do not assess site selection, adapting to natural slopes, mob defense or resource availability.

The Workshop controller assigns tasks to two non-operator Survival players. The planner checks the live model during construction. The stopped-world check reads block states and biome palettes from the saved chunks across 35 × 35 × 23 positions. Strict inspection requires zero gaps, extra blocks, temporary supports or blocked excavations. A single-floor house needs a walkable ground level and estimated access to its planned workstations, chests and beds. As with Hearthwick, the walk estimate assumes open doors and approximate collision geometry.

For a comparison of three checked builds, run the following with their printed lab names. The gallery uses saved-world blocks and trims the surrounding terrain. Individual viewers preserve the blueprint, saved result and recorded progress.

```sh
node lab/homes/biome-gallery.mjs homes-XXXXXX homes-YYYYYY homes-ZZZZZZ
```

## First three commissions

Willow chose the direction and wrote the first draft on each plot. Alder completed the partner pass. Review changes included a taiga porch ceiling, visible torch placements, an extended cherry path and two beds per house. The original cherry and desert survey briefs lacked wool. A follow-up design brief confirmed six supplied wool and planks per house. The agents wrote those additions before construction. The gallery shows the saved worlds.

| Biome | Design | Lab | Exact positions | Recorded checks | Temporary blocks |
| --- | --- | --- | ---: | ---: | ---: |
| Taiga | Woodcutter's Lodge | homes-NdoU4u | 461/461 | 53 | 0 |
| Desert | Ochre Gable | homes-FsFzS8 | 492/492 | 22 | 0 |
| Cherry grove | Petal Gable Cottage | homes-TAfxMG | 476/476 | 48 | 0 |

Each passed from a fresh start on its first construction attempt. The first biome reader assumed four-block sampling. Inspection of the taiga save showed this version stores individual biome entries per block. All three unchanged saves passed the corrected reader. Each layout had estimated access to five fixtures. The houses share similar footprints and pitched roofs, so this test covers palette variation better than architectural diversity.
