# Two-player Survival construction trial

Paper 26.4.1 build 90 ran two non-operator fake players in a private Docker container with networking disabled. Both used Survival on the same project at the same time. The plans came from the two archived revised designs. The lab uses its own deterministic Java controller. No production planner, live memories, live world data, remote model calls or inventory economy were involved.

| Design | Matched | Alder actions | Willow actions | Remaining temporary dirt |
| --- | ---: | ---: | ---: | ---: |
| Lanternhead Lodge | 1497 / 1533 | 967 | 645 | 0 |
| Hearthseed Hollow | 1391 / 1412 | 702 | 735 | 2 |

Actions count successful matches after placement or interaction, including replacements. Multi-block items can fill two cells. The score compares every designed coordinate to its actual block type and all explicitly requested properties except transient lighting. It does not penalize extra blocks, measure walkability, check unintended terrain changes or require crops to mature. The viewer reconstructs the server scan with the studio renderer, including leftover supports. It simplifies shapes and textures.

The lodge lacks 16 underground cells for the tower, three path blocks under stairs, 12 tree blocks and five other details including a ladder and lantern. The Hollow lacks 15 tree blocks and six structural blocks, including a plank occupied by dirt. One more temporary dirt block is outside the design. The original plots have different terrain from the test platform.

## Conditions and interventions

* Prepared a raised grass platform and rear bank with console fills before spawning the crew. No house blocks were filled or pasted. The trial used Peaceful, fixed daylight, zero random ticks and up to 160 target ticks per second. The archive retains these world rules and the server returned to 20 TPS before shutdown. The plot edge is a drop. Spawn is between the houses at 24, 180, 10.
* Supplied tools and materials directly into the active slot as needed. Placement uses server item interactions after reach and line-of-sight checks. Movement uses velocity, facing can be chosen separately from a visible click, and digging uses the player break API without ordinary mining time. These are server-controlled players, so the trial does not establish vanilla client parity.
* The crew shared target reservations, found standing positions, routed, pillared up, broke obstructions and rechecked the world after changes. I selected subsets of work, requested access openings, ordered dirt supports and cleanup, restarted jobs and teleported players between plots and out of stuck situations, including into the loft for cleanup. Early runs adjusted the controller during construction. This was an assisted experiment. The scripts reproduce the environment, not the exact movement history.
* Next steps are to build and check buried layers before closing floors, preserve exits and ladder access, keep a route back from every pillar, and test a fresh run with no manual rescues. Track displaced terrain and validate interior routes separately.

## Repeating the experiment

Requires local Docker, Python 3.9+, the existing runtime/hill Paper installation with its accepted EULA and fakeplayer and CommandAPI jars, and the studio gallery. The scripts use the local Java 25 Minecraft server and JDK images. Do not install this controller on a shared server.

Run from the repository root. Use the newly printed homes-XXXXXX directory name for LAB. The prepare step is for a fresh lab only.

```bash
bash lab/homes/setup.sh
LAB=homes-XXXXXX
home_trial() { bash lab/homes/server.sh "$LAB" "$@"; }
home_trial build
home_trial start
bash lab/homes/prepare.sh "$LAB"
```

Run the first project, check periodically and request cleanup when placement settles. Pause writes a synchronized checkpoint. Use resume to continue current orders or start to reload and reconcile a plan. The bare workshop command only reads status.

```bash
home_trial cmd 'tick rate 160' 'workshop start Alder 19'
home_trial cmd 'workshop'
home_trial cmd 'workshop clean'
home_trial cmd 'workshop pause'
python3 lab/homes/check.py "$LAB" Alder
home_trial cmd 'tp NPC_Alder 43.5 180 10.5' 'tp NPC_Willow 52.5 180 10.5' 'workshop start Willow 19'
# Allow time to work before requesting cleanup, then wait again before pausing.
home_trial cmd 'workshop clean'
home_trial cmd 'workshop pause'
python3 lab/homes/check.py "$LAB" Willow
home_trial cmd 'tick rate 20' 'save-all flush'
home_trial stop
python3 lab/homes/report.py "$LAB"
```

The report command overwrites examples/survival-trial.html after independently comparing both scans with the plans. The per-design files in the lab's plugins/Workshop directory store the plan (.json), block data (.scan), unmet targets (.missing), and supplies, successful actions and temporary dirt (.ledger). For supervised repairs, write a JSON array of [x,y,z,operation] rows to Alder.orders or Willow.orders. Coordinates are relative to (0,180,0) or (48,180,0). Operation 0 orders removal, 1 adds temporary dirt and 2 restores a design block. Use workshop tasks for those orders alone or workshop all to overlay them on the plan. Only use removal on inspected disposable sites.
