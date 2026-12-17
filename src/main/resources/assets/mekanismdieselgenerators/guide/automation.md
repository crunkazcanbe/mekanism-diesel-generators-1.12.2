---
navigation:
  title: Automation
  icon: mekanismdieselgenerators:control_panel
  position: 110
---

# Automation

## Redstone

Each engine panel has a redstone mode: ignored, run on a signal, or run without a signal. A comparator on the control
panel block reads the fuel level.

## OpenComputers

Every formed engine controller is an OpenComputers component `mdg_genset`: machine id, state, running, rpm, power,
rated power, load, fuel use, fuel tank, cooling tanks, temperature, overheated, oil level, broken part, energy buffer,
start / stop and the hand throttle (0-100, or -1 for automatic).

## Config

* Fuel lists per engine kind and the lubricants (oil fluids) are 1.12 fluid names in `config/mekanismdieselgenerators.cfg`.
* Every recipe is a plain JSON recipe in the jar.

## Commands (operators)

| Command | What it does |
|---|---|
| `/mdg spawn <machine> [unformed]` | Builds a machine in front of you (formed unless `unformed`). |
| `/mdg spawn offshore_platform / refinery_site / hill_plant` | Builds one of the oil sites. |
| `/mdg fuel` | Fills the machines around you with a fuel they accept and what they need. |
| `/mdg start [radius]`, `/mdg stop [radius]` | Starts / stops the engines around you. |
| `/mdg light <1-64> on/off`, `/mdg locate`, `/mdg dangling` | Site lights, find generated sites, list loose parts. |
