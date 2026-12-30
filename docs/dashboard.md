# Camp journal and map

Open [the local dashboard](http://127.0.0.1:4317) once the dashboard is running.
The read-only service binds to loopback. Keep it local since it shows chat,
coordinates and inventory without a sign-in. It adds no Claude requests.

With Node 22.13 or newer, installed dependencies (`npm ci`) and the Mineions
0.9.0 plugin running, use `npm run dashboard` from the checkout. Or run
`python3 dashboard/start.py` for the current macOS login session. Stop the
background copy with `python3 dashboard/start.py --stop`. The service
log and SQLite history live in the ignored runtime directory.

- Item icons come from your locally installed Java 26.4.1 client. For another
  installation path, set `MINEIONS_CLIENT_JAR` to the full path of the client
  JAR before starting the dashboard. Textures stay on this machine. The server
  reads sprites in memory and renders block icons using their model textures.
  Unsupported items fall back to text. The grid groups all stacks of each item
  and highlights the held item. Expand **Plan & inventory** to see both hands
  and all four armor slots. Hover, tap or focus an item to read its name.
- Select a portrait or map pin to locate a companion and filter the journal.
  Expand a card to see the remaining plan, obstacles, equipment and inventory.
- The Three.js view opens by default with WebGL 2. Drag to rotate, Shift-drag
  or right-drag to pan and scroll to zoom. Use the fullscreen button for a
  wider view. The 2D button returns to the flat map with drag-to-pan.
- Pick a companion, yourself or a nearby mob in **Free camera**. **Orbit** circles
  the current target. Selecting a companion card also filters the journal.
  The camera switches between surface and cave views as the target moves.
- **Watch Alder** and **Watch Willow** open the live eye-level view directly
  from each companion card. Alternatively select a target and press **First
  person**. Drag to look around, double-click to reset, scroll to zoom and use
  **Exit view** to return. The dashboard reconstructs the scene from saved
  blocks and live positions, gaze and eye height. Move the pointer or tap
  to reveal the camera controls. The survival HUD for you and the companions
  shows the nine real hotbar slots, selection, counts, durability, offhand,
  health, hunger, armor, air and XP. Lighting, hand motion and block outlines
  are estimated by the viewer.
- **Layers → Block textures** defaults on in first person. It reads common
  block faces from the same local Java client as the inventory icons. Other
  blocks use representative materials. Without the client, the viewer falls
  back to generated pixel patterns. The overview keeps its own texture toggle.
- **Caves** shows stacked passages in 3D. Zooming out widens the vertical
  range from 32 to 144 blocks around Y, bounded by world height. Use **Side view**
  for a low-angle 3D overview. Drag to rotate, Shift-drag to pan vertically,
  or follow a companion to keep their level in view. Y labels show heights at
  the center of the camera view. Drag the Y slider to change levels, or type
  a value and use **− / +** for fine adjustment.
  Translucent blue walls and ceilings outline the open space above cave floors.
  Distant rock fades into shadow while torchlight highlights nearby paths.
  The cutaway and tree shapes are approximations. Ores look like stone.
  **Layers** toggles wildlife, hostiles, trees, trails, bases and death markers.
- Models track real Overworld entities with interpolated motion and simplified
  designs. Less common species reuse a model. Actors are drawn above foreground
  terrain so you can see them through trees and walls. The server samples loaded
  mobs within 48 blocks per axis of a player or companion, up to 160 total actors.
  Offline companions leave last-seen markers. No mobs are simulated for display.
- The plugin publishes a snapshot once per second. Terrain is read from saved
  Overworld chunks every 30 seconds and may lag until Paper saves. The 3D view
  overlays up to 384 recent block breaks and placements between saves. No chunks
  are generated. Offline cards show the last known state.
- The journal includes the latest 180 companion chat, work and decision events.
  Pause freezes this feed only. History is local, with 30 days of journal events
  and one day of sampled movement retained. The map shows the last 120 samples.
  The Opus counter summarizes local CLI calls for the past hour.
