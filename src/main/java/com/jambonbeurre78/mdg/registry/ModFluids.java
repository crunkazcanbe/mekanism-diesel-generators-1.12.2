package com.jambonbeurre78.mdg.registry;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import javax.annotation.Nullable;

/**
 * Hot water, methane, compressed air and the fuels / process fluids (upstream 1.5.0: 42 of them). Each one is only added when no other mod in the pack has a fluid of that
 * name already, so the pack shares one diesel / gasoline / ... (1.12 fluids are matched by name).
 * Modified for the 1.12.2 port: Forge 1.12 fluids (no placeable fluid blocks), our grey fluid textures with the original tints;
 * buckets through the universal bucket. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class ModFluids {
    private ModFluids() {}

    private static final ResourceLocation STILL = new ResourceLocation(MDG.MODID, "blocks/fluid_still");
    private static final ResourceLocation FLOW = new ResourceLocation(MDG.MODID, "blocks/fluid_flow");

    public static Fluid HOT_WATER, METHANE, COMPRESSED_AIR;

    public static void register() {
        HOT_WATER = add("hot_water", 0xFF6FA8DC, 353, 972, 350, false);
        METHANE = add("methane", 0xFFB8D8A0, 300, -1, 10, true);
        COMPRESSED_AIR = add("compressed_air", 0xFFE8F0F8, 300, -1, 10, true);
        add("crude_oil", 0xFF3B2E22, 300, 850, 2500, false);
        add("diesel", 0xFFE0B040, 300, 850, 1500, false);
        add("gasoline", 0xFFF0D890, 300, 850, 1500, false);
        add("kerosene", 0xFFB8D8F0, 300, 850, 1500, false);
        add("heavy_fuel", 0xFF5A3E22, 300, 850, 1500, false);
        add("vegetable_oil", 0xFFD8C030, 300, 850, 1500, false);
        add("biodiesel", 0xFFB8D040, 300, 850, 1500, false);
        add("engine_oil", 0xFFB07818, 300, 850, 1500, false);
        add("used_engine_oil", 0xFF3C2C14, 300, 850, 1500, false);
        add("desalted_crude", 0xFF4A3A28, 300, 850, 2300, false);
        add("oil_sludge", 0xFF2A2620, 300, 850, 4500, false);
        add("hot_crude", 0xFF6A4628, 300, 850, 1900, false);
        add("atmospheric_residue", 0xFF241A12, 300, 850, 5500, false);
        add("vacuum_residue", 0xFF141010, 300, 850, 7500, false);
        add("naphtha", 0xFFE8E0B8, 300, 850, 1500, false);
        add("gas_oil", 0xFFC89040, 300, 850, 1700, false);
        add("vacuum_gas_oil", 0xFF9A6A30, 300, 850, 2700, false);
        add("reformate", 0xFFF0E070, 300, 850, 1500, false);
        add("refinery_gas", 0xFFD0D8C8, 300, -1, 10, true);
        add("sour_gas", 0xFFD8D890, 300, -1, 10, true);
        add("hydrogen", 0xFFE8F0FF, 300, -1, 10, true);
        add("compressed_hydrogen", 0xFFC8D8FF, 300, -1, 10, true);
        add("drilling_mud", 0xFF8A7A5A, 300, 850, 4000, false);
        add("hydraulic_fluid", 0xFFC03030, 300, 850, 1700, false);
        add("wet_gas", 0xFFB8C8A0, 300, -1, 10, true);
        add("dry_gas", 0xFFE8F0C0, 300, -1, 10, true);
        add("compressed_gas", 0xFFD0E0A0, 300, -1, 10, true);
        add("produced_water", 0xFF6A6A4A, 300, 850, 1800, false);
        add("seawater", 0xFF2A6A9A, 300, 850, 1500, false);
        add("injection_water", 0xFF4A8AB0, 300, 850, 1500, false);
        add("sour_water", 0xFF8A9A6A, 300, 850, 1500, false);
        add("acid_gas", 0xFFE0D860, 300, -1, 10, true);
        add("fuel_gas", 0xFFC8E0E8, 300, -1, 10, true);
        add("propane", 0xFFF0C8D0, 300, -1, 10, true);
        add("butane", 0xFFE8D0F0, 300, -1, 10, true);
        add("light_naphtha", 0xFFF4F0D0, 300, 850, 1500, false);
        add("isomerate", 0xFFF8E8A0, 300, 850, 1500, false);
        add("steam", 0xFFF0F0F0, 373, -1, 10, true);
        add("waste_water", 0xFF5A6A5A, 300, 850, 1600, false);
        add("alkylate", 0xFFFCEFA8, 300, 850, 1500, false);
        add("spent_acid", 0xFF6A5A3A, 300, 850, 1800, false);
        add("jet_fuel", 0xFFC8E4F4, 300, 850, 1500, false);
        add("treated_gas", 0xFFD8DCDC, 300, -1, 10, true);
        add("superheated_steam", 0xFFF8F4F0, 773, -1, 10, true);
    }

    private static Fluid add(String name, int argb, int temperature, int density, int viscosity, boolean gas) {
        Fluid existing = FluidRegistry.getFluid(name);
        if (existing != null) {
            MDG.LOG.info("fluid {} already comes from another mod: using that one", name);
            return existing;
        }
        Fluid f = new Fluid(name, STILL, FLOW, argb).setUnlocalizedName(MDG.MODID + "." + name)
                .setTemperature(temperature).setDensity(density).setViscosity(viscosity).setGaseous(gas);
        FluidRegistry.registerFluid(f);
        FluidRegistry.addBucketForFluid(f);
        return f;
    }

    public static boolean isWater(@Nullable Fluid f) {
        return f == FluidRegistry.WATER || f != null && f == HOT_WATER;
    }
}
