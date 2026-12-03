"""1.12.2 port: close the gaps of model parts that float off their machine (pipes, filters, doors, lamps 1-4 px clear
of everything else in the original's multiblock / cabinet models). For each multi-cell model group the elements are
put together in one space, split into touching groups; a group that touches neither the main body nor the floor is
moved (all its elements, in whichever cell files they are) straight toward the nearest element until they touch.
Run: python3 tools/fix_floating_models.py [--dry]
"""
import collections, json, os, re, sys

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'mekanismdieselgenerators', 'models', 'block')
EPS = 0.05


def boxes(path, off):
    with open(path) as f:
        m = json.load(f)
    out = []
    for k, e in enumerate(m.get('elements') or []):
        lo = [min(e['from'][i], e['to'][i]) + off[i] * 16 for i in range(3)]
        hi = [max(e['from'][i], e['to'][i]) + off[i] * 16 for i in range(3)]
        r = e.get('rotation')
        if r and abs(float(r.get('angle', 0))) > 0:
            g = max(hi[i] - lo[i] for i in range(3)) * 0.25
            lo = [lo[i] - g for i in range(3)]
            hi = [hi[i] + g for i in range(3)]
        out.append((lo, hi, path, k))
    return out


def num(v):
    v = round(v, 4)
    return int(v) if v == int(v) else v


def touch(a, b):
    return all(a[0][i] <= b[1][i] + EPS and b[0][i] <= a[1][i] + EPS for i in range(3))


def gapvec(a, b):
    """move a by this to touch b"""
    v = [0.0, 0.0, 0.0]
    for i in range(3):
        if a[0][i] > b[1][i]:
            v[i] = b[1][i] - a[0][i]
        elif b[0][i] > a[1][i]:
            v[i] = b[0][i] - a[1][i]
    return v


def groups():
    for sub, _, fs in os.walk(ROOT):
        g = collections.defaultdict(list)
        for f in fs:
            m = re.match(r'(.+)_(-?\d+)_(-?\d+)_(-?\d+)\.json$', f)
            if m:
                g[m.group(1)].append((os.path.join(sub, f), tuple(int(v) for v in m.groups()[1:])))
        for name, cells in g.items():
            if len(cells) > 1:
                yield os.path.relpath(sub, ROOT) + '/' + name, cells


def main(dry):
    moves = collections.defaultdict(dict)      # path -> element index -> vector
    report = []
    for name, cells in groups():
        B = []
        for p, off in cells:
            B += boxes(p, off)
        n = len(B)
        if n < 2:
            continue
        ymin = min(b[0][1] for b in B)
        parent = list(range(n))

        def find(x):
            while parent[x] != x:
                parent[x] = parent[parent[x]]
                x = parent[x]
            return x
        idx = sorted(range(n), key=lambda i: B[i][0][0])
        for a in range(n):
            i = idx[a]
            for b in range(a + 1, n):
                j = idx[b]
                if B[j][0][0] > B[i][1][0] + EPS:
                    break
                if touch(B[i], B[j]):
                    parent[find(i)] = find(j)
        comp = collections.defaultdict(list)
        for i in range(n):
            comp[find(i)].append(i)
        if len(comp) < 2:
            continue
        big = max(comp.values(), key=len)
        for c in comp.values():
            if c is big or any(B[i][0][1] <= ymin + EPS for i in c):
                continue
            others = [j for cc in comp.values() if cc is not c for j in cc]
            lo = [min(B[i][0][k] for i in c) for k in range(3)]
            hi = [max(B[i][1][k] for i in c) for k in range(3)]
            ext = [hi[k] - lo[k] for k in range(3)]
            # the part's thin axis (it sits on something along it); a tie goes to the axis where it lies on a cell face
            thin = [k for k in range(3) if ext[k] <= min(ext) + 0.5]
            ax = min(thin, key=lambda k: (0 if lo[k] % 16 < EPS or hi[k] % 16 < EPS else 1, ext[k]))
            best = None
            for j in others:
                if not all(B[j][0][k] <= hi[k] + EPS and lo[k] <= B[j][1][k] + EPS for k in range(3) if k != ax):
                    continue
                d = B[j][0][ax] - hi[ax] if B[j][0][ax] > hi[ax] else B[j][1][ax] - lo[ax] if B[j][1][ax] < lo[ax] else 0
                if best is None or abs(d) < abs(best[0]):
                    best = (d, [d if k == ax else 0.0 for k in range(3)])
            if best is None or abs(best[0]) > 6 or best[0] == 0:
                continue      # nothing behind it along its thin axis / too far: not a part that slipped off
            names = collections.Counter(json.load(open(B[c[0]][2]))['elements'][B[c[0]][3]].get('name', '?') for _ in [0])
            report.append((name, len(c), round(abs(best[0]), 2), [round(x, 2) for x in best[1]], B[c[0]][2].split('/')[-1], list(names)[0]))
            for i in c:
                moves[B[i][2]][B[i][3]] = best[1]
    for r in report:
        print(*r)
    print(len(report), 'floating parts,', len(moves), 'files')
    if dry:
        return
    for path, el in moves.items():
        with open(path) as f:
            m = json.load(f)
        for k, v in el.items():
            e = m['elements'][k]
            e['from'] = [num(e['from'][i] + v[i]) for i in range(3)]
            e['to'] = [num(e['to'][i] + v[i]) for i in range(3)]
            if e.get('rotation') and 'origin' in e['rotation']:
                e['rotation']['origin'] = [num(e['rotation']['origin'][i] + v[i]) for i in range(3)]
        with open(path, 'w') as f:
            json.dump(m, f, separators=(',', ':'))


if __name__ == '__main__':
    main('--dry' in sys.argv)
