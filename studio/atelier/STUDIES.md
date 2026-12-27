# Biome design studies

Run one joint design session from the repository root. Each run uses the signed-in studio profiles, sends the corresponding palette mockup as a visual reference and saves a new project under runtime. The study brief supplies materials for design purposes. Survey counts only guide the palette. These commands make model calls.

```sh
python3 studio/atelier/team.py --study taiga --rounds 4
python3 studio/atelier/team.py --study desert --rounds 4
python3 studio/atelier/team.py --study cherry_grove --rounds 4
```

Willow directs the project and picks the lead. The lead generates an original shell. The partner sees its front, back and floor renders alongside the reference and extends the block generator. The lead reviews the merged result. Both designers can receive corrective tasks. Use the saved project directory with --resume to reuse prior turns.

Regional briefs are in design-studies.json. Shared composition and furnishing goals are in design-study.txt. The study evaluator checks that the requested stations exist and estimates access from the south edge, treating doors as open. It checks bed pairing and direction. This is a studio exercise. Placement, structural enclosure and survival access still require a world trial.

After all three designs are approved, pass the printed project paths to the offline gallery builder. The earlier homes come from the saved-world side of the three biome Survival comparisons.

```sh
node studio/atelier/study-gallery.mjs runtime/team-TAIGA runtime/team-DESERT runtime/team-CHERRY
```

The result is a standalone page, three exterior PNGs and three block models in examples/biome-studies. Each model records the full plot and marks natural ground separately from authored blocks.

The first series used the following selection. An explicit @round-N displays a draft with passing block and route checks and a draft label. It does not approve the project or authorize building it.

```sh
node studio/atelier/study-gallery.mjs runtime/team-lch3rdrm runtime/team-8g6n2vyu@round-6 runtime/team-h3pr6aeu
```

The desert house still has an open landscaping review. The window study compares the agents' original tea house with two separate Codex facade sketches. Neither sketch updates the block model. A loft would require an interior design pass and an open hall would need clear space below its high windows.
