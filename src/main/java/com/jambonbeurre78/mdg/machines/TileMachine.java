package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.genset.Multiblock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A single-block machine with a facing: ticks on the server, tells watching players when it starts / stops (and every
 * 2 s), and pushes fluid / energy out of a side. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public abstract class TileMachine extends TileEntity implements ITickable {
    private int syncTimer;
    private boolean lastActive;

    protected abstract void tickServer();

    public abstract boolean active();

    public abstract List<ITextComponent> statusLines();

    @Override
    public void update() {
        if (world.isRemote) {
            clientTick();
            return;
        }
        tickServer();
        boolean a = active();
        if (a != lastActive || ++syncTimer >= 40) {
            lastActive = a;
            syncTimer = 0;
            PlayerChunkMapEntry e = ((WorldServer) world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);
            if (e != null) e.sendPacket(getUpdatePacket());
        }
    }

    public void clientTick() {}

    protected EnumFacing facing() {
        IBlockState s = world.getBlockState(pos);
        return s.getPropertyKeys().contains(BlockFacingMachine.FACING) ? s.getValue(BlockFacingMachine.FACING) : EnumFacing.NORTH;
    }

    /** a side of the machine as seen facing north (WEST = its left), in the world */
    protected EnumFacing side(EnumFacing local) { return Multiblock.toWorld(facing(), local); }

    protected void pushFluid(FluidTank tank, EnumFacing worldSide, int max) {
        if (tank.getFluidAmount() <= 0) return;
        TileEntity te = world.getTileEntity(pos.offset(worldSide));
        if (te == null || !te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, worldSide.getOpposite())) return;
        IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, worldSide.getOpposite());
        FluidStack offer = tank.drain(max, false);
        if (offer == null) return;
        int n = h.fill(offer, true);
        if (n > 0) tank.drain(n, true);
    }

    protected int pushEnergy(int available, EnumFacing worldSide) {
        if (available <= 0) return 0;
        TileEntity te = world.getTileEntity(pos.offset(worldSide));
        if (te == null || !te.hasCapability(CapabilityEnergy.ENERGY, worldSide.getOpposite())) return 0;
        IEnergyStorage h = te.getCapability(CapabilityEnergy.ENERGY, worldSide.getOpposite());
        return h == null ? 0 : h.receiveEnergy(available, false);
    }

    @Override
    public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(World w, BlockPos p, IBlockState oldState, IBlockState newState) { return oldState.getBlock() != newState.getBlock(); }

    /** an FE buffer that only takes energy in */
    public static class Battery extends EnergyStorage {
        public Battery(int capacity) { super(capacity, capacity, 0); }

        public void use(int fe) { energy = Math.max(0, energy - fe); }

        public void set(int fe) { energy = Math.max(0, Math.min(capacity, fe)); }
    }

    /** a tank seen from outside as fill-only or drain-only */
    public static IFluidHandler oneWay(FluidTank tank, boolean fill, boolean drain) {
        return new IFluidHandler() {
            @Override
            public net.minecraftforge.fluids.capability.IFluidTankProperties[] getTankProperties() { return tank.getTankProperties(); }

            @Override
            public int fill(FluidStack s, boolean doFill) { return fill ? tank.fill(s, doFill) : 0; }

            @Nullable
            @Override
            public FluidStack drain(FluidStack s, boolean doDrain) { return drain ? tank.drain(s, doDrain) : null; }

            @Nullable
            @Override
            public FluidStack drain(int m, boolean doDrain) { return drain ? tank.drain(m, doDrain) : null; }
        };
    }
}
