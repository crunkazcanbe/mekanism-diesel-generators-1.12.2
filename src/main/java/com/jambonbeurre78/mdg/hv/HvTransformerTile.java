package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.Config;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A transformer: buffers two ticks of its rating; step-ups pull FE from their neighbours, step-downs push it out; HvLines
 * balances supply and demand between all transformers whose bushings are wired together (minus the efficiency loss).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class HvTransformerTile extends TileEntity implements ITickable {
    private int energy;
    private boolean enabled = true;
    private final List<BlockPos> bushings = new ArrayList<>();
    int group = -1;
    private boolean registered;
    double moved;
    private int inTick, outTick, lastIn, lastOut, rotate;

    public final IEnergyStorage port = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            if (!stepUp() || !enabled) return 0;
            int r = Math.min(max, Math.min(rating() - inTick, capacity() - energy));
            if (r <= 0) return 0;
            if (!simulate) {
                energy += r;
                inTick += r;
                markDirty();
            }
            return r;
        }

        @Override
        public int extractEnergy(int max, boolean simulate) {
            if (stepUp()) return 0;
            int r = Math.min(max, Math.min(energy, rating() - outTick));
            if (r <= 0) return 0;
            if (!simulate) {
                energy -= r;
                outTick += r;
                markDirty();
            }
            return r;
        }

        @Override
        public int getEnergyStored() { return energy; }

        @Override
        public int getMaxEnergyStored() { return capacity(); }

        @Override
        public boolean canExtract() { return !stepUp(); }

        @Override
        public boolean canReceive() { return stepUp() && enabled; }
    };

    private HvTransformerBlock block() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof HvTransformerBlock ? (HvTransformerBlock) s.getBlock() : null;
    }

    public boolean stepUp() {
        HvTransformerBlock b = block();
        return b != null && b.stepUp;
    }

    public int rating() {
        HvTransformerBlock b = block();
        return b != null && b.large ? Config.HV_LARGE_RATING : Config.HV_SMALL_RATING;
    }

    private int capacity() { return rating() * 2; }

    private static double eff() { return Config.HV_EFFICIENCY; }

    public boolean enabled() { return enabled; }

    public void setEnabled(boolean e) {
        enabled = e;
        markDirty();
    }

    public int stored() { return energy; }

    public void setStored(int fe) {
        energy = Math.max(0, Math.min(capacity(), fe));
        markDirty();
    }

    public List<BlockPos> bushings() { return bushings; }

    public double flow() { return moved; }

    public int lastIn() { return lastIn; }

    public int lastOut() { return lastOut; }

    public void setBushings(List<BlockPos> list) {
        bushings.clear();
        for (BlockPos p : list) bushings.add(p.toImmutable());
        markDirty();
        if (world != null && !world.isRemote) HvLines.get(world).register(this);
    }

    public int network() { return world != null && !world.isRemote ? HvLines.get(world).group(this) : -1; }

    public int wired() {
        int n = 0;
        if (world == null || world.isRemote) return 0;
        HvLines h = HvLines.get(world);
        for (BlockPos b : bushings) if (h.degree(b) > 0) n++;
        return n;
    }

    public int peers() {
        if (world == null || world.isRemote || group < 0) return 0;
        int n = 0;
        for (HvTransformerTile t : HvLines.get(world).transformers()) if (t != this && t.group == group) n++;
        return n;
    }

    double offer() { return Math.min(rating(), energy) * eff(); }

    double take(double ht) {
        int fe = (int) Math.min(energy, Math.floor(ht / eff() + 1e-6));
        energy -= fe;
        moved = fe * eff();
        markDirty();
        return moved;
    }

    double want() { return Math.min(rating(), capacity() - energy) / eff(); }

    void give(double ht) {
        int fe = (int) Math.min(capacity() - energy, Math.floor(ht * eff() + 1e-6));
        energy += fe;
        moved = ht;
        markDirty();
    }

    @Override
    public void update() {
        if (world.isRemote) return;
        if (!registered) {
            HvLines.get(world).register(this);
            registered = true;
        }
        lastIn = inTick;
        lastOut = outTick;
        inTick = outTick = 0;
        if (!enabled) return;
        EnumFacing[] dirs = EnumFacing.values();
        rotate = (rotate + 1) % 6;
        for (int i = 0; i < 6; i++) {
            EnumFacing d = dirs[(i + rotate) % 6];
            BlockPos np = pos.offset(d);
            if (!world.isBlockLoaded(np)) continue;
            TileEntity te = world.getTileEntity(np);
            if (te == null || !te.hasCapability(CapabilityEnergy.ENERGY, d.getOpposite())) continue;
            IEnergyStorage h = te.getCapability(CapabilityEnergy.ENERGY, d.getOpposite());
            if (h == null) continue;
            if (stepUp()) {
                if (energy >= capacity() || inTick >= rating() || !h.canExtract()) continue;
                int want = Math.min(rating() - inTick, capacity() - energy);
                int got = h.extractEnergy(want, false);
                energy += got;
                inTick += got;
            } else {
                if (energy <= 0 || outTick >= rating() || !h.canReceive()) continue;
                int sent = h.receiveEnergy(Math.min(energy, rating() - outTick), false);
                energy -= sent;
                outTick += sent;
            }
            markDirty();
        }
    }

    /** look for free bushing tops around the yard */
    public ITextComponent rescan() {
        HvLines h = HvLines.get(world);
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos p : BlockPos.getAllInBox(pos.add(-9, -1, -9), pos.add(9, 12, 9))) {
            if (!world.isBlockLoaded(p) || HvConnectorBlock.kindOf(world.getBlockState(p)) != HvConnectorBlock.Kind.BUSHING_TOP) continue;
            boolean taken = false;
            for (HvTransformerTile t : h.transformers()) if (t != this && t.bushings.contains(p)) taken = true;
            if (!taken) found.add(p.toImmutable());
        }
        setBushings(found);
        return new TextComponentTranslation("message.mekanismdieselgenerators.hv_transformer.rescan", found.size());
    }

    public ITextComponent status() {
        return new TextComponentTranslation("message.mekanismdieselgenerators.hv_transformer." + (stepUp() ? "up" : "down"),
                String.format("%,d", Math.round(moved)), String.format("%,d", rating()), wired(), bushings.size());
    }

    public void signals(Map<String, Double> m) {
        m.put("STEP_UP", stepUp() ? 1.0 : 0.0);
        m.put("ENABLED", enabled ? 1.0 : 0.0);
        m.put("RATING", (double) rating());
        m.put("FLOW", moved);
        m.put("LOAD", 100.0 * moved / Math.max(1, rating()));
        m.put("FE_IN", (double) lastIn);
        m.put("FE_OUT", (double) lastOut);
        m.put("ENERGY", 100.0 * energy / Math.max(1, capacity()));
        m.put("BUSHINGS", (double) bushings.size());
        m.put("WIRED", (double) wired());
        m.put("NETWORK", (double) network());
        m.put("PEERS", (double) peers());
    }

    @Override
    public void onLoad() {
        if (!world.isRemote) {
            HvLines.get(world).register(this);
            registered = true;
        }
    }

    @Override
    public void invalidate() {
        if (world != null && !world.isRemote) HvLines.get(world).unregister(this);
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (world != null && !world.isRemote) HvLines.get(world).unregister(this);
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side); }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(port) : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("Energy", energy);
        tag.setBoolean("Enabled", enabled);
        NBTTagList l = new NBTTagList();
        for (BlockPos b : bushings) l.appendTag(new NBTTagLong(b.toLong()));
        tag.setTag("Bushings", l);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energy = tag.getInteger("Energy");
        enabled = !tag.hasKey("Enabled") || tag.getBoolean("Enabled");
        bushings.clear();
        NBTTagList l = tag.getTagList("Bushings", 4);
        for (int i = 0; i < l.tagCount(); i++) bushings.add(BlockPos.fromLong(((NBTTagLong) l.get(i)).getLong()));
    }
}
