package com.jambonbeurre78.mdg.pipe;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;

import java.util.Arrays;

/**
 * A pipe / cable's own state: closed sides (wrench), the computed sides and core, synced to the client for the model.
 * New in the 1.12.2 port (in 1.21 these are block state properties); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public abstract class ConnectorTile extends TileEntity implements ITickable {
    private int closed;
    /** sides the generated site's template kept apart from a neighbouring pipe / cable of the same kind (parallel runs stay separate networks) */
    private int apart;
    private final String[] sides = {"none", "none", "none", "none", "none", "none"};
    private String key;
    private boolean shapedOnce;

    public boolean closed(EnumFacing d) { return (closed >> d.getIndex() & 1) != 0; }

    boolean toggle(EnumFacing d) {
        closed ^= 1 << d.getIndex();
        markDirty();
        return closed(d);
    }

    public void setClosed(EnumFacing d, boolean c) {
        closed = c ? closed | 1 << d.getIndex() : closed & ~(1 << d.getIndex());
        markDirty();
    }

    public boolean apart(EnumFacing d) { return (apart >> d.getIndex() & 1) != 0; }

    /** sides the generated site's template shows running into a block (a "port" there): drawn joined when that block is solid, as in the original */
    private int stub;

    public boolean stub(EnumFacing d) { return (stub >> d.getIndex() & 1) != 0; }

    public void setStub(int mask) {
        stub = mask & 63;
        markDirty();
    }

    public void setApart(int mask) {
        apart = mask & 63;
        markDirty();
    }

    public String side(EnumFacing d) { return sides[d.getIndex()]; }

    /** an arm is drawn on d (a real join or a blind flange; a cap is not an arm) */
    public boolean connected(EnumFacing d) { return !"none".equals(sides[d.getIndex()]) && !ConnectorBlock.CAP.equals(sides[d.getIndex()]); }

    /** d joins something for real (not a drawn-only blind flange / cap) */
    public boolean joins(EnumFacing d) { return ConnectorBlock.real(sides[d.getIndex()]); }

    /** what holds the line up, "dir:px" or "" (looks only, see ConnectorBlock.support) */
    private String support = "";

    public String supportKey() { return support; }

    boolean setSupport(String s) {
        if (s.equals(support)) return false;
        support = s;
        key = null;
        markDirty();
        return true;
    }

    boolean setSides(String[] s) {
        if (Arrays.equals(s, sides)) return false;
        System.arraycopy(s, 0, sides, 0, 6);
        key = null;
        markDirty();
        sync();
        return true;
    }

    protected void sync() {
        if (world != null && !world.isRemote) world.notifyBlockUpdate(pos, world.getBlockState(pos), world.getBlockState(pos), 2);
    }

    /** node / x / y / z, as the original */
    public String core() {
        int n = 0;
        EnumFacing one = null;
        for (EnumFacing d : EnumFacing.values()) if (connected(d)) {
            n++;
            one = d;
        }
        if (n == 0) return coreWhenAlone();
        if (n == 1 && singleArmAxis()) return one.getAxis().getName();
        if (n != 2) return "node";
        for (EnumFacing.Axis a : EnumFacing.Axis.values()) {
            EnumFacing p = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a);
            if (connected(p) && connected(p.getOpposite())) return a.getName();
        }
        return "node";
    }

    protected String coreWhenAlone() { return "node"; }

    protected boolean singleArmAxis() { return false; }

    protected String extraKey() { return ""; }

    public String partsKey() {
        if (key == null) {
            StringBuilder b = new StringBuilder("core=").append(core());
            for (EnumFacing d : EnumFacing.values()) b.append(',').append(d.getName()).append('=').append(side(d));
            if (!support.isEmpty()) b.append(",support=").append(support);
            key = b.append(extraKey()).toString();
        }
        return key;
    }

    protected void invalidateKey() { key = null; }

    @Override
    public void update() {
        if (world.isRemote) return;
        if (!shapedOnce || Math.floorMod(world.getTotalWorldTime() + pos.hashCode(), 200) == 0) {
            // also every 10 s: generated sites set blocks without neighbour updates, so a machine formed after this pipe would stay unseen
            shapedOnce = true;
            ((ConnectorBlock) getBlockType()).reshape(world, pos);
        }
        serverTick();
    }

    protected abstract void serverTick();

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setByte("Closed", (byte) closed);
        if (apart != 0) tag.setByte("Apart", (byte) apart);
        if (stub != 0) tag.setByte("Stub", (byte) stub);
        for (int i = 0; i < 6; i++) tag.setString("S" + i, sides[i]);
        if (!support.isEmpty()) tag.setString("Sup", support);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        closed = tag.getByte("Closed") & 63;
        apart = tag.getByte("Apart") & 63;
        stub = tag.getByte("Stub") & 63;
        for (int i = 0; i < 6; i++) if (tag.hasKey("S" + i)) sides[i] = tag.getString("S" + i);
        support = tag.getString("Sup");
        key = null;
    }

    @Override
    public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        readFromNBT(pkt.getNbtCompound());
        if (world != null) world.markBlockRangeForRenderUpdate(pos, pos);
    }
}
