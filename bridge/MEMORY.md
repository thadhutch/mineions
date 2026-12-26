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

## A decision in a cave

Suppose Willow needs sticks underground. If she has planks, she can insert
a stick craft before the interrupted recipe. If she lacks timber, she can
insert a visit to a remembered exit, a wood collection step and the right
plank recipe for the wood she has found. She may also ask Alder for supplies.
Opus chooses the sequence using the current inventory, nearby terrain, planner,
up to eight landmarks and up to three matching experiences. The existing
combat controller retains priority. No extra model calls are scheduled.

A visit step takes the form `{"action":"visit","site":"<id from landmarks>"}`.
Only server-issued IDs resolve. The server validates world, availability,
kind and a 40-block distance limit, then uses the existing walking search.
Visits cannot excavate, repair floors, generate items or teleport. Arrival
requires the original feet block and a fresh check of the sighting. On failure,
the planner removes the detour, reports the reason and suppresses that route
for a minute. The remaining task can continue if the model is unavailable.
A missing sighting is forgotten. Warnings have no visit ID.

## Persistence and limits

* Each plugin data folder holds sites-Alder.json and sites-Willow.json.
  Stores flush on a 30-second sampling interval and at shutdown. Each holds
  up to 160 observations, at most 32 per kind. Confidence decays and expiry
  varies by kind. World UUIDs isolate different maps.
* The last 12 outcomes ride along with each persisted plan. On live planning
  turns the worker merges them into runtime/experience.json, retaining 128 per
  companion. Missing sequence numbers interrupt a replay. Opus receives only
  retrieved examples. This is retrieval, with no model training.
* A landmark can become inaccessible. The current design has no persistent
  graph connecting distant rooms. The next useful measurement is the share of
  blocked tasks that resume successfully after a detour, alongside repeated
  failures at the same coordinates. A graph of verified walks could help if
  long-distance returns dominate failures.

## Checks

Run `python3 -m unittest discover -s bridge` from the project root.
SpatialMemoryCheck.java runs with the server Gson library and JDK 25.
Run lab/memory_check.py and lab/planner_check.py only in a disposable
network-isolated hill lab with NPC_Alder online. They alter lab terrain and
inventory and supply scripted planner replies.
