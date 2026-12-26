---
name: first-night
description: Rehearse a Mineions survival shift with Alder and Willow on sample observations.
disable-model-invocation: true
---
This is an offline fixture exercise. Do not contact a game server.
Use the Agent tool to invoke alder and willow once each. Give both the exact
path examples/morning.json and request their respective JSON decisions.
If either is unavailable, returns hold, or produces an invalid decision,
report the reason and stop. Never substitute sample decisions for agent output.
Use Write to save their combined answers to runtime/first-night.json with
top-level keys alder and willow. Only JSON data belongs there.
Run exactly `npm run rehearse -- runtime/first-night.json` using Bash.
Report the selected camp, limits and simulated reactions. Label them simulated.
