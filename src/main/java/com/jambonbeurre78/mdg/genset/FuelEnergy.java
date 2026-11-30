package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.Config;
import net.minecraftforge.fluids.FluidStack;

/**
 * Energy of a fuel in FE per mB: config "fuelEnergy" first, then the built-in table by fluid name.
 * Modified for the 1.12.2 port: fluid names instead of forge fluid tags, plus common 1.12 fuel names.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class FuelEnergy {
    private FuelEnergy() {}

    // order matters: names are matched with contains(), more specific first
    private static final String[] KEYS = {"boosted_diesel", "biodiesel", "diesel", "kerosene", "gasoline", "petrol", "lpg", "bioethanol", "ethanol",
            "light_fuel", "heavy_fuel", "naphtha", "creosote", "crude_oil", "methane", "biogas", "ethylene", "ethene", "hydrogen", "biofuel",
            "refined_fuel", "tree_oil", "plantoil", "fuel", "oil"};
    private static final double[] FE = {8000, 3000, 4000, 4400, 6000, 6000, 7200, 1600, 1600,
            1600, 2400, 800, 1600, 800, 2000, 1500, 3600, 3600, 40, 1600,
            6000, 1600, 1200, 4000, 800};

    public static double of(FluidStack stack) {
        if (stack == null || stack.amount <= 0) return 4000;
        String name = stack.getFluid().getName();
        Double v = Config.FUEL_ENERGY.get(name);
        if (v != null && v > 0) return v;
        for (int i = 0; i < KEYS.length; i++) if (name.equals(KEYS[i])) return FE[i];
        for (int i = 0; i < KEYS.length; i++) if (name.contains(KEYS[i])) return FE[i];
        return 4000;
    }
}
