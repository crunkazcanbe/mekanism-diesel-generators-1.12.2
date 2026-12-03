package com.jambonbeurre78.mdg.cable;

import com.jambonbeurre78.mdg.pipe.ConnectorTile;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;

/**
 * A power cable: takes FE on any open side into its network (which pushes it to the consumers next tick).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class PowerCableTile extends ConnectorTile {
    private final IEnergyStorage[] faces = new IEnergyStorage[7];

    @Override
    protected String coreWhenAlone() { return "z"; }

    @Override
    protected boolean singleArmAxis() { return true; }

    @Override
    protected void serverTick() { PowerCableNetwork.tick(world, pos); }

    @Override
    public void onLoad() { if (!world.isRemote) PowerCableNetwork.invalidate(world); }

    @Override
    public void onChunkUnload() { if (!world.isRemote) PowerCableNetwork.invalidate(world); }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY && (side == null || !closed(side)) || super.hasCapability(cap, side);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        if (cap != CapabilityEnergy.ENERGY) return super.getCapability(cap, side);
        if (side != null && closed(side)) return null;
        int i = side == null ? 6 : side.getIndex();
        if (faces[i] == null) faces[i] = new Face(side);
        return CapabilityEnergy.ENERGY.cast(faces[i]);
    }

    private final class Face implements IEnergyStorage {
        @Nullable
        private final EnumFacing side;

        Face(@Nullable EnumFacing side) { this.side = side; }

        @Nullable
        private PowerCableNetwork net() { return world != null && !world.isRemote ? PowerCableNetwork.of(world, pos) : null; }

        @Override
        public int receiveEnergy(int max, boolean simulate) {
            PowerCableNetwork n = net();
            return n == null ? 0 : n.receive(world, pos, side == null ? null : pos.offset(side), max, simulate);
        }

        @Override
        public int extractEnergy(int max, boolean simulate) { return 0; }

        @Override
        public int getEnergyStored() {
            PowerCableNetwork n = net();
            return n == null ? 0 : n.stored();
        }

        @Override
        public int getMaxEnergyStored() {
            PowerCableNetwork n = net();
            return n == null ? 0 : n.capacity();
        }

        @Override
        public boolean canExtract() { return false; }

        @Override
        public boolean canReceive() { return true; }
    }
}
