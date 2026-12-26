# Mineions

A private survival world for Mac and Xbox, with autonomous builders planned.

## Start on a Mac

Install Docker with Compose and run these commands from the repository root.

```sh
sh fetch.sh
cp -n .env.example .env
```

Enter your Java Edition profile name in `.env` as `JAVA_PLAYER`. Review the
[Minecraft EULA](https://aka.ms/MinecraftEULA) and set `EULA=TRUE` only if you agree.
Leave the Bedrock address on loopback for the first launch.

```sh
docker compose up -d
docker compose logs -f server
```

Wait for Paper to report Done and Geyser to start listening. Ctrl-C exits the
log view. Join from Minecraft Java 26.4.1 on the Mac at `localhost:25565`.
Run `docker compose down` to stop. The world persists in `data/`.

## Join from Xbox on the same home network

1. For one shared inventory, [link your Java and Bedrock profiles](https://geysermc.org/wiki/floodgate/linking/)
   before playing on Xbox. Global linking affects other participating servers too.
   The Java profile supplies inventory and position. Existing inventories do not merge.
2. Confirm the generated Geyser config under `data/plugins/Geyser-Spigot/`
   uses Floodgate authentication. If needed, stop the server and set
   `auth-type: floodgate` in its Java connection settings.
3. Set `BEDROCK_HOST` in `.env` to the Mac's private Wi-Fi IPv4 address from
   System Settings → Wi-Fi → Details → TCP/IP. Run `docker compose up -d`.
   Keep the Mac awake. No router port forwarding is needed.
4. Use a [LAN helper](https://geysermc.org/wiki/geyser/using-geyser-with-consoles/)
   such as MCCompanion on a phone on the same network. Enter the Mac's IP and port
   19132, start advertising, then look for the LAN world on Xbox.
   Sign out on Mac before joining as the same player.
5. Check that your inventory and coordinates match. If login fails, check
   the logs, account link and [supported versions](https://geysermc.org/wiki/geyser/supported-versions/)
   before changing access controls.

## Operations

- Paper 26.4.1 build 90 is a beta. Geyser 2.13.0 build 1355 and Floodgate
  2.2.5 build 143 are pinned with SHA-256 checks in `fetch.sh`. Xbox updates
  may require newer plugins. Update version and checksum together.
- Stop the server before copying the entire `data/` directory to a separate
  backup location. Back up before upgrading. Keep the world, credentials and
  Floodgate keys private. Git does not back them up.
- Java listens on Mac loopback. Only Bedrock TCP and UDP are published to
  the selected interface for Xbox. The console port stays inside Docker.

## Next milestones

- Verify Mac → Xbox → Mac with a shared inventory and a server restart.
- Test a Mineflayer client against the chosen Java protocol before choosing
  the bot version. Give the first builder a separate account and no operator rights.
- Start with a small fenced plot. Build a shelter from a blueprint, verify
  each block and stop on player edits. Add persistent jobs after that works.

## Health checks

Run `sh check.sh` to query the Java and Bedrock listeners inside Docker
and print the current allowlist. This does not test Xbox discovery or account
linking. The local defaults use a 512 MiB initial heap, a 1536 MiB maximum
and short view and simulation distances to share Docker memory with other apps.
