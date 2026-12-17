---
navigation:
  title: Cooling
  icon: mekanismdieselgenerators:radiator_core
  position: 70
item_ids:
  - mekanismdieselgenerators:block_heater
  - mekanismdieselgenerators:heat_exchanger
---

# Cooling

An engine is not cooled at all until it reaches its working temperature, like a real thermostat. At **72 °C** the
thermostat opens: water in through the cold port, **hot water** out through the hot port, sized to the engine's power,
and the engine holds about 72-75 °C, even at full load. Without water, the diesels' radiator fan cuts in at 88 °C and
they run hotter (88-92 °C). The marine engine has no radiator and trips without water.

* **75-90 °C: +3 % power.**
* Above **100 °C** power drops and parts wear out (see [breakdowns](maintenance.md)).
* At **110 °C** the engine trips and won't restart until it is back under 90 °C.

Send the hot water to a [cooling tower](cooling_tower.md) and bring the cold water back, or use the heat. A worked example with
Create pipes and a small tower: [cooling an engine in a closed loop](plumbing.md).

## Heat exchanger

The <ItemLink id="heat_exchanger" /> links the engines' water to the **Mekanism heat network** (top and bottom faces).
Dump engine heat into Mekanism, or use Mekanism heaters to pre-heat your water. Needs Mekanism.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="structures/heat_exchanger.nbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<Row>
  <RecipeFor id="heat_exchanger" />
</Row>

## Block heater

The <ItemLink id="block_heater" />: energy in the back, water in on one side, hot water (80 °C) out on the other.
It keeps the water of a stopped engine warm, so it starts straight into its sweet spot.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="structures/block_heater.nbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<Row>
  <RecipeFor id="block_heater" />
</Row>
