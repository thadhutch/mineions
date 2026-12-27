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

## Shared studio session

From the repository root, give the pair one commission.

```sh
python3 studio/atelier/team.py 'Design a shared woodland base for both of you. Pick the purpose, layout and landmark.'
```

Willow opens the session as creative director. She chooses the lead, assigns each designer work and proposes acceptance tests. The lead starts from the same blank terrain and toolkit as the independent sessions. The partner gets that draft, its handoff, three renders, layer maps and validation report, then writes a second pass on the same plot. The lead reviews the combined result and can assign up to two further corrections to either designer by default. Use `--rounds 4` to allow four total rounds, including when resuming after a rejected review. Python runs this sequence and enforces the limits. The designers choose the concept and make all block edits. The partner can overwrite earlier work.

The command prints a new directory under runtime. Each subscription turn saves its response and a model receipt there. A clean session takes four turns. Rework and generator errors can trigger extra calls. To resume an interrupted session, run `python3 studio/atelier/team.py --resume runtime/team-XXXXXXXX` with the printed directory unchanged. Completed responses are reused by stage. Use a new session to change the commission. Only resume your own trusted session directories.

The studio writes gallery.html after the lead approves and the report has no warnings. Compare the first draft and joint model, expand the assignments panel, or export the selected cells. Changes isolates added or replaced blocks on the terrain. Removed blocks are absent. The standing-room estimate assumes an entrance at the front center, passable doors and one-block steps. It is advisory, as are the plot margin and nearby water measurements. Model-generated source runs only in the same isolated Node container used for independent sessions. The gallery contains data and the renderer. Review approval is a design opinion. Proposed gameplay checks such as traversability, hydration and light levels still need separate verification. This command neither starts Minecraft nor dispatches a build.

Run `python3 studio/atelier/test_team.py` for simulated turns and `node --test test/architect.test.js test/atelier.test.js` for the original studio checks.

[Rootlight Hollow](../../examples/rootlight-hollow.html) is the first shared example. Willow directed it. Alder added the workshop. Three rounds of corrections followed the partner pass.

## Renovating a shared design

To ask the original pair for a second pass, point the renovation tool at a completed team directory containing review.txt. For Rootlight Hollow the room runs from X −5 to 5 and Z −9 to −1 with the floor blocks at Y −1.

```sh
python3 studio/atelier/renovate.py runtime/team-xpxoqzxh 'Make the hall feel lived in and refine the roofline.' --room -5 -9 5 -1 -1
```

This requires the local generator from the previous session. The gallery alone contains only display data. The new run has its own directory and copies the original generator before editing. Willow takes the interior pass, directs Alder’s contribution and reviews their combined work. The same subscription, isolated evaluator and review limits apply, with three correction rounds by default. To resume, run `python3 studio/atelier/renovate.py --resume runtime/renovate-XXXXXXXX` with the printed path.

The optional room argument sets the southwest cutaway using inclusive minimum X, minimum Z, maximum X, maximum Z and floor Y. It hides the south and west walls and everything above the third layer over the floor by default. Use the layer slider for higher beams or switch to Exterior to see the whole plot. Original and Renovated preserve the current camera for comparison. The renderer uses approximate block shapes and lighting.

[Compare the original and renovated Rootlight Hollow](../../examples/rootlight-renovated.html).
