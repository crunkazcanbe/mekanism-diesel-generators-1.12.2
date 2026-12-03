package com.jambonbeurre78.mdg.pipe;

import com.jambonbeurre78.mdg.Config;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.*;

/**
 * A connected run of pipes: its outlets (handlers that only give) feed everything else that takes the fluid, round-robin,
 * "surplus only" sinks last; the budget is pipeRate x the slowest pipe's share. One pipe per network (the lowest
 * position) runs the transfer each tick.
 * Modified for the 1.12.2 port: Forge 1.12 IFluidHandler; no window fluid rendering yet.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class FluidPipeNetwork {
    final BlockPos first;
    final Set<BlockPos> pipes;
    final List<End> ends;
    long lastTick = -1, extTick = -1;
    float rate = 1;
    int moved, turn, extIn, extOut;
    private static final Map<World, Map<BlockPos, FluidPipeNetwork>> CACHE = new WeakHashMap<>();

    private FluidPipeNetwork(BlockPos first, Set<BlockPos> pipes, List<End> ends) {
        this.first = first;
        this.pipes = pipes;
        this.ends = ends;
    }

    static final class End {
        final BlockPos pipe;
        final EnumFacing side;

        End(BlockPos pipe, EnumFacing side) {
            this.pipe = pipe;
            this.side = side;
        }

        BlockPos block() { return pipe.offset(side); }
    }

    public static void invalidate(World world) {
        Map<BlockPos, FluidPipeNetwork> m = CACHE.get(world);
        if (m != null) m.clear();
    }

    /** how many ends (ports) the network of the pipe at pos has */
    public static int ends(World world, BlockPos pos) { return of(world, pos).ends.size(); }

    static FluidPipeNetwork of(World world, BlockPos pos) {
        Map<BlockPos, FluidPipeNetwork> m = CACHE.computeIfAbsent(world, w -> new HashMap<>());
        FluidPipeNetwork net = m.get(pos);
        if (net != null) return net;
        net = build(world, pos);
        for (BlockPos p : net.pipes) m.put(p, net);
        return net;
    }

    private static FluidPipeNetwork build(World world, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        List<End> ends = new ArrayList<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        seen.add(start);
        BlockPos first = start;
        float minRate = 1;
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            if (p.toLong() < first.toLong()) first = p;
            IBlockState s = world.getBlockState(p);
            TileEntity te = world.getTileEntity(p);
            if (!(s.getBlock() instanceof FluidPipeBlock) || !(te instanceof FluidPipeTile)) continue;
            minRate = Math.min(minRate, ((FluidPipeBlock) s.getBlock()).rate);
            for (EnumFacing d : EnumFacing.values()) {
                String side = ((FluidPipeTile) te).side(d);
                if (side.equals("pipe")) {
                    BlockPos n = p.offset(d);
                    if (world.isBlockLoaded(n) && seen.add(n)) todo.add(n);
                } else if (side.equals("port")) {      // not the drawn-only blind / cap sides
                    ends.add(new End(p, d));
                }
            }
        }
        FluidPipeNetwork net = new FluidPipeNetwork(first, seen, ends);
        net.rate = minRate;
        return net;
    }

    @Nullable
    private static IFluidHandler handler(World world, End e) {
        BlockPos b = e.block();
        if (!world.isBlockLoaded(b)) return null;
        TileEntity te = world.getTileEntity(b);
        EnumFacing f = e.side.getOpposite();
        return te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f) ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f) : null;
    }

    /** gives but does not take back what it holds */
    private static boolean outletOnly(IFluidHandler h) {
        FluidStack f = h.drain(Integer.MAX_VALUE, false);
        return f != null && f.amount > 0 && h.fill(copy(f, 1), false) == 0;
    }

    private static FluidStack copy(FluidStack f, int amount) {
        FluidStack c = f.copy();
        c.amount = amount;
        return c;
    }

    private int extTurn;

    private int budget() { return Math.max(1, Math.round(Config.PIPE_RATE * rate)); }

    /** the pipe cells something pushed in through last tick / this tick, and how much each got in this tick */
    private Set<BlockPos> fillersPrev = new HashSet<>(), fillersNow = new HashSet<>();
    private final Map<BlockPos, Integer> filledNow = new HashMap<>();

    private void extReset(World world) {
        if (extTick == world.getTotalWorldTime()) return;
        extTick = world.getTotalWorldTime();
        extIn = extOut = 0;
        fillersPrev = fillersNow;
        fillersNow = new HashSet<>();
        filledNow.clear();
    }

    /** a fill from outside (another mod's pump, a machine pushing into the pipe): into the network's takers, one pipe budget per tick */
    int fillExternal(World world, BlockPos from, @Nullable FluidStack s, boolean doFill) {
        if (s == null || s.amount <= 0) return 0;
        extReset(world);
        // several pushers on one line (two pumps into a tiny header) share its budget instead of the first one each tick taking it all (upstream: round robin)
        int pushers = fillersPrev.size() + (fillersPrev.contains(from) ? 0 : 1), mine = (budget() + pushers - 1) / pushers;
        int left = Math.min(s.amount, Math.min(budget() - extIn, mine - filledNow.getOrDefault(from, 0))), done = 0;
        // as transfer(): takers share in turn, surplus-only takers (a flare's KO drum, a gas engine on the header) get what is left
        List<IFluidHandler> first = new ArrayList<>(), last = new ArrayList<>();
        for (End e : ends) {
            IFluidHandler h = handler(world, e);
            if (h != null) (h instanceof SurplusSink && ((SurplusSink) h).surplusOnly() ? last : first).add(h);
        }
        int rot = extTurn;
        if (doFill) extTurn++;
        for (int k = 0; k < first.size() && left > 0; k++) {
            int share = (left + first.size() - k - 1) / (first.size() - k);
            int n = first.get(Math.floorMod(k + rot, first.size())).fill(copy(s, share), doFill);
            done += n;
            left -= n;
        }
        if (!last.isEmpty()) Collections.rotate(last, Math.floorMod(rot, last.size()));      // surplus takers in turn too (both flares of a site burn)
        first.addAll(last);
        for (int k = 0; k < first.size() && left > 0; k++) {
            int n = first.get(k).fill(copy(s, left), doFill);
            done += n;
            left -= n;
        }
        if (doFill) {
            extIn += done;
            fillersNow.add(from);
            filledNow.merge(from, done, Integer::sum);
        }
        return Math.max(0, done);
    }

    /** a drain from outside: out of the network's outlets (want null = whatever the first outlet gives), one pipe budget per tick */
    @Nullable
    FluidStack drainExternal(World world, @Nullable FluidStack want, int max, boolean doDrain) {
        extReset(world);
        int left = Math.min(max, budget() - extOut);
        FluidStack got = null;
        // outlets first, then ends that give as well as take (a tank's port, an engine's oil drain that also takes fresh oil)
        for (int pass = 0; pass < 2; pass++) for (End e : ends) {
            if (left <= 0) break;
            IFluidHandler h = handler(world, e);
            if (h == null || outletOnly(h) != (pass == 0)) continue;
            FluidStack like = got != null ? got : want;
            FluidStack d = like == null ? h.drain(left, doDrain) : h.drain(copy(like, left), doDrain);
            if (d == null || d.amount <= 0 || got != null && !got.isFluidEqual(d)) continue;
            if (got == null) got = d.copy();
            else got.amount += d.amount;
            left -= d.amount;
        }
        if (doDrain && got != null) extOut += got.amount;
        return got;
    }

    static void tick(World world, BlockPos pos) {
        FluidPipeNetwork net = of(world, pos);
        if (!net.first.equals(pos) || net.lastTick == world.getTotalWorldTime()) return;
        net.lastTick = world.getTotalWorldTime();
        net.moved = net.transfer(world, net.budget());
    }

    int transfer(World world, int budget) {
        if (ends.isEmpty()) return 0;
        List<End> from = new ArrayList<>(), to = new ArrayList<>();
        List<IFluidHandler> src = new ArrayList<>(), dst = new ArrayList<>();
        for (End e : ends) {
            IFluidHandler h = handler(world, e);
            if (h == null) continue;
            if (outletOnly(h)) {
                from.add(e);
                src.add(h);
            }
            // an outlet still takes other fluids (an engine's oil port gives used oil, takes fresh oil): it is a destination for those
            to.add(e);
            dst.add(h);
        }
        if (src.isEmpty() || dst.isEmpty()) return 0;
        int left = budget;
        turn++;
        for (int i = 0; i < src.size() && left > 0; i++) {
            int si = (i + turn) % src.size();
            IFluidHandler s = src.get(si);
            FluidStack avail = s.drain(left, false);
            if (avail == null || avail.amount <= 0) continue;
            int n = dst.size();
            List<Integer> order = new ArrayList<>(n), last = new ArrayList<>();
            for (int k = 0; k < n; k++) {
                int di = (k + turn) % n;
                (dst.get(di) instanceof SurplusSink && ((SurplusSink) dst.get(di)).surplusOnly() ? last : order).add(di);
            }
            int firsts = order.size();
            order.addAll(last);
            for (int k = 0; k < n && left > 0 && avail != null && avail.amount > 0; k++) {
                int di = order.get(k);
                if (dst.get(di) == s || to.get(di).block().equals(from.get(si).block())) continue;
                int group = k < firsts ? firsts - k : n - k;
                int share = Math.max(1, Math.min(avail.amount, left) / Math.max(1, group));
                IFluidHandler d = dst.get(di);
                int can = d.fill(copy(avail, share), false);
                if (can <= 0) continue;
                FluidStack got = s.drain(copy(avail, can), true);
                if (got == null || got.amount <= 0) break;
                int put = d.fill(got, true);
                if (put < got.amount) s.fill(copy(got, got.amount - put), true);
                left -= put;
                avail = s.drain(left, false);
            }
        }
        return budget - left;
    }

    /** /mdg flows: one line per network - its first cell, size, last move, and every end (machine type @ controller, port, source / destination) */
    public static String describe(World world, BlockPos pos, java.util.Set<FluidPipeNetwork> done) {
        FluidPipeNetwork net = of(world, pos);
        if (!done.add(net)) return null;
        StringBuilder b = new StringBuilder("NET ").append(net.first.getX()).append(',').append(net.first.getY()).append(',').append(net.first.getZ())
                .append(" pipes ").append(net.pipes.size()).append(" moved ").append(world.getTotalWorldTime() - net.lastTick <= 2 ? net.moved : 0).append(':');
        for (End e : net.ends) {
            IFluidHandler h = handler(world, e);
            BlockPos at = e.block();
            TileEntity te = world.getTileEntity(at);
            IBlockState st = world.getBlockState(at);
            String what = (st.getBlock().getRegistryName() == null ? "?" : st.getBlock().getRegistryName().getPath()) + "@" + at.getX() + "," + at.getY() + "," + at.getZ() + "/" + e.side.getOpposite().getName();
            if (te instanceof com.jambonbeurre78.mdg.genset.TileFormedPart && st.getBlock() instanceof com.jambonbeurre78.mdg.genset.FormedPartBlock) {
                com.jambonbeurre78.mdg.genset.FormedPartBlock fb = (com.jambonbeurre78.mdg.genset.FormedPartBlock) st.getBlock();
                com.jambonbeurre78.mdg.genset.MachineData data = com.jambonbeurre78.mdg.genset.MachineData.get(fb.type);
                com.jambonbeurre78.mdg.genset.MachineData.Cell c = data.cell(fb.module.name(), ((com.jambonbeurre78.mdg.genset.TileFormedPart) te).cell());
                if (c != null) {
                    EnumFacing facing = st.getValue(com.jambonbeurre78.mdg.genset.FormedPartBlock.FACING);
                    BlockPos ctrl = com.jambonbeurre78.mdg.genset.Multiblock.toWorld(com.jambonbeurre78.mdg.genset.Multiblock.origin(at, facing, c.local), facing, data.controller);
                    com.jambonbeurre78.mdg.genset.MachineData.Port p = null;
                    for (com.jambonbeurre78.mdg.genset.MachineData.Port q : data.ports)
                        if (q.local.equals(c.local) && com.jambonbeurre78.mdg.genset.Multiblock.toWorld(facing, q.face) == e.side.getOpposite()) p = q;
                    what = fb.type.id() + "@" + ctrl.getX() + "," + ctrl.getY() + "," + ctrl.getZ() + "#" + (p == null ? "?" : data.ports.indexOf(p) + p.kind.name().toLowerCase(java.util.Locale.ROOT));
                }
            }
            FluidStack in = h == null ? null : h.drain(Integer.MAX_VALUE, false);
            b.append(' ').append(what).append(h == null ? "[none]" : outletOnly(h) ? "[src " + (in == null ? "" : in.getFluid().getName() + " " + in.amount) + "]" : "[dst]");
        }
        return b.toString();
    }

    public static ITextComponent status(World world, BlockPos pos) {
        FluidPipeNetwork net = of(world, pos);
        int pulls = 0, outs = 0;
        for (End e : net.ends) {
            IFluidHandler h = handler(world, e);
            com.jambonbeurre78.mdg.MDG.LOG.info("pipe end {} -> {} {}: {}", e.pipe, e.side, e.block(), h == null ? "no handler" : outletOnly(h) ? "source" : "destination");
            if (h == null) continue;
            if (outletOnly(h)) pulls++;
            else outs++;
        }
        return new TextComponentTranslation("message.mekanismdieselgenerators.pipe.status", net.pipes.size(), pulls, outs,
                world.getTotalWorldTime() - net.lastTick <= 2 ? net.moved : 0);
    }
}
