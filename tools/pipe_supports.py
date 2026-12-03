"""1.12.2 port: support posts for the generated sites' fluid lines that nothing holds up.

The original templates run many horizontal pipe lines through the air with nothing under, beside or over them (they
look like they float). For every straight run, each stretch of 2+ such cells gets a slim steel post
(mekanismdieselgenerators:pipe_support) down to the first full block / deck / beam below it, at
most 16 blocks tall, every 4 cells. Output: data/mekanismdieselgenerators/structure/<kind>_supports.json, a list of
[x, yTop, yBottom, z] in site-local coordinates (Sites.supports places them where the world is still air), and
data/mekanismdieselgenerators/hill_plant/supports.json, {pad group: [[x, yTop, yBottom, z], ...]} in the plant's
design coordinates (y over the pad; HillPlantPiece.supports).
Run: python3 tools/pipe_supports.py   (needs nbtlib)
"""
import glob, json, os, re
import nbtlib

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'data', 'mekanismdieselgenerators', 'structure')
T = 40
KINDS = {'refinery_site': 17, 'offshore_platform': 0, 'offshore_platform_red': 0}
AXIS = {'x': (1, 0, 0), 'z': (0, 0, 1)}
SIDES = {'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0), 'up': (0, 1, 0), 'down': (0, -1, 0)}
THIN = ('slab', 'stairs', 'trapdoor', 'pane', 'bars', 'rail', 'torch', 'lantern', 'light', 'lamp', 'button', 'lever', 'sign',
        'ladder', 'fence', 'wall', 'carpet', 'railing', 'chain', 'catwalk', 'window', 'door', 'glass', 'flower', 'grass', 'leaves', 'track')


def load(kind, under):
    w = {}
    for p in glob.glob(os.path.join(ROOT, kind + '_*.nbt')):
        m = re.search(r'_(\d+)_(\d+)_(\d+)\.nbt$', p)
        if not m:
            continue
        i, j, k = map(int, m.groups())
        n = nbtlib.load(p)
        pal = [(str(e['Name']), {str(a): str(b) for a, b in e.get('Properties', {}).items()}) for e in n['palette']]
        for b in n['blocks']:
            x, y, z = (int(v) for v in b['pos'])
            w[(i * T + x, j * T + y - under, k * T + z)] = pal[int(b['state'])]
    return w


def is_air(b, y):
    if b is None:
        return y > 0           # outside the template: air above the ground line, the site's ground below
    return b[0].endswith((':air', ':structure_void', ':cave_air'))


def is_line(b):
    return b is not None and b[0].endswith(('_fluid_pipe', 'item_tube')) or b is not None and 'power_cable' in b[0]


def full(b, y):
    if b is None:
        return y <= 0
    if is_air(b, y) or is_line(b):
        return False
    n = b[0].split(':')[1]
    return not any(t in n for t in THIN) and 'water' not in n and 'lava' not in n


def arm(b, d):
    return b[1].get(d, 'none') not in ('none', 'false')


def supports(w):
    pipes = {p: b for p, b in w.items() if b[0].endswith('_fluid_pipe')}

    def held(p):
        x, y, z = p
        b = pipes[p]
        if any(v == 'port' for v in b[1].values()):
            return True
        below = w.get((x, y - 1, z))
        if not is_air(below, y - 1):
            return True        # on a block / on another line
        for d in ('north', 'south', 'west', 'east', 'up'):
            if arm(b, d):
                continue
            dx, dy, dz = SIDES[d]
            if full(w.get((x + dx, y + dy, z + dz)), y + dy):
                return True
        return False

    out, seen = [], set()
    for p, b in sorted(pipes.items()):
        c = b[1].get('core')
        if c not in AXIS or p in seen or arm(b, 'up') or arm(b, 'down'):
            continue
        ax = AXIS[c]
        # walk back to the run's first cell, then forward over the whole straight run
        q = p
        while True:
            r = (q[0] - ax[0], q[1], q[2] - ax[2])
            if r in pipes and pipes[r][1].get('core') == c and arm(pipes[q], 'west' if c == 'x' else 'north'):
                q = r
            else:
                break
        run = [q]
        while True:
            r = (run[-1][0] + ax[0], run[-1][1], run[-1][2] + ax[2])
            if r in pipes and pipes[r][1].get('core') == c and arm(pipes[run[-1]], 'east' if c == 'x' else 'south'):
                run.append(r)
            else:
                break
        seen.update(run)
        stretch = []
        for cell in run + [None]:
            if cell is not None and not held(cell):
                stretch.append(cell)
                continue
            if len(stretch) >= 2:
                picks = [stretch[len(stretch) // 2]] if len(stretch) <= 5 else stretch[2::4]
                for pick in picks:
                    post = column(w, pick)
                    if post is None:      # try a neighbour of the pick in the stretch
                        for alt in stretch:
                            if abs(alt[0] - pick[0]) + abs(alt[2] - pick[2]) == 1 and (post := column(w, alt)):
                                break
                    if post:
                        out.append(post)
            stretch = []
    return out


FOOTING = ('slab', 'stairs', 'trapdoor', 'catwalk', 'fence', 'wall', 'carpet', 'bars', 'support', 'girder')


def footing(b, y):
    """a post may stand on a full block, a deck / grating / slab / beam, or a lower line of a rack tier"""
    if full(b, y) or b is not None and b[0].endswith('_fluid_pipe'):
        return True
    return b is not None and not is_line(b) and any(t in b[0].split(':')[1] for t in FOOTING) and 'railing' not in b[0]


def column(w, p):
    x, y, z = p
    for yy in range(y - 1, y - 17, -1):
        b = w.get((x, yy, z))
        if is_air(b, yy):
            continue
        if footing(b, yy) and yy < y - 1:
            return [x, y - 1, yy + 1, z]
        return None
    return None


def hill_plant():
    with open(os.path.join(ROOT, '..', 'hill_plant', 'plant.json')) as f:
        d = json.load(f)
    pal = []
    for raw in d['palette']:
        name, props = raw, {}
        if '[' in raw:
            name = raw[:raw.index('[')]
            props = dict(kv.split('=', 1) for kv in raw[raw.index('[') + 1:-1].split(','))
        pal.append((name, props))
    out = {}
    for g, b in d['groups'].items():
        w = {(b[i], b[i + 1], b[i + 2]): pal[b[i + 3]] for i in range(0, len(b) - 3, 4)}
        out[g] = supports(w)
    return out


if __name__ == '__main__':
    for kind, under in KINDS.items():
        posts = supports(load(kind, under))
        with open(os.path.join(ROOT, kind + '_supports.json'), 'w') as f:
            json.dump(posts, f, separators=(',', ':'))
        print(kind, len(posts), 'posts,', sum(p[1] - p[2] + 1 for p in posts), 'blocks')
    hp = hill_plant()
    with open(os.path.join(ROOT, '..', 'hill_plant', 'supports.json'), 'w') as f:
        json.dump(hp, f, separators=(',', ':'))
    print('hill_plant', {g: len(v) for g, v in hp.items()}, 'posts')
