"""Three independent proposals for one commission. Preserve every author's original."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import tempfile

from team import HERE, ROOT, ask, render, surveyed_brief

AUTHORS = ['Alder', 'Willow', 'Willow']
LENSES = ['Begin with structure and a memorable skyline.', 'Begin with the gardens and a welcoming sequence of rooms.', 'Explore a bold unconventional alternative with a striking asymmetrical footprint.']
COMMISSION = """Design a beautiful two-story woodland home for Alder and Willow with two distinct bedrooms, proper kitchen, dining area, fireplace, storage cellar, workshop, balcony, gardens and an interesting roofline. Make it somewhere you would genuinely want to live. Choose the architecture yourself."""
CRITERIA = {'composition':20, 'interior':20, 'roof':15, 'detailing':15, 'function':10, 'terrain':10, 'materials':10}


def draft(folder, i):
    d = folder/str(i)
    d.mkdir(exist_ok=True)
    name = AUTHORS[i]
    prompt = '\n'.join([(folder/'brief.txt').read_text(), LENSES[i], (folder/'lessons.txt').read_text(),
        (HERE/'brief.txt').read_text(), """Use the following vertical convention so the reviewers can inspect both floors. Ground floor blocks y=0, upper floor blocks y=5. Cellar floor is the existing stone at -3. Explicitly clear y=-2,-1 for cellar and provide access. Connect floors with usable stair runs or supported ladders. Allow 2 clear blocks over every step. Include the intervening partition and doors between bedrooms. Use any wool colors for carpets and beds. Include a short "plan" string in the metadata with actual room locations, stair or ladder positions and entry, plus "bounds":[minX,minZ,maxX,maxZ] for the building excluding landscape. Output a complete, efficient generator. Use the metadata line then fenced js as requested. You have no other proposals to copy."""])
    raw = ask(d, name, 'original', prompt)
    source, report = render(d, 'draft', name, raw)
    print(i, name, report['count'], report['issues'][:4], flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group()
    source.add_argument('--resume',type=Path)
    source.add_argument('--survey',type=Path)
    parser.add_argument('--brief')
    args = parser.parse_args()
    if args.resume:
        folder = args.resume.resolve()
    else:
        (ROOT/'runtime').mkdir(exist_ok=True)
        folder = Path(tempfile.mkdtemp(dir=ROOT/'runtime',prefix='competition-'))
        brief = args.brief or ('Design an early Survival home for two.' if args.survey else COMMISSION)
        (folder/'brief.txt').write_text(surveyed_brief(brief, args.survey))
        (folder/'lessons.txt').write_text((HERE/'lessons.txt').read_text())
    print(folder,flush=True)
    with ThreadPoolExecutor(3) as pool:
        list(pool.map(lambda i:draft(folder,i),range(3)))
