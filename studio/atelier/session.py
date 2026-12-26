"""Generate independent drafts, get each author's visual critique, then publish locally."""
from concurrent.futures import ThreadPoolExecutor
import argparse
import json
from pathlib import Path
import subprocess
import tempfile

from agents import HERE, ROOT, NAMES, turn


def design(name, folder):
    directory = folder/name.lower()
    for stage in ['draft','review']:
        turn(name, folder, review=stage=='review')
        command=['node', HERE/'evaluate.js', directory, stage]
        for attempt in range(3):
            report=directory/(stage+'.report.json')
            report.unlink(missing_ok=True)
            proc=subprocess.run(command)
            if not report.exists():
                proc.check_returncode()
            issues=json.loads(report.read_text())['issues']
            if stage!='review' or not issues or attempt==2:
                proc.check_returncode()
                if stage=='review' and issues:
                    print(name,'still has warnings',issues)
                break
            turn(name,folder,repair=json.dumps(issues))


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--output',type=Path,help='New directory for this run. Defaults to a fresh runtime directory.')
    args = cli.parse_args()
    if args.output:
        folder=args.output.resolve()
        folder.mkdir(parents=True,exist_ok=False)
    else:
        runtime=ROOT/'runtime'
        runtime.mkdir(exist_ok=True)
        folder=Path(tempfile.mkdtemp(prefix='atelier-',dir=runtime))
    print('Saving this design session in',folder,flush=True)
    with ThreadPoolExecutor(2) as pool:
        jobs=[pool.submit(design,name,folder) for name in NAMES]
        for job in jobs:
            job.result()
    subprocess.run(['node',HERE/'publish.js',folder,folder/'gallery.html'],check=True)
    print('Open',folder/'gallery.html')


if __name__=='__main__':
    main()
