package com.jambonbeurre78.mdg.compat.create;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;

/**
 * Pumps on a Create shaft (upstream AuxMachine): the end-suction pump (one block: sucks from the end opposite the shaft,
 * discharges upwards, 1000 mB/t at 256 rpm) and the shaft pump (3 x 3 x 2, 4000 mB/t; one block on the drive cell
 * draws the whole machine, its inlet and outlet sit on the outer cells as in the original). Nothing under 8 rpm.
 * Like the original, the impeller holds a buffer: pumps in series hand over through it.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class AuxPumpTile extends TileEntityKinetic {
    private int movedNow, level;
    /** upstream setReversed: a single pump with inlet and outlet swapped (sucks from above, discharges at the far end) */
    private boolean reversed;
    private double movedAvg;
    /** what the impeller holds (upstream buffer): pumps in series hand over through it, the outlet side gives from it */
    private final FluidTank buffer = new FluidTank(1000);
    private final IFluidHandler inlet = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return buffer.getTankProperties(); }

        @Override
        public int fill(FluidStack s, boolean doFill) { return buffer.fill(s, doFill); }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) { return null; }
    }, outlet = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return buffer.getTankProperties(); }

        @Override
        public int fill(FluidStack s, boolean doFill) { return 0; }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return buffer.drain(s, doDrain); }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) { return buffer.drain(max, doDrain); }
    };

    private boolean big() { return getBlockType() != null && getBlockType().getRegistryName() != null && "shaft_pump".equals(getBlockType().getRegistryName().getPath()); }

    public static float impact(String block) { return "shaft_pump".equals(block) ? 64f : 16f; }

    @Override
    public float calculateImpact() { return this.lastStressApplied = big() ? 64f : 16f; }

    @Override
    public void tick() {
        super.tick();
        if (world.isRemote) return;
        EnumFacing shaft = shaft();
        if (shaft != null && getSpeed() == 0 && world.getTotalWorldTime() % 40 == Math.floorMod(pos.hashCode(), 40) && turningNeighbour(shaft)) {
            // 1.12.2 port: after its chunk reloaded the pump could keep a dead source while the motor beside it turns
            // (the W50 oil loop pumps stood still and both engines broke): attach to the turning shaft again
            removeSource();
            updateSpeed = true;
        }
        float rpm = overstressed || shaft == null ? 0 : Math.abs(getSpeed());
        movedNow = Math.max(0, level - buffer.getFluidAmount());      // what the outlet line took from the buffer since our last tick
        try {
            pump(rpm, shaft);
        } finally {
            level = buffer.getFluidAmount();
            movedAvg += (movedNow - movedAvg) * 0.05;
        }
    }

    private void pump(float rpm, EnumFacing shaft) {
        if (rpm < 8) return;
        int rate = Math.round((big() ? 4000 : 1000) * Math.min(256, rpm) / 256f);
        IFluidHandler in, out;
        if (big()) {
            BlockPos o = origin(pos, shaft);
            in = handler(cell(o, 1, 1, 0, shaft), turn(EnumFacing.NORTH, shaft));
            out = handler(cell(o, 2, 2, 0, shaft), turn(EnumFacing.EAST, shaft));
        } else {
            in = handler(pos, reversed ? EnumFacing.UP : shaft.getOpposite());
            out = handler(pos, reversed ? shaft.getOpposite() : EnumFacing.UP);
        }
        buffer.setCapacity(Math.max(1000, rate * 2));
        int room = Math.min(rate, buffer.getCapacity() - buffer.getFluidAmount());
        if (in != null && room > 0) {
            FluidStack can = buffer.getFluid() == null ? in.drain(room, false) : in.drain(new FluidStack(buffer.getFluid(), room), false);
            int n = can == null ? 0 : buffer.fill(can, false);
            FluidStack got = n <= 0 ? null : in.drain(new FluidStack(can, n), true);
            if (got != null) buffer.fill(got, true);
        }
        if (out != null && buffer.getFluidAmount() > 0) {
            FluidStack give = buffer.drain(rate, false);
            int n = give == null ? 0 : out.fill(give, true);
            if (n > 0) buffer.drain(n, true);
            movedNow += n;
        }
    }

    private boolean turningNeighbour(EnumFacing shaft) {
        for (EnumFacing d : new EnumFacing[]{shaft, shaft.getOpposite()}) {
            TileEntity te = world.getTileEntity(pos.offset(d));
            if (te instanceof nl.melonstudios.create.tileentity.TileEntityKinetic && ((nl.melonstudios.create.tileentity.TileEntityKinetic) te).getSpeed() != 0) return true;
        }
        return false;
    }

    /** the fluid handler beside cell 'at' on side d */
    @Nullable
    private IFluidHandler handler(BlockPos at, EnumFacing d) {
        TileEntity te = world.getTileEntity(at.offset(d));
        return te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite())
                ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite()) : null;
    }

    private static EnumFacing turn(EnumFacing model, EnumFacing shaft) { return com.jambonbeurre78.mdg.worldgen.Sites.auxTurn(model, shaft); }

    private static BlockPos origin(BlockPos drive, EnumFacing shaft) { return com.jambonbeurre78.mdg.worldgen.Sites.auxOrigin(drive, shaft); }

    private static BlockPos cell(BlockPos origin, int x, int y, int z, EnumFacing shaft) { return com.jambonbeurre78.mdg.worldgen.Sites.auxCell(origin, x, y, z, shaft); }

    public String status() { return String.format("%s%s: %.0f rpm, %d mB/t", big() ? "Shaft pump" : "End-suction pump", reversed ? " (reversed)" : "", Math.abs(getSpeed()), Math.round(Math.max(movedNow, movedAvg)))
            + (buffer.getFluid() == null ? "" : ", holds " + buffer.getFluidAmount() + " mB " + buffer.getFluid().getFluid().getName()); }

    /** the end-suction pump's own faces: inlet (takes into the buffer) and outlet (gives from it); the big pump's ports sit on outer cells */
    @Nullable
    private IFluidHandler port(@Nullable EnumFacing side) {
        EnumFacing shaft = shaft();
        if (big() || side == null || shaft == null) return null;
        EnumFacing up = reversed ? shaft.getOpposite() : EnumFacing.UP, end = reversed ? EnumFacing.UP : shaft.getOpposite();
        return side == up ? outlet : side == end ? inlet : null;
    }

    public void setReversed(boolean r) {
        if (big() || reversed == r) return;
        reversed = r;
        buffer.setFluid(null);
        markDirty();
    }

    public boolean reversed() { return reversed; }

    /** upstream OffshoreCreate.reversePump (call only with Create loaded) */
    public static boolean reverse(net.minecraft.world.World world, BlockPos p) {
        TileEntity te = world.getTileEntity(p);
        if (!(te instanceof AuxPumpTile) || ((AuxPumpTile) te).big()) return false;
        ((AuxPumpTile) te).setReversed(true);
        return true;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && port(side) != null || super.hasCapability(cap, side); }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        IFluidHandler h = cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? port(side) : null;
        return h != null ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(h) : super.getCapability(cap, side);
    }

    @Override
    public net.minecraft.nbt.NBTTagCompound writeToNBT(net.minecraft.nbt.NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("MdgBuffer", buffer.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        if (reversed) tag.setBoolean("Reversed", true);
        return tag;
    }

    @Override
    public void readFromNBT(net.minecraft.nbt.NBTTagCompound tag) {
        super.readFromNBT(tag);
        buffer.readFromNBT(tag.getCompoundTag("MdgBuffer"));
        reversed = tag.getBoolean("Reversed");
    }

    @Nullable
    private EnumFacing shaft() {
        net.minecraft.block.state.IBlockState s = world == null ? null : world.getBlockState(pos);
        return s != null && s.getBlock() instanceof KineticBlock ? ((KineticBlock) s.getBlock()).shaftSide(s) : null;
    }
}
