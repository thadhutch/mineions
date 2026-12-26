# Alder and Willow’s design lab

Open [the first session](../../examples/companion-homes.html) locally. The gallery contains block data and the studio renderer. No agent code runs in the gallery.

The lab uses the project's named [Alder](../../.claude/agents/alder.md) and [Willow](../../.claude/agents/willow.md) profiles with Claude Code and the Opus model selection used by the gameplay bridge. Each call runs in a fresh temporary directory with only its own profile copied in. The lab sends the shared [architecture brief](brief.txt) and keeps tool access disabled. No live observations, memories, past cottage generators, other designer's drafts or server queues are inputs.

Each author writes a JavaScript generator from an empty 29×29 plot using put, fill, clear and get. The temporary Node container has no network, mounts or writable root and runs as an unprivileged user with resource limits. The host reads the resulting cells as data, checks coordinates and known block IDs against the local 1.21.4 registry, records warnings, and renders three views using the studio renderer. The second turn receives the same author's draft, views, layer maps and report and writes a new complete generator. The two versions are kept separately. A correction turn can return exact text replacements for its own reviewed generator. In the first session Alder corrected a tree at the plot edge, removed an unsupported lantern and grounded a lightning rod. Willow corrected the rooftop supports.

## Running another session

From the repository root run `python3 studio/atelier/session.py`. This uses four design and review calls plus up to two correction calls per author on the signed-in Claude subscription, Python 3, the project's Node dependencies, and Docker with the Node image specified in [evaluate.js](evaluate.js). Each session gets a new directory under runtime. To vary the request, change the creative instructions in brief.txt while preserving the toolkit and output format.

To rebuild the archived gallery without any model calls, run the following in the repository root.

```sh
out=$(mktemp -d)
for who in alder willow; do
  mkdir "$out/$who"
  for stage in draft review; do
    cp "examples/companion-designs/$who/$stage.txt" "$out/$who/"
    node studio/atelier/evaluate.js "$out/$who" "$stage" || exit 1
  done
done
node studio/atelier/publish.js "$out" "$out/gallery.html"
echo "$out/gallery.html"
```

## Limits

These proposals live in a block simulator. Renders approximate lighting, connected blocks and shapes. Counts group paired door and bed halves and include landscaping. They are not a recipe or resource budget. The checks flag isolated cells, some missing supports, incomplete pairs and invalid states. They cannot establish weatherproofing, movement, lighting safety, gravity, legal placement order or survival feasibility. Server execution remains separate. Never run a generated body directly on the host.
