package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.genset.TileFormedPart;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;

import javax.annotation.Nullable;

/**
 * A fuel machine's body cell: knows its cell index; a port cell hands out the machine's fluid / energy / items on its
 * port face. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TileFuelPart extends TileFormedPart {
    @Nullable
    protected Object fuelPort(Capability<?> cap, @Nullable EnumFacing side) {
        if (side == null || world == null) return null;
        if (cap != CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && cap != CapabilityEnergy.ENERGY && cap != CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return null;
        IBlockState s = world.getBlockState(pos);
        if (!(s.getBlock() instanceof BlockFuelMachine)) return null;
        TileFuelMachine m = ((BlockFuelMachine) s.getBlock()).machine(world, pos, s);
        int p = m == null ? -1 : m.portAt(pos, side);
        if (p < 0) return null;
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return m.portFluid(p);
        if (cap == CapabilityEnergy.ENERGY) return m.energyIn;
        return m.spec().itemIn == null && m.spec().itemOut == null ? null : m.portItems(p);
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return fuelPort(cap, side) != null || super.hasCapability(cap, side); }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        Object h = fuelPort(cap, side);
        return h != null ? (T) h : super.getCapability(cap, side);
    }
}
