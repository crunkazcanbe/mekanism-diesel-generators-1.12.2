#!/usr/bin/env python3
"""
Second pass on the converted recipes (run after convert_resources.py): 1.20 items that 1.12 does not have become their
1.12 twins (dyes / wool / concrete by damage value, copper by ore dictionary, bamboo -> sugar cane), and items with
subtypes get their "data". (Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78, Apache-2.0.)
"""
import json, glob, os
D = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/mekanismdieselgenerators/recipes')
ITEM = {
    'minecraft:copper_ingot': {'type': 'forge:ore_dict', 'ore': 'ingotCopper'},
    'minecraft:blue_dye': {'item': 'minecraft:dye', 'data': 4},
    'minecraft:red_dye': {'item': 'minecraft:dye', 'data': 1},
    'minecraft:yellow_dye': {'item': 'minecraft:dye', 'data': 11},
    'minecraft:white_wool': {'item': 'minecraft:wool', 'data': 0},
    'minecraft:light_gray_concrete': {'item': 'minecraft:concrete', 'data': 8},
    'minecraft:magma_block': {'item': 'minecraft:magma'},
    'minecraft:bamboo': {'item': 'minecraft:reeds'},
    'minecraft:stone': {'item': 'minecraft:stone', 'data': 0},
    'minecraft:black_wool': {'item': 'minecraft:wool', 'data': 15},
    'create:andesite_alloy': {'item': 'create:ingredient', 'data': 15},   # Create Legacy+ ingredient meta
    'minecraft:dried_kelp': {'item': 'minecraft:dye', 'data': 0},
    'minecraft:glass_pane': {'type': 'forge:ore_dict', 'ore': 'paneGlass'},
    'minecraft:polished_andesite': {'item': 'minecraft:stone', 'data': 6},
    'minecraft:smooth_stone': {'item': 'minecraft:stone', 'data': 0},
    'minecraft:blast_furnace': {'item': 'minecraft:furnace'},
    'minecraft:cyan_dye': {'item': 'minecraft:dye', 'data': 6},
    'minecraft:green_dye': {'item': 'minecraft:dye', 'data': 2},
    'minecraft:orange_dye': {'item': 'minecraft:dye', 'data': 14},
    'minecraft:purple_dye': {'item': 'minecraft:dye', 'data': 5},
}
ORE = {'mdgFuelTankCore': 'blockSteel'}

def fix(o):
    if isinstance(o, list):
        return [fix(v) for v in o]
    if isinstance(o, dict):
        if o.get('item') in ITEM and set(o) <= {'item', 'count'}:
            n = dict(ITEM[o['item']])
            if 'count' in o: n['count'] = o['count']
            return n
        if o.get('type') == 'forge:ore_dict' and o.get('ore') in ORE:
            return {'type': 'forge:ore_dict', 'ore': ORE[o['ore']]}
        return {k: (fix(v) if k != 'result' else v) for k, v in o.items()}
    return o

n = 0
for f in glob.glob(os.path.join(D, '*.json')):
    d = json.load(open(f))
    nd = fix(d)
    if nd != d:
        json.dump(nd, open(f, 'w'), indent=1)
        n += 1
print('fixed', n, 'recipes')
