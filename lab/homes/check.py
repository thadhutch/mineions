"""Inspect an offline Workshop checkpoint. No server or command access."""
from pathlib import Path
import collections,sys,json
root=Path(__file__).resolve().parents[2]/'runtime'/sys.argv[1]/'plugins/Workshop'
job=sys.argv[2]
plan=json.loads((root/(job+'.json')).read_text())
missing=json.loads((root/(job+'.missing')).read_text())
print('Matched',len(plan)-len(missing),'of',len(plan))
for y in sorted(set(row[1] for row in missing)):
    print(y,dict(collections.Counter(c[3] for c in missing if c[1]==y)))
print('Mismatches', [c for c in missing if c[4]!='minecraft:air' and 'grass_block' not in c[4]][:12])
print('Temporary blocks',len(json.loads((root/(job+'.ledger')).read_text())['temporary']))
