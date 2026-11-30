package com.jambonbeurre78.mdg.exhaust;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/** A block an exhaust pipe joins on that side. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public interface ExhaustConnectable {
    boolean connectsExhaust(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side);

    static boolean canConnect(IBlockAccess world, BlockPos from, EnumFacing dir) {
        BlockPos n = from.offset(dir);
        IBlockState s = world.getBlockState(n);
        return s.getBlock() instanceof ExhaustConnectable && ((ExhaustConnectable) s.getBlock()).connectsExhaust(world, n, s, dir.getOpposite());
    }
}
