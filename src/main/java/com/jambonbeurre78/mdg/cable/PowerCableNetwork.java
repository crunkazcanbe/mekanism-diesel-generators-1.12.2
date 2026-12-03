package com.jambonbeurre78.mdg.cable;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.*;

/**
 * A connected set of cables. It buffers up to its widest cable's rating and moves energy from sources (give-only
 * handlers, or whoever pushed in) to consumers, each path limited by its narrowest cable (widest-path search from the
 * sources and from the sinks, Dijkstra on the minimum rating). One cable per network per tick runs the transfer.
 * Modified for the 1.12.2 port (FE only); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class PowerCableNetwork {
    final Set<BlockPos> cables;
    final List<End> ends;
    private final Map<BlockPos, Integer> index;
    private final int[] rating;
    private final int[][] adj;
    final int capacity;
    int stored;
    long lastTick = -1;
    int moved;
    long movedTotal;
    int turn;
    private final Map<BlockPos, Long> senders = new HashMap<>();
    private final BitSet sources = new BitSet(), sinks = new BitSet();
    private boolean dirty = true, sinksKnown;
    private int[] outWidth, inWidth;
    private int[][] outChain, inChain;
    private final Map<Integer, Integer> outUsed = new HashMap<>(), inUsed = new HashMap<>(), inUsedEnd = new HashMap<>();
    private long inTick = -1;
    private static final Map<World, Map<BlockPos, PowerCableNetwork>> CACHE = new WeakHashMap<>();
    private static final Map<World, Map<BlockPos, PowerCableNetwork>> STALE = new WeakHashMap<>();
    private static final int[] NO_CHAIN = new int[0];

    static final class End {
        final BlockPos cable;
        final int node;
        final EnumFacing side;

        End(BlockPos cable, int node, EnumFacing side) {
            this.cable = cable;
            this.node = node;
            this.side = side;
        }

        BlockPos block() { return cable.offset(side); }
    }

    private PowerCableNetwork(Set<BlockPos> cables, List<End> ends, Map<BlockPos, Integer> index, int[] rating, int[][] adj, int capacity) {
        this.cables = cables;
        this.ends = ends;
        this.index = index;
        this.rating = rating;
        this.adj = adj;
        this.capacity = capacity;
    }

    /** the cable layout changed: drop every cached network (their stored energy carries over to the rebuilt ones) */
    public static void invalidate(World world) {
        Map<BlockPos, PowerCableNetwork> m = CACHE.get(world);
        if (m == null || m.isEmpty()) return;
        Map<BlockPos, PowerCableNetwork> stale = STALE.computeIfAbsent(world, w -> new HashMap<>());
        for (Map.Entry<BlockPos, PowerCableNetwork> e : m.entrySet()) if (e.getValue().stored > 0) stale.putIfAbsent(e.getKey(), e.getValue());
        m.clear();
    }

    public static PowerCableNetwork of(World world, BlockPos pos) {
        Map<BlockPos, PowerCableNetwork> m = CACHE.computeIfAbsent(world, w -> new HashMap<>());
        PowerCableNetwork net = m.get(pos);
        if (net != null) return net;
        net = build(world, pos);
        for (BlockPos p : net.cables) m.put(p, net);
        Map<BlockPos, PowerCableNetwork> stale = STALE.get(world);
        if (stale != null && !stale.isEmpty()) {
            Set<PowerCableNetwork> taken = new HashSet<>();
            for (BlockPos p : net.cables) {
                PowerCableNetwork old = stale.remove(p);
                if (old != null && taken.add(old)) {
                    net.stored += old.stored;
                    old.stored = 0;
                }
            }
            net.stored = Math.min(net.stored, net.capacity);
            stale.values().removeIf(o -> o.stored <= 0);
        }
        return net;
    }

    private static PowerCableNetwork build(World world, BlockPos start) {
        Map<BlockPos, Integer> index = new HashMap<>();
        List<BlockPos> order = new ArrayList<>();
        List<Integer> ratings = new ArrayList<>();
        List<int[]> links = new ArrayList<>();
        List<End> ends = new ArrayList<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        index.put(start, 0);
        order.add(start);
        int cap = 0;
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            int i = index.get(p);
            Block b = world.getBlockState(p).getBlock();
            if (!(b instanceof PowerCableBlock)) {
                ratings.add(0);
                continue;
            }
            PowerCableBlock cb = (PowerCableBlock) b;
            ratings.add(cb.fePerTick());
            cap = Math.max(cap, cb.fePerTick());
            TileEntity te = world.getTileEntity(p);
            PowerCableTile be = te instanceof PowerCableTile ? (PowerCableTile) te : null;
            for (EnumFacing d : EnumFacing.values()) {
                if (be != null && be.closed(d)) continue;
                BlockPos n = p.offset(d);
                if (!world.isBlockLoaded(n)) continue;
                if (world.getBlockState(n).getBlock() instanceof PowerCableBlock) {
                    TileEntity nt = world.getTileEntity(n);
                    if (nt instanceof PowerCableTile && ((PowerCableTile) nt).closed(d.getOpposite())) continue;
                    Integer j = index.get(n);
                    if (j == null) {
                        j = order.size();
                        index.put(n, j);
                        order.add(n);
                        todo.add(n);
                    }
                    links.add(new int[]{i, j});
                } else if (PowerCableBlock.powered(world, n, d.getOpposite())) {
                    ends.add(new End(p, i, d));
                }
            }
        }
        int n = order.size();
        int[] rating = new int[n];
        for (int i = 0; i < n; i++) rating[i] = ratings.get(i);
        int[] deg = new int[n];
        for (int[] l : links) deg[l[0]]++;
        int[][] adj = new int[n][];
        for (int i = 0; i < n; i++) adj[i] = new int[deg[i]];
        for (int[] l : links) adj[l[0]][--deg[l[0]]] = l[1];
        return new PowerCableNetwork(new HashSet<>(order), ends, index, rating, adj, cap);
    }

    private void widest(BitSet from, int[] width, int[][] chain) {
        Arrays.fill(width, 0);
        Arrays.fill(chain, NO_CHAIN);
        PriorityQueue<int[]> pq = new PriorityQueue<>((a, b) -> Integer.compare(b[1], a[1]));
        for (int s = from.nextSetBit(0); s >= 0; s = from.nextSetBit(s + 1)) {
            width[s] = rating[s];
            pq.add(new int[]{s, rating[s]});
        }
        while (!pq.isEmpty()) {
            int[] top = pq.poll();
            int u = top[0];
            if (top[1] < width[u]) continue;
            for (int v : adj[u]) {
                int w = Math.min(width[u], rating[v]);
                if (w <= width[v]) continue;
                width[v] = w;
                if (rating[v] < width[u]) {
                    int[] c = Arrays.copyOf(chain[u], chain[u].length + 1);
                    c[c.length - 1] = v;
                    chain[v] = c;
                } else chain[v] = chain[u];
                pq.add(new int[]{v, w});
            }
        }
    }

    private void paths(World world) {
        if (!sinksKnown) {
            sinksKnown = true;
            for (End e : ends) {
                IEnergyStorage h = handler(world, e);
                if (h == null) continue;
                if (sourceOnly(h)) sources.set(e.node);
                else if (h.canReceive()) sinks.set(e.node);
            }
            dirty = true;
        }
        if (!dirty) return;
        dirty = false;
        int n = rating.length;
        outWidth = new int[n];
        inWidth = new int[n];
        outChain = new int[n][];
        inChain = new int[n][];
        if (sources.isEmpty()) {
            System.arraycopy(rating, 0, outWidth, 0, n);
            Arrays.fill(outChain, NO_CHAIN);
        } else widest(sources, outWidth, outChain);
        if (sinks.isEmpty()) {
            System.arraycopy(rating, 0, inWidth, 0, n);
            Arrays.fill(inChain, NO_CHAIN);
        } else widest(sinks, inWidth, inChain);
    }

    private int inRoom(int node) {
        int room = inWidth[node] - inUsedEnd.getOrDefault(node, 0);
        for (int g : inChain[node]) room = Math.min(room, rating[g] - inUsed.getOrDefault(g, 0));
        return Math.max(0, room);
    }

    private void tookIn(int node, int fe) {
        if (fe <= 0) return;
        inUsedEnd.merge(node, fe, Integer::sum);
        for (int g : inChain[node]) inUsed.merge(g, fe, Integer::sum);
    }

    private void newInTick(long now) {
        if (inTick == now) return;
        inTick = now;
        inUsed.clear();
        inUsedEnd.clear();
    }

    private int outRoom(int node, int got) {
        int room = outWidth[node] - got;
        for (int g : outChain[node]) room = Math.min(room, rating[g] - outUsed.getOrDefault(g, 0));
        return Math.max(0, room);
    }

    public int capacity() { return capacity; }

    public int stored() { return stored; }

    public int sectionLimit(World world, BlockPos pos) {
        Integer i = index.get(pos);
        if (i == null) return 0;
        paths(world);
        return outWidth[i];
    }

    int receive(World world, BlockPos cable, @Nullable BlockPos from, int max, boolean simulate) {
        Integer node = index.get(cable);
        if (node == null) return 0;
        newInTick(world.getTotalWorldTime());
        if (!simulate && !sources.get(node)) {
            sources.set(node);
            dirty = true;
        }
        paths(world);
        int r = Math.max(0, Math.min(Math.min(max, capacity - stored), inRoom(node)));
        if (!simulate && r > 0) {
            stored += r;
            tookIn(node, r);
            if (from != null) senders.put(from.toImmutable(), world.getTotalWorldTime());
        }
        return r;
    }

    @Nullable
    private static IEnergyStorage handler(World world, End e) {
        BlockPos b = e.block();
        return com.jambonbeurre78.mdg.compat.gt.GtEnergy.target(world, b, e.side.getOpposite());      // FE, or GregTech EU
    }

    private static boolean sourceOnly(IEnergyStorage h) { return h.canExtract() && !h.canReceive(); }

    static void tick(World world, BlockPos pos) {
        PowerCableNetwork net = of(world, pos);
        long now = world.getTotalWorldTime();
        if (net.lastTick == now) return;
        net.lastTick = now;
        net.transfer(world, now);
    }

    private void transfer(World world, long now) {
        moved = 0;
        if (ends.isEmpty()) return;
        senders.values().removeIf(t -> now - t > 1);
        newInTick(now);
        List<IEnergyStorage> src = new ArrayList<>(), dst = new ArrayList<>();
        List<Integer> srcNode = new ArrayList<>(), dstNode = new ArrayList<>();
        Set<BlockPos> fed = new HashSet<>();
        BitSet sinkNow = new BitSet();
        for (End e : ends) {
            IEnergyStorage h = handler(world, e);
            if (h == null) continue;
            if (sourceOnly(h)) {
                src.add(h);
                srcNode.add(e.node);
                if (!sources.get(e.node)) {
                    sources.set(e.node);
                    dirty = true;
                }
            } else if (h.canReceive()) {
                sinkNow.set(e.node);
                if (!senders.containsKey(e.block()) && fed.add(e.block())) {
                    dst.add(h);
                    dstNode.add(e.node);
                }
            }
        }
        if (!sinkNow.equals(sinks) || !sinksKnown) {
            sinks.clear();
            sinks.or(sinkNow);
            sinksKnown = true;
            dirty = true;
        }
        paths(world);
        turn++;
        for (int i = 0; i < src.size() && stored < capacity; i++) {
            int k = (i + turn) % src.size(), node = srcNode.get(k);
            int want = Math.min(capacity - stored, inRoom(node));
            if (want <= 0) continue;
            int got = Math.max(0, Math.min(want, src.get(k).extractEnergy(want, false)));
            stored += got;
            tookIn(node, got);
        }
        stored = Math.min(stored, capacity);
        if (dst.isEmpty() || stored <= 0) return;
        outUsed.clear();
        int n = dst.size(), left = stored;
        int[] got = new int[n];
        boolean[] done = new boolean[n];
        for (int pass = 0; pass < 4 && left > 0; pass++) {
            int open = 0;
            for (boolean d : done) if (!d) open++;
            if (open == 0) break;
            for (int k = 0; k < n && left > 0; k++) {
                int ix = (k + turn) % n;
                if (done[ix]) continue;
                int node = dstNode.get(ix);
                int share = Math.max(1, left / open--);
                int offer = Math.min(share, outRoom(node, got[ix]));
                int t = offer <= 0 ? 0 : Math.max(0, Math.min(offer, dst.get(ix).receiveEnergy(offer, false)));
                if (t < share) done[ix] = true;
                got[ix] += t;
                left -= t;
                for (int g : outChain[node]) outUsed.merge(g, t, Integer::sum);
            }
        }
        moved = stored - left;
        movedTotal += moved;
        stored = left;
    }

    public static ITextComponent status(World world, BlockPos pos) {
        PowerCableNetwork net = of(world, pos);
        int gives = 0, fed = 0;
        for (End e : net.ends) {
            IEnergyStorage h = handler(world, e);
            com.jambonbeurre78.mdg.MDG.LOG.info("cable end {} -> {}: {}", e.block(), world.getBlockState(e.block()).getBlock().getRegistryName(), h == null ? "no handler" : sourceOnly(h) ? "gives" : "fed " + h.getEnergyStored() + "/" + h.getMaxEnergyStored());
            if (h == null) continue;
            if (sourceOnly(h)) gives++;
            else fed++;
        }
        return new TextComponentTranslation("message.mekanismdieselgenerators.cable.status", net.cables.size(), gives, fed,
                fmt(world.getTotalWorldTime() - net.lastTick <= 2 ? net.moved : 0), fmt(net.capacity), fmt(net.capacity / 4), fmt(net.sectionLimit(world, pos)));
    }

    static String fmt(long v) { return String.format(Locale.ROOT, "%,d", v).replace(',', ' '); }
}
