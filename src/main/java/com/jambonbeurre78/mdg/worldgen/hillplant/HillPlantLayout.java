package com.jambonbeurre78.mdg.worldgen.hillplant;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;

/**
 * Where one hill plant stands: centre (the design's ref point), rotation (design north = uphill), foot level, rise and
 * the pipeline heights. Plan: per design column, the terrace top, the earthworks limit (cut slopes 6 in 8 around pads
 * and the road) and the retaining wall base.
 * Modified: a final class instead of a record; NBT instead of CompoundTag.
 * 1.12.2 port of upstream hillplant/HillPlantLayout; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HillPlantLayout {
    public static final int MARGIN = 34, WALL = 8, NONE = Integer.MIN_VALUE;
    public static final int RISE = HillPlantData.get().fixedRise > 0 ? HillPlantData.get().fixedRise : 50;
    static final int REF_X = HillPlantData.get().refX, REF_Z = HillPlantData.get().refZ;

    public final int cx, cz, foot, rise;
    public final Rotation rotation;
    public final int[] pipe;

    public HillPlantLayout(int cx, int cz, Rotation rotation, int foot, int rise, int[] pipe) {
        this.cx = cx;
        this.cz = cz;
        this.rotation = rotation;
        this.foot = foot;
        this.rise = rise;
        this.pipe = pipe;
    }

    public BlockPos world(int dx, int y, int dz) {
        BlockPos r = new BlockPos(dx - REF_X, 0, dz - REF_Z).rotate(rotation);
        return new BlockPos(cx + r.getX(), y, cz + r.getZ());
    }

    public int[] design(int wx, int wz) {
        BlockPos r = new BlockPos(wx - cx, 0, wz - cz).rotate(inverse(rotation));
        return new int[]{r.getX() + REF_X, r.getZ() + REF_Z};
    }

    public static Rotation inverse(Rotation r) {
        return r == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90 : r == Rotation.COUNTERCLOCKWISE_90 ? Rotation.CLOCKWISE_90 : r;
    }

    public int level(HillPlantData.Pad p) { return foot + padRel(rise, p); }

    static int padRel(int rise, HillPlantData.Pad p) {
        HillPlantData d = HillPlantData.get();
        return d.fixedRise > 0 ? p.y - d.valley : (int) Math.round(rise * p.t);
    }

    public Plan plan() { return Plan.of(rise); }

    public NBTTagCompound save(NBTTagCompound t) {
        t.setInteger("X", cx);
        t.setInteger("Z", cz);
        t.setInteger("Rot", rotation.ordinal());
        t.setInteger("Y", foot);
        t.setInteger("Rise", rise);
        t.setIntArray("Pipe", pipe);
        return t;
    }

    public static HillPlantLayout load(NBTTagCompound t) {
        return new HillPlantLayout(t.getInteger("X"), t.getInteger("Z"), Rotation.values()[t.getInteger("Rot") & 3], t.getInteger("Y"), t.getInteger("Rise"), t.getIntArray("Pipe"));
    }

    /** earthworks: how far the ground may drop d columns away from a pad (6 in 8) */
    public static int cut(int d) { return d <= 0 ? 0 : d / 8 * 6 + Math.min(6, d % 8); }

    /** distance outside a box, given the overshoot on each axis (0 inside) */
    static int distance(int dx, int dz) {
        if (dx <= 0 && dz <= 0) return 0;
        dx = Math.max(dx, 0);
        dz = Math.max(dz, 0);
        return (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
    }

    /** pipeline heights along design x, from the pipe pad down to the manifold, clear of the (final) ground */
    public static int[] pipeline(int foot, int rise, IntBinaryOperator natural) {
        HillPlantData data = HillPlantData.get();
        Plan plan = Plan.of(rise);
        HillPlantData.Pad t3 = data.pad(data.pipePad);
        int n = data.pipeX1 - data.pipeX0 + 1;
        int[] y = new int[n];
        int prev = foot + padRel(rise, t3) + 1;
        for (int i = 0; i < n; i++) {
            int dx = data.pipeX0 + i, v;
            if (dx <= t3.x1) v = prev;
            else {
                int c = plan.index(dx, data.pipeZ);
                int ground = foot + plan.finalRel(c, natural.applyAsInt(dx, data.pipeZ) - foot);
                v = Math.min(prev, Math.max(ground + data.clearance, foot + data.manifold));
            }
            y[i] = v;
            prev = v;
        }
        return y;
    }

    /** a pipeline cell: type 0 pipe, 1 support post (down to the ground), 2 girder */
    public static final class PipeCell {
        public final int dx, y, dz, type;

        PipeCell(int dx, int y, int dz, int type) {
            this.dx = dx;
            this.y = y;
            this.dz = dz;
            this.type = type;
        }
    }

    public List<PipeCell> pipeCells() {
        HillPlantData data = HillPlantData.get();
        HillPlantData.Pad t3 = data.pad(data.pipePad);
        List<PipeCell> out = new ArrayList<>();
        if (pipe.length == 0) return out;
        int z = data.pipeZ, prev = pipe[0];
        for (int i = 0; i < pipe.length; i++) {
            int dx = data.pipeX0 + i, y = pipe[i];
            for (int yy = y; yy <= Math.max(y, prev); yy++) out.add(new PipeCell(dx, yy, z, 0));
            if (dx > t3.x1 && dx % data.supports == 0 && dx < data.pipeX1) {
                out.add(new PipeCell(dx, y - 1, z, 1));
                out.add(new PipeCell(dx, y, z - 1, 2));
                out.add(new PipeCell(dx, y, z + 1, 2));
            }
            prev = y;
        }
        int low = foot + data.manifold;
        for (int yy = low; yy < pipe[pipe.length - 1]; yy++) out.add(new PipeCell(data.pipeX1, yy, z, 0));
        for (int zz = z + 1; zz < data.stationZ; zz++) out.add(new PipeCell(data.pipeX1, low, zz, 0));
        return out;
    }

    public static final class Plan {
        private static final Map<Integer, Plan> CACHE = new ConcurrentHashMap<>();
        private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        public final int x0, z0, w, d;
        public final int[] top, kind, limit, wallBase;

        public static Plan of(int rise) { return CACHE.computeIfAbsent(rise, Plan::new); }

        public int index(int dx, int dz) {
            int i = dx - x0, k = dz - z0;
            return i >= 0 && k >= 0 && i < w && k < d ? i + k * w : -1;
        }

        private Plan(int rise) {
            HillPlantData data = HillPlantData.get();
            x0 = -MARGIN;
            z0 = -MARGIN;
            w = data.sizeX + 2 * MARGIN;
            d = data.sizeZ + 2 * MARGIN;
            top = new int[w * d];
            kind = new int[w * d];
            limit = new int[w * d];
            wallBase = new int[w * d];
            Arrays.fill(top, NONE);
            Arrays.fill(limit, Integer.MAX_VALUE);
            Arrays.fill(wallBase, Integer.MAX_VALUE);
            List<int[]> road = new ArrayList<>();
            for (int dz = 0; dz < data.sizeZ; dz++) {
                for (int dx = 0; dx < data.sizeX; dx++) {
                    int i = index(dx, dz);
                    HillPlantData.Pad p = data.padAt(dx, dz);
                    if (p != null) {
                        top[i] = padRel(rise, p);
                        kind[i] = 0;
                    } else {
                        int t = data.roadT[dx + dz * data.sizeX];
                        if (t >= 0) {
                            int half = (int) Math.round(2.0 * rise * t / 10000.0);
                            int k = data.roadKind[dx + dz * data.sizeX];
                            top[i] = Math.floorDiv(half, 2);
                            kind[i] = k == 3 ? 3 : k + (half % 2 != 0 ? 8 : 0);
                            road.add(new int[]{dx, dz, top[i] + (half % 2 != 0 ? 1 : 0)});
                        }
                    }
                }
            }
            for (int k = 0; k < d; k++) {
                for (int i = 0; i < w; i++) {
                    int c = i + k * w;
                    if (top[c] != NONE) continue;
                    int dxx = i + x0, dz = k + z0;
                    for (HillPlantData.Pad p : data.pads) {
                        int dist = distance(Math.max(p.x0 - dxx, dxx - p.x1), Math.max(p.z0 - dz, dz - p.z1));
                        if (dist <= MARGIN) limit[c] = Math.min(limit[c], padRel(rise, p) + WALL + cut(dist - 1));
                    }
                }
            }
            int R = 16;
            for (int[] r : road) {
                for (int ddz = -R; ddz <= R; ddz++) {
                    for (int ddx = -R; ddx <= R; ddx++) {
                        int c = index(r[0] + ddx, r[1] + ddz);
                        if (c < 0 || top[c] != NONE) continue;
                        int dist = (int) Math.round(Math.sqrt(ddx * ddx + ddz * ddz));
                        if (dist <= R) limit[c] = Math.min(limit[c], r[2] + 3 + cut(dist - 1));
                    }
                }
            }
            for (int k = 0; k < d; k++) {
                for (int ix = 0; ix < w; ix++) {
                    int c = ix + k * w;
                    if (top[c] != NONE) continue;
                    for (int[] o : N4) {
                        int n = index(ix + x0 + o[0], k + z0 + o[1]);
                        if (n >= 0 && top[n] != NONE) wallBase[c] = Math.min(wallBase[c], top[n] + ((kind[n] & 8) != 0 ? 1 : 0));
                    }
                }
            }
        }

        public boolean pad(int c) { return c >= 0 && top[c] != NONE; }

        public int finalRel(int c, int natRel) {
            if (c < 0) return natRel;
            return top[c] != NONE ? top[c] : Math.min(natRel, limit[c]);
        }

        public boolean padEdge(int dx, int dz) {
            int c = index(dx, dz);
            if (!pad(c)) return false;
            for (int[] o : N4) {
                int n = index(dx + o[0], dz + o[1]);
                if (!pad(n) || top[n] < top[c]) return true;
            }
            return false;
        }
    }
}
