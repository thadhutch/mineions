# Woodland design studio

The studio uses the project's two named companion profiles, its signed-in Opus workflow, Docker and the offline block toolkit described in NOTES.md. The exercise stops at design review. It makes no world changes.

## Generate and compare

Run from the project root. Use the directory printed by the first command for the following commands.

```sh
python3 studio/atelier/competition.py
RUN=runtime/competition-XXXXXXXX
python3 studio/atelier/jury.py "$RUN"
node studio/atelier/showcase.js "$RUN" "$RUN/gallery.html"
```

The three independent calls receive the same commission and a copy of lessons.txt. Alder explores structure, Willow explores garden and room planning, and a second isolated Willow turn explores an unconventional footprint. The designers choose their forms, materials, plans and block placements. The runner gives them a common floor convention so the cutaways can use the same heights. The original responses and usage receipts stay in the session directory. The renderer reads validated cells and excludes the JavaScript generators from the gallery.

Use `--brief` for another two-story brief, or `--resume "$RUN"` on the first command to replay a trusted run. Repeat the jury command in the same directory to resume review. Responses are cached by stage. A fresh directory is required when changing inputs.

## Selection and revisions

Both profiles see the three proposals without explicit author labels, in the same order. The generator metadata can still hint at authorship. They critique the proposals independently. Each gives seven marks out of ten. Composition and interior quality each contribute 20%, roof and detailing each contribute 15%, and function, terrain and materials each contribute 10%. Highest mean wins, then combined interior marks, then input order. The partner revises the winning generator first. Its author reviews their changes and completes the joint pass. Each stage is rendered again. The scores describe the competing first drafts only.

## Inspection

Drag the model to orbit. Hall, Bedrooms and Cellar isolate a floor. Walk starts on the southern approach. Drag to look around and use WASD for cardinal movement relative to the view, E and Q for ladders. The three interior shortcuts move the viewpoint directly and do not demonstrate a route. Dusk is illustrative.

The access estimate assumes open doors, one-block steps, two clear blocks and climbable ladders. Furniture can count as a step. It approximates collision shapes, omits neighbor updates and does not test actual block use, lighting or Survival construction. A cellar requires removing terrain. Its air cells must be carried through any later construction import. Do not send this model straight to the earlier above-ground Survival importer.
