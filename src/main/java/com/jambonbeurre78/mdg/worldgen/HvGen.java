package com.jambonbeurre78.mdg.worldgen;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.hv.HvLine;
import com.jambonbeurre78.mdg.hv.HvPylonWiring;
import com.jambonbeurre78.mdg.hv.HvPylons;
import com.jambonbeurre78.mdg.hv.HvTemplate;
import net.minecraft.block.material.Material;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Generated HV lines (cheap version of upstream hv/HvPlanner + HvLineStructure): every generated refinery site gets one
 * straight line of lattice towers to the nearest village (vanilla village grid, asked from the biome provider only),
 * or else to the next refinery site east / south, if it is within Config hvLineMaxLength. Planned once per site on
 * the server tick (no chunk loaded for it); each tower is built when its area is loaded, a few per tick inside the
 * worldgen time budget, and wired to the tower before it. Towers that would stand in water are left out.
 * New in the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class HvGen {
    static final byte PLANNED = 0, BUILT = 1, SKIPPED = 2;

    private HvGen() {}

    public static final class Data extends WorldSavedData {
        static final String NAME = MDG.MODID + "_hvlines";
        /** per line: X (int array x0,z0,x1,z1,...), S (states), H (heading index) */
        final List<NBTTagCompound> lines = new ArrayList<>();
        final List<int[]> toPlan = new ArrayList<>();        // site centres x, z still to plan

        public Data(String name) { super(name); }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            NBTTagList l = tag.getTagList("Lines", 10);
            for (int i = 0; i < l.tagCount(); i++) lines.add(l.getCompoundTagAt(i));
            NBTTagList p = tag.getTagList("ToPlan", 11);
            for (int i = 0; i < p.tagCount(); i++) toPlan.add(p.getIntArrayAt(i));
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            NBTTagList l = new NBTTagList();
            for (NBTTagCompound c : lines) l.appendTag(c);
            tag.setTag("Lines", l);
            NBTTagList p = new NBTTagList();
            for (int[] a : toPlan) p.appendTag(new NBTTagIntArray(a));
            tag.setTag("ToPlan", p);
            return tag;
        }
    }

    static Data data(World world) {
        Data d = (Data) world.getPerWorldStorage().getOrLoadData(Data.class, Data.NAME);
        if (d == null) {
            d = new Data(Data.NAME);
            world.getPerWorldStorage().setData(Data.NAME, d);
        }
        return d;
    }

    /** SiteGen: a refinery site was accepted (called during population: only notes it) */
    static void siteAccepted(World world, int x, int z) {
        if (!Config.WORLDGEN_HV) return;
        Data d = data(world);
        d.toPlan.add(new int[]{x, z});
        d.markDirty();
    }

    /** the line's far end: nearest village, else the next refinery site east / south (within max length) */
    @Nullable
    static int[] target(World world, int x, int z) {
        int max = Config.HV_LINE_MAX;
        BlockPos v = null;
        try {
            v = world.findNearestStructure("Village", new BlockPos(x, 64, z), false);
        } catch (RuntimeException ignored) {}                  // modded chunk generators: no villages to ask about
        if (v != null && v.distanceSq(x, v.getY(), z) <= (double) max * max && v.distanceSq(x, v.getY(), z) > 64 * 64) return new int[]{v.getX(), v.getZ()};
        int spacing = Config.REFINERY_SPACING, rx = Math.floorDiv(x >> 4, spacing), rz = Math.floorDiv(z >> 4, spacing);
        for (int[] n : new int[][]{{rx + 1, rz}, {rx, rz + 1}}) {
            int[] c = SiteGen.candidate(world.getSeed(), Sites.Kind.REFINERY, n[0], n[1]);
            if (c != null && SiteGen.accepts(world, Sites.Kind.REFINERY, c[0], c[1]) && Math.hypot(c[0] - x, c[1] - z) <= max) return c;
        }
        return null;
    }

    /** plan: towers every ~0.9 span from just outside the site (and its earthworks) to near the target */
    static void plan(World world, int x, int z, Data d) {
        int[] t = target(world, x, z);
        if (t == null) {
            MDG.LOG.info("no HV line from {} {}: no village or refinery site within {} blocks", x, z, Config.HV_LINE_MAX);
            return;
        }
        double dx = t[0] - x, dz = t[1] - z, len = Math.hypot(dx, dz);
        if (len < 1) return;
        double ux = dx / len, uz = dz / len;
        Sites.Kind k = Sites.Kind.REFINERY;
        double m = Sites.SKIRT + 8;                       // leave the site box and its earthworks
        double start = Math.min((k.sx / 2.0 + m) / Math.max(1e-6, Math.abs(ux)), (k.sz / 2.0 + m) / Math.max(1e-6, Math.abs(uz)));
        double end = len - 24, step = Math.max(16, Config.HV_MAX_SPAN * 0.85);
        if (end <= start) return;
        int n = (int) Math.floor((end - start) / step) + 1;
        int[] xz = new int[n * 2];
        for (int i = 0; i < n; i++) {
            double s = start + i * step;
            xz[i * 2] = (int) Math.round(x + ux * s);
            xz[i * 2 + 1] = (int) Math.round(z + uz * s);
        }
        NBTTagCompound c = new NBTTagCompound();
        c.setIntArray("X", xz);
        c.setByteArray("S", new byte[n]);
        c.setIntArray("Y", new int[n]);
        c.setInteger("H", (Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? EnumFacing.EAST : EnumFacing.WEST) : (dz > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH)).getHorizontalIndex());
        d.lines.add(c);
        d.markDirty();
        MDG.LOG.info("planned an HV line of {} towers from {} {} to {} {}", n, x, z, t[0], t[1]);
    }

    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.world.isRemote || e.world.provider.getDimension() != 0 || !Config.WORLDGEN_HV) return;
        Data d = data(e.world);
        if (!d.toPlan.isEmpty()) {                                // one plan per tick
            long t0 = System.nanoTime();
            plan(e.world, d.toPlan.get(0)[0], d.toPlan.remove(0)[1], d);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            if (ms > 50) MDG.LOG.info("HV line planning took {} ms", ms);
        }
        if (d.lines.isEmpty() || e.world.getTotalWorldTime() % 5 != 0) return;
        long end = System.nanoTime() + Config.WORLDGEN_MS_PER_TICK * 1_000_000L;
        for (NBTTagCompound c : d.lines) {
            if (System.nanoTime() > end) break;
            int[] xz = c.getIntArray("X");
            byte[] s = c.getByteArray("S");
            EnumFacing heading = EnumFacing.byHorizontalIndex(c.getInteger("H"));
            for (int i = 0; i < s.length && System.nanoTime() < end; i++) {
                if (s[i] != PLANNED) continue;
                BlockPos at = new BlockPos(xz[i * 2], 64, xz[i * 2 + 1]);
                if (!e.world.isAreaLoaded(at, 24)) continue;
                int[] ys = c.getIntArray("Y");
                long t0 = System.nanoTime();
                s[i] = build(e.world, at, heading, xz, ys, s, i) ? BUILT : SKIPPED;
                long ms = (System.nanoTime() - t0) / 1_000_000;
                if (ms > 50) MDG.LOG.info("HV tower at {} {} took {} ms", at.getX(), at.getZ(), ms);
                c.setByteArray("S", s);
                c.setIntArray("Y", ys);
                d.markDirty();
            }
        }
        d.lines.removeIf(c -> {
            for (byte b : c.getByteArray("S")) if (b == PLANNED) return false;
            return true;
        });
    }

    private static boolean build(World world, BlockPos at, EnumFacing heading, int[] xz, int[] ys, byte[] s, int i) {
        BlockPos top = world.getTopSolidOrLiquidBlock(at);
        if (world.getBlockState(top).getMaterial().isLiquid() || world.getBlockState(top.down()).getMaterial() == Material.WATER) return false;
        HvTemplate t = HvTemplate.get(HvTemplate.MEDIUM);
        if (t == null || t.check(world, top, HvTemplate.turn(heading)) == HvTemplate.Problem.NOT_LOADED) return false;
        if (HvLine.placePylon(world, HvTemplate.MEDIUM, top, heading) == null) return false;
        ys[i] = top.getY();
        HvPylons pylons = HvPylons.get(world);
        HvPylons.Pylon here = pylons.byOrigin(top);
        for (int j : new int[]{i - 1, i + 1}) {                  // wire to built neighbours (either may come first)
            if (j < 0 || j >= s.length || s[j] != BUILT) continue;
            HvPylons.Pylon other = pylons.byOrigin(new BlockPos(xz[j * 2], ys[j], xz[j * 2 + 1]));
            if (here != null && other != null) HvPylonWiring.string(world, other, here, Integer.MAX_VALUE);
        }
        return true;
    }

    /** /mdg locate hvline: the nearest planned or built tower */
    @Nullable
    public static BlockPos nearest(World world, BlockPos from) {
        BlockPos best = null;
        for (NBTTagCompound c : data(world).lines) {
            int[] xz = c.getIntArray("X");
            for (int i = 0; i < xz.length; i += 2)
                if (best == null || from.distanceSq(xz[i], from.getY(), xz[i + 1]) < from.distanceSq(best)) best = new BlockPos(xz[i], from.getY(), xz[i + 1]);
        }
        return best;
    }

    /** /mdg hvline: plan a line from here now (testing) */
    public static void planHere(WorldServer world, BlockPos at) { plan(world, at.getX(), at.getZ(), data(world)); }
}
