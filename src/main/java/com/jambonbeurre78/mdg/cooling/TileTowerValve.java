package com.jambonbeurre78.mdg.cooling;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.Objects;

/** A tower valve: hot water in, or (output mode) cold water out. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class TileTowerValve extends TileEntity {
    @Nullable
    private BlockPos controller;

    void link(@Nullable BlockPos controllerPos) {
        if (Objects.equals(controllerPos, this.controller)) return;
        this.controller = controllerPos;
        markDirty();
    }

    @Nullable
    public TileTowerController controller() {
        if (controller == null || world == null || !world.isBlockLoaded(controller)) return null;
        TileEntity te = world.getTileEntity(controller);
        return te instanceof TileTowerController && ((TileTowerController) te).isFormed() && ((TileTowerController) te).hasValve(pos) ? (TileTowerController) te : null;
    }

    @Nullable
    public IFluidHandler handler() {
        TileTowerController be = controller();
        if (be == null) return null;
        return world.getBlockState(pos).getValue(TowerBlocks.Valve.OUTPUT) ? be.outputHandler : be.inputHandler;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && handler() != null || super.hasCapability(cap, side);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            IFluidHandler h = handler();
            if (h != null) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(h);
        }
        return super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (controller != null) tag.setLong("controller", controller.toLong());
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        controller = tag.hasKey("controller") ? BlockPos.fromLong(tag.getLong("controller")) : null;
    }
}
