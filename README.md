<p align="center">
  <img src="docs/camp.svg" width="100%" alt="Mineions — Alder and Willow around a campfire at dusk">
</p>

<h3 align="center">Two companions for your Minecraft Survival world</h3>

<p align="center">
  <a href="#try-it-offline">Quick start</a> ·
  <a href="bridge/README.md">Companion guide</a> ·
  <a href="docs/dashboard.md">Live map</a> ·
  <a href="CONTRIBUTING.md">Contribute</a>
</p>

Alder and Willow join your Paper server as two players with their own inventories, hunger and health. Ask Alder to follow you into a cave or leave Willow guarding the entrance. If the trip goes badly, they can retreat, eat and try to recover their gear.

Claude Code helps them choose what to do next. The Java plugin handles movement, crafting and combat between decisions. You can check on both companions from a local map or look through their eyes as they explore.

[![Alder’s first-person cave view with Willow ahead, a pickaxe in hand and the camp journal alongside](docs/cave.png)](docs/dashboard.md)

*Watch Alder* in the [local dashboard](docs/dashboard.md). This screenshot uses a staged cave and sample journal entries to keep private worlds and chat out of the demo.

## Try it offline

Run a first-night rehearsal with Node.js 22.13 or newer.

```sh
git clone https://github.com/thadhutch/mineions.git
cd mineions
npm ci
npm run rehearse
```

The rehearsal prints decisions for scripted scenarios, including when to stop following and seek shelter. It runs without Minecraft, Docker or a Claude account.

## Play on a Mac

1. **[Start a world](docs/server.md)** with Docker Compose and Paper 26.4.1. Join from Java Edition at `localhost:25565`. Xbox players can [join over the LAN](docs/server.md#join-from-xbox-on-the-same-home-network) through Geyser and Floodgate.
2. **[Install the companions](bridge/README.md#install-on-macos)** with Python 3.11, GitHub CLI and Claude Code. Back up your world first. The companions can change blocks and lose items.
3. **[Open the map](docs/dashboard.md)** with `npm run dashboard`. Visit [localhost:4317](http://127.0.0.1:4317) to follow a trail, inspect a pack or review recent decisions in the journal.

> **Privacy and usage** · Live orders and autonomous decisions send chat and selected world details to Claude Code and consume plan usage. Check `/mineions usage` in game. Keep the dashboard on loopback because it shows chat and coordinates without a sign-in.

## Your first outing

Press **T** in Java Edition and enter one line at a time as the configured owner.

| Chat or command | What happens |
| --- | --- |
| `Alder, follow me` | Ask Alder to come along. |
| `Willow, guard this spot` | Ask Willow to hold the area. |
| `/mineions mine` | Send both companions to gather materials for iron gear. |
| `/mineions status` | Check location, health, hunger and orders. |
| `/mineions stop` | Cancel work for both. They can still evade danger. |

## Follow the crew underground

[![The dashboard’s 3D cave cutaway showing Alder and Willow at Y 12, with torchlit passages branching above and below them](docs/cave-system.png)](docs/cave-system.png)

In the [dashboard](docs/dashboard.md), select **Caves** and scroll out to see how the tunnels connect. Choose **Follow Alder** or **Follow Willow** to keep a companion in view as they change depth. This demo uses staged terrain and movement trails.

## From the workshop

<p>
  <img src="examples/woodland-salon/lanternwatch-croft.png" width="49%" alt="Lanternwatch Croft design study">
  <img src="examples/woodland-salon/the-hearthwatch-inn.png" width="49%" alt="The Hearthwatch Inn design study">
</p>

*Lanternwatch Croft and the Hearthwatch Inn* are two woodland design studies. Open [the cottage studio](examples/cottages.html) locally to rotate a design, peel back the roof and estimate materials. [Studio notes](studio/NOTES.md) explain how to change the footprint and export a plan.

## Development

Run `npm test` for the Node.js suite. The [experiments guide](docs/experiments.md) covers the offline Mineflayer prototype and isolated Paper tests. See [Contributing](CONTRIBUTING.md) for where to start.

[MIT license](LICENSE) · Unofficial project. Unaffiliated with Mojang or Microsoft.
