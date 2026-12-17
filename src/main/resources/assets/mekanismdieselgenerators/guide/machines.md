---
navigation:
  title: Process machines
  icon: mekanismdieselgenerators:portable_genset
  position: 90
item_ids:
  - mekanismdieselgenerators:portable_genset
  - mekanismdieselgenerators:load_bank
---

# Process machines

## Anaerobic digester

A 5 x 5 x 6 tank: put any **compostable item** in through the item port (its composting chance counts), add water and
40 FE/t, and after a slow digestion it gives **methane** through its gas port. It makes Modern Industrialization's
methane when MI is installed, otherwise its own. Feed the methane to the [gas turbine](engines/gas_turbine.md) or the
[turboshaft](engines/turboshaft.md). Shift-click items from your inventory in its panel.

![Anaerobic digester](images/digester.png)

<GameScene zoom="2.2" interactive={true}>
  <ImportStructure src="structures/digester.nbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

## Portable petrol genset

The <ItemLink id="portable_genset" />: two blocks long, placed like a bed. Fuel in on one side, energy out on the other
(2 048 FE/t), smoke on the spot. Sneak + right-click starts and stops it. **Pick it up and it keeps its fuel.**

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="structures/portable_genset.nbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<Row>
  <RecipeFor id="portable_genset" />
</Row>

## Load bank

Put the <ItemLink id="load_bank" /> against an energy port to test an engine under load. Right-click to change the
load step; the energy turns into heat.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="structures/load_bank.nbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<Row>
  <RecipeFor id="load_bank" />
</Row>
