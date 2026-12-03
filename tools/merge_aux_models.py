"""1.12.2 port: one block model for a 3x3x2 aux machine (shaft pump, air compressor) from its per-cell models, drawn
around the drive cell (1,1,1) so a single block shows the whole machine (1.12 models reach -16..32)."""
import glob, json, os, re, sys

BASE = os.path.join(os.path.dirname(__file__), '../src/main/resources/assets/mekanismdieselgenerators/models/block')
for name in ('cpump', 'aircomp'):
    out = {'textures': None, 'elements': []}
    for f in sorted(glob.glob(f'{BASE}/{name}/{name}/{name}_*_*_*.json')):
        x, y, z = map(int, re.findall(r'_(\d)_(\d)_(\d)\.json$', f)[0])
        m = json.load(open(f))
        out['textures'] = out['textures'] or m['textures']
        d = ((x - 1) * 16, (y - 1) * 16, (z - 1) * 16)
        for e in m['elements']:
            e = json.loads(json.dumps(e))
            e['from'] = [a + b for a, b in zip(e['from'], d)]
            e['to'] = [a + b for a, b in zip(e['to'], d)]
            if 'rotation' in e: e['rotation']['origin'] = [a + b for a, b in zip(e['rotation']['origin'], d)]
            for face in e['faces'].values(): face.pop('cullface', None)
            out['elements'].append(e)
    lo = min(min(e['from']) for e in out['elements']); hi = max(max(e['to']) for e in out['elements'])
    assert lo >= -16 and hi <= 32, (name, lo, hi)
    json.dump(out, open(f'{BASE}/{name}/{name}/{name}_full.json', 'w'), separators=(',', ':'))
    print(name, len(out['elements']), 'elements', lo, hi)
