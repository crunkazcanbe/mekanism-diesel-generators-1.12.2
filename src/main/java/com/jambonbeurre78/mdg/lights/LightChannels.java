package com.jambonbeurre78.mdg.lights;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;

import java.util.*;

/**
 * 64 wireless light channels per dimension (/mdg light, OpenComputers, PLC): which are on is saved with the world; the
 * loaded lights on each channel are tracked so switching a channel refreshes them.
 * Modified for the 1.12.2 port (WorldSavedData per dimension); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class LightChannels {
    public static final int MAX = 64;
    private static final Map<Integer, Map<Integer, Set<BlockPos>>> LIGHTS = new HashMap<>();

    private LightChannels() {}

    public static boolean setChannel(World world, int channel, boolean on) {
        if (!(world instanceof WorldServer) || channel < 1 || channel > MAX) return false;
        Data d = data(world);
        if (d.on.get(channel) == on) return false;
        d.on.set(channel, on);
        d.markDirty();
        for (BlockPos p : new ArrayList<>(tracked(world, channel))) {
            TileEntity te = world.isBlockLoaded(p) ? world.getTileEntity(p) : null;
            if (te instanceof LightTile) ((LightTile) te).refresh();
        }
        return true;
    }

    public static boolean isOn(World world, int channel) {
        return world instanceof WorldServer && channel >= 1 && channel <= MAX && data(world).on.get(channel);
    }

    public static int lights(World world, int channel) { return tracked(world, channel).size(); }

    private static Data data(World world) {
        String name = MDG.MODID + "_light_channels";
        Data d = (Data) world.getPerWorldStorage().getOrLoadData(Data.class, name);
        if (d == null) {
            d = new Data(name);
            world.getPerWorldStorage().setData(name, d);
        }
        return d;
    }

    private static Set<BlockPos> tracked(World world, int channel) {
        Map<Integer, Set<BlockPos>> m = LIGHTS.get(world.provider.getDimension());
        Set<BlockPos> s = m == null ? null : m.get(channel);
        return s == null ? Collections.emptySet() : s;
    }

    public static void track(World world, BlockPos pos, int channel) {
        if (world.isRemote || channel <= 0) return;
        LIGHTS.computeIfAbsent(world.provider.getDimension(), k -> new HashMap<>()).computeIfAbsent(channel, k -> new HashSet<>()).add(pos.toImmutable());
    }

    public static void untrack(World world, BlockPos pos, int channel) {
        if (world.isRemote) return;
        Map<Integer, Set<BlockPos>> m = LIGHTS.get(world.provider.getDimension());
        Set<BlockPos> s = m == null ? null : m.get(channel);
        if (s != null && s.remove(pos) && s.isEmpty()) m.remove(channel);
    }

    public static void clear() { LIGHTS.clear(); }

    public static final class Data extends WorldSavedData {
        final BitSet on = new BitSet(MAX + 1);

        public Data(String name) { super(name); }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            this.on.clear();
            long[] l = new long[0];
            if (tag.hasKey("On")) {
                net.minecraft.nbt.NBTBase b = tag.getTag("On");
                if (b instanceof net.minecraft.nbt.NBTTagIntArray) {
                    int[] a = ((net.minecraft.nbt.NBTTagIntArray) b).getIntArray();
                    l = new long[a.length / 2];
                    for (int i = 0; i < l.length; i++) l[i] = (long) a[2 * i] << 32 | a[2 * i + 1] & 0xFFFFFFFFL;
                }
            }
            this.on.or(BitSet.valueOf(l));
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            long[] l = this.on.toLongArray();
            int[] a = new int[l.length * 2];
            for (int i = 0; i < l.length; i++) {
                a[2 * i] = (int) (l[i] >>> 32);
                a[2 * i + 1] = (int) l[i];
            }
            tag.setIntArray("On", a);
            return tag;
        }
    }
}
