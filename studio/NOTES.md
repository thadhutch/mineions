# Woodland cottage studio

Open [the studio](../examples/cottages.html) locally. The file contains its own renderer and design rules. Drag the model to orbit, use the layer slider to cut through it, and switch to dusk for a lighting study. The expandable panel changes the footprint and exports the current proposal as JSON. The export describes desired cells in local coordinates. It is not a server command or an executable bot plan.

## Choosing a starting point

- **Foxglove** has the smallest default envelope. The front wing screens the pond from the approach. The dormer and intersecting roofs are the hardest parts to scaffold.
- **Reedwatch** offers a lookout, a separate ladder and a strong landmark. Its copper stairs and high stone tower add material and access costs.
- **Rowan Hall** has a recessed entrance between two reading bays. Repeated gables simplify design reuse but require a wider site.

The hall runs along X. The entrance faces positive Z. The floor occupies Y=0. Three forms, three palettes, two hall depths, three wing lengths and the legal widths give 180 combinations. A seed selects stone variation, path details and planting. The cot and door halves each cost one item per pair. Counts include matching stairs, slabs and fittings. Dirt represents paths and farmland before tool use. The bill excludes tool wear, recipe rounding, scaffolding and the scenic woodland. The estimate for crops assumes planting seeds and allowing time for growth.

## Offline workflow

Run these commands at the project root.

```sh
node studio/build.js
node --test test/architect.test.js test/survival.test.js
```

Edit the files in this directory and rebuild the standalone HTML. The tests check for a stale bundle. The software renderer uses original procedural textures and approximate shapes. Lighting, pane connections and stair corners are illustrative.

For a site comparison, feed a local survey to the planner. This example makes a synthetic site with a two-column exclusion zone.

```sh
node -e 'console.log(JSON.stringify({terrain:Array.from({length:32},()=>Array.from({length:36},(_,x)=>x<2?null:64)),approach:[18,31],inventory:{spruce_stairs:100}}))' > runtime/cottage-survey.json
node studio/propose.js runtime/cottage-survey.json > runtime/cottage-proposals.json
```

The survey uses a rectangular terrain[z][x] grid of safe ground block heights. Mark occupied, wet, protected, unknown or overhead-obstructed columns null. The caller supplies the approach as [x,z] and optional combined item counts. Use small local surveys. The selector tries four rotations and site origins, rejects height spreads over two blocks and ranks sites by extra foundation fill and proximity to the approach. Candidate designs are then sorted by missing item count and site cost. These scores do not measure travel time or the relative value of different items.

The site origin is [x,y,z]. Apply the returned number of quarter turns to local X and Z with rotate in survey.js. Fill coordinates are already in survey space. Plan states are local and will need corresponding rotation at execution. Site proposals replace the display model's downhill footings with survey-specific fill. Crew task arrays reference zero-based block indices. They are suggested responsibilities by construction phase, not an ordered placement schedule.

## Execution boundary

This work is offline and deterministic. No Opus call, plugin action, server connection or world edit is involved. The review checks approximate support, plot contents, two-block circulation, the stair run, and access to beds and workstations. It does not simulate player reach, landing surfaces, mob safety, placement physics, weathering, full roof sealing or dynamic neighbor updates. Hanging lights, two-cell items, ladders and directional parts need Paper placement tests. The next integration step is a disposable survival fixture for those parts, scaffold removal and recovery before accepting cottage plans in the plugin.
