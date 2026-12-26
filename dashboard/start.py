"""Launch the loopback dashboard from a local Mac terminal and verify readiness."""
from pathlib import Path
import os
import shutil
import signal
import subprocess
import sys
import time
from urllib.request import urlopen

root=Path(__file__).resolve().parents[1]
node=shutil.which('node')
if not node:
    raise SystemExit('Node.js 22.13 or newer is required')
script=root/'dashboard/server.js'
pidfile=root/'runtime/dashboard.pid'
log=root/'runtime/dashboard.log'
log.parent.mkdir(exist_ok=True)
address='http://127.0.0.1:'+os.getenv('MINEIONS_PORT','4317')
if pidfile.exists():
    pid=int(pidfile.read_text())
    command=subprocess.run(['ps','-p',str(pid),'-o','command='],capture_output=True,text=True)
    if command.stdout.strip().endswith(' '+str(script)):
        if '--stop' in sys.argv:
            os.kill(pid,signal.SIGTERM)
            pidfile.unlink()
            sys.exit()
        print('Already running at',address)
        sys.exit()
if '--stop' in sys.argv:
    raise SystemExit('Dashboard is not running.')
with log.open('a') as out:
    process=subprocess.Popen([node,str(script)],cwd=root,stdin=subprocess.DEVNULL,stdout=out,
                             stderr=subprocess.STDOUT,start_new_session=True)
for _ in range(40):
    time.sleep(.2)
    if process.poll() is not None:
        break
    try:
        with urlopen(address,timeout=.5) as page:
            if b'Mineions' in page.read():
                pidfile.write_text(str(process.pid))
                print(address)
                sys.exit()
    except OSError:
        pass
if process.poll() is None:
    process.terminate()
raise SystemExit('Dashboard startup failed. See '+str(log))
