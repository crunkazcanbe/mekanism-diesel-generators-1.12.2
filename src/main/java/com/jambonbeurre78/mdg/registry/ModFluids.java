package com.jambonbeurre78.mdg.registry;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import javax.annotation.Nullable;

/**
 * Hot water, methane and the eight fuels. Each one is only added when no other mod in the pack has a fluid of that
 * name already, so the pack shares one diesel / gasoline / ... (1.12 fluids are matched by name).
 * Modified for the 1.12.2 port: Forge 1.12 fluids (no placeable fluid blocks), our grey fluid textures with the original tints;
 * buckets through the universal bucket. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class ModFluids {
    private ModFluids() {}

    private static final ResourceLocation STILL = new ResourceLocation(MDG.MODID, "blocks/fluid_still");
    private static final ResourceLocation FLOW = new ResourceLocation(MDG.MODID, "blocks/fluid_flow");

    public static Fluid HOT_WATER, METHANE;

    public static void register() {
        HOT_WATER = add("hot_water", 0xFF6FA8DC, 353, 972, 350, false);
        METHANE = add("methane", 0xFFB8D8A0, 300, -1, 10, true);
        add("crude_oil", 0xFF3B2E22, 300, 850, 2500, false);
        add("diesel", 0xFFE0B040, 300, 850, 1500, false);
        add("gasoline", 0xFFF0D890, 300, 850, 1500, false);
        add("kerosene", 0xFFB8D8F0, 300, 850, 1500, false);
        add("heavy_fuel", 0xFF5A3E22, 300, 850, 1500, false);
        add("vegetable_oil", 0xFFD8C030, 300, 850, 1500, false);
        add("biodiesel", 0xFFB8D040, 300, 850, 1500, false);
        add("engine_oil", 0xFFB07818, 300, 850, 1500, false);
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
