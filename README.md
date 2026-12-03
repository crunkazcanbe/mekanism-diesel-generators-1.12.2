# Mekanism Diesel Generators (Unofficial 1.12.2 port) — 1.5.0 PREVIEW

A port of **Mekanism Diesel Generators** by **JambonBeurre78** (1.20.1 / 1.21.1, Apache-2.0) to Minecraft **1.12.2**
(Forge / Cleanroom) with **Mekanism CE Unofficial 10**. Version 1.5.0 brings the huge upstream 1.5.0 update to 1.12.2:
dual-fuel power-plant engines, a full oil refinery, offshore oil rigs and a hill power plant that **generate in your world**.

> Based on Mekanism Diesel Generators by JambonBeurre78. This is an unofficial port; every source file was rewritten
> or modified for 1.12.2 and carries a "Modified for the 1.12.2 port" notice. See `NOTICE` and `THIRD_PARTY_NOTICES.md`.

> **PREVIEW / beta.** 1.5.0 is big and new. It was play-tested a lot, but expect bugs — please
> **[report them here](../../issues/new?template=bug_report.md)** (not to JambonBeurre78).

![Refinery](docs/images/94_refinery_overview.png)

## New in 1.5.0
- **Wärtsilä 18V50DF power-plant engine** (W50): dual fuel (gas / diesel), air start, lube-oil loop, lights.
- **38 refinery units** — distillation columns, separators, hydrotreaters, FCC, reformer, alkylation, isomerisation,
  hydrogen plant, Claus unit, sulfur granulator, blending, lube separator ... each with its own screen.
- **Generated sites:** offshore oil rigs (grey and red), a big oil refinery and a hill power plant spawn naturally
  and **run out of the box** (`/mdg locate rig|refinery`, `/mdg spawn offshore_platform|refinery_site`).
  Every pipe line is held up by racks, lattice towers, piles, hangers or stanchions.
- **HV grid:** switchgear, cables and generated high-voltage lines from sites to villages.
- **Pipes are real Forge fluid handlers**, item tubes, multiblock motors, TDI / petrol units.
- Optional **Create** support (with Create Legacy+): drive ends, W22 motors / generators, air compressor, train engines.
- **GregTech CEu** EU output, OpenComputers component on genset controllers, Ponder scenes.

## Everything from 1.4.x
- **Multiblock engines** formed with the **Genset Wrench**: Inline-6, V8, V12 and V16 diesel gensets, Petrol V8,
  Turboshaft, Gas Turbine (with heat-recovery boiler), Marine 2-stroke, Anaerobic Digester, Small Cooling Tower.
- **Engine simulation**: starter battery and cranking, throttle following the load, fuel by energy content, cooling,
  overheat shutdown, oil use and breakdowns, redstone control.
- **Engine screen** with rpm / kW / temperature dials; engine sounds; ear defenders.
- **Exhaust** pipes, stacks, silencers, fumes and smoke; **cooling towers** of any shape; block heater; heat exchanger.
- **Fuel machines**: refinery, oil press, biodiesel reactor, oil blender, oil pumpjack; portable genset; load bank.
- **Machine blueprint**, The One Probe + OpenComputers support, `/mdg` commands.

## Screenshots
| | |
|---|---|
| ![Red offshore rig](docs/images/92_rig_red_overview.png) | ![Rig derrick running](docs/images/86_rig_derrick_running.png) |
| ![Hill power plant](docs/images/84_hill_plant_overview.png) | ![W50 engine](docs/images/18_w50.png) |
| ![W50 engine screen](docs/images/97_refinery_w50_gui.png) | ![HV lines](docs/images/100_hv_towers_wires.png) |
| ![Rig at night](docs/images/91_rig_night_lights.png) | |

## Requirements
- Minecraft **1.12.2** with **Forge 14.23.5.2860+** or **[Cleanroom](https://github.com/CleanroomMC/Cleanroom)**
- **[Mekanism CE Unofficial](https://www.curseforge.com/minecraft/mc-mods/mekanism-ce-unofficial)** 10.x
- Optional: The One Probe, OpenComputers, GregTech CEu, Create Legacy+

## Config
`config/mekanismdieselgenerators.cfg` — fuels (by 1.12 fluid name), engine numbers, worldgen on/off. The mod only
registers its own diesel / gasoline / kerosene / ... when no other mod already has them.

## Known issues
- Generated refinery: ~67-70 of 77 units run on their own; the 6 tanker loading arms wait for carts by design and some
  downstream units can starve. Rigs run 27/28 (the KO drum only works on surplus gas).
- Not ported: multiblock motor skins (one look only), cabinet GUI details, the
  GuideME guide.
- A world opened with GregTech CEu and then without it hangs on the missing-registry screen.
- Formed engines have many model variants: the first load bakes for a while.

## Please report bugs!
Found something broken? **[Open an issue](../../issues/new?template=bug_report.md)** with your log
(`logs/latest.log`) and mod list. Every report helps.

## Building
`JAVA_HOME=/path/to/jdk-21+ ./gradlew build` — needs `libs/Mekanism-CE-Unofficial-All-10.0.5.021.jar` and
`libs/compat-api.jar` (The One Probe CE + OpenComputers API packages) for compiling only.

## Credits & license
- **[Mekanism Diesel Generators](https://www.curseforge.com/minecraft/mc-mods/mekanism-diesel-generator)** by
  **JambonBeurre78** — Apache-2.0. Textures partly from Mekanism and Mekanism: More Machine (MIT).
- This port: Apache-2.0, see `LICENSE`, `NOTICE` and `THIRD_PARTY_NOTICES.md`.
- Made with AI (Claude Opus 5.5), directed by Josie. Built with Claude Code and Blockbench.
