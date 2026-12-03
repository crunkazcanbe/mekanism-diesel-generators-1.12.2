package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Stringing wires: span limits (long spans need a 4+ insulator string or an earth peak), matching conductors across
 * two pylons, placing pylons / transformer yards, and a whole line (step-up, towers every 40 / 60 blocks, step-down).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HvLine {
    private HvLine() {}

    public static boolean string(World world, BlockPos a, BlockPos b) {
        if (!world.isBlockLoaded(a) || !world.isBlockLoaded(b)) return false;
        IBlockState sa = world.getBlockState(a), sb = world.getBlockState(b);
        if (!HvConnectorBlock.linkable(sa) || !HvConnectorBlock.linkable(sb)) return false;
        return span(a, sa, b, sb) <= maxSpan(world, a, sa, b, sb) && HvLines.get(world).link(a, b);
    }

    public static int maxSpan(IBlockAccess world, BlockPos a, IBlockState sa, BlockPos b, IBlockState sb) {
        return isLong(world, a, sa) && isLong(world, b, sb) ? Math.max(Config.HV_MAX_SPAN, Config.HV_MAX_SPAN_XL) : Config.HV_MAX_SPAN;
    }

    private static boolean isLong(IBlockAccess world, BlockPos p, IBlockState s) {
        HvConnectorBlock.Kind k = HvConnectorBlock.kindOf(s);
        if (k == HvConnectorBlock.Kind.EARTH) return true;
        if (k != HvConnectorBlock.Kind.HANG_BOT) return false;
        int n = 1;
        BlockPos q = p.up();
        while (n < 8) {
            HvConnectorBlock.Kind uk = HvConnectorBlock.kindOf(world.getBlockState(q));
            if (uk != HvConnectorBlock.Kind.HANG_MID && uk != HvConnectorBlock.Kind.HANG_TOP) break;
            n++;
            q = q.up();
        }
        return n >= 4;
    }

    public static double span(BlockPos a, IBlockState sa, BlockPos b, IBlockState sb) {
        return HvConnectorBlock.attach(a, sa).distanceTo(HvConnectorBlock.attach(b, sb));
    }

    private static int acrossOf(BlockPos p, EnumFacing across) { return p.getX() * across.getXOffset() + p.getZ() * across.getZOffset(); }

    private static Comparator<Map.Entry<String, BlockPos>> earthLast(EnumFacing across) {
        return Comparator.<Map.Entry<String, BlockPos>>comparingInt(e -> e.getKey().startsWith("earth") ? 1 : 0).thenComparingInt(e -> acrossOf(e.getValue(), across));
    }

    public static List<BlockPos> sortedAcross(HvTemplate.Placed p, EnumFacing heading) {
        List<Map.Entry<String, BlockPos>> l = new ArrayList<>(p.connectors.entrySet());
        l.sort(earthLast(heading.rotateY()));
        List<BlockPos> out = new ArrayList<>();
        for (Map.Entry<String, BlockPos> e : l) out.add(e.getValue());
        return out;
    }

    public static int stringPylons(World world, HvTemplate.Placed from, HvTemplate.Placed to, EnumFacing heading) {
        List<BlockPos> a = sortedAcross(from, heading), b = sortedAcross(to, heading);
        int n = 0;
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) if (string(world, a.get(i), b.get(i))) n++;
        return n;
    }

    public static int stringBushings(World world, HvTemplate.Placed transformer, HvTemplate.Placed pylon, EnumFacing heading) {
        EnumFacing across = heading.rotateY();
        List<BlockPos> a = new ArrayList<>(transformer.bushings);
        a.sort(Comparator.comparingInt(c -> acrossOf(c, across)));
        List<BlockPos> b = sortedAcross(pylon, heading);
        int n = 0;
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) if (string(world, a.get(i), b.get(i))) n++;
        return n;
    }

    @Nullable
    public static HvTemplate.Placed placePylon(World world, String name, BlockPos origin, EnumFacing heading) {
        HvTemplate t = HvTemplate.get(name);
        if (t == null) return null;
        HvPylons.get(world).register(name, origin, heading);
        return t.place(world, origin, HvTemplate.turn(heading), null);
    }

    @Nullable
    public static HvTemplate.Placed placeTransformer(World world, boolean up, boolean large, BlockPos origin, EnumFacing heading) {
        String name = up ? HvTemplate.STEP_UP : HvTemplate.STEP_DOWN;
        HvTemplate t = HvTemplate.get(name);
        if (t == null) return null;
        HvPylons.get(world).register(name, origin, heading);
        return t.place(world, origin, HvTemplate.turn(heading), ModBlocks.hvTerminal(up, large).getDefaultState());
    }

    /** a whole line: step-up at origin, towers, step-down at length; returns the two transformer terminals */
    @Nullable
    public static BlockPos[] buildLine(World world, BlockPos origin, EnumFacing heading, int length, boolean largeUp, boolean largeDown, boolean xl) {
        int n = Math.max(1, (int) Math.ceil(length / (xl ? 60.0 : 40.0)) - 1);
        HvTemplate.Placed up = placeTransformer(world, true, largeUp, origin, heading);
        List<HvTemplate.Placed> towers = new ArrayList<>();
        for (int i = 1; i <= n; i++) towers.add(placePylon(world, xl ? HvTemplate.XL : HvTemplate.MEDIUM, origin.offset(heading, length * i / (n + 1)), heading));
        HvTemplate.Placed down = placeTransformer(world, false, largeDown, origin.offset(heading, length), heading);
        if (up == null || down == null || towers.contains(null)) return null;
        stringBushings(world, up, towers.get(0), heading);
        for (int i = 0; i + 1 < towers.size(); i++) stringPylons(world, towers.get(i), towers.get(i + 1), heading);
        stringBushings(world, down, towers.get(n - 1), heading);
        return new BlockPos[]{up.terminal, down.terminal};
    }
}
