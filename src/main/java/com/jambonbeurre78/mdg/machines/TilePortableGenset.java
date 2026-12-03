package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.genset.FuelEnergy;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Portable genset: burns petrol-type fuel at its efficiency into a 40 kFE buffer and pushes it out of the far end.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TilePortableGenset extends TileMachine {
    public static final int TANK = 16000, BUFFER = 40000;
    private final FluidTank fuel = new FluidTank(TANK) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return s != null && s.getFluid() != null && Config.listed(Config.PORTABLE_FUELS, s.getFluid().getName())
                && com.jambonbeurre78.mdg.genset.FuelTable.allows(com.jambonbeurre78.mdg.genset.MachineType.Kind.PETROL, s); }

        @Override
        protected void onContentsChanged() { markDirty(); }
    };
    private final Battery energy = new Battery(BUFFER);
    private final IEnergyStorage energyOut = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean sim) { return 0; }

        @Override
        public int extractEnergy(int max, boolean sim) {
            int n = Math.min(max, energy.getEnergyStored());
            if (!sim) energy.use(n);
            return n;
        }

        @Override
        public int getEnergyStored() { return energy.getEnergyStored(); }

        @Override
        public int getMaxEnergyStored() { return BUFFER; }

        @Override
        public boolean canExtract() { return true; }

        @Override
        public boolean canReceive() { return false; }
    };
    private double burnFrac;
    private boolean running, enabled = true;
    @Nullable
    private Object sound;

    @Override
    protected EnumFacing facing() {
        net.minecraft.block.state.IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof BlockPortableGenset ? s.getValue(BlockPortableGenset.FACING) : EnumFacing.NORTH;
    }

    private BlockPos auxPos() { return pos.offset(BlockPortableGenset.toOther(world.getBlockState(pos))); }

    public FluidTank fuelTank() { return fuel; }

    @Nullable
    Object fluid(BlockPos at, @Nullable EnumFacing side) { return at.equals(pos) && side == side(EnumFacing.WEST) ? fuel : null; }

    @Nullable
    Object energy(BlockPos at, @Nullable EnumFacing side) { return at.equals(auxPos()) && side == side(EnumFacing.EAST) ? energyOut : null; }

    public void loadFuel(@Nullable FluidStack content) {
        if (content != null && content.amount > 0) fuel.setFluid(content.copy());
        markDirty();
    }

    @Nullable
    public FluidStack fuelContent() { return fuel.getFluid() == null ? null : fuel.getFluid().copy(); }

    public void toggle() {
        enabled = !enabled;
        markDirty();
    }

    @Override
    protected void tickServer() {
        int fe = Config.PORTABLE_FE;
        running = false;
        if (enabled && fuel.getFluidAmount() > 0 && energy.getEnergyStored() + fe <= BUFFER) {
            burnFrac += fe / (FuelEnergy.of(fuel.getFluid()) * Config.PORTABLE_EFFICIENCY
                    * com.jambonbeurre78.mdg.genset.FuelTable.efficiency(fuel.getFluid(), com.jambonbeurre78.mdg.genset.MachineType.Kind.PETROL));
            int whole = (int) burnFrac;
            if (whole > 0) {
                burnFrac -= whole;
                fuel.drain(whole, true);
            }
            energy.set(energy.getEnergyStored() + fe);
            running = true;
            markDirty();
        }
        EnumFacing out = side(EnumFacing.EAST);
        IEnergyStorage h = com.jambonbeurre78.mdg.compat.gt.GtEnergy.target(world, auxPos().offset(out), out.getOpposite());
        if (h != null) energy.use(h.receiveEnergy(energy.getEnergyStored(), false));
    }

    @Override
    public void clientTick() {
        if (running && world.rand.nextInt(4) == 0)
            world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, pos.getX() + 0.5 + (world.rand.nextDouble() - 0.5) * 0.4, pos.getY() + 1.0, pos.getZ() + 0.5, 0, 0.04, 0);
        sound = com.jambonbeurre78.mdg.client.ClientHooks.portableSound(this, running, sound);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (world != null && world.isRemote) com.jambonbeurre78.mdg.client.ClientHooks.stopPortableSound(sound);
    }

    @Override
    public boolean active() { return running; }

    @Override
    public List<ITextComponent> statusLines() {
        FluidStack f = fuel.getFluid();
        boolean empty = f == null || f.amount <= 0;
        return Collections.singletonList(new TextComponentTranslation("status.mekanismdieselgenerators.portable",
                new TextComponentTranslation(running ? "status.mekanismdieselgenerators.on" : enabled ? "status.mekanismdieselgenerators.waiting" : "status.mekanismdieselgenerators.off"),
                empty ? new TextComponentTranslation("gui.mekanismdieselgenerators.empty") : new TextComponentString(f.getLocalizedName()),
                empty ? 0 : f.amount, TANK, energy.getEnergyStored(),
                String.format(Locale.ROOT, "%.2f", empty ? 0.0 : Config.PORTABLE_FE / (FuelEnergy.of(f) * Config.PORTABLE_EFFICIENCY))));
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return handler(pos, cap, side) != null || super.hasCapability(cap, side); }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        Object h = handler(pos, cap, side);
        return h != null ? (T) h : super.getCapability(cap, side);
    }

    @Nullable
    Object handler(BlockPos at, Capability<?> cap, @Nullable EnumFacing side) {
        if (world == null) return null;
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return fluid(at, side);
        if (cap == CapabilityEnergy.ENERGY) return energy(at, side);
        return null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("Fuel", fuel.writeToNBT(new NBTTagCompound()));
        tag.setInteger("Energy", energy.getEnergyStored());
        tag.setDouble("Burn", burnFrac);
        tag.setBoolean("Running", running);
        tag.setBoolean("Enabled", enabled);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        fuel.readFromNBT(tag.getCompoundTag("Fuel"));
        energy.set(tag.getInteger("Energy"));
        burnFrac = tag.getDouble("Burn");
        running = tag.getBoolean("Running");
        enabled = !tag.hasKey("Enabled") || tag.getBoolean("Enabled");
    }

    /** the energy end: hands out the main block's energy */
    public static class Aux extends TileEntity {
        @Nullable
        private TilePortableGenset main() {
            if (world == null) return null;
            BlockPos m = BlockPortableGenset.mainPos(world.getBlockState(pos), pos);
            TileEntity te = world.isBlockLoaded(m) ? world.getTileEntity(m) : null;
            return te instanceof TilePortableGenset ? (TilePortableGenset) te : null;
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            TilePortableGenset m = main();
            return m != null && m.handler(pos, cap, side) != null || super.hasCapability(cap, side);
        }

        @SuppressWarnings("unchecked")
        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            TilePortableGenset m = main();
            Object h = m == null ? null : m.handler(pos, cap, side);
            return h != null ? (T) h : super.getCapability(cap, side);
        }
    }
}
