# How companions remember and replan

The existing journal preserves conversations, intentions and personal facts. Two
other kinds of memory help with decisions that need coordinates or evidence.

* **Landmarks** answer “Where could I go?” Each companion records safe places
  it stood, the locations of nearby visible resources and stations, daylight,
  route failures and deaths. The position on each observation is the viewing
  location. The evidence identifies the block seen from there. Sampling once
  per second uses up to 24 short sight checks. A dense voxel map would need
  updates whenever a player mined, built or flooded a cave. Landmarks keep
  the storage small and leave collision checks to the current world.
* **Outcomes** answer “What happened last time?” The server records the step,
  location, world UUID, result and sequence number before advancing a plan.
  The worker looks for a previous failure of the same step, intervening
  completed tasks and a retry. Matching the actual recipe, count, level and
  blocker avoids the ambiguity of similarity search over chat. A successful
  retry is evidence of a sequence, with no guarantee of causation. Partners
  can learn from each other's attempts. Landmark IDs stay private.
  When examples match equally well on blocker and location, repeated failures
  come first, followed by successful recoveries from either companion. A newer
  failed retry of the same sequence can supersede a previous success.

## A decision in a cave

Suppose Willow needs sticks underground. If she has planks, she can insert
a stick craft before the interrupted recipe. If she lacks timber, she can
insert a visit to a remembered exit, a wood collection step and the right
plank recipe for the wood she has found. She may also ask Alder for supplies.
Opus chooses the sequence using the current inventory, nearby terrain, planner,
up to eight landmarks and up to three matching experiences. The existing
combat controller retains priority. No extra model calls are scheduled.

If an inserted prerequisite fails three times in a row, the server drops
the remaining detour and resumes the saved steps. The failure stays in the
outcome history. This limit does not discard an original objective. Visits
and physical actions keep their existing immediate failure handling.

A visit step takes the form `{"action":"visit","site":"<id from landmarks>"}`.
Only server-issued IDs resolve. The server validates world, availability,
and kind. A loaded destination within 40 blocks can use the local walking
search. Farther destinations require a connected route from the current feet
block. The optional `walkSteps` field estimates the walking distance.
Visits cannot excavate, repair floors, generate items or teleport. Arrival
requires the original feet block and a fresh check of the sighting. On failure,
the planner removes the detour, reports the reason and suppresses that route
for a minute. The remaining task can continue if the model is unavailable.
A missing sighting is forgotten. Warnings have no visit ID.

## Persistent navigation

Each companion samples movement every five ticks. When safe stances change,
a short search checks the intervening footsteps. A gap over four blocks or
two seconds starts a new trail. A one-block stair works in both directions.
A two-block drop only works downhill. Each node includes the world UUID and
all three coordinates so overlapping tunnels remain separate.

A breadth-first search finds routes up to 256 steps. The server checks up to
12 steps at a time and asks the local pathfinder to walk each leg. A blocked
connection is removed when found during that check. The bot tries a known
alternative or a local bypass. Walking the bypass adds it to the graph.
If the next leg is unloaded or no safe walk can be found, the planner reports
failure. A destination can be far away and initially unloaded. Graph search
uses saved coordinates and never requests remote terrain.

## Persistence and limits

* Each plugin data folder holds sites-Alder.json and sites-Willow.json.
  Stores flush on a 30-second sampling interval and at shutdown. Each holds
  up to 160 observations, at most 32 per kind. Confidence decays and expiry
  varies by kind. World UUIDs isolate different maps.
* The last 12 outcomes ride along with each persisted plan. On live planning
  turns the worker merges them into runtime/experience.json, retaining 128 per
  companion. Missing sequence numbers interrupt a replay. Opus receives only
  retrieved examples. This is retrieval, with no model training.
* walks-Alder.json and walks-Willow.json hold up to 4,096 directed links
  each. Connections expire after seven days without a verified traversal.
  A restart preserves the graph and pending visits. A fresh path search
  chooses the next leg from the companion's current position.

## Checks

Run `python3 -m unittest discover -s bridge` from the project root.
SpatialMemoryCheck.java and NavigationGraphCheck.java run with the server Gson library and JDK 25.
Run lab/memory_check.py and lab/planner_check.py only in a disposable
network-isolated hill lab with NPC_Alder online. They alter lab terrain and
inventory and supply scripted planner replies.

For a return trip, run `python3 lab/navigation_check.py learn`, restart the
same isolated lab, then run `python3 lab/navigation_check.py return`.
The setup moves Alder along a flat corridor in controlled increments.
The return adds a wall and submits a single visit to the original furnace.
