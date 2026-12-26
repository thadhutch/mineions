# Hands-off Survival test

This lab tests whether two Survival players can execute their archived designs under one construction controller. The Opus profiles designed the houses earlier. The controller uses their saved plans and the in-world block state. Neither profile generates model calls during building.

Use the same prerequisites as TRIAL.md plus the repository’s Node dependencies (prismarine-nbt for reading saved chunks) and run from the repository root. Keep the generated lab name. The preparation script only works on a fresh isolated lab. Check that both players are present before starting.

```bash
bash lab/homes/setup.sh
LAB=homes-XXXXXX
home_trial() { bash lab/homes/server.sh "$LAB" "$@"; }
home_trial build
home_trial start
bash lab/homes/prepare.sh "$LAB"
home_trial cmd 'list'
home_trial cmd 'setworldspawn 24 180 10 115 0' 'gamerule minecraft:respawn_radius 0' 'tick rate 500' 'workshop trial'
```

After launch, use only the read-only status command and log. Workshop blocks manual orders during a trial. The private server console still has normal administrative privileges. Intervening or reloading invalidates a hands-off run.

```bash
home_trial cmd 'workshop'
cat "runtime/$LAB/plugins/Workshop/trial.log"
```

The crew excavates below the floor, places footings, lays floors and builds low walls before tackling the roof. It seeds end supports for horizontal logs, uses dirt pillars for reach, defers doors, fencing and vegetation, and removes temporary supports. Workers clear supports from the top and check their landing before descending. They can build a pillar to an exposed roof edge and step onto it to approach the ridge. Workers temporarily avoid failed routes and can break their own work to escape. The first project ends with a walk to two clear lanes beyond the footprint, then an eastbound crossing to the second plot. No teleport or automatic completion by block edits is part of the controller.

Each phase can end after progress stalls. The controller runs up to three repair and cleanup passes before leaving a build. DONE means the schedule finished. Check both scans for actual completion. A safety stop, stalled transfer, missing actor or incomplete checkpoint is a failed trial. The script below checks the original plans against the saved scans and requires a completed run with contributions from both actors on each plot.

```bash
python3 lab/homes/verify.py "$LAB"
python3 lab/homes/report.py "$LAB"
home_trial cmd 'tick rate 20' 'save-all flush'
home_trial stop
node lab/homes/check-save.cjs "$LAB"
python3 lab/homes/archive.py "$LAB"
```

Tools and materials are supplied directly to the active slot. The controller uses server velocity, ray checks, player item interactions, separately chosen facing and accelerated block breaking. Conditions are Peaceful, fixed daylight and disabled random ticks on a raised platform with an exposed edge. Matches check requested blocks and explicit states except transient lighting. Extra blocks, access and functionality require separate review. The trial measures construction with supplies and a known plan, excluding resource gathering and live-world integration.

## Trial history

Runs were independent, using different revisions. Each started with an empty platform. Scores from different worlds must stay separate. The assisted baseline used a different workflow.

1. The crew stalled on transfer after a teammate removed the lower section of an occupied dirt pillar. The run stopped at the safety timeout. The next controller protected occupied columns and checked landings.
2. The crew completed the schedule in one uninterrupted run. The lodge matched 1,454 of 1,533 positions and the Hollow matched 1,341 of 1,412. No dirt supports remained on the first site and four remained on the second. High tower and roof details were difficult to reach from the ground.
3. With a new step from vertical pillars onto the roof, the lodge matched 1,510 positions but retained 48 supports. The Docker host ran out of memory while a second lab was starting. This interrupted the second build. Exclude this run. The launch script now checks for other running housing labs.
4. The revised cleanup reached tall columns using adjacent pillars. The lodge matched 1,484 positions with one temporary block left. Both workers became trapped on the upper landing in the Hollow, matching only 952 positions with 44 temporary blocks left. This shows why reaching the end of the schedule is insufficient evidence of completion.
5. The navigator computes confined upper landings around planned ladders using a horizontal flood fill before walls go up. It avoids these landings and both workers observe the cooldown after a worker removes an obstruction.

The fifth run finished both sites. The lodge matched 1,420 positions with two supports left. The Hollow matched 1,310 with 15 supports left. The tower did not trap both players again, and the roofs have fewer missing pieces, but the overall match count decreased versus run two. The code in this directory corresponds to run five. Conditions and scheduling varied across revisions. This sample does not estimate a success rate.

The best combined score was run two at 2,795 of 2,945. Run five matched 2,730. On each of runs two, four and five, the original gallery and saved scans passed verify.py, and the offline chunk reader checked 56,350 positions including air. No result reached 100%. No runtime plugin was deployed.
