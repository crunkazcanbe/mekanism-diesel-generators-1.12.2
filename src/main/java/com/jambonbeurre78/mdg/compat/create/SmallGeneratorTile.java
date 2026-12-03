package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.Config;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;

/**
 * A W22 generator on a Create shaft: loads the shaft with its rating and gives FE = SU x efficiency / SU per FE,
 * pushed to the blocks around it (not the shaft side).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class SmallGeneratorTile extends TileEntityKinetic {
    private int stored, feNow;

    private int size() { return getBlockType() instanceof SmallMotorBlock ? ((SmallMotorBlock) getBlockType()).size : 1; }

    private final IEnergyStorage energy = new IEnergyStorage() {
        @Override public int receiveEnergy(int max, boolean sim) { return 0; }

        @Override
        public int extractEnergy(int max, boolean sim) {
            int r = Math.min(max, stored);
            if (!sim) stored -= r;
            return r;
        }

        @Override public int getEnergyStored() { return stored; }
        @Override public int getMaxEnergyStored() { return Math.max(1, SmallMotorTile.CAPACITY_SU[size() - 1] * 2); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    };

    @Override
    public float calculateImpact() { return this.lastStressApplied = SmallMotorTile.CAPACITY_SU[size() - 1] / 256f; }

    @Override
    public void tick() {
        super.tick();
        if (world.isRemote) return;
        float rpm = overstressed ? 0 : Math.abs(getSpeed());
        feNow = (int) Math.floor(rpm * calculateImpact() * SmallMotorTile.EFFICIENCY[size() - 1] / Config.MOTOR_SU_PER_FE);
        stored = Math.min(energy.getMaxEnergyStored(), stored + feNow);
        EnumFacing shaft = shaft();
        for (EnumFacing d : EnumFacing.values()) {
            if (d == shaft || stored <= 0) continue;
            IEnergyStorage t = com.jambonbeurre78.mdg.compat.gt.GtEnergy.target(world, pos.offset(d), d.getOpposite());
            if (t != null && t.canReceive()) stored -= t.receiveEnergy(stored, false);
        }
    }

    String status() { return String.format("W22 generator: %d FE/t at %.0f rpm%s", feNow, Math.abs(getSpeed()), overstressed ? " (overstressed)" : ""); }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side); }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(energy) : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("MdgFe", stored);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        stored = tag.getInteger("MdgFe");
    }

    /** the shaft side, or null once the block is gone (Create may still ask while removing it) */
    @javax.annotation.Nullable
    private EnumFacing shaft() {
        net.minecraft.block.state.IBlockState s = world == null ? null : world.getBlockState(pos);
        return s != null && s.getBlock() instanceof KineticBlock ? ((KineticBlock) s.getBlock()).shaftSide(s) : null;
    }
}
