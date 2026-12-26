"""Isolated Paper acceptance test. Never connects to the main server."""
import hashlib
import json
import math
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile
import time
import zipfile

root = Path(__file__).resolve().parents[1]
lab = Path(tempfile.mkdtemp(prefix="pair-", dir=root / "runtime"))
plugins = lab / "plugins"
plugins.mkdir()
secret = secrets.token_hex(18)


def run(*args):
    return subprocess.check_output(args, text=True).strip()


def download(repo, version, name, digest):
    jar = lab / name
    run("gh", "release", "download", version, "-R", repo, "-p", name, "-D", lab)
    if hashlib.sha256(jar.read_bytes()).hexdigest() != digest:
        raise ValueError(name)
    return jar


def prepare():
    for name in ["cache", "libraries", "versions"]:
        shutil.copytree(root / "data" / name, lab / name)
    shutil.copy(root / "data/eula.txt", lab)
    shutil.copy(root / "runtime/paper.jar", lab)
    api = download("CommandAPI/CommandAPI", "12.1.0", "CommandAPI-12.1.0-Paper.jar",
                   "ab48e55fd06264dd239cf015b501936cb50eb6c38d967fbffca6c91a48064049")
    api.rename(plugins / api.name)
    jar = download("CraftAmethyst/fakeplayer-QM", "0.4.4", "fakeplayer-0.4.4.jar",
                   "5ee2fb6192ff147cf77e4b819744977fa5970e6e51c65d576f71d6e1bb1e70bd")
    # Paper 26.4.1 build 90 takes HolderGetter.Provider in both tag factories.
    old = b"net.minecraft.core.HolderLookup$Provider"
    new = b"net.minecraft.core.HolderGetter$Provider"
    changed = 0
    with zipfile.ZipFile(jar) as src, zipfile.ZipFile(plugins / jar.name, "w") as dst:
        config = src.read("config.yml").decode()
        for entry in src.infolist():
            data = src.read(entry)
            if entry.filename.endswith("FoliaPlayerData$Codec.class"):
                changed += data.count(old)
                data = data.replace(old, new)
            dst.writestr(entry, data)
    if changed != 1:
        raise ValueError("unexpected plugin bytecode")
    (plugins / "fakeplayer").mkdir()
    (plugins / "fakeplayer/config.yml").write_text(
        config.replace("player-limit: 1", "player-limit: 2")
        .replace("skin: true", "skin: false").replace("name-prefix: ''", "name-prefix: 'NPC_'"))
    (lab / "server.properties").write_text(
        "online-mode=true\nwhite-list=true\ndifficulty=normal\ngamemode=survival\n"
        "level-type=minecraft:flat\ngenerate-structures=false\nview-distance=3\n"
        "simulation-distance=3\nenable-rcon=true\nrcon.password=" + secret + "\n")


def command(text):
    return run("docker", "exec", container, "rcon-cli", "--password", secret, text)


def wait_for(predicate):
    for _ in range(60):
        if predicate():
            return
        time.sleep(.5)
    raise TimeoutError(f"See {lab}/logs/latest.log")


def test_pair():
    run("docker", "exec", container, "mc-monitor", "status", "-retry-limit", "30",
        "-retry-interval", "2s")
    for name in ["Alder", "Willow"]:
        command("fp spawn " + name)
        wait_for(lambda: "NPC_" + name in command("list"))
    print(command("list"))
    if "Count: 2" not in command("minecraft:execute if entity @a[gamemode=survival]"):
        raise RuntimeError("Expected two Survival players")
    command("minecraft:damage NPC_Alder 5 minecraft:generic")
    if "15.0f" not in command("minecraft:data get entity NPC_Alder Health"):
        raise RuntimeError("Damage did not register")
    pos = command("minecraft:data get entity NPC_Alder Pos").split("[")[-1].rstrip("]")
    coords = [math.floor(float(n.strip().removesuffix("d"))) for n in pos.split(",")]
    dimension = command("minecraft:data get entity NPC_Alder Dimension").split('"')[1]
    if len(coords) != 3 or dimension != "minecraft:overworld":
        raise ValueError("Unexpected location")
    record = dict(name="Alder", dimension=dimension, xyz=coords, observed=time.time())
    (lab / "last-seen.json").write_text(json.dumps(record))
    location = dimension + " " + " ".join(map(str, coords))
    alert = "Willow, help at " + location
    command("minecraft:execute as NPC_Alder run minecraft:say " + alert)
    time.sleep(1)
    command("minecraft:damage NPC_Alder 40 minecraft:generic")
    wait_for(lambda: "NPC_Alder" not in command("list"))
    last = json.loads((lab / "last-seen.json").read_text())
    reply = "Alder last seen at " + last["dimension"] + " " + " ".join(map(str, last["xyz"]))
    command("minecraft:execute as NPC_Willow run minecraft:say " + reply)
    wait_for(lambda: all(line in (lab / "logs/latest.log").read_text()
                         for line in ["[NPC_Alder] " + alert, "[NPC_Willow] " + reply]))
    print(alert, reply, sep="\n")
    command("fp spawn Alder")
    wait_for(lambda: "NPC_Alder" in command("list"))
    print(command("minecraft:data get entity NPC_Alder Health"))


print(lab, flush=True)
prepare()
container = run("docker", "run", "-di", "--network", "none", "--memory", "1550m",
                "--cpus", "1.5", "--user", "1000:1000", "--cap-drop", "ALL",
                "--security-opt", "no-new-privileges", "-v", f"{lab}:/data", "-w", "/data",
                "--entrypoint", "java", "itzg/minecraft-server:java25",
                "-Xmx960M", "-XX:ActiveProcessorCount=2", "-jar", "paper.jar", "--nogui")
try:
    test_pair()
finally:
    run("docker", "stop", "-t", "45", container)
    run("docker", "rm", container)
