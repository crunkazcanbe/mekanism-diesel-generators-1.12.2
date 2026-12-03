package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.net.ModNetwork;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import java.util.*;

/**
 * Every HV wire of a dimension (connector pairs), saved with the world. Transformers whose bushings are wired together
 * form a group; each tick the step-ups of a group feed its step-downs (supply = demand, efficiency loss). Players get
 * the wires within 320 blocks for drawing.
 * Modified for the 1.12.2 port (WorldSavedData per dimension, SimpleNetworkWrapper sync).
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HvLines extends WorldSavedData {
    private static final String NAME = "mdg_hv_lines";
    private static final WeakHashMap<World, HvLines> ACTIVE = new WeakHashMap<>();
    private final Map<BlockPos, Set<BlockPos>> adj = new HashMap<>();
    private final Set<HvTransformerTile> transformers = new LinkedHashSet<>();
    private World world;
    private int links;
    private boolean dirty = true;
    private Map<BlockPos, Integer> comp = new HashMap<>();
    private int[] uf = new int[0];
    private final Map<Integer, List<HvTransformerTile>> groups = new HashMap<>();
    private static final Map<UUID, long[]> SYNCED = new HashMap<>();

    public HvLines(String name) { super(name); }

    public static HvLines get(World world) {
        HvLines h = ACTIVE.get(world);
        if (h != null) return h;
        h = (HvLines) world.getPerWorldStorage().getOrLoadData(HvLines.class, NAME);
        if (h == null) {
            h = new HvLines(NAME);
            world.getPerWorldStorage().setData(NAME, h);
        }
        h.world = world;
        ACTIVE.put(world, h);
        return h;
    }

    public boolean linked(BlockPos a, BlockPos b) {
        Set<BlockPos> s = adj.get(a);
        return s != null && s.contains(b);
    }

    public int degree(BlockPos a) {
        Set<BlockPos> s = adj.get(a);
        return s == null ? 0 : s.size();
    }

    public Set<BlockPos> neighbours(BlockPos a) {
        Set<BlockPos> s = adj.get(a);
        return s == null ? Collections.emptySet() : s;
    }

    public int linkCount() { return links; }

    public boolean link(BlockPos a, BlockPos b) {
        a = a.toImmutable();
        b = b.toImmutable();
        if (a.equals(b) || linked(a, b)) return false;
        adj.computeIfAbsent(a, k -> new LinkedHashSet<>()).add(b);
        adj.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(a);
        links++;
        changed(a, b, 1);
        return true;
    }

    public boolean unlink(BlockPos a, BlockPos b) {
        if (!linked(a, b)) return false;
        drop(a, b);
        links--;
        changed(a, b, 2);
        return true;
    }

    public int removeAll(BlockPos a) {
        Set<BlockPos> s = adj.get(a);
        if (s == null) return 0;
        List<BlockPos> others = new ArrayList<>(s);
        for (BlockPos o : others) {
            drop(a, o);
            links--;
            changed(a, o, 2);
        }
        return others.size();
    }

    private void drop(BlockPos a, BlockPos b) {
        Set<BlockPos> sa = adj.get(a), sb = adj.get(b);
        if (sa != null && sa.remove(b) && sa.isEmpty()) adj.remove(a);
        if (sb != null && sb.remove(a) && sb.isEmpty()) adj.remove(b);
    }

    private void changed(BlockPos a, BlockPos b, int mode) {
        dirty = true;
        markDirty();
        if (world != null && !world.isRemote)
            ModNetwork.CH.sendToAllAround(new ModNetwork.HvSync(mode, Arrays.asList(a, b)),
                    new NetworkRegistry.TargetPoint(world.provider.getDimension(), a.getX(), a.getY(), a.getZ(), 320));
    }

    public List<BlockPos> near(BlockPos pos, int r) {
        List<BlockPos> out = new ArrayList<>();
        long r2 = (long) r * r;
        for (Map.Entry<BlockPos, Set<BlockPos>> e : adj.entrySet()) {
            BlockPos a = e.getKey();
            if (a.distanceSq(pos) > r2) continue;
            for (BlockPos b : e.getValue()) {
                if (a.toLong() < b.toLong() || b.distanceSq(pos) > r2) {
                    out.add(a);
                    out.add(b);
                }
            }
        }
        return out;
    }

    void register(HvTransformerTile t) {
        transformers.add(t);
        dirty = true;
    }

    void unregister(HvTransformerTile t) {
        transformers.remove(t);
        dirty = true;
    }

    public void invalidate() { dirty = true; }

    public Set<HvTransformerTile> transformers() { return transformers; }

    private int find(int i) {
        while (uf[i] != i) {
            uf[i] = uf[uf[i]];
            i = uf[i];
        }
        return i;
    }

    private void rebuild() {
        dirty = false;
        comp = new HashMap<>();
        int n = 0;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos start : adj.keySet()) {
            if (comp.containsKey(start)) continue;
            comp.put(start, n);
            queue.add(start);
            while (!queue.isEmpty()) for (BlockPos o : adj.get(queue.poll())) if (comp.putIfAbsent(o, n) == null) queue.add(o);
            n++;
        }
        uf = new int[n];
        for (int i = 0; i < n; i++) uf[i] = i;
        for (HvTransformerTile t : transformers) {
            int first = -1;
            for (BlockPos b : t.bushings()) {
                Integer c = comp.get(b);
                if (c == null) continue;
                if (first < 0) first = c;
                else uf[find(c)] = find(first);
            }
            t.group = first;
        }
        for (HvTransformerTile t : transformers) if (t.group >= 0) t.group = find(t.group);
    }

    public int network(BlockPos connector) {
        if (dirty) rebuild();
        Integer c = comp.get(connector);
        return c == null ? -1 : find(c);
    }

    public List<HvTransformerTile> members(BlockPos connector) {
        int g = network(connector);
        List<HvTransformerTile> out = new ArrayList<>();
        if (g >= 0) for (HvTransformerTile t : transformers) if (t.group == g) out.add(t);
        return out;
    }

    int group(HvTransformerTile t) {
        if (dirty) rebuild();
        return t.group;
    }

    private void balance() {
        if (transformers.isEmpty()) return;
        if (dirty) rebuild();
        for (List<HvTransformerTile> l : groups.values()) l.clear();
        for (HvTransformerTile t : transformers) {
            t.moved = 0;
            if (t.group >= 0 && t.enabled() && !t.isInvalid()) groups.computeIfAbsent(t.group, k -> new ArrayList<>()).add(t);
        }
        for (List<HvTransformerTile> g : groups.values()) {
            double supply = 0, demand = 0;
            for (HvTransformerTile t : g) {
                if (t.stepUp()) supply += t.offer();
                else demand += t.want();
            }
            double moved = Math.min(supply, demand);
            if (moved <= 0) continue;
            double taken = 0;
            for (HvTransformerTile t : g) if (t.stepUp()) taken += t.take(t.offer() * moved / supply);
            double share = Math.min(1, taken / demand);
            for (HvTransformerTile t : g) if (!t.stepUp()) t.give(t.want() * share);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<BlockPos, Set<BlockPos>> e : adj.entrySet()) {
            for (BlockPos b : e.getValue()) {
                if (e.getKey().toLong() >= b.toLong()) continue;
                NBTTagCompound c = new NBTTagCompound();
                c.setLong("A", e.getKey().toLong());
                c.setLong("B", b.toLong());
                list.appendTag(c);
            }
        }
        tag.setTag("Links", list);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        adj.clear();
        links = 0;
        NBTTagList l = tag.getTagList("Links", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            BlockPos a = BlockPos.fromLong(c.getLong("A")), b = BlockPos.fromLong(c.getLong("B"));
            adj.computeIfAbsent(a, k -> new LinkedHashSet<>()).add(b);
            adj.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(a);
            links++;
        }
        dirty = true;
    }

    public static void stopped() {
        ACTIVE.clear();
        SYNCED.clear();
    }

    @Mod.EventBusSubscriber(modid = MDG.MODID)
    public static final class Events {
        @SubscribeEvent
        public static void worldTick(TickEvent.WorldTickEvent e) {
            if (e.phase != TickEvent.Phase.END || e.world.isRemote) return;
            HvLines h = ACTIVE.get(e.world);
            if (h != null) h.balance();
        }

        @SubscribeEvent
        public static void serverTick(TickEvent.ServerTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            net.minecraft.server.MinecraftServer server = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server == null || server.getTickCounter() % 20 != 0) return;
            for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
                long[] last = SYNCED.get(p.getUniqueID());
                BlockPos at = p.getPosition();
                if (last != null && last[0] == p.dimension && BlockPos.fromLong(last[1]).distanceSq(at) < 96 * 96) continue;
                SYNCED.put(p.getUniqueID(), new long[]{p.dimension, at.toLong()});
                ModNetwork.CH.sendTo(new ModNetwork.HvSync(0, get(p.world).near(at, 320)), p);
            }
        }
    }
}
