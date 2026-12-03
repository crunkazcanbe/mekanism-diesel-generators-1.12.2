package com.jambonbeurre78.mdg.hv;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/**
 * Pylon-to-pylon stringing: the phase conductors (or a yard's bushings) of two pylons, sorted across the line, joined
 * one to one, then the earth wires.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HvPylonWiring {
    private HvPylonWiring() {}

    public static final class Result {
        public final int strung, tooFar, already, noWire, phasesA, phasesB, earthA, earthB;

        Result(int strung, int tooFar, int already, int noWire, int phasesA, int phasesB, int earthA, int earthB) {
            this.strung = strung;
            this.tooFar = tooFar;
            this.already = already;
            this.noWire = noWire;
            this.phasesA = phasesA;
            this.phasesB = phasesB;
            this.earthA = earthA;
            this.earthB = earthB;
        }

        public boolean mismatch() { return phasesA != phasesB || earthA != earthB; }
    }

    private static EnumFacing wayOf(BlockPos a, BlockPos b) {
        int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ();
        return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? EnumFacing.EAST : EnumFacing.WEST) : (dz >= 0 ? EnumFacing.SOUTH : EnumFacing.NORTH);
    }

    private static int across(BlockPos p, EnumFacing way) {
        EnumFacing c = way.rotateY();
        return p.getX() * c.getXOffset() + p.getZ() * c.getZOffset();
    }

    public static List<List<BlockPos>> conductors(HvPylons.Pylon p, EnumFacing way) {
        HvTemplate t = HvTemplate.get(p.template);
        Rotation rot = HvTemplate.turn(p.heading);
        List<BlockPos> phases = new ArrayList<>(), earth = new ArrayList<>();
        if (t != null) {
            if (p.transformer()) for (int[] b : t.bushings) phases.add(HvTemplate.at(p.origin, rot, b));
            else for (Map.Entry<String, int[]> e : t.connectors.entrySet()) (e.getKey().startsWith("earth") ? earth : phases).add(HvTemplate.at(p.origin, rot, e.getValue()));
            Comparator<BlockPos> order = Comparator.<BlockPos>comparingInt(q -> across(q, way)).thenComparingInt(BlockPos::getY);
            phases.sort(order);
            earth.sort(order);
        }
        return Arrays.asList(phases, earth);
    }

    public static Result string(World world, HvPylons.Pylon a, HvPylons.Pylon b, int budget) {
        EnumFacing way = wayOf(a.origin, b.origin);
        List<List<BlockPos>> ca = conductors(a, way), cb = conductors(b, way);
        int strung = 0, far = 0, already = 0, none = 0;
        HvLines lines = HvLines.get(world);
        for (int g = 0; g < 2; g++) {
            int n = Math.min(ca.get(g).size(), cb.get(g).size());
            for (int i = 0; i < n; i++) {
                BlockPos x = ca.get(g).get(i), y = cb.get(g).get(i);
                if (!world.isBlockLoaded(x) || !world.isBlockLoaded(y) || !HvConnectorBlock.linkable(world.getBlockState(x)) || !HvConnectorBlock.linkable(world.getBlockState(y)))
                    continue;
                if (lines.linked(x, y)) already++;
                else if (strung >= budget) none++;
                else if (HvLine.span(x, world.getBlockState(x), y, world.getBlockState(y)) > HvLine.maxSpan(world, x, world.getBlockState(x), y, world.getBlockState(y)))
                    far++;
                else if (lines.degree(x) < HvWireItem.MAX_WIRES_PER_CONNECTOR && lines.degree(y) < HvWireItem.MAX_WIRES_PER_CONNECTOR && lines.link(x, y)) strung++;
            }
        }
        return new Result(strung, far, already, none, ca.get(0).size(), cb.get(0).size(), ca.get(1).size(), cb.get(1).size());
    }
}
