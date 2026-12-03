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
    private static final String[] KEYS = {"refinery_gas", "oil_sludge", "used_engine_oil", "boosted_diesel", "biodiesel", "diesel", "kerosene", "gasoline", "petrol", "lpg", "bioethanol", "ethanol",
            "light_fuel", "heavy_fuel", "naphtha", "creosote", "crude_oil", "methane", "biogas", "ethylene", "ethene", "hydrogen", "biofuel",
            "refined_fuel", "tree_oil", "plantoil", "fuel", "oil"};
    private static final double[] FE = {3000, 700, 1450, 8000, 3000, 4000, 4400, 6000, 6000, 7200, 1600, 1600,
            1600, 2400, 800, 1600, 800, 2000, 1500, 3600, 3600, 40, 1600,
            6000, 1600, 1200, 4000, 800};

    /** config "fuelEnergy" first, then the fuel table (upstream 1.5.0), then the built-in names */
    public static double of(FluidStack stack) {
        if (stack == null || stack.amount <= 0) return 4000;
        Double v = Config.FUEL_ENERGY.get(stack.getFluid().getName());
        if (v != null && v > 0) return v;
        double t = FuelTable.energy(stack);
        return t > 0 ? t : builtIn(stack);
    }

    /** a fixed-rate engine burns a better fuel slower: built-in energy / actual energy / family efficiency */
    public static double fixedRateFactor(@javax.annotation.Nullable FluidStack stack, MachineType.Kind env) {
        return stack == null || stack.amount <= 0 ? 1 : builtIn(stack) / of(stack) / Math.max(0.01, FuelTable.efficiency(stack, env));
    }

    public static double builtIn(FluidStack stack) {
        if (stack == null || stack.amount <= 0) return 4000;
        String name = stack.getFluid().getName();
        Double v = Config.FUEL_ENERGY.get(name);
        if (v != null && v > 0) return v;
        for (int i = 0; i < KEYS.length; i++) if (name.equals(KEYS[i])) return FE[i];
        for (int i = 0; i < KEYS.length; i++) if (name.contains(KEYS[i])) return FE[i];
        return 4000;
    }
}
