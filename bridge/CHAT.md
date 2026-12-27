# Talking to the crew

The configured owner can address a companion in normal game chat. Only messages addressed to a companion enter the planner. Ordinary chat is still visible to other players. Use the existing owner command for private input and avoid sending secrets.

| Message | Result |
| --- | --- |
| Willow, tend the farm | Starts a farm shift and resumes the previous assignment afterward |
| Alder, gather timber | Starts a woodlot shift |
| Hey Willow, what are you doing? | Shows the current task, progress and position to the owner |
| Alder, remember the orchard is east | Saves a shared note for both planners |
| Willow, go home | Returns to the marked home |
| Alder, store supplies | Visits the shared pantry |
| Alder, follow me | Changes the current assignment |
| Willow, stay here | Stops the active assignment |

These exact requests work without a model call. Other addressed messages go to the existing planner for natural conversation and more complex directions. The five most recent explicit notes are saved in the plugin configuration. Notes provide context and cannot assign work. Other players cannot issue companion orders.

Routine announcements share a five-minute cooldown. Casual exchanges can start after ten minutes and include at most one partner reply. The explicit command `/mineions chat` enables conversation and allows a first turn after nine seconds. `/mineions quiet` suppresses unsolicited conversation and routine updates. Requested task results, direct answers, death reports and local danger warnings remain available. Local status and command acknowledgements go to the requesting player. Planner speech and task results can still be heard by everyone.
