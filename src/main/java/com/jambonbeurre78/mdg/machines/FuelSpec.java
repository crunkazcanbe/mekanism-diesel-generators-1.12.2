package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.registry.ModItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * What each fuel machine takes and makes per batch, its energy and time, and its ports (cell, face, default mode).
 * Refinery: crude oil -> diesel, gasoline, kerosene, heavy fuel. Oil press: seeds -> vegetable oil + press cake.
 * Biodiesel reactor: vegetable oil + ethanol -> biodiesel. Oil blender: heavy fuel + additive -> engine oil.
 * Pumpjack: crude oil from a deposit under deserts.
 * Modified for the 1.12.2 port: fluids by 1.12 registry name (outputs prefer another mod's fluid of the kind, so the
 * machines join the pack's fuel chains), items by name or ore dictionary ("ore:"). Based on Mekanism Diesel Generators
 * by JambonBeurre78 (Apache-2.0).
 */
public final class FuelSpec {
    public static final int ITEM_OUT = 100;
    public final String id;
    public final List<FluidIn> fluidIns;
    @Nullable
    public final ItemIn itemIn;
    public final int fePerTick, ticks;
    public final List<FluidOut> fluidOuts;
    @Nullable
    public final ItemOut itemOut;
    public final List<Port> ports;

    private FuelSpec(String id, List<FluidIn> fluidIns, @Nullable ItemIn itemIn, int fePerTick, int ticks, List<FluidOut> fluidOuts, @Nullable ItemOut itemOut,
                     List<Port> ports) {
        this.id = id;
        this.fluidIns = fluidIns;
        this.itemIn = itemIn;
        this.fePerTick = fePerTick;
        this.ticks = ticks;
        this.fluidOuts = fluidOuts;
        this.itemOut = itemOut;
        this.ports = ports;
    }

    public static final FuelSpec REFINERY = new FuelSpec("refinery",
            Arrays.asList(new FluidIn("crude", Arrays.asList("crude_oil", "oil", "crude", "oil_crude"), 250)), null, 5000, 20,
            Arrays.asList(new FluidOut("diesel", Arrays.asList("diesel"), 40), new FluidOut("gasoline", Arrays.asList("gasoline", "petrol"), 25),
                    new FluidOut("kerosene", Arrays.asList("kerosene"), 20), new FluidOut("heavy_fuel", Arrays.asList("heavy_fuel", "heavy_oil"), 15)),
            null, standardPorts(0, -2, 2, 3, 1));
    public static final FuelSpec OIL_PRESS = new FuelSpec("oil_press", Arrays.asList(),
            new ItemIn("seeds", Arrays.asList("ore:listAllseed", "ore:seed", "minecraft:wheat_seeds", "minecraft:beetroot_seeds", "minecraft:melon_seeds",
                    "minecraft:pumpkin_seeds"), 2), 160, 20,
            Arrays.asList(new FluidOut("vegetable_oil", Arrays.asList("plantoil", "seed_oil", "vegetable_oil"), 75)),
            new ItemOut("press_cake", () -> ModItems.PRESS_CAKE, 1), standardPorts(100, 0, 0, 0, 0));
    public static final FuelSpec BIODIESEL = new FuelSpec("biodiesel_reactor",
            Arrays.asList(new FluidIn("vegetable_oil", Arrays.asList("vegetable_oil", "plantoil", "seed_oil", "seed.oil"), 100),
                    new FluidIn("ethanol", Arrays.asList("ethanol", "bioethanol", "methanol", "bio.ethanol"), 20)), null, 320, 20,
            Arrays.asList(new FluidOut("biodiesel", Arrays.asList("biodiesel"), 100)), null, standardPorts(0, 0, 0, 0, 0));
    public static final FuelSpec OIL_BLENDER = new FuelSpec("oil_blender",
            Arrays.asList(new FluidIn("heavy_fuel", Arrays.asList("heavy_fuel", "heavy_oil", "fuel_oil", "crude_oil", "oil"), 100)),
            new ItemIn("additive", Arrays.asList("ore:dustSulfur", "ore:dustRedstone", "ore:dustCoal", "minecraft:redstone"), 1), 240, 40,
            Arrays.asList(new FluidOut("engine_oil", Arrays.asList("lubricant", "engine_oil", "lubrication_oil"), 100)), null,
            Arrays.asList(p(-1, 0, 1, EnumFacing.SOUTH, 0), p(0, 0, 1, EnumFacing.SOUTH, 0), p(1, 0, 1, EnumFacing.SOUTH, 0), p(1, 1, 0, EnumFacing.EAST, -1),
                    p(-1, 1, 0, EnumFacing.WEST, -1)));
    public static final FuelSpec PUMPJACK = new FuelSpec("oil_pumpjack", Arrays.asList(), null, 400, 20,
            Arrays.asList(new FluidOut("crude", Arrays.asList("oil", "crude_oil"), 150)), null, standardPorts(0, -2, 0, -1, -1));

    private static Port p(int x, int y, int z, EnumFacing d, int out) { return new Port(new BlockPos(x, y, z), d, out); }

    /** two inputs at the front corners, three back ports, and one on each side at the back */
    private static List<Port> standardPorts(int back1, int back2, int back3, int east, int west) {
        return Arrays.asList(p(-1, 0, -1, EnumFacing.NORTH, -1), p(1, 0, -1, EnumFacing.NORTH, -1), p(-1, 0, 1, EnumFacing.SOUTH, back1),
                p(0, 0, 1, EnumFacing.SOUTH, back2), p(1, 0, 1, EnumFacing.SOUTH, back3), p(1, 0, 1, EnumFacing.EAST, east), p(-1, 0, 1, EnumFacing.WEST, west));
    }

    public boolean pumpsOil() { return this == PUMPJACK; }

    public static FuelSpec of(String id) {
        switch (id) {
            case "oil_pumpjack": return PUMPJACK;
            case "refinery": return REFINERY;
            case "oil_press": return OIL_PRESS;
            case "biodiesel_reactor": return BIODIESEL;
            default: return OIL_BLENDER;
        }
    }

    public static final class FluidIn {
        public final String key;
        public final List<String> accepted;
        public final int amount;

        FluidIn(String key, List<String> accepted, int amount) {
            this.key = key;
            this.accepted = accepted;
            this.amount = amount;
        }

        public boolean accepts(@Nullable FluidStack s) { return s != null && s.getFluid() != null && accepted.contains(s.getFluid().getName()); }
    }

    public static final class FluidOut {
        public final String key;
        public final List<String> names;
        public final int amount;

        FluidOut(String key, List<String> names, int amount) {
            this.key = key;
            this.names = names;
            this.amount = amount;
        }

        /** the first of the names any mod has (ours are registered under the last name when nobody else has it) */
        public Fluid fluid() {
            for (String n : names) {
                Fluid f = FluidRegistry.getFluid(n);
                if (f != null) return f;
            }
            return FluidRegistry.WATER;
        }
    }

    public static final class ItemIn {
        public final String key;
        public final List<String> accepted;
        public final int count;

        ItemIn(String key, List<String> accepted, int count) {
            this.key = key;
            this.accepted = accepted;
            this.count = count;
        }

        public boolean accepts(ItemStack s) {
            if (s.isEmpty()) return false;
            ResourceLocation id = s.getItem().getRegistryName();
            for (String a : accepted) {
                if (a.startsWith("ore:")) {
                    int want = OreDictionary.doesOreNameExist(a.substring(4)) ? OreDictionary.getOreID(a.substring(4)) : -1;
                    if (want >= 0) for (int oid : OreDictionary.getOreIDs(s)) if (oid == want) return true;
                } else if (id != null && id.toString().equals(a)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static final class ItemOut {
        public final String key;
        public final Supplier<Item> item;
        public final int count;

        ItemOut(String key, Supplier<Item> item, int count) {
            this.key = key;
            this.item = item;
            this.count = count;
        }
    }

    public static final class Port {
        public final BlockPos cell;
        public final EnumFacing face;
        /** default mode: -1 input, -2 off, 0.. an output tank, 100 the item output */
        public final int out;

        Port(BlockPos cell, EnumFacing face, int out) {
            this.cell = cell;
            this.face = face;
            this.out = out;
        }
    }
}
