package com.jambonbeurre78.mdg.compat.gt;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/**
 * GregTech CEu (1.12, modid "gregtech") EU out of MDG's FE sources: where a neighbour has no FE capability but a
 * GregTech energy container that takes energy, FE pushed at it goes in as EU packets of the highest tier the machine
 * accepts (and the FE covers), at GregTech's own euToFeRatio (default 4 FE = 1 EU). Reflection only: no GregTech
 * class is needed to build or run MDG. 1.12.2 port of upstream compat/gt/GtEnergy (GTCEu Modern there); based on
 * Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class GtEnergy {
    private static final long[] V = {8, 32, 128, 512, 2048, 8192, 32768, 131072, 524288, 2097152, 8388608, 33554432, 134217728, 536870912};
    private static boolean tried;
    @Nullable
    private static Capability<?> cap;
    private static Method accept, inputs, inV, inA, canInsert;
    private static long ratio = 4;

    private GtEnergy() {}

    private static boolean ready() {
        if (tried) return cap != null;
        tried = true;
        if (!Loader.isModLoaded("gregtech")) return false;
        try {
            cap = (Capability<?>) Class.forName("gregtech.api.capability.GregtechCapabilities").getField("CAPABILITY_ENERGY_CONTAINER").get(null);
            Class<?> c = Class.forName("gregtech.api.capability.IEnergyContainer");
            accept = c.getMethod("acceptEnergyFromNetwork", EnumFacing.class, long.class, long.class);
            inputs = c.getMethod("inputsEnergy", EnumFacing.class);
            inV = c.getMethod("getInputVoltage");
            inA = c.getMethod("getInputAmperage");
            canInsert = c.getMethod("getEnergyCanBeInserted");
            try {
                Object compat = Class.forName("gregtech.common.ConfigHolder").getField("compat").get(null);
                Object energy = compat.getClass().getField("energy").get(compat);
                ratio = Math.max(1, ((Number) energy.getClass().getField("euToFeRatio").get(energy)).longValue());
            } catch (RuntimeException | ReflectiveOperationException e) {
                ratio = 4;
            }
            MDG.LOG.info("GregTech EU output on, {} FE = 1 EU", ratio);
        } catch (RuntimeException | ReflectiveOperationException e) {
            MDG.LOG.warn("GregTech energy compat not loaded: {}", e.toString());
            cap = null;
        }
        return cap != null;
    }

    /** the FE storage at pos seen from side, or a GregTech EU input wrapped as one, or null */
    @Nullable
    public static IEnergyStorage target(World world, BlockPos pos, EnumFacing side) {
        if (!world.isBlockLoaded(pos)) return null;
        TileEntity te = world.getTileEntity(pos);
        if (te == null) return null;
        if (te.hasCapability(CapabilityEnergy.ENERGY, side)) return te.getCapability(CapabilityEnergy.ENERGY, side);
        if (!ready() || !te.hasCapability(cap, side)) return null;
        try {
            Object c = te.getCapability(cap, side);
            return c != null && (Boolean) inputs.invoke(c, side) ? new Eu(c, side) : null;
        } catch (RuntimeException | ReflectiveOperationException e) {
            return null;
        }
    }

    /** a cable may connect here (FE or GregTech energy) */
    public static boolean anyTarget(World world, BlockPos pos, EnumFacing side) {
        if (!world.isBlockLoaded(pos)) return false;
        TileEntity te = world.getTileEntity(pos);
        return te != null && (te.hasCapability(CapabilityEnergy.ENERGY, side) || ready() && te.hasCapability(cap, side));
    }

    private static final class Eu implements IEnergyStorage {
        private final Object c;
        private final EnumFacing side;

        Eu(Object c, EnumFacing side) {
            this.c = c;
            this.side = side;
        }

        /** {voltage, amps} for maxFe, or null */
        @Nullable
        private long[] plan(int maxFe) throws ReflectiveOperationException {
            long eu = maxFe / ratio, max = (Long) inV.invoke(c), amps = (Long) inA.invoke(c), v = 0;
            for (long t : V) if (t <= max && t <= eu) v = t;
            if (v == 0 || amps <= 0) return null;
            long n = Math.min(amps, eu / v);
            return n <= 0 ? null : new long[]{v, n};
        }

        @Override
        public int receiveEnergy(int maxFe, boolean simulate) {
            try {
                long[] p = plan(maxFe);
                if (p == null) return 0;
                if (simulate) {
                    long room = (Long) canInsert.invoke(c);
                    long eu = Math.min(p[0] * p[1], room <= 0 ? p[0] * p[1] : Math.max(p[0], room));
                    return (int) Math.min(maxFe, eu * ratio);
                }
                long used = (Long) accept.invoke(c, side, p[0], p[1]);
                return (int) Math.min(maxFe, used * p[0] * ratio);
            } catch (RuntimeException | ReflectiveOperationException e) {
                return 0;
            }
        }

        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return 0; }
        @Override public int getMaxEnergyStored() { return 0; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }
}
