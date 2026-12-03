package com.jambonbeurre78.mdg.pipe;

import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * An item tube's state: which inventory sides pull, and the stacks this tube sent that are still on their way (they
 * are kept by the sending tube until they arrive; tubes in between hold nothing). 1.12.2 port of upstream
 * itemtube/ItemTubeBlockEntity + ItemTubeNetwork routing; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ItemTubeTile extends ConnectorTile {
    static final int TICKS_PER_BLOCK = 4, PULL_EVERY = 10, PULL_COUNT = 8, MAX_TUBES = 1024;
    private int pull, timer, turn;
    private final List<Packet> packets = new ArrayList<>();

    private static final class Packet {
        ItemStack stack;
        BlockPos dest;
        EnumFacing destSide;
        int ticks;
    }

    boolean pulls(EnumFacing d) { return (pull >> d.getIndex() & 1) != 0; }

    /** generated sites: the template's "pull" sides */
    public void setPulls(int mask) {
        pull = mask & 63;
        markDirty();
    }

    boolean togglePull(EnumFacing d) {
        pull ^= 1 << d.getIndex();
        markDirty();
        return pulls(d);
    }

    @Override
    protected String extraKey() { return ",glass=" + !"node".equals(core()); }

    @Nullable
    private static IItemHandler handler(World w, BlockPos p, EnumFacing side) {
        if (!w.isBlockLoaded(p)) return null;
        TileEntity te = w.getTileEntity(p);
        return te != null && !(te instanceof ItemTubeTile) && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side)
                ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side) : null;
    }

    /** every "port" side reachable through the tubes that takes some of stack: {dest pos, side index, distance} */
    private List<Object[]> destinations(ItemStack stack, BlockPos source) {
        List<Object[]> out = new ArrayList<>();
        Map<BlockPos, Integer> dist = new HashMap<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        dist.put(pos, 0);
        todo.add(pos);
        while (!todo.isEmpty() && dist.size() < MAX_TUBES) {
            BlockPos p = todo.poll();
            TileEntity te = world.getTileEntity(p);
            if (!(te instanceof ItemTubeTile)) continue;
            ItemTubeTile t = (ItemTubeTile) te;
            for (EnumFacing d : EnumFacing.values()) {
                BlockPos n = p.offset(d);
                String side = t.side(d);
                if ("tube".equals(side)) {
                    if (!dist.containsKey(n) && world.isBlockLoaded(n)) {
                        dist.put(n, dist.get(p) + 1);
                        todo.add(n);
                    }
                } else if ("port".equals(side) && !n.equals(source)) {
                    IItemHandler h = handler(world, n, d.getOpposite());
                    if (h != null && ItemHandlerHelper.insertItem(h, stack, true).getCount() < stack.getCount())
                        out.add(new Object[]{n, d.getOpposite().getIndex(), dist.get(p) + 1});
                }
            }
        }
        return out;
    }

    @Override
    protected void serverTick() {
        for (Iterator<Packet> it = packets.iterator(); it.hasNext(); ) {
            Packet k = it.next();
            if (--k.ticks > 0) continue;
            it.remove();
            IItemHandler h = handler(world, k.dest, k.destSide);
            ItemStack left = h == null ? k.stack : ItemHandlerHelper.insertItem(h, k.stack, false);
            if (!left.isEmpty() && !send(left, null)) InventoryHelper.spawnItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, left);
            markDirty();
        }
        if (pull == 0 || ++timer < PULL_EVERY) return;
        timer = 0;
        for (EnumFacing d : EnumFacing.values()) {
            if (!pulls(d) || !"pull".equals(side(d))) continue;
            BlockPos src = pos.offset(d);
            IItemHandler h = handler(world, src, d.getOpposite());
            if (h == null) continue;
            for (int s = 0; s < h.getSlots(); s++) {
                ItemStack try_ = h.extractItem(s, PULL_COUNT, true);
                if (try_.isEmpty()) continue;
                List<Object[]> dests = destinations(try_, src);
                if (dests.isEmpty()) continue;
                ItemStack got = h.extractItem(s, PULL_COUNT, false);
                if (!got.isEmpty()) launch(got, dests.get(Math.floorMod(turn++, dests.size())));
                break;
            }
        }
    }

    private void launch(ItemStack stack, Object[] d) {
        Packet k = new Packet();
        k.stack = stack;
        k.dest = (BlockPos) d[0];
        k.destSide = EnumFacing.byIndex((Integer) d[1]);
        k.ticks = Math.max(1, (Integer) d[2] * TICKS_PER_BLOCK);
        packets.add(k);
        markDirty();
    }

    /** reroute a stack that did not fit (null source: anywhere but where it failed) */
    private boolean send(ItemStack stack, @Nullable BlockPos source) {
        List<Object[]> dests = destinations(stack, source == null ? BlockPos.ORIGIN : source);
        if (dests.isEmpty()) return false;
        launch(stack, dests.get(Math.floorMod(turn++, dests.size())));
        return true;
    }

    void dropAll() {
        for (Packet k : packets) InventoryHelper.spawnItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, k.stack);
        packets.clear();
    }

    /** tubes, stacks and items on the way in the line through pos */
    static int[] lineStats(World world, BlockPos start) {
        int tubes = 0, stacks = 0, items = 0;
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        seen.add(start);
        while (!todo.isEmpty() && seen.size() < MAX_TUBES) {
            BlockPos p = todo.poll();
            TileEntity te = world.getTileEntity(p);
            if (!(te instanceof ItemTubeTile)) continue;
            ItemTubeTile t = (ItemTubeTile) te;
            tubes++;
            stacks += t.packets.size();
            for (Packet k : t.packets) items += k.stack.getCount();
            for (EnumFacing d : EnumFacing.values()) if ("tube".equals(t.side(d)) && seen.add(p.offset(d))) todo.add(p.offset(d));
        }
        return new int[]{tubes, stacks, items};
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("Pull", pull);
        NBTTagList l = new NBTTagList();
        for (Packet k : packets) {
            NBTTagCompound c = k.stack.writeToNBT(new NBTTagCompound());
            c.setLong("Dest", k.dest.toLong());
            c.setByte("Side", (byte) k.destSide.getIndex());
            c.setInteger("Ticks", k.ticks);
            l.appendTag(c);
        }
        tag.setTag("Packets", l);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        pull = tag.getInteger("Pull");
        packets.clear();
        NBTTagList l = tag.getTagList("Packets", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            Packet k = new Packet();
            k.stack = new ItemStack(c);
            k.dest = BlockPos.fromLong(c.getLong("Dest"));
            k.destSide = EnumFacing.byIndex(c.getByte("Side"));
            k.ticks = c.getInteger("Ticks");
            if (!k.stack.isEmpty()) packets.add(k);
        }
    }
}
