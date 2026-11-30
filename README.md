# Mekanism Diesel Generators — 1.12.2 port

A port of **Mekanism Diesel Generators** by **JambonBeurre78** (1.20.1 / 1.21.1, Apache-2.0) to Minecraft **1.12.2**
(Forge / Cleanroom) with **Mekanism CE Unofficial 10**.

> Based on Mekanism Diesel Generators by JambonBeurre78. This is an unofficial port; every source file was rewritten
> or modified for 1.12.2 and carries a "Modified for the 1.12.2 port" notice. See `NOTICE` and `THIRD_PARTY_NOTICES.md`.

## What is in it

- **Multiblock engines** built from construction blocks and formed with the **Genset Wrench** (any wrench, or Mekanism's
  configurator): Inline-6, V8, V12 and V16 diesel gensets, Petrol V8, Turboshaft, Gas Turbine (with a heat-recovery
  boiler), Marine 2-stroke (switches to heavy fuel after warm-up), Anaerobic Digester, Small Cooling Tower.
- **Engine simulation**: starter battery and cranking, throttle notches that follow the power drawn, fuel burnt by its
  energy content, thermostat + water cooling or radiator, overheat shutdown, oil use and breakdowns (pistons,
  connecting rods, pumps), redstone control, manual throttle.
- **Engine screen** with rpm / kW / temperature dials, gauges, status screen; engine sounds for every machine; ear defenders.
- **Exhaust**: pipes, insulated pipes, stacks, wall outlets, bulkheads, silencers; fumes when not led outside; smoke plume.
- **Cooling**: cooling towers of any shape (floods each level to measure itself), block heater, heat exchanger to
  Mekanism heat.
- **Fuel machines**: refinery, oil press, biodiesel reactor, oil blender, oil pumpjack (oil under deserts), each with
  port setup and Mekanism speed / energy upgrades; portable petrol genset; load bank.
- **Machine blueprint**: projects a machine as a ghost, then builds it from your inventory.
- The One Probe and OpenComputers support; `/mdg spawn|fuel|start|stop` for operators.

Fuels are matched by 1.12 fluid name, configurable in `config/mekanismdieselgenerators.cfg`; the mod only registers its
own diesel / gasoline / kerosene / ... when no other mod already has them.

Not ported (they need Create, which is not on 1.12.2): the shaft-output TDI engine, the three-phase motors, Create
train engines; also the Ponder scenes and the GuideME guide.

## Building

`JAVA_HOME=/path/to/jdk-21+ ./gradlew build` — needs `libs/Mekanism-CE-Unofficial-All-10.0.5.021.jar` and
`libs/compat-api.jar` (The One Probe CE + OpenComputers API packages) for compiling only.

Made with Claude Code.


## Compile-only jars

The build compiles against these jars in `libs/` (other authors' mods / APIs). They are not included in this repo — get them from their official pages and drop them in `libs/` before building:

- `Mekanism-CE-Unofficial-All-10.0.5.021.jar`
- `compat-api.jar`
