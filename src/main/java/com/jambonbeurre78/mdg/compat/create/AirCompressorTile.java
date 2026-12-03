package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;

/**
 * Starting-air compressor on a Create shaft: rpm / 4 mB/t of compressed air (256 SU at full load), into its bottle and
 * on to the pipes / air-start engines around it.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class AirCompressorTile extends TileEntityKinetic {
    private final FluidTank tank = new FluidTank(8000) {
        @Override
        public boolean canFill() { return false; }
    };

    @Override
    public float calculateImpact() { return this.lastStressApplied = 8f; }

    @Override
    public void tick() {
        super.tick();
        if (world.isRemote || ModFluids.COMPRESSED_AIR == null) return;
        float rpm = overstressed ? 0 : Math.abs(getSpeed());
        int mb = (int) (rpm / 4);
        if (mb > 0) tank.fillInternal(new FluidStack(ModFluids.COMPRESSED_AIR, mb), true);
        EnumFacing shaft = shaft();
        if (shaft != null && shaft.getAxis().isHorizontal() && tank.getFluidAmount() > 0) {     // the original's outlet: cell (2, 1, 0) of the 3 x 3 x 2 machine drawn around this block
            EnumFacing f = com.jambonbeurre78.mdg.worldgen.Sites.auxTurn(EnumFacing.EAST, shaft);
            TileEntity te = world.getTileEntity(com.jambonbeurre78.mdg.worldgen.Sites.auxCell(com.jambonbeurre78.mdg.worldgen.Sites.auxOrigin(pos, shaft), 2, 1, 0, shaft).offset(f));
            IFluidHandler h = te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f.getOpposite()) ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f.getOpposite()) : null;
            if (h != null) tank.drainInternal(h.fill(tank.drainInternal(tank.getFluidAmount(), false), true), true);
        }
        for (EnumFacing d : EnumFacing.values()) {
            if (d == shaft || tank.getFluidAmount() <= 0) continue;
            TileEntity te = world.getTileEntity(pos.offset(d));
            if (te == null || !te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite())) continue;
            IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite());
            if (h != null) tank.drainInternal(h.fill(tank.drainInternal(tank.getFluidAmount(), false), true), true);
        }
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, side); }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(tank) : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("MdgAir", tank.writeToNBT(new NBTTagCompound()));
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        tank.readFromNBT(tag.getCompoundTag("MdgAir"));
    }

    /** the shaft side, or null once the block is gone (Create may still ask while removing it) */
    @javax.annotation.Nullable
    private EnumFacing shaft() {
        net.minecraft.block.state.IBlockState s = world == null ? null : world.getBlockState(pos);
        return s != null && s.getBlock() instanceof KineticBlock ? ((KineticBlock) s.getBlock()).shaftSide(s) : null;
    }
}
