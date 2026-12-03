package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.registry.ModItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Oil and wear: the sump drains while running, a dry or overheated engine wears, and at full wear a part breaks
 * (piston / connecting rod, water pump when it overheated, fuel pump for turbines) until it is replaced by hand.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class Maintenance {
    public static final double LOW_OIL = 0.1, WARN_OIL = 0.2, CAN = 0.25;
    private static final double WEAR_TICKS = 600;
    private final MachineType type;
    private double oil = 1, wear;
    /** upstream 1.5.0 oil loop (W50, ship engine): oil out in the external loop, share of used oil in the sump */
    private int inLoop;
    private double dirty;
    public static final double LOOP_MAX = 0.4;
    @Nullable
    private Part broken;

    public Maintenance(MachineType type) { this.type = type; }

    public double oil() { return oil; }

    public double dirty() { return dirty; }

    /** oil level counting what is out in the loop (up to 40 % of the sump) */
    public double oilWithLoop() { return Math.min(1, oil + Math.min(inLoop, LOOP_MAX * sumpMb()) / (double) sumpMb()); }

    public double wear() { return wear; }

    @Nullable
    public Part broken() { return broken; }

    public int sumpMb() { return 1000 * (int) Math.max(1L, Math.round(type.defaultFe / 16384.0)); }

    @Nullable
    public Part tick(double load, double temperature, Random rng) { return tick(load, temperature, rng, false); }

    @Nullable
    public Part tick(double load, double temperature, Random rng, boolean notCirculated) {
        if (!Config.BREAKDOWNS || broken != null) return null;
        oil = Math.max(0, oil - (0.25 + 0.75 * load) / (Config.OIL_MINUTES * 1200));
        double lub = oilWithLoop();
        double starve = lub < LOW_OIL ? (LOW_OIL - lub) / LOW_OIL : 0;
        if (notCirculated) starve = Math.max(starve, 0.5);
        double heat = !type.isTurbine() && temperature > 100 ? (temperature - 100) / 10 : 0;
        double stress = starve + heat + 0.3 * dirty * (0.25 + 0.75 * load);
        if (stress <= 0) {
            wear = Math.max(0, wear - 1 / 6000.0);
            return null;
        }
        wear += stress / WEAR_TICKS;
        if (wear < 1) return null;
        wear = 0;
        if (type.isTurbine()) broken = Part.FUEL_PUMP;
        else if (heat > starve) broken = Part.WATER_PUMP;
        else broken = rng.nextBoolean() ? Part.PISTON : Part.ROD;
        return broken;
    }

    public boolean service(ItemStack stack) {
        if (broken != null && stack.getItem() == broken.item()) {
            broken = null;
            wear = 0;
            return true;
        }
        if (stack.getItem() == ModItems.ENGINE_OIL && oil < 1 - CAN / 2) {
            oil = Math.min(1, oil + CAN);
            return true;
        }
        return false;
    }

    public boolean accepts(ItemStack stack) {
        return broken != null && stack.getItem() == broken.item() || stack.getItem() == ModItems.ENGINE_OIL;
    }

    public static boolean isLubricant(@Nullable FluidStack s) {
        return s != null && s.amount > 0 && Config.listed(Config.OIL_FLUIDS, s.getFluid().getName());
    }

    public int fillOil(FluidStack s, boolean execute) {
        boolean used = s != null && s.getFluid() != null && "used_engine_oil".equals(s.getFluid().getName());
        if (!used && !isLubricant(s)) return 0;
        int room = (int) Math.floor((1 - oil) * sumpMb());
        int take = Math.min(room, s.amount);
        if (execute && take > 0) {
            double add = (double) take / sumpMb();
            dirty = (dirty * oil + (used ? add : 0)) / Math.max(1e-6, oil + add);
            oil = Math.min(1, oil + add);
            inLoop = Math.max(0, inLoop - take);
        }
        return take;
    }

    /** pump oil out into the external loop (keeps 10 % in the sump) */
    public int takeOil(int max, boolean execute) {
        int can = (int) Math.floor((oil - 0.1) * sumpMb());
        int take = Math.max(0, Math.min(max, can));
        if (execute && take > 0) {
            oil -= (double) take / sumpMb();
            inLoop += take;
        }
        return take;
    }

    public void set(double oil, double wear, @Nullable Part broken) {
        this.oil = oil;
        this.wear = wear;
        this.broken = broken;
    }

    public void save(NBTTagCompound tag) {
        tag.setDouble("oil", oil);
        tag.setDouble("wear", wear);
        tag.setDouble("dirty", dirty);
        tag.setInteger("inLoop", inLoop);
        if (broken != null) tag.setString("broken", broken.name());
    }

    public void load(NBTTagCompound tag) {
        oil = tag.hasKey("oil") ? tag.getDouble("oil") : 1;
        wear = tag.getDouble("wear");
        dirty = tag.getDouble("dirty");
        inLoop = tag.getInteger("inLoop");
        broken = null;
        if (tag.hasKey("broken")) {
            try {
                broken = Part.valueOf(tag.getString("broken"));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public enum Part {
        PISTON(() -> ModItems.ENGINE_PISTON), ROD(() -> ModItems.CONNECTING_ROD), FUEL_PUMP(() -> ModItems.FUEL_PUMP), WATER_PUMP(() -> ModItems.WATER_PUMP);

        private final Supplier<Item> item;

        Part(Supplier<Item> item) { this.item = item; }

        public Item item() { return item.get(); }

        public String key() { return name().toLowerCase(Locale.ROOT); }
    }
}
