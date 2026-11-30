package com.jambonbeurre78.mdg.exhaust;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/**
 * Follows the exhaust from an engine's outlet through pipes, silencers and bulkheads to the stacks: length, bends,
 * silencers and leaks set the back-pressure efficiency; no open stack = fumes.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class ExhaustNetwork {
    public static final int MAX_PIPES = 96;

    private ExhaustNetwork() {}

    public static Result trace(World world, BlockPos outlet) {
        BlockPos start = outlet.up();
        if (!world.isBlockLoaded(start) || !(world.getBlockState(start).getBlock() instanceof ExhaustConnectable))
            return new Result(false, false, Collections.emptyList(), Collections.singletonList(outlet), 0, 0, 0);
        List<BlockPos> stacks = new ArrayList<>(), leaks = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int length = 0, bends = 0, silencers = 0;
        while (!queue.isEmpty() && length < MAX_PIPES) {
            BlockPos p = queue.poll();
            if (!world.isBlockLoaded(p)) continue;
            IBlockState s = world.getBlockState(p);
            Block b = s.getBlock();
            if (b instanceof ExhaustStackBlock || b instanceof ExhaustOutletBlock) {
                stacks.add(p);
            } else if (b instanceof ExhaustInlineBlock) {
                length++;
                if (((ExhaustInlineBlock) b).kind == ExhaustInlineBlock.Kind.SILENCER) silencers++;
                EnumFacing.Axis axis = s.getValue(ExhaustInlineBlock.AXIS);
                for (EnumFacing d : EnumFacing.VALUES) {
                    if (d.getAxis() != axis) continue;
                    BlockPos n = p.offset(d);
                    if (n.equals(outlet)) continue;
                    if (!ExhaustConnectable.canConnect(world, p, d)) leaks.add(p);
                    else if (seen.add(n)) queue.add(n);
                }
            } else if (b instanceof ExhaustPipeBlock) {
                length++;
                int conns = ExhaustPipeBlock.connections(world, p);
                if (conns <= 1) leaks.add(p);                      // an open pipe end
                if (conns == 2 && !ExhaustPipeBlock.isStraight(world, p)) bends++;
                for (EnumFacing d : EnumFacing.VALUES) {
                    if (!ExhaustConnectable.canConnect(world, p, d)) continue;
                    BlockPos n = p.offset(d);
                    if (!n.equals(outlet) && seen.add(n)) queue.add(n);
                }
            }
        }
        boolean outside = false;
        for (BlockPos st : stacks) {
            IBlockState ss = world.getBlockState(st);
            if (ss.getBlock() instanceof ExhaustOutletBlock ? ExhaustOutletBlock.outside(world, st, ss) : world.getHeight(st.getX(), st.getZ()) <= st.getY() + 1) {
                outside = true;
                break;
            }
        }
        return new Result(!stacks.isEmpty(), outside, stacks, leaks, length, bends, silencers);
    }

    public static final class Result {
        public final boolean connected, stackOutside;
        public final List<BlockPos> stacks, leaks;
        public final int length, bends, silencers;

        public Result(boolean connected, boolean stackOutside, List<BlockPos> stacks, List<BlockPos> leaks, int length, int bends, int silencers) {
            this.connected = connected;
            this.stackOutside = stackOutside;
            this.stacks = stacks;
            this.leaks = leaks;
            this.length = length;
            this.bends = bends;
            this.silencers = silencers;
        }

        public double efficiency() {
            if (!connected) return 0.7;
            return Math.max(0.8, 1 - 0.003 * Math.max(0, length - 16) - 0.008 * bends - 0.015 * silencers);
        }

        public boolean polluting() { return !connected || !leaks.isEmpty() || !stackOutside; }
    }
}
