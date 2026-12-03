package com.jambonbeurre78.mdg.pipe;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import javax.annotation.Nullable;

/**
 * A fluid pipe: closed sides, the glass window (steel pipes) and the fluid seen through it. Other mods' pumps and
 * machines see every pipe as a fluid handler: filling pushes into the network's takers, draining pulls from its outlets.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class FluidPipeTile extends ConnectorTile {
    private ItemStack glass = ItemStack.EMPTY;
    private final IFluidHandler port = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return new IFluidTankProperties[]{new FluidTankProperties(null, 1000, true, true)}; }

        @Override
        public int fill(FluidStack s, boolean doFill) { return world == null || world.isRemote ? 0 : FluidPipeNetwork.of(world, pos).fillExternal(world, pos, s, doFill); }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) {
            return world == null || world.isRemote || s == null ? null : FluidPipeNetwork.of(world, pos).drainExternal(world, s, s.amount, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) { return world == null || world.isRemote ? null : FluidPipeNetwork.of(world, pos).drainExternal(world, null, max, doDrain); }
    };

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, side); }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(port) : super.getCapability(cap, side);
    }

    public boolean hasGlass() { return !glass.isEmpty(); }

    void setGlass(ItemStack g) {
        glass = g;
        invalidateKey();
        markDirty();
        sync();
    }

    ItemStack takeGlass() {
        ItemStack g = glass.isEmpty() ? new ItemStack(Blocks.GLASS) : glass;
        glass = ItemStack.EMPTY;
        invalidateKey();
        markDirty();
        sync();
        return g;
    }

    @Override
    protected String extraKey() { return ",glass=" + (hasGlass() && !"node".equals(core())); }

    @Override
    protected void serverTick() { FluidPipeNetwork.tick(world, pos); }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (!glass.isEmpty()) tag.setTag("Glass", glass.writeToNBT(new NBTTagCompound()));
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        glass = tag.hasKey("Glass") ? new ItemStack(tag.getCompoundTag("Glass")) : ItemStack.EMPTY;
    }
}
