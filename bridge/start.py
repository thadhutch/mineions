"""Launch the owner-only Claude Code worker in this macOS login session."""
import os
from pathlib import Path
import shutil
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
queue = root / 'data/plugins/Mineions/queue'
queue.mkdir(parents=True, exist_ok=True)
log = root / 'runtime/brain.log'
claude = shutil.which('claude')
if not claude:
    sys.exit('Install and sign in to Claude Code first.')
path = str(Path(claude).parent) + ':/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin'
label = 'local.mineions.brain'
if subprocess.run(['launchctl','list',label],capture_output=True).returncode == 0:
    sys.exit('Already loaded. Stop with launchctl remove '+label)
subprocess.run(['launchctl','submit','-l',label,'-o',str(log),'-e',str(log),'--',
                '/usr/bin/env','PATH='+path,sys.executable,str(root/'bridge/brain.py'),str(queue)],check=True)
