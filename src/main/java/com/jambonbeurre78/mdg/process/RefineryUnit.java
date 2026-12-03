package com.jambonbeurre78.mdg.process;

import com.jambonbeurre78.mdg.genset.MachineType;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * The refinery / offshore / utility process units (upstream 1.5.0): throughput (mB/t at full speed), shaft load (SU per
 * rpm; 0 = runs on FE), FE per tick, the drive side, and the slots (fluid / item in and out, ratio per mB of feed).
 * Slot "port" = index in the machine's port list.
 * Modified for the 1.12.2 port: plain classes, 1.12 fluid names (looked up when used), the separator as a unit.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class RefineryUnit {
   public static final int TURBINE_STEAM = 4096;
   public static final int TURBINE_FE_PER_MB = 192;
   public static final double BACK_PRESSURE = 0.6;
   public static final int BOILER_FE_PER_MB = 240;
   public static final double TURBINE_EXHAUST = 0.98;
   private static final String[] GASES = new String[]{
      "mekanismdieselgenerators:refinery_gas",
      "mekanismdieselgenerators:sour_gas",
      "mekanismdieselgenerators:hydrogen",
      "mekanismdieselgenerators:compressed_hydrogen",
      "mekanismdieselgenerators:methane",
      "mekanismdieselgenerators:wet_gas",
      "mekanismdieselgenerators:dry_gas",
      "mekanismdieselgenerators:compressed_gas",
      "mekanismdieselgenerators:fuel_gas",
      "mekanismdieselgenerators:acid_gas",
      "#c:methane",
      "#c:natural_gas",
      "#c:lpg",
      "#c:hydrogen"
   };
   private static final String[] STEAM_FUELS = concat(GASES, new String[]{"mekanismdieselgenerators:heavy_fuel", "#c:heavy_fuel", "#c:fuel_oil"});
   private static final String[] BOILER_FUELS = concat(STEAM_FUELS, new String[]{
            "#c:light_fuel", "#c:diesel", "mekanismdieselgenerators:diesel", "mekanismdieselgenerators:oil_sludge", "mekanismdieselgenerators:used_engine_oil"
         });
   public static final List<RefineryUnit> ALL = Arrays.asList(
      // 1.12.2 port: the crude separator (desalter) as a unit too (upstream: separate code, same numbers)
      new RefineryUnit(MachineType.SEPARATOR, 100, 192.0F, 0, EnumFacing.DOWN, Arrays.asList(in(0, "crude", 1.0, "#c:crude_oil", "#c:oil", "mekanismdieselgenerators:crude_oil"), out(1, "desalted", 0.96, f("desalted_crude")), out(2, "sludge", 0.04, f("oil_sludge"))), RefineryUnit.Special.NONE),
      new RefineryUnit(
         MachineType.RADIATOR,
         2000,
         64.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(in(0, "hot", 1.0, "#mekanismdieselgenerators:hot_water"), out(1, "cold", 1.0, f("water"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.FURNACE,
         100,
         128.0F,
         0,
         EnumFacing.EAST,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:desalted_crude"), in(1, "fuel_gas", 0.05, GASES), out(2, "hot_crude", 1.0, f("hot_crude"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.COLUMN,
         100,
         0.0F,
         8000,
         null,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:hot_crude"),
            out(1, "residue", 0.2, f("atmospheric_residue")),
            out(2, "naphtha", 0.15, f("naphtha")),
            out(3, "kerosene", 0.12, f("kerosene")),
            out(4, "diesel", 0.25, f("diesel")),
            out(5, "gas_oil", 0.15, f("gas_oil")),
            out(6, "heavy_fuel", 0.08, f("heavy_fuel")),
            out(7, "gas", 0.05, f("refinery_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.VACUUM_COLUMN,
         50,
         0.0F,
         6000,
         null,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:atmospheric_residue"),
            out(1, "vacuum_residue", 0.25, f("vacuum_residue")),
            out(2, "gas_oil", 0.25, f("gas_oil")),
            out(3, "vgo", 0.3, f("vacuum_gas_oil")),
            out(4, "heavy_fuel", 0.15, f("heavy_fuel")),
            out(5, "gas", 0.05, f("refinery_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.VACUUM_PUMP, 500, 64.0F, 0, EnumFacing.DOWN, Arrays.asList(in(0, "suction", 1.0), out(1, "discharge", 1.0, null)), RefineryUnit.Special.PULL_GAS
      ),
      new RefineryUnit(
         MachineType.FLARE, 200, 0.0F, 0, null, Arrays.asList(in(0, "gas", 1.0, GASES), out(1, "condensate", 0.02, f("naphtha"))), RefineryUnit.Special.FLARE
      ),
      new RefineryUnit(
         MachineType.COKER,
         50,
         256.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:vacuum_residue", "mekanismdieselgenerators:atmospheric_residue", "mekanismdieselgenerators:oil_sludge"),
            out(1, "gas_oil", 0.6, f("gas_oil")),
            item(2, "coke", 0.005, "mekanismdieselgenerators:petroleum_coke")
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.HYDROTREATER,
         50,
         0.0F,
         6000,
         null,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:gas_oil", "#c:gas_oil"),
            in(1, "hydrogen", 0.1, "mekanismdieselgenerators:compressed_hydrogen"),
            out(2, "diesel", 0.95, f("diesel")),
            out(3, "sour_gas", 0.15, f("sour_gas")),
            vent(4, "sour_water", 0.1, f("sour_water"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.REFORMER,
         50,
         0.0F,
         8000,
         null,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:naphtha", "#c:naphtha"),
            out(1, "reformate", 0.85, f("reformate")),
            out(2, "hydrogen", 0.15, f("hydrogen"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.RECYCLE_COMPRESSOR,
         100,
         3515.0F,
         0,
         EnumFacing.SOUTH,
         Arrays.asList(in(0, "hydrogen", 1.0, "mekanismdieselgenerators:hydrogen", "#c:hydrogen"), out(1, "compressed", 1.0, f("compressed_hydrogen"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.CLAUS,
         50,
         128.0F,
         0,
         EnumFacing.EAST,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:sour_gas", "mekanismdieselgenerators:acid_gas"),
            item(1, "sulfur", 0.01, "mekanismdieselgenerators:sulfur"),
            out(2, "tail_gas", 0.5, f("refinery_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.STORAGE_TANK,
         2000,
         0.0F,
         0,
         null,
         Arrays.asList(
            new Slot(0, true, Arrays.asList(), null, null, 1.0, 256000, "stored"),
            new Slot(1, false, Arrays.asList(), null, null, 1.0, 256000, "out")
         ),
         RefineryUnit.Special.STORE
      ),
      new RefineryUnit(
         MachineType.BLENDING,
         100,
         64.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "reformate", 1.0, "mekanismdieselgenerators:reformate"),
            in(1, "naphtha", 0.5, "mekanismdieselgenerators:naphtha", "#c:naphtha", "mekanismdieselgenerators:isomerate", "mekanismdieselgenerators:alkylate"),
            out(2, "gasoline", 1.5, f("gasoline"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.FCC,
         100,
         256.0F,
         0,
         EnumFacing.EAST,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:vacuum_gas_oil", "mekanismdieselgenerators:gas_oil"),
            out(1, "gasoline", 0.6, f("gasoline")),
            out(2, "gas", 0.3, f("refinery_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.LUBE_SEPARATOR,
         400,
         32.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "dirty_oil", 1.0, "mekanismdieselgenerators:used_engine_oil", "mekanismdieselgenerators:engine_oil", "#mekanismdieselgenerators:lubricants"),
            out(1, "clean_oil", 0.9999, f("engine_oil")),
            out(2, "sludge", 1.0E-4, f("oil_sludge"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.FUEL_PURIFIER,
         200,
         64.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:heavy_fuel", "#c:heavy_fuel", "#c:fuel_oil"),
            out(1, "heavy_fuel", 0.97, f("heavy_fuel")),
            out(2, "sludge", 0.03, f("oil_sludge"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.FUEL_BOOSTER,
         200,
         32.0F,
         0,
         EnumFacing.EAST,
         Arrays.asList(in(0, "feed", 1.0, "mekanismdieselgenerators:heavy_fuel", "#c:heavy_fuel", "#c:fuel_oil"), out(1, "heavy_fuel", 1.0, f("heavy_fuel"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_TOPDRIVE,
         100,
         128.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(in(0, "mud", 1.0, "mekanismdieselgenerators:drilling_mud"), out(1, "crude", 1.0, f("crude_oil"))),
         RefineryUnit.Special.DRILL
      ),
      new RefineryUnit(MachineType.OFS_DRAWWORKS, 16, 96.0F, 0, EnumFacing.WEST, Arrays.asList(), RefineryUnit.Special.NONE),
      new RefineryUnit(
         MachineType.OFS_MUD_PUMP,
         300,
         200.0F,
         0,
         EnumFacing.SOUTH,
         Arrays.asList(tank(0, true, "suction", 4000, "mekanismdieselgenerators:drilling_mud"), tank(1, false, "discharge", 4000)),
         RefineryUnit.Special.PUMP
      ),
      new RefineryUnit(
         MachineType.OFS_MUD_SYSTEM,
         300,
         64.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(in(0, "water", 1.0, "minecraft:water"), out(1, "mud", 1.0, f("drilling_mud"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(MachineType.OFS_BOP, 1, 0.0F, 0, null, Arrays.asList(), RefineryUnit.Special.BOP),
      new RefineryUnit(
         MachineType.OFS_ACCUMULATOR, 50, 32.0F, 0, EnumFacing.EAST, Arrays.asList(out(0, "pressure", 1.0, f("hydraulic_fluid"))), RefineryUnit.Special.NONE
      ),
      pass(MachineType.OFS_XMAS_TREE, 100, "mekanismdieselgenerators:crude_oil"),
      pass(MachineType.OFS_MANIFOLD, 400, "mekanismdieselgenerators:crude_oil"),
      separator(MachineType.OFS_HP_SEPARATOR, 400, 600, 0.84, 0.2, 0.06),
      separator(MachineType.OFS_LP_SEPARATOR, 400, 400, 0.93, 0.06, 0.04),
      separator(MachineType.OFS_TEST_SEPARATOR, 100, 200, 0.85, 0.2, 0.05),
      new RefineryUnit(
         MachineType.OFS_CENTRIFUGE,
         150,
         64.0F,
         0,
         EnumFacing.DOWN,
         Arrays.asList(
            in(0, "crude", 1.0, "mekanismdieselgenerators:crude_oil"),
            out(1, "crude", 0.98, f("crude_oil")),
            out(2, "water", 0.02, f("produced_water"))
         ),
         RefineryUnit.Special.NONE
      ),
      pass(MachineType.OFS_METERING, 2000),
      pass(MachineType.OFS_PIG_LAUNCHER, 1000),
      new RefineryUnit(
         MachineType.OFS_COMPRESSOR_TRAIN,
         400,
         0.0F,
         0,
         null,
         Arrays.asList(
            in(0, "gas", 1.04, "mekanismdieselgenerators:dry_gas", "mekanismdieselgenerators:wet_gas"), out(1, "compressed", 1.0, f("compressed_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_GLYCOL,
         200,
         0.0F,
         1000,
         null,
         Arrays.asList(in(0, "wet", 1.0, "mekanismdieselgenerators:wet_gas"), out(1, "dry", 0.995, f("dry_gas"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_KO_DRUM,
         400,
         0.0F,
         0,
         null,
         Arrays.asList(in(0, "gas", 1.0, GASES), out(1, "gas_out", 0.98, f("refinery_gas")), out(2, "drain", 0.02, f("produced_water"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_LIFT_PUMP, 1000, 128.0F, 0, EnumFacing.UP, Arrays.asList(out(0, "seawater", 1.0, f("seawater"))), RefineryUnit.Special.LIFT
      ),
      new RefineryUnit(
         MachineType.OFS_DEAERATOR,
         500,
         64.0F,
         0,
         EnumFacing.DOWN,
         Arrays.asList(in(0, "seawater", 1.0, "mekanismdieselgenerators:seawater"), out(1, "injection", 1.0, f("injection_water"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_INJECTION_PUMP,
         400,
         1000.0F,
         0,
         EnumFacing.SOUTH,
         Arrays.asList(in(0, "water", 1.0, "mekanismdieselgenerators:injection_water")),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_HYDROCYCLONES,
         400,
         0.0F,
         200,
         null,
         Arrays.asList(
            in(0, "produced", 1.0, "mekanismdieselgenerators:produced_water"),
            out(1, "clean", 0.98, f("water")),
            out(2, "oil", 0.02, f("crude_oil"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.OFS_FRESH_WATER,
         300,
         128.0F,
         0,
         EnumFacing.EAST,
         Arrays.asList(in(0, "feed", 1.0, "mekanismdieselgenerators:seawater"), out(1, "brine", 0.6, f("seawater")), out(2, "fresh", 0.4, f("water"))),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.AMINE_UNIT,
         200,
         64.0F,
         2000,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "sour_gas", 1.0, "mekanismdieselgenerators:sour_gas", "mekanismdieselgenerators:refinery_gas", "mekanismdieselgenerators:wet_gas"),
            out(1, "fuel_gas", 0.85, f("fuel_gas")),
            out(2, "acid_gas", 0.15, f("acid_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.SOUR_WATER_STRIPPER,
         200,
         0.0F,
         1500,
         null,
         Arrays.asList(
            in(0, "sour_water", 1.0, "mekanismdieselgenerators:sour_water"),
            out(1, "waste_water", 0.95, f("waste_water")),
            out(2, "acid_gas", 0.05, f("acid_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.GAS_PLANT,
         100,
         64.0F,
         4000,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "naphtha", 1.0, "mekanismdieselgenerators:naphtha", "#c:naphtha"),
            in(1, "gas", 0.5, "mekanismdieselgenerators:refinery_gas", "mekanismdieselgenerators:wet_gas", "mekanismdieselgenerators:dry_gas"),
            out(2, "light_naphtha", 0.75, f("light_naphtha")),
            out(3, "fuel_gas", 0.1, f("fuel_gas")),
            out(4, "propane", 0.3, f("propane")),
            out(5, "butane", 0.35, f("butane"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.HYDROGEN_PLANT,
         100,
         64.0F,
         6000,
         EnumFacing.UP,
         Arrays.asList(
            in(
               0,
               "feed",
               1.0,
               "mekanismdieselgenerators:methane",
               "#c:methane",
               "#c:natural_gas",
               "mekanismdieselgenerators:fuel_gas",
               "mekanismdieselgenerators:dry_gas"
            ),
            in(1, "water", 1.5, "minecraft:water"),
            out(2, "hydrogen", 3.0, f("hydrogen"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.ISOMERISATION,
         100,
         0.0F,
         4000,
         null,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:light_naphtha", "#c:naphtha"),
            in(1, "hydrogen", 0.05, "mekanismdieselgenerators:hydrogen", "mekanismdieselgenerators:compressed_hydrogen", "#c:hydrogen"),
            out(2, "isomerate", 0.95, f("isomerate")),
            out(3, "gas", 0.1, f("refinery_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.SULFUR_GRANULATOR,
         10,
         128.0F,
         0,
         EnumFacing.UP,
         Arrays.asList(
            itemIn(0, "sulfur", 0.02, "mekanismdieselgenerators:sulfur", "#c:sulfur"),
            in(1, "water", 1.0, "minecraft:water"),
            item(2, "granules", 0.02, "mekanismdieselgenerators:sulfur_granules")
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.STEAM_PLANT,
         400,
         64.0F,
         1000,
         EnumFacing.UP,
         Arrays.asList(in(1, "water", 1.0, "minecraft:water"), in(0, "fuel", 0.04, STEAM_FUELS), out(2, "steam", 1.0, TileRefineryUnit::steamFluid)),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(MachineType.LOADING_ARM, 500, 32.0F, 0, EnumFacing.UP, Arrays.asList(tank(0, true, "product", 16000)), RefineryUnit.Special.LOAD),
      new RefineryUnit(
         MachineType.WASTE_WATER_TREATMENT,
         400,
         64.0F,
         500,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "waste_water", 1.0, "mekanismdieselgenerators:waste_water", "mekanismdieselgenerators:produced_water"),
            in(1, "air", 0.05, "mekanismdieselgenerators:compressed_air"),
            out(2, "water", 0.98, f("water")),
            item(3, "sludge", 0.0025, "mekanismdieselgenerators:oily_sludge")
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.HYDROCRACKER,
         50,
         128.0F,
         6000,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:vacuum_gas_oil", "#c:gas_oil"),
            in(1, "hydrogen", 0.2, "mekanismdieselgenerators:compressed_hydrogen", "mekanismdieselgenerators:hydrogen", "#c:hydrogen"),
            out(2, "naphtha", 0.25, f("naphtha")),
            out(3, "kerosene", 0.3, f("kerosene")),
            out(4, "diesel", 0.45, f("diesel")),
            vent(5, "off_gas", 0.1, f("fuel_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.ALKYLATION,
         60,
         64.0F,
         3000,
         EnumFacing.UP,
         Arrays.asList(
            in(0, "olefins", 1.0, "mekanismdieselgenerators:propane", "mekanismdieselgenerators:butane"),
            in(1, "isobutane", 1.1, "mekanismdieselgenerators:butane"),
            out(2, "alkylate", 1.7, f("alkylate")),
            out(3, "lpg", 0.2, f("propane")),
            vent(4, "spent_acid", 0.02, f("spent_acid"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.KEROSENE_HYDROTREATER,
         80,
         0.0F,
         3000,
         null,
         Arrays.asList(
            in(0, "feed", 1.0, "mekanismdieselgenerators:kerosene", "#c:kerosene"),
            in(1, "hydrogen", 0.02, "mekanismdieselgenerators:compressed_hydrogen", "mekanismdieselgenerators:hydrogen", "#c:hydrogen"),
            out(2, "jet_fuel", 0.97, f("jet_fuel")),
            vent(3, "off_gas", 0.05, f("fuel_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.TAIL_GAS_UNIT,
         100,
         0.0F,
         2500,
         null,
         Arrays.asList(
            in(0, "tail_gas", 1.0, "mekanismdieselgenerators:refinery_gas", "mekanismdieselgenerators:sour_gas"),
            vent(1, "treated_gas", 0.85, f("treated_gas")),
            out(2, "sour_water", 0.12, f("sour_water")),
            out(3, "acid_gas", 0.08, f("acid_gas"))
         ),
         RefineryUnit.Special.NONE
      ),
      new RefineryUnit(
         MachineType.STEAM_BOILER,
         8192,
         128.0F,
         4000,
         EnumFacing.EAST,
         Arrays.asList(
            new Slot(1, true, Arrays.asList("minecraft:water"), null, null, 1.0, 64000, "feedwater"),
            new Slot(0, true, Arrays.asList(BOILER_FUELS), null, null, 0.1, 16000, "fuel"),
            new Slot(2, false, Arrays.asList(), f("superheated_steam"), null, 1.0, 32000, "steam")
         ),
         RefineryUnit.Special.BOILER
      ),
      new RefineryUnit(
         MachineType.STEAM_TURBINE,
         4096,
         0.0F,
         0,
         null,
         Arrays.asList(
            new Slot(0, true, Arrays.asList("mekanismdieselgenerators:superheated_steam"), null, null, 1.0, 32000, "steam"),
            new Slot(1, false, Arrays.asList(), TileRefineryUnit::steamFluid, null, 0.98, 8192, "exhaust")
         ),
         RefineryUnit.Special.TURBINE
      ),
      new RefineryUnit(
         MachineType.STEAM_CONDENSER,
         4160,
         0.0F,
         0,
         null,
         Arrays.asList(
            new Slot(0, true, Arrays.asList("#c:steam", "mekanismdieselgenerators:steam"), null, null, 1.0, 16000, "exhaust"),
            new Slot(2, true, Arrays.asList("minecraft:water"), null, null, 1.0, 16000, "cooling"),
            new Slot(1, false, Arrays.asList(), f("water"), null, 1.0, 16000, "condensate"),
            new Slot(3, false, Arrays.asList(), f("hot_water"), null, 1.0, 16000, "warm")
         ),
         RefineryUnit.Special.NONE
      )
   );


   public final MachineType type;
   public final int flow;
   public final float suPerRpm;
   public final int fe;
   @Nullable
   public final EnumFacing driveSide;
   public final List<Slot> slots;
   public final Special special;

   RefineryUnit(MachineType type, int flow, float suPerRpm, int fe, @Nullable EnumFacing driveSide, List<Slot> slots, Special special) {
      this.type = type;
      this.flow = flow;
      this.suPerRpm = suPerRpm;
      this.fe = fe;
      this.driveSide = driveSide;
      this.slots = slots;
      this.special = special;
   }

   private static String[] concat(String[] a, String[] b) {
      String[] r = Arrays.copyOf(a, a.length + b.length);
      System.arraycopy(b, 0, r, a.length, b.length);
      return r;
   }

   public MachineType type() { return this.type; }
   public int flow() { return this.flow; }
   public float suPerRpm() { return this.suPerRpm; }
   public int fe() { return this.fe; }
   @Nullable
   public EnumFacing driveSide() { return this.driveSide; }
   public List<Slot> slots() { return this.slots; }
   public Special special() { return this.special; }

   public int feOutput() { return this.special == Special.TURBINE ? this.flow * TURBINE_FE_PER_MB : 0; }

   /** 1.12.2 port: FE per tick a shaft-driven unit takes when it runs on energy instead (full speed = 256 rpm, 80 SU per FE) */
   public int energyModeFe() { return this.suPerRpm <= 0 ? 0 : Math.max(1, Math.round(this.suPerRpm * 256 / 80f)); }

   static Slot in(int port, String key, double ratio, String... accepts) { return new Slot(port, true, Arrays.asList(accepts), null, null, ratio, 16000, key, false); }

   static Slot out(int port, String key, double ratio, Supplier<Fluid> fluid) { return new Slot(port, false, Collections.emptyList(), fluid, null, ratio, 16000, key, false); }

   static Slot vent(int port, String key, double ratio, Supplier<Fluid> fluid) { return new Slot(port, false, Collections.emptyList(), fluid, null, ratio, 16000, key, true); }

   static Slot item(int port, String key, double ratio, String item) { return new Slot(port, false, Collections.emptyList(), null, item, ratio, 0, key, false); }

   static Slot itemIn(int port, String key, double ratio, String... accepts) { return new Slot(port, true, Arrays.asList(accepts), null, accepts[0], ratio, 0, key, false); }

   /** a fluid by its 1.12 name (ours, or another mod's of the same name) */
   static Supplier<Fluid> f(String name) { return () -> FluidRegistry.getFluid(name); }

   private static Slot tank(int port, boolean input, String key, int capacity, String... accepts) { return new Slot(port, input, Arrays.asList(accepts), null, null, 1.0, capacity, key, false); }

   private static RefineryUnit pass(MachineType type, int flow, String... accepts) {
      return new RefineryUnit(type, flow, 0.0F, 0, null, Arrays.asList(tank(0, true, "in", 4000, accepts), tank(1, false, "out", 4000)), Special.STORE);
   }

   private static RefineryUnit separator(MachineType type, int flow, int fe, double oil, double gas, double water) {
      return new RefineryUnit(type, flow, 0.0F, fe, null, Arrays.asList(in(0, "crude", 1.0, "mekanismdieselgenerators:crude_oil"), out(1, "oil", oil, f("crude_oil")),
            out(2, "gas", gas, f("wet_gas")), out(3, "water", water, f("produced_water"))), Special.NONE);
   }

   @Nullable
   public static RefineryUnit of(MachineType t) {
      for (RefineryUnit u : ALL) if (u.type == t) return u;
      return null;
   }

   public boolean shaft() { return this.suPerRpm > 0.0F; }

   public boolean driveBoth() { return this.type == MachineType.OFS_DRAWWORKS; }

   @Nullable
   public Slot slotAt(int port) {
      for (Slot s : this.slots) if (s.port == port) return s;
      return null;
   }

   public static final class Slot {
      public final int port;
      public final boolean input;
      public final List<String> accepts;
      @Nullable
      public final Supplier<Fluid> fluid;
      @Nullable
      public final String item;
      public final double ratio;
      public final int capacity;
      public final String key;
      public final boolean optional;

      public Slot(int port, boolean input, List<String> accepts, @Nullable Supplier<Fluid> fluid, @Nullable String item, double ratio, int capacity, String key, boolean optional) {
         this.port = port;
         this.input = input;
         this.accepts = accepts;
         this.fluid = fluid;
         this.item = item;
         this.ratio = ratio;
         this.capacity = capacity;
         this.key = key;
         this.optional = optional;
      }

      public Slot(int port, boolean input, List<String> accepts, @Nullable Supplier<Fluid> fluid, @Nullable String item, double ratio, int capacity, String key) {
         this(port, input, accepts, fluid, item, ratio, capacity, key, false);
      }

      public boolean isItem() { return this.item != null; }
      public int port() { return this.port; }
      public boolean input() { return this.input; }
      public String key() { return this.key; }
      public double ratio() { return this.ratio; }
      public boolean optional() { return this.optional; }
   }

   public enum Special { NONE, PULL_GAS, FLARE, STORE, PUMP, DRILL, BOP, LIFT, LOAD, BOILER, TURBINE }
}
