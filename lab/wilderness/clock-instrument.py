"""Apply only to copies compiled for the isolated Opus survival runner."""
from pathlib import Path
import sys

src = Path(sys.argv[1]).resolve()
if src.name != 'src' or not (src.parent / 'workshop.lab').is_file():
    raise SystemExit('Expected a disposable housing lab')
for name in ('Crew', 'Defense', 'FieldNotes', 'Footpaths', 'Mineions', 'NightShift',
             'Perception', 'SpatialMemory', 'Trail', 'Work'):
    path = src / (name + '.java')
    source = path.read_text().replace('System.currentTimeMillis()', 'TrialClock.millis()')
    source = source.replace('System::currentTimeMillis', 'TrialClock::millis')
    source = source.replace('System.nanoTime()/1_000_000L', 'TrialClock.millis()')
    if name == 'Mineions':
        source = source.replace('    private void pulse() {',
            '    void startTrialClock(){TrialClock.start(this,()->!waiting.isEmpty());}\n    private void pulse() {')
    path.write_text(source)
path = src / 'FarmTrial.java'
source = path.read_text().replace('if(tick==0&&auto)command("mineions mine");',
    'if(tick==0&&auto){plugin.startTrialClock();command("mineions mine");}')
source = source.replace('data.put("stopReason",', 'TrialClock.finish(data);data.put("stopReason",')
if 'plugin.startTrialClock()' not in source or 'TrialClock.finish(data)' not in source:
    raise SystemExit("FarmTrial entry points changed")
path.write_text(source)

# New wall-clock cooldowns should never silently change a benchmark.
for path in src.glob("*.java"):
    if path.stem in ("TrialClock", "Telemetry"):
        continue
    source = path.read_text()
    if any(token in source for token in ("System.currentTimeMillis", "System::currentTimeMillis",
                                         "System.nanoTime", "System::nanoTime", "Instant.now(")):
        raise SystemExit(f"Unscaled gameplay timer in {path.name}")
