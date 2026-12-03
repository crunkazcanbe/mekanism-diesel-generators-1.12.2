#!/usr/bin/env python3
"""
1.21.1 (upstream 1.5.0; 1.20.1 for 1.4.1) -> 1.12.2 resource converter for the Mekanism Diesel Generators port.
(Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78, Apache-2.0.)

Reads the extracted original resources (~/mc-mods/research/mdg-src/resources) and writes 1.12 resources into
src/main/resources:
  - models: copied, minus 1.20-only keys (neoforge_data, render_type, loader-free already)
  - textures: copied; 1024^2 sheets scaled to 512^2 (atlas budget in a ~900-mod pack)
  - blockstates: model paths "modid:block/x" -> "modid:x" (1.12 resolves variants under models/block), "" -> "normal"
  - sounds.json + oggs: copied (attenuation_distance dropped; 1.12 ignores it)
  - lang: en_us.json / fr_fr.json -> .lang, block./item. keys -> tile.X.name / item.X.name
  - recipes: assets/<modid>/recipes, tags -> forge:ore_dict, category/show_notification dropped,
    recipes gated on create/guideme dropped
  - machine + fuel_machine layout JSON: copied to the same classpath paths (MachineData loads them with Gson)
Then run tools/fix_recipes_112.py (1.20-only items -> 1.12 twins). NOTE: this script wipes assets/: re-add textures/blocks/fluid_* (own grey fluid textures).
Skips: advancements, loot tables, ponder, GuideME guides, structures, tags (become oredict / config in code).
"""
import json, os, re, shutil, sys
from pathlib import Path

SRC = Path.home() / 'mc-mods/research/mdg-1.5.0/jar'   # extracted upstream 1.5.0 jar (was mdg-src/resources for 1.4.1)
DST = Path(__file__).resolve().parent.parent / 'src/main/resources'
MOD = 'mekanismdieselgenerators'
A_SRC, A_DST = SRC / 'assets' / MOD, DST / 'assets' / MOD

stats = {}
def bump(k, n=1): stats[k] = stats.get(k, 0) + n

def clean_model(o):
    if isinstance(o, dict):
        o.pop('neoforge_data', None)
        o.pop('render_type', None)
        o.pop('loader', None)
        return {k: clean_model(v) for k, v in o.items()}
    if isinstance(o, list):
        return [clean_model(v) for v in o]
    return o

def fix_model_ref(m):
    # blockstate variant model: "modid:block/x" -> "modid:x"; "minecraft:block/x" -> "minecraft:x"
    m = re.sub(r'^([a-z0-9_]+):block/', r'\1:', m)
    if ':' not in m and m.startswith('block/'):
        m = m[len('block/'):]
    return m

def convert_blockstate(o, name=''):
    if 'variants' in o:
        out = {}
        for k, v in o['variants'].items():
            key = 'normal' if k == '' else k
            if 'skin=' in key and name.startswith('motor'):   # 1.12.2 port: multiblock motor skins not ported, the default (skin 0) only
                parts = key.split(',')
                if 'skin=0' not in parts: continue
                key = ','.join(x for x in parts if x != 'skin=0')
            vs = v if isinstance(v, list) else [v]
            nv = []
            for e in vs:
                e = dict(e)
                if 'model' in e: e['model'] = fix_model_ref(e['model'])
                nv.append(e)
            out[key] = nv if isinstance(v, list) else nv[0]
        return {'variants': out}
    if 'multipart' in o:
        parts = []
        for p in o['multipart']:
            p = dict(p)
            ap = p.get('apply')
            aps = ap if isinstance(ap, list) else [ap]
            for e in aps:
                if 'model' in e: e['model'] = fix_model_ref(e['model'])
            parts.append(p)
        return {'multipart': parts}
    return o

TAG_ORE = {
    f'{MOD}:steel': 'ingotSteel', 'forge:ingots/steel': 'ingotSteel', 'forge:ingots/copper': 'ingotCopper',
    'forge:ingots/iron': 'ingotIron', 'forge:ingots/gold': 'ingotGold', 'forge:ingots/tin': 'ingotTin',
    'forge:ingots/bronze': 'ingotBronze', 'forge:ingots/osmium': 'ingotOsmium',
    'forge:circuits/basic': 'circuitBasic', 'forge:circuits/advanced': 'circuitAdvanced', 'forge:circuits/elite': 'circuitElite',
    'forge:circuits/ultimate': 'circuitUltimate',
    'forge:dusts/redstone': 'dustRedstone', 'forge:dusts/glowstone': 'dustGlowstone', 'minecraft:wool': 'wool',
    'minecraft:planks': 'plankWood', 'minecraft:logs': 'logWood', 'forge:glass': 'blockGlass', 'forge:glass_panes': 'paneGlass',
    'forge:stone': 'stone', 'forge:cobblestone': 'cobblestone', 'forge:rods/wooden': 'stickWood', 'forge:slimeballs': 'slimeball',
    'forge:storage_blocks/iron': 'blockIron', 'forge:storage_blocks/steel': 'blockSteel', 'forge:plates/steel': 'plateSteel',
    'forge:nuggets/iron': 'nuggetIron', 'forge:gems/diamond': 'gemDiamond', 'forge:leather': 'leather',
    f'{MOD}:fuel_tank_core': 'mdgFuelTankCore',
}
ITEM_REMAP = {  # 1.20 item ids with no 1.12 twin
    'minecraft:iron_bars': ('minecraft:iron_bars', 0),
}

def convert_ingredient(i):
    if isinstance(i, list):
        return [convert_ingredient(x) for x in i]
    if 'tag' in i:
        t = i['tag']
        if t.startswith('c:'): t = 'forge:' + t[2:]
        m = re.match(r'forge:dyes/([a-z_]+)$', t)
        if m: return {'type': 'forge:ore_dict', 'ore': 'dye' + ''.join(w.capitalize() for w in m.group(1).split('_'))}
        if t == 'forge:ingots/andesite_alloy': return {'item': 'create:andesite_alloy'}
        if t == 'forge:buckets/empty': return {'item': 'minecraft:bucket'}
        if t == 'forge:glass_blocks': return {'type': 'forge:ore_dict', 'ore': 'blockGlass'}
        if t == 'forge:stones': return {'type': 'forge:ore_dict', 'ore': 'stone'}
        if t == 'minecraft:coals':
            return {'item': 'minecraft:coal', 'data': 32767}
        if t == 'forge:fuels/bio':
            return {'item': 'mekanism:biofuel'}
        ore = TAG_ORE.get(t)
        if ore is None:
            # forge:ingots/x -> ingotX etc.
            m = re.match(r'forge:(ingots|nuggets|dusts|plates|gears|rods|storage_blocks|gems)/([a-z_]+)$', t)
            pre = {'ingots': 'ingot', 'nuggets': 'nugget', 'dusts': 'dust', 'plates': 'plate', 'gears': 'gear',
                   'rods': 'stick', 'storage_blocks': 'block', 'gems': 'gem'}
            if m:
                ore = pre[m.group(1)] + ''.join(w.capitalize() for w in m.group(2).split('_'))
            else:
                bump('unknown_tag'); print('  ? tag', t, file=sys.stderr)
                ore = 'mdgUnknown_' + re.sub(r'[^a-zA-Z0-9]', '_', t)
        return {'type': 'forge:ore_dict', 'ore': ore}
    if 'item' in i:
        o = {'item': i['item']}
        if 'count' in i: o['count'] = i['count']
        return o
    return i

def convert_recipe(o):
    if 'neoforge:conditions' in o: o['conditions'] = o.pop('neoforge:conditions')
    if isinstance(o.get('result'), dict) and 'id' in o['result']: o['result']['item'] = o['result'].pop('id')
    for c in o.get('conditions', []):
        if c.get('type') == 'neoforge:mod_loaded': c['type'] = 'forge:mod_loaded'
        if c.get('type') == 'forge:mod_loaded' and c.get('modid') in ('guideme', 'emi', 'ponder'):
            return None     # create recipes stay: our optional Create integration (1.12 forge:mod_loaded condition)
    t = o.get('type')
    r = {}
    if o.get('conditions'):
        r['conditions'] = [c for c in o['conditions'] if c.get('type') == 'forge:mod_loaded']
    def res(x):
        out = {'item': x['item']}
        if x.get('count', 1) != 1: out['count'] = x['count']
        return out
    if t == 'minecraft:crafting_shaped':
        r['type'] = 'forge:ore_shaped'
        r['pattern'] = o['pattern']
        r['key'] = {k: convert_ingredient(v) for k, v in o['key'].items()}
        r['result'] = res(o['result'])
        return r
    if t == 'minecraft:crafting_shapeless':
        r['type'] = 'forge:ore_shapeless'
        r['ingredients'] = [convert_ingredient(v) for v in o['ingredients']]
        r['result'] = res(o['result'])
        return r
    bump('skip_recipe_type'); print('  ? recipe type', t, file=sys.stderr)
    return None

def lang_key(k):
    m = re.match(rf'^block\.{MOD}\.(.+)$', k)
    if m: return f'tile.{MOD}.{m.group(1)}.name'
    m = re.match(rf'^item\.{MOD}\.(.+)$', k)
    if m: return f'item.{MOD}.{m.group(1)}.name'
    m = re.match(rf'^fluid(_type)?\.{MOD}\.(.+)$', k)
    if m: return f'fluid.{MOD}.{m.group(2)}'
    return k

# results the 1.12.2 port does not register (yet): their recipes would only log errors
UNPORTED = {'guide', 'tank_valve', 'tank_controller', 'petrol_v6_engine', 'petrol_i4t_engine', 'petrol_i4_engine', 'mechanic_workbench',
            'jerrycan', 'item_filter', 'item_blower', 'fuel_dispenser', 'control_desk', 'shaft_coupling', 'shaft_pump',
            'inline_pump', 'end_suction_pump'}

def main():
    keep = A_DST / 'textures' / 'blocks'
    stash = Path('/tmp/mdg_keep_blocks')
    if stash.exists(): shutil.rmtree(stash)
    if keep.exists(): shutil.copytree(keep, stash)
    if DST.joinpath('assets').exists():
        shutil.rmtree(DST / 'assets')
    # models
    for p in (A_SRC / 'models').rglob('*.json'):
        o = clean_model(json.load(open(p)))
        q = A_DST / 'models' / p.relative_to(A_SRC / 'models')
        q.parent.mkdir(parents=True, exist_ok=True)
        json.dump(o, open(q, 'w'), separators=(',', ':'))
        bump('models')
    # textures
    from PIL import Image
    for p in (A_SRC / 'textures').rglob('*'):
        if p.is_dir(): continue
        q = A_DST / 'textures' / p.relative_to(A_SRC / 'textures')
        q.parent.mkdir(parents=True, exist_ok=True)
        if p.suffix == '.png':
            im = Image.open(p)
            if im.size[0] > 512 and not p.with_suffix('.png.mcmeta').exists():
                im = im.resize((512, im.size[1] * 512 // im.size[0]), Image.LANCZOS)
                bump('textures_downscaled')
            im.save(q)
        else:
            shutil.copy(p, q)
        bump('textures')
    # blockstates
    for p in (A_SRC / 'blockstates').glob('*.json'):
        o = convert_blockstate(json.load(open(p)), p.name)
        q = A_DST / 'blockstates' / p.name
        q.parent.mkdir(parents=True, exist_ok=True)
        json.dump(o, open(q, 'w'), separators=(',', ':'))
        bump('blockstates')
    # sounds
    sj = json.load(open(A_SRC / 'sounds.json'))
    for ev in sj.values():
        for s in ev.get('sounds', []):
            if isinstance(s, dict): s.pop('attenuation_distance', None)
    json.dump(sj, open(A_DST / 'sounds.json', 'w'), indent=1)
    shutil.copytree(A_SRC / 'sounds', A_DST / 'sounds')
    bump('sound_files', sum(1 for _ in (A_DST / 'sounds').rglob('*.ogg')))
    # lang
    (A_DST / 'lang').mkdir(parents=True, exist_ok=True)
    for p in (A_SRC / 'lang').glob('*.json'):
        d = json.load(open(p))
        lines = [f'{lang_key(k)}={str(v).replace(chr(10), "\\n")}' for k, v in d.items()]
        name = p.stem.split('_')[0] + '_' + p.stem.split('_')[1].upper()
        open(A_DST / 'lang' / (name + '.lang'), 'w').write('\n'.join(lines) + '\n')
        bump('lang_keys', len(lines))
    # recipes
    (A_DST / 'recipes').mkdir(parents=True, exist_ok=True)
    rdir = SRC / 'data' / MOD / ('recipe' if (SRC / 'data' / MOD / 'recipe').exists() else 'recipes')
    for p in rdir.rglob('*.json'):
        if re.match(r'(ingot|nugget|raw|block)_(raw_)?(tin|aluminum|platinum)', p.stem) or p.stem in UNPORTED:
            bump('recipes_skipped_ores'); continue      # no ores of our own on 1.12: the pack has tin/aluminium/platinum
        r = convert_recipe(json.load(open(p)))
        if r is None:
            bump('recipes_dropped'); continue
        json.dump(r, open(A_DST / 'recipes' / p.name, 'w'), indent=1)
        bump('recipes')
    # machine layouts (classpath JSON)
    for sub in ('machines', 'fuel_machines'):
        s = SRC / 'data' / MOD / sub
        if s.exists():
            d = DST / 'data' / MOD / sub
            if d.exists(): shutil.rmtree(d)
            shutil.copytree(s, d)
            bump(sub, sum(1 for _ in d.glob('*.json')))
    # every data dir the code reads from the classpath (layouts, refinery/offshore data, HV + structure templates)
    for sub in ('refinery', 'offshore', 'hv_templates', 'structure', 'hill_plant', 'mdg_engines'):
        s_ = SRC / 'data' / MOD / sub
        if s_.exists():
            d = DST / 'data' / MOD / sub
            if d.exists(): shutil.rmtree(d)
            shutil.copytree(s_, d)
            bump(sub, sum(1 for _ in d.rglob('*') if _.is_file()))
    if stash.exists(): shutil.copytree(stash, keep, dirs_exist_ok=True)
    # our own 1.12-only assets (fluid ripple textures, invisible light source, ...) live in tools/extra_assets
    extra = Path(__file__).resolve().parent / 'extra_assets'
    if extra.exists(): shutil.copytree(extra, A_DST, dirs_exist_ok=True)
    for p_ in (Path(__file__).resolve().parent / 'extra_lang').glob('*.lang'):
        with open(A_DST / 'lang' / p_.name, 'a') as f: f.write(p_.read_text())
    # 1.12.2 port: one shared lazily-baking model for every formed part (LazyCellModel) + the textures it needs stitched
    json.dump({'variants': {'normal': {'model': MOD + ':empty'}, 'connectors': {'model': MOD + ':empty'}}}, open(A_DST / 'blockstates' / 'formed_cells.json', 'w'))
    tex = set()
    for p in (A_DST / 'models' / 'block').rglob('*.json'):
        for v in (json.load(open(p)).get('textures') or {}).values():
            if isinstance(v, str) and not v.startswith('#'):
                v = v if ':' in v else 'minecraft:' + v
                if v.startswith(MOD + ':') and (A_DST / 'textures' / (v.split(':', 1)[1] + '.png')).exists(): tex.add(v)
    open(A_DST / 'formed_textures.txt', 'w').write('\n'.join(sorted(tex)) + '\n')
    bump('stitched_textures', len(tex))
    print(json.dumps(stats, indent=1))

if __name__ == '__main__':
    main()
