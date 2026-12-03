package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.Config;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;

import javax.annotation.Nullable;

/**
 * A W22 motor: a Create rotation source at Config motorRpm while it has FE; it draws FE for the stress the network
 * actually puts on it (SU / (efficiency x SU per FE)). A redstone signal stops it.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class SmallMotorTile extends TileEntityKineticGeneratorBase {
    static final int[] CAPACITY_SU = {16384, 32768, 65536};
    static final double[] EFFICIENCY = {0.896, 0.914, 0.926};
    private int stored, feNow;
    private boolean running;

    int size() {
        return getBlockType() instanceof SmallMotorBlock ? ((SmallMotorBlock) getBlockType()).size : 1;
    }

    int maxFe() { return (int) Math.ceil(CAPACITY_SU[size() - 1] / (EFFICIENCY[size() - 1] * Config.MOTOR_SU_PER_FE)); }

    private final IEnergyStorage energy = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean sim) {
            int r = Math.max(0, Math.min(max, getMaxEnergyStored() - stored));
            if (!sim && r > 0) {
                stored += r;
                markDirty();
            }
            return r;
        }

        @Override public int extractEnergy(int max, boolean sim) { return 0; }
        @Override public int getEnergyStored() { return stored; }
        @Override public int getMaxEnergyStored() { return maxFe() * 100; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };

    @Override
    public float getGeneratedSpeed() {
        EnumFacing f = shaft();
        if (!running || f == null) return 0;
        return f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? Config.MOTOR_RPM : -Config.MOTOR_RPM;
    }

    @Override
    /** rated torque x 1.15, as the original: a unit sized to the motor (shaft pump on a 1-block W22) is not overstressed */
    public float calculateCapacity() { return this.lastCapacityProvided = CAPACITY_SU[size() - 1] * 1.15f / (float) Math.max(1, Config.MOTOR_RPM); }

    @Override
    public void tick() {
        if (!world.isRemote && world.getTileEntity(pos) != this) {
            // 1.12.2 port: a stray copy left ticking after its chunk reloaded (seen on the generated refinery: no energy,
            // stopped, but still the source of its Create shaft network, so the pump / fan on it stood still). Drop it and
            // let the real motor drive the network again.
            invalidate();
            net.minecraft.tileentity.TileEntity real = world.getTileEntity(pos);
            if (real instanceof SmallMotorTile) ((SmallMotorTile) real).updateGeneratedRotation();
            return;
        }
        super.tick();
        if (world.isRemote) return;
        EnumFacing sf = shaft();
        if (running && sf != null && world.getTotalWorldTime() % 40 == Math.floorMod(pos.hashCode(), 40)) {
            // 1.12.2 port: after a chunk reload the machine on this shaft could keep a dead source and stand still while
            // this motor turns unloaded (generated refinery: air cooler fans, W50 oil pumps): attach it again
            net.minecraft.tileentity.TileEntity te = world.getTileEntity(pos.offset(sf));
            if (te instanceof nl.melonstudios.create.tileentity.TileEntityKinetic && ((nl.melonstudios.create.tileentity.TileEntityKinetic) te).getSpeed() == 0) {
                ((nl.melonstudios.create.tileentity.TileEntityKinetic) te).removeSource();
                ((nl.melonstudios.create.tileentity.TileEntityKinetic) te).updateSpeed = true;
            }
        }
        // runs while it has energy (hysteresis: starts from 1 s of full-load energy, stops when empty)
        boolean want = !world.isBlockPowered(pos) && (running ? stored > 0 : stored >= Math.min(maxFe() * 20, energy.getMaxEnergyStored() / 2));
        if (want != running) {
            running = want;
            updateGeneratedRotation();
            markDirty();
        }
        feNow = 0;
        if (running) {
            double used = capacity > 0 ? Math.min(1, stress / capacity) : 0;
            feNow = Math.max(1, (int) Math.ceil(CAPACITY_SU[size() - 1] * used / (EFFICIENCY[size() - 1] * Config.MOTOR_SU_PER_FE)));
            stored = Math.max(0, stored - feNow);
        }
    }

    String status() {
        return String.format("W22 motor: %s, %d FE/t, %d / %d FE, %.0f rpm%s", running ? "running" : "stopped", feNow, stored, energy.getMaxEnergyStored(),
                Math.abs(getSpeed()), overstressed ? " (overstressed)" : "");
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY && side != shaft() || super.hasCapability(cap, side);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        if (cap == CapabilityEnergy.ENERGY && side != shaft()) return CapabilityEnergy.ENERGY.cast(energy);
        return super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("MdgFe", stored);
        tag.setBoolean("MdgRun", running);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        stored = tag.getInteger("MdgFe");
        running = tag.getBoolean("MdgRun");
    }

    /** the shaft side, or null once the block is gone (Create may still ask while removing it) */
    @javax.annotation.Nullable
    private EnumFacing shaft() {
        net.minecraft.block.state.IBlockState s = world == null ? null : world.getBlockState(pos);
        return s != null && s.getBlock() instanceof KineticBlock ? ((KineticBlock) s.getBlock()).shaftSide(s) : null;
    }
}
