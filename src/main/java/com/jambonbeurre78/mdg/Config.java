package com.jambonbeurre78.mdg;

import com.jambonbeurre78.mdg.genset.MachineType;
import net.minecraftforge.common.config.Configuration;

import java.io.File;
import java.util.*;

/**
 * config/mekanismdieselgenerators.cfg: the original's server + client settings, same names and defaults.
 * Modified for the 1.12.2 port: Forge Configuration instead of ForgeConfigSpec; fuel lists hold 1.12 fluid registry
 * names (no fluid tags on 1.12); the Create-only settings (shaft coupling, three-phase motors, train sounds) are gone.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class Config {
    private Config() {}

    public static Configuration cfg;
    public static final Map<MachineType, Integer> FE_MAX = new EnumMap<>(MachineType.class);
    public static final Map<MachineType, Double> FUEL_MAX = new EnumMap<>(MachineType.class);
    public static final Map<MachineType, Double> EFFICIENCY = new EnumMap<>(MachineType.class);
    public static final Map<MachineType, List<String>> MACHINE_FUELS = new EnumMap<>(MachineType.class);
    /** every diesel genset (fixed fuel rate) burns these */
    public static List<String> DIESEL_FUELS = MachineType.GENSET6.defaultFuels();
    public static List<String> HEAVY_FUELS, STEAM_FLUIDS, OIL_FLUIDS, METHANE_FLUIDS, PORTABLE_FUELS;
    /** extra "fluid=FE per mB" energy values, checked before the built-in table */
    public static Map<String, Double> FUEL_ENERGY = new HashMap<>();
    public static int FUEL_TANK = 16000, COOLANT_FLOW = 200;
    public static boolean STARTER_ENERGY = true, POLLUTION = true, BREAKDOWNS = true;
    public static double POWER_MULTIPLIER = 1, FUEL_MULTIPLIER = 1, OIL_MINUTES = 120, POLLUTION_RADIUS = 6, ROOM_SMOKE = 1;
    public static double TOWER_FLOW_PER_BLOCK = 0.5, TOWER_EVAPORATION = 0.005;
    public static int TOWER_FLOW_PER_FILL = 4, TOWER_MAX_FLOW = 8000, TOWER_MAX_RADIUS = 15, TOWER_MAX_HEIGHT = 64;
    public static int LOAD_BANK_FE = 1048576;
    public static int DIGESTER_FE = 40, DIGESTER_METHANE_PER_ITEM = 25, DIGESTER_WATER_PER_ITEM = 25, DIGESTER_SECONDS = 30;
    public static int SMALL_TOWER_FLOW = 2000, SMALL_TOWER_FE = 200, HEATER_FE = 100, HEATER_FLOW = 50, EXCHANGER_FLOW = 200;
    public static double EXCHANGER_HEAT_PER_MB = 4;
    public static int PORTABLE_FE = 2048;
    public static double PORTABLE_EFFICIENCY = 0.3;
    // client
    public static double SOUND_VOLUME = 1, SMOKE_AMOUNT = 1;
    public static boolean STACK_SOUND = true, STARTER_SOUND = false;
    public static int SMOKE_DISTANCE = 128;

    public static void load(File file) {
        cfg = new Configuration(file);
        cfg.load();
        Configuration c = cfg;
        String g = "gensets";
        c.setCategoryComment(g, "Diesel generators: FE/t at full load and fuel use (mB/t) at full load.");
        for (MachineType m : MachineType.values()) {
            if (m.isProcess() || !m.formable()) continue;
            String cat = g + "." + m.id();
            FE_MAX.put(m, c.getInt("maxFePerTick", cat, m.defaultFe, 1, Integer.MAX_VALUE, "FE/t at full load"));
            if (m.fixedFuelRate()) {
                FUEL_MAX.put(m, d(c, "maxFuelPerTick", cat, m.defaultFuel, 0, 100000, "Fuel use in mB/t at full load (0.15 + 0.85 x load while running)"));
            } else {
                EFFICIENCY.put(m, d(c, "efficiency", cat, m.defaultEfficiency, 0.01, 1,
                        "Efficiency: fuel use = FE/t / (fuel energy in FE/mB x efficiency) x (0.15 + 0.85 x load)"));
                MACHINE_FUELS.put(m, list(c, "fuels", cat, m.defaultFuels(), "Accepted fuels: fluid registry names (as /forge fluids or JEI show them)"));
            }
        }
        DIESEL_FUELS = list(c, "fuels", g, MachineType.GENSET6.defaultFuels(), "Fluids the diesel gensets accept as fuel (fluid registry names)");
        HEAVY_FUELS = list(c, "heavyFuels", g, MachineType.MARINE6.defaultHeavyFuels(), "Marine engine: heavy fuels, burnt after 60 s on light fuel");
        STEAM_FLUIDS = list(c, "steamFluids", g, Arrays.asList("steam", "ic2steam"), "Gas turbine heat recovery boiler: steam fluid made (first one that exists)");
        STARTER_ENERGY = c.getBoolean("starterEnergy", g, true, "Engines need energy to crank: a starter battery (starting air for the ship engine) full "
                + "when formed, three cranks, refilled while running or by FE sent into the FE port. Flat: no start");
        FUEL_TANK = c.getInt("minFuelTank", g, 16000, 1000, 10000000, "Smallest internal fuel tank (mB); big engines get at least one minute at full load");
        POWER_MULTIPLIER = d(c, "powerMultiplier", g, 1, 0.01, 1000, "Multiplies the FE/t of every engine (fuel use follows: same energy per mB)");
        FUEL_MULTIPLIER = d(c, "fuelMultiplier", g, 1, 0.01, 1000, "Multiplies the fuel use of every engine on top of that (less than 1 = more FE per mB)");
        COOLANT_FLOW = c.getInt("coolantFlow", g, 200, 1, 100000, "Max water flow through the cold -> hot ports (mB/t) per 16 384 FE/t of engine power "
                + "(at least this value). A thermostat opens it from 72 to 82 C, so the water leaves hot.");
        FUEL_ENERGY = new HashMap<>();
        for (String s : c.getStringList("fuelEnergy", g, new String[0], "Energy of a fuel in FE per mB, \"fluid=value\" (e.g. \"refined_fuel=6000\"); "
                + "overrides the built-in table")) {
            int eq = s.indexOf('=');
            if (eq <= 0) continue;
            try {
                FUEL_ENERGY.put(s.substring(0, eq).trim(), Double.parseDouble(s.substring(eq + 1).trim()));
            } catch (NumberFormatException ignored) {
                MDG.LOG.warn("fuelEnergy: bad entry {}", s);
            }
        }

        String mt = "maintenance";
        BREAKDOWNS = c.getBoolean("breakdowns", mt, true, "Engines use oil; without oil or above 100 C a part breaks and the engine stops until repaired");
        OIL_MINUTES = d(c, "oilMinutes", mt, 120, 1, 100000, "Minutes of full-load running on a full sump (about 3 times longer at idle)");
        OIL_FLUIDS = list(c, "oilFluids", mt, Arrays.asList("lubricant", "lubricating_oil", "engine_oil", "oil_lubricant"),
                "Lubricants accepted through the fuel or oil port to top up the oil");

        String ex = "exhaust";
        POLLUTION = c.getBoolean("pollution", ex, true, "Fumes (nausea, weakness, poison) when the exhaust is not led to an open stack");
        POLLUTION_RADIUS = d(c, "pollutionRadius", ex, 6, 1, 32, "Base radius of the fumes, + 4 blocks at full load");
        ROOM_SMOKE = d(c, "roomSmoke", ex, 1, 0, 1, "Smoke particles of an exhaust that is not led outside, as a share of the full amount: 0 = none (the fumes still hurt)");

        String ct = "coolingTower";
        TOWER_FLOW_PER_BLOCK = d(c, "flowPerBlock", ct, 0.5, 0, 100, "Cooling flow (mB/t) per block of inner volume, scaled by height (full at 16 blocks)");
        TOWER_FLOW_PER_FILL = c.getInt("flowPerFill", ct, 4, 0, 1000, "Extra cooling flow (mB/t) per fill (packing) block inside the tower");
        TOWER_MAX_FLOW = c.getInt("maxFlow", ct, 8000, 1, 1000000, "Max cooling flow (mB/t)");
        TOWER_EVAPORATION = d(c, "evaporation", ct, 0.005, 0, 1, "Fraction of the water lost as vapour");
        TOWER_MAX_RADIUS = c.getInt("maxRadius", ct, 15, 2, 32, "Max inner half-width of a layer (blocks)");
        TOWER_MAX_HEIGHT = c.getInt("maxHeight", ct, 64, 4, 256, "Max height of the shell (blocks)");

        LOAD_BANK_FE = c.getInt("fePerTick", "loadBank", 1048576, 1, Integer.MAX_VALUE, "Load bank power at 100 % (FE/t)");

        String dg = "digester";
        DIGESTER_FE = c.getInt("fePerTick", dg, 40, 0, 1000000, "Mixer and heating (FE/t) while digesting");
        DIGESTER_METHANE_PER_ITEM = c.getInt("methanePerItem", dg, 25, 1, 10000, "Methane (mB) per item");
        DIGESTER_WATER_PER_ITEM = c.getInt("waterPerItem", dg, 25, 0, 10000, "Water (mB) used per item");
        DIGESTER_SECONDS = c.getInt("digestionSeconds", dg, 30, 1, 3600, "Digestion time constant (s)");
        METHANE_FLUIDS = list(c, "methaneFluids", dg, Arrays.asList("methane", "biogas"), "Methane fluid made (first one that exists)");

        SMALL_TOWER_FLOW = c.getInt("maxFlow", "smallCoolingTower", 2000, 1, 1000000, "Max flow (mB/t) with the fan running; without energy, a quarter (natural draught)");
        SMALL_TOWER_FE = c.getInt("fePerTick", "smallCoolingTower", 200, 0, 1000000, "Fan (FE/t)");
        HEATER_FE = c.getInt("fePerTick", "blockHeater", 100, 0, 1000000, "FE/t while heating");
        HEATER_FLOW = c.getInt("flow", "blockHeater", 50, 1, 100000, "Water heated (mB/t)");
        EXCHANGER_FLOW = c.getInt("flow", "heatExchanger", 200, 1, 100000, "Max water flow (mB/t)");
        EXCHANGER_HEAT_PER_MB = d(c, "heatPerMbKelvin", "heatExchanger", 4, 0.01, 1000, "Mekanism heat units per mB of water and per kelvin");
        PORTABLE_FE = c.getInt("maxFePerTick", "portableGenset", 2048, 1, 1000000, "FE/t");
        PORTABLE_EFFICIENCY = d(c, "efficiency", "portableGenset", 0.3, 0.01, 1, "Efficiency (fuel use = FE/t / (fuel energy x efficiency))");
        PORTABLE_FUELS = list(c, "fuels", "portableGenset", MachineType.PETROL8.defaultFuels(), "Accepted fuels");

        String cl = "client";
        SOUND_VOLUME = d(c, "soundVolume", cl, 1, 0, 2, "Engine sound volume (heard up to 32 blocks)");
        STACK_SOUND = c.getBoolean("stackSound", cl, true, "Also play a quiet copy of the engine loop at the exhaust stack");
        STARTER_SOUND = c.getBoolean("starterSound", cl, false, "Play <machine>.starter while cranking (4-stroke engines)");
        SMOKE_AMOUNT = d(c, "smokeAmount", cl, 1, 0, 1, "Exhaust plume at the stacks: 1 = full, 0.25 = a light plume, 0 = no plume");
        SMOKE_DISTANCE = c.getInt("smokeDistance", cl, 128, 16, 256, "Stacks farther than this (blocks) make no plume");
        if (c.hasChanged()) c.save();
    }

    private static double d(Configuration c, String name, String cat, double def, double min, double max, String comment) {
        return c.get(cat, name, def, comment, min, max).getDouble(def);
    }

    private static List<String> list(Configuration c, String name, String cat, List<String> def, String comment) {
        return Collections.unmodifiableList(Arrays.asList(c.getStringList(name, cat, def.toArray(new String[0]), comment)));
    }

    public static boolean listed(List<String> list, String fluidName) {
        return list != null && list.contains(fluidName);
    }
}
