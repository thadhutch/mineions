"""Save a world-only ZIP from a stopped lab and check the project chunks."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import json, re, subprocess, sys

lab = sys.argv[1]
assert re.fullmatch("homes-[A-Za-z0-9]{6}",lab)
base = Path(__file__).resolve().parents[2]/"runtime"/lab
assert (base/"workshop.lab").exists() and not base.is_symlink()
containers = subprocess.check_output(["docker","ps","--format","{{.Names}}"],text=True)
assert "mineions-"+lab not in containers.splitlines(), "Stop the server before packaging"
world = base/"world"
out = base/"Alder-and-Willow.zip"
with ZipFile(out,"w",ZIP_DEFLATED) as archive:
    for path in world.rglob("*"):
        rel = path.relative_to(world)
        if path.is_file() and not path.is_symlink() and rel.parts[0] != "players" and path.name not in {"session.lock","level.dat_old","paper-world.yml"}:
            archive.write(path,Path("Alder and Willow")/rel)
with ZipFile(out) as archive:
    assert archive.testzip() is None and "Alder and Willow/level.dat" in archive.namelist()
    plots = [("Alder",0)] if (base/"plugins/Workshop/studio.html").exists() else [("Alder",0),("Willow",48)]
    for name, origin in plots:
        plan = json.loads((base/"plugins/Workshop"/(name+".json")).read_text())
        for x,z in {((b["x"]+origin)//16,b["z"]//16) for b in plan}:
            region = archive.read(f"Alder and Willow/dimensions/minecraft/overworld/region/r.{x//32}.{z//32}.mca")
            assert region[4*((x%32)+32*(z%32))+3]
print(out)
