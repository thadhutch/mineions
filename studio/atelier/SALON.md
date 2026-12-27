# Woodland design studio

Alder and Willow each draw three proposals from a shared reference and six different briefs. Both profiles receive anonymous pairs of exterior renders in the same order. They score windows, proportions, roof, landscape and room potential, up to ten points each. The two totals add to 100. These are subjective marks from the designers themselves, before furnishing. A tie keeps submission order.

The other designer furnishes each finalist, using the original generator, renderings, review notes and the shared furniture list. The evaluator checks block states, selected supports, beds, storage and access from the south edge. It can send issues back for three rounds of repairs. The walk approximation allows open doors and full-block steps. It cannot verify placement order, actual player movement, light, redstone or interactions. Four exterior studies can still have issues. No step connects to a world.

## Reproduce from the project root

Use the studio dependencies, Docker with node:22.24.0-bookworm-slim, and the signed-in Claude CLI. The first two design commands use the subscription and may run multiple requests concurrently.

```sh
python3 studio/atelier/furniture.py
mkdir -p runtime
run=$(mktemp -d "$PWD/runtime/salon-XXXXXXXX")
python3 studio/atelier/salon.py "$run"
python3 studio/atelier/salon_review.py "$run"
node studio/atelier/salon-gallery.mjs "$run"
```

Resume with the same directory. Model replies are cached by stage. Start a fresh directory for new briefs or new profiles. The default reference is examples/biome-views/taiga.png. Place a different reference.png in the run directory before sketching to change it. Once the ballots are saved, use --sketches on the gallery command for a provisional /tmp/salon-sketches.html. The final export replaces examples/woodland-salon/index.html and writes PNGs and model JSON alongside it.

## Extend the interior library

Edit furniture.json. Each row contains room, title, estimated footprint, technique, interaction category, credit and source link. Add a matching miniature in furniture-views.js. Run furniture.py to synchronize both local profiles and examples/interior-library.html. The studio copies the profiles at invocation time. The illustrations are original simplified arrangements. Check the linked community examples for details and test interactions separately in a disposable world.

Run the checks with `(cd studio/atelier && python3 -m unittest test_salon test_biome_profiles test_team test_jury)`.

## Window review

The atelier evaluator checks pane connections, one-block breaks and likely offsets into the room. The two Studio cameras share the same pane geometry. Each pane has a central post and arms to adjacent connecting faces. Shapes are approximated for the studio palette. The evaluator infers the wall direction from neighbouring panes and solid faces. It records immediately adjacent obstructions separately in report.windows.views. Review corners, intentional recesses and low furnishings by eye. An entirely missing window with no neighbouring glass or an obstruction farther away can escape these checks. The salon sends both findings and structural issues to the furnishing agent.

To rerun the two-house exercise against the original furnished models, use the saved woodland salon directory as the first argument and a new empty output directory as the second. This uses signed-in model calls. Reusing the output resumes cached responses for the same inputs.

```sh
python3 studio/atelier/window_trial.py "$run" runtime/window-trial
node studio/atelier/window-gallery.mjs runtime/window-trial
node --test test/studio-windows.test.js
```

The trial sends each designer their original model, its generator, renders and diagnostics. It does not load the manual review copy. Both original and repaired models in examples/window-trial/index.html use the same updated renderer. The two JSON exports are Studio plots. These tests do not simulate Survival block placement.
