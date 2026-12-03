package com.jambonbeurre78.mdg.lights;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * A light's mode: redstone (channel 0), always on, or one of 64 wireless channels; a remote command (OpenComputers,
 * control desk) overrides it while supervised. When lit it places invisible light sources ahead of the lamp ("boost").
 * Modified for the 1.12.2 port: "lit" lives here (1.12 metadata is full with the facing), the boost uses our own
 * invisible light source block (1.12 has no minecraft:light). Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class LightTile extends TileEntity {
    private int channel;
    private int command = -1;
    private long supervisedUntil;
    private boolean alwaysOn, lit;
    private final List<BlockPos> boosted = new ArrayList<>();

    public int channel() { return channel; }

    public int command() { return command; }

    public boolean alwaysOn() { return alwaysOn; }

    public boolean lit() { return lit; }

    public void supervise(int ticks) { supervisedUntil = world.getTotalWorldTime() + ticks; }

    public boolean supervised() { return world != null && world.getTotalWorldTime() < supervisedUntil; }

    public void setAlwaysOn(boolean v) {
        if (v == alwaysOn) return;
        if (v) setChannel(0);
        alwaysOn = v;
        markDirty();
        refresh();
    }

    /** right-click: redstone -> always on -> channel 1..64 -> redstone */
    public void cycleMode(int dir) {
        int n = 66, cur = alwaysOn ? 1 : channel == 0 ? 0 : channel + 1, next = Math.floorMod(cur + dir, n);
        if (next == 1) setAlwaysOn(true);
        else {
            alwaysOn = false;
            setChannel(next == 0 ? 0 : next - 1);
            markDirty();
            refresh();
        }
    }

    public void setChannel(int ch) {
        ch = Math.floorMod(ch, LightChannels.MAX + 1);
        if (ch > 0) alwaysOn = false;
        if (ch == channel) return;
        if (world != null) {
            LightChannels.untrack(world, pos, channel);
            LightChannels.track(world, pos, ch);
        }
        channel = ch;
        markDirty();
        refresh();
    }

    public void setCommand(boolean on) {
        command = on ? 1 : 0;
        markDirty();
        refresh();
    }

    public boolean wanted() {
        if (world == null) return false;
        if (command >= 0 && supervised()) return command == 1;
        if (alwaysOn) return true;
        return channel > 0 ? LightChannels.isOn(world, channel) : world.isBlockPowered(pos);
    }

    public void refresh() {
        if (world == null || world.isRemote) return;
        IBlockState st = world.getBlockState(pos);
        if (!(st.getBlock() instanceof LightBlock)) return;
        boolean on = wanted();
        if (on != lit) {
            lit = on;
            markDirty();
            world.checkLight(pos);
            world.notifyBlockUpdate(pos, st, st, 3);
        }
        boost(on && Config.LIGHT_BOOST ? ((LightBlock) st.getBlock()).boostCells(world, pos, st) : new ArrayList<>());
    }

    private void boost(List<BlockPos> want) {
        for (BlockPos p : boosted)
            if (!want.contains(p) && world.isBlockLoaded(p) && world.getBlockState(p).getBlock() == ModBlocks.LIGHT_SOURCE) world.setBlockToAir(p);
        boosted.retainAll(want);
        for (BlockPos p : want) {
            if (!boosted.contains(p) && world.isBlockLoaded(p) && world.isAirBlock(p) && world.getBlockState(p).getBlock() != ModBlocks.LIGHT_SOURCE) {
                world.setBlockState(p, ModBlocks.LIGHT_SOURCE.getDefaultState(), 2);
                boosted.add(p.toImmutable());
            }
        }
        markDirty();
    }

    public void dropBoost() { if (world != null && !world.isRemote) boost(new ArrayList<>()); }

    @Override
    public void onLoad() {
        if (world.isRemote) return;
        LightChannels.track(world, pos, channel);
        world.getMinecraftServer().addScheduledTask(() -> { if (!isInvalid() && world.isBlockLoaded(pos)) refresh(); });
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (world != null) LightChannels.untrack(world, pos, channel);
    }

    @Override
    public void onChunkUnload() {
        if (world != null) LightChannels.untrack(world, pos, channel);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("Channel", channel);
        tag.setInteger("Command", command);
        tag.setBoolean("SelfLit", alwaysOn);
        tag.setBoolean("Lit", lit);
        long[] b = new long[boosted.size()];
        for (int i = 0; i < b.length; i++) b[i] = boosted.get(i).toLong();
        net.minecraft.nbt.NBTTagList l = new net.minecraft.nbt.NBTTagList();
        for (long v : b) l.appendTag(new net.minecraft.nbt.NBTTagLong(v));
        tag.setTag("Boost", l);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        channel = Math.max(0, Math.min(LightChannels.MAX, tag.getInteger("Channel")));
        command = tag.hasKey("Command") ? tag.getInteger("Command") : -1;
        alwaysOn = tag.getBoolean("SelfLit");
        boolean was = lit;
        lit = tag.getBoolean("Lit");
        boosted.clear();
        net.minecraft.nbt.NBTTagList l = tag.getTagList("Boost", 4);
        for (int i = 0; i < l.tagCount(); i++) boosted.add(BlockPos.fromLong(((net.minecraft.nbt.NBTTagLong) l.get(i)).getLong()));
        if (world != null && world.isRemote && was != lit) {
            world.checkLight(pos);
            world.markBlockRangeForRenderUpdate(pos, pos);
        }
    }

    @Override
    public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { readFromNBT(pkt.getNbtCompound()); }
}
