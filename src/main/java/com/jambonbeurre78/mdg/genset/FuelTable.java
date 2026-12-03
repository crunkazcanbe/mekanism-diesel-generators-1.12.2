package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.Config;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Fuel table (upstream 1.5.0): energy (FE/mB) and how well each engine family burns a fuel, as
 * "fluid = energy, petrol, diesel, marine, turbine". Efficiency 0 = that family refuses it.
 * Modified for the 1.12.2 port: 1.12 fluid registry names instead of fluid tags.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class FuelTable {
    public static final List<String> DEFAULTS = Collections.unmodifiableList(Arrays.asList(
            "boosted_diesel = 8000, 0, 1, 1, 1", "biodiesel = 3000, 0, 1, 1, 1", "diesel = 4000, 0, 1, 1, 1", "gas_oil = 4000, 0, 0.9, 0, 0",
            "kerosene = 4400, 0, 0.85, 0, 1", "jet_fuel = 4400, 0, 0.85, 0, 1", "gasoline = 6000, 1, 0, 0, 0", "petrol = 6000, 1, 0, 0, 0",
            "lpg = 7200, 1, 0, 0, 1", "bioethanol = 1600, 1, 0, 0, 1", "ethanol = 1600, 1, 0, 0, 1", "light_fuel = 1600, 0, 1, 1, 0",
            "heavy_fuel = 2400, 0, 0, 1, 0", "heavy_oil = 2400, 0, 0, 1, 0", "naphtha = 800, 1, 0, 0, 1", "creosote = 1600, 0, 0, 1, 0",
            "crude_oil = 800, 0, 0, 1, 0", "oil = 800, 0, 0, 1, 0", "methane = 2000, 0, 0, 1, 1", "biogas = 1500, 0, 0, 1, 1",
            "ethylene = 3600, 0, 0, 0, 1", "ethene = 3600, 0, 0, 0, 1", "hydrogen = 40, 0, 0, 0, 1", "biofuel = 1600, 1, 0, 0, 0",
            "dry_gas = 4000, 0, 0, 1, 1", "refinery_gas = 3000, 0, 0, 1, 1", "compressed_gas = 4000, 0, 0, 1, 1", "natural_gas = 4000, 0, 0, 1, 1"));

    private static List<String> parsedFrom;
    private static List<Entry> parsed = Collections.emptyList();

    private FuelTable() {}

    @Nullable
    public static Entry parse(String line) {
        try {
            int eq = line.indexOf('=');
            if (eq < 0) return null;
            String[] v = line.substring(eq + 1).split(",");
            if (v.length != 5) return null;
            double[] d = new double[5];
            for (int i = 0; i < 5; i++) d[i] = Math.max(0, Double.parseDouble(v[i].trim()));
            return new Entry(line.substring(0, eq).trim(), d);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static synchronized List<Entry> entries() {
        List<String> l = Config.FUEL_TABLE;
        if (l != parsedFrom) {
            List<Entry> out = new ArrayList<>();
            for (String s : l) {
                Entry e = parse(s);
                if (e != null) out.add(e);
            }
            parsed = out;
            parsedFrom = l;
        }
        return parsed;
    }

    @Nullable
    public static Entry find(@Nullable FluidStack s) {
        if (s == null || s.getFluid() == null) return null;
        String name = s.getFluid().getName();
        for (Entry e : entries()) if (e.match.equals(name)) return e;
        return null;
    }

    public static double energy(@Nullable FluidStack s) {
        Entry e = find(s);
        return e == null ? 0 : e.energy;
    }

    public static double efficiency(@Nullable FluidStack s, MachineType.Kind env) {
        Entry e = find(s);
        return e == null ? 1 : e.efficiency(env);
    }

    public static boolean allows(MachineType.Kind env, @Nullable FluidStack s) { return efficiency(s, env) > 0; }

    public static final class Entry {
        public final String match;
        public final double energy, petrol, diesel, marine, turbine;

        Entry(String match, double[] d) {
            this.match = match;
            this.energy = d[0];
            this.petrol = d[1];
            this.diesel = d[2];
            this.marine = d[3];
            this.turbine = d[4];
        }

        public double efficiency(MachineType.Kind env) {
            switch (env) {
                case PETROL: return this.petrol;
                case DIESEL: return this.diesel;
                case MARINE: return this.marine;
                case TURBINE: return this.turbine;
                default: return 1;
            }
        }
    }
}
