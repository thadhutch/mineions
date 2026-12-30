# Contributing to Mineions

Start with a small change you can reproduce in a disposable world or an offline fixture.

| Area | Start here |
| --- | --- |
| Survival behavior and Claude worker | [Companion guide](bridge/README.md) |
| Map and journal | [Dashboard guide](docs/dashboard.md) |
| Cottage planner and renderer | [Studio workflow](studio/NOTES.md) |
| Rehearsals and server fixtures | [Experiments](docs/experiments.md) |

Use Node.js 22.13 or newer. Run `npm ci`, `npm test` and `npm run rehearse`
from the repository root. For studio changes, rebuild with `node studio/build.js`
before testing. For plugin changes, [compile against Paper](bridge/README.md#rebuild)
and describe the scenario you exercised. Some lab fixtures clear inventories or
replace terrain. Use a disposable server for those tests.

Include the observed behavior, expected result and verification steps in a pull
request. Add a regression test when possible. Mention any change to world data,
network access or model usage.

Keep credentials, private chats, full logs, world saves and local paths out of
issues and patches. For sensitive reports, use [private reporting](SECURITY.md).
