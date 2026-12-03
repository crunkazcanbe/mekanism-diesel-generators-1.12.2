package com.jambonbeurre78.mdg.worldgen;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.worldgen.hillplant.HillPlantData;
import com.jambonbeurre78.mdg.worldgen.hillplant.HillPlantLayout;
import com.jambonbeurre78.mdg.worldgen.hillplant.HillPlantPiece;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Where hill plants go and how they are built, riding on SiteGen (same saved to-do list, same per-tick budget):
 * <ul>
 * <li>Where: one candidate per region (Config hillPlantSpacing chunks), from the seed; accepted when its centre is in a
 * hills / mountain biome (BiomeDictionary HILLS or MOUNTAIN, forest hills included) and none of 9 probes over the
 * footprint is ocean / river / beach / swamp. The slope direction (design north = uphill) is the side whose biome base
 * height is highest. Only the biome provider is asked.</li>
 * <li>The foot level is taken once, from the first of its chunks to be built (its ground height, less the height of
 * the terrace it lies under); the pipeline heights at the same time (ground where loaded, else the foot).</li>
 * <li>Each populated chunk column inside the plant is built by SiteGen's tick, clipped; the transformer is wired to
 * the XL tower once both are built.</li>
 * </ul>
 * Modified: the original fits a 1.21 structure to the noise terrain (HillPlantStructure#fit) before any chunk exists;
 * 1.12 cannot read heights of chunks not generated, so the terraces' earthworks take up the difference.
 * 1.12.2 port of upstream hillplant/HillPlantStructure; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HillPlantGen {
    private static final long SALT = 1630945127L;
    /** half the plant's footprint with its earthworks, any rotation */
    static final int HALF = 110;

    private HillPlantGen() {}

    static long key(int rx, int rz) { return 3L << 60 ^ ChunkPos.asLong(rx, rz) & 0x0FFFFFFFFFFFFFFFL; }

    static int[] candidate(long seed, int rx, int rz) {
        int spacing = Config.HILL_PLANT_SPACING, sep = Math.min(spacing - 1, 24);
        Random r = new Random(rx * 341873128712L + rz * 132897987541L + seed + SALT);
        int cx = rx * spacing + r.nextInt(spacing - sep), cz = rz * spacing + r.nextInt(spacing - sep);
        return new int[]{cx * 16 + 8, cz * 16 + 8};
    }

    private static boolean refused(Biome b) {
        return BiomeDictionary.hasType(b, Type.OCEAN) || BiomeDictionary.hasType(b, Type.RIVER) || BiomeDictionary.hasType(b, Type.BEACH)
                || BiomeDictionary.hasType(b, Type.SWAMP) || BiomeDictionary.hasType(b, Type.NETHER) || BiomeDictionary.hasType(b, Type.END)
                || BiomeDictionary.hasType(b, Type.MUSHROOM);
    }

    private static Biome biome(World world, int x, int z) { return world.getBiomeProvider().getBiome(new BlockPos(x, 0, z)); }

    static boolean accepts(World world, int x, int z) {
        if (world.provider.getDimension() != 0) return false;
        Biome c = biome(world, x, z);
        if (refused(c) || !BiomeDictionary.hasType(c, Type.HILLS) && !BiomeDictionary.hasType(c, Type.MOUNTAIN)) return false;
        for (int i = -1; i <= 1; i++)
            for (int k = -1; k <= 1; k++)
                if (refused(biome(world, x + i * 80, z + k * 80))) return false;
        return true;
    }

    /** the side (N, E, S, W) whose biome base height rises most over the opposite side; ties from the key */
    static Rotation rotation(World world, int x, int z, long key) {
        int[][] o = {{0, -60}, {60, 0}, {0, 60}, {-60, 0}};
        float[] h = new float[4];
        for (int i = 0; i < 4; i++) h[i] = biome(world, x + o[i][0], z + o[i][1]).getBaseHeight();
        int best = new Random(key).nextInt(4);
        for (int i = 0; i < 4; i++) if (h[i] - h[(i + 2) % 4] > h[best] - h[(best + 2) % 4]) best = i;
        return Rotation.values()[best];
    }

    /** SiteGen#generate: the hill plants this populated chunk touches (accepted sites are added to the saved data) */
    static void touching(World world, int chunkX, int chunkZ, SiteGen.Data d, List<Long> touching) {
        int spacing = Config.HILL_PLANT_SPACING, bx = chunkX * 16 + 8, bz = chunkZ * 16 + 8;
        int rx0 = Math.floorDiv(chunkX, spacing), rz0 = Math.floorDiv(chunkZ, spacing);
        for (int rx = rx0 - 1; rx <= rx0 + 1; rx++) {
            for (int rz = rz0 - 1; rz <= rz0 + 1; rz++) {
                int[] c = candidate(world.getSeed(), rx, rz);
                if (bx + 15 < c[0] - HALF || bx > c[0] + HALF || bz + 15 < c[1] - HALF || bz > c[1] + HALF) continue;
                long key = key(rx, rz);
                if (!d.sites.containsKey(key)) {
                    if (!accepts(world, c[0], c[1])) continue;
                    NBTTagCompound s = new NBTTagCompound();
                    s.setLong("K", key);
                    s.setBoolean("Hill", true);
                    s.setInteger("X", c[0]);
                    s.setInteger("Z", c[1]);
                    s.setInteger("Rot", rotation(world, c[0], c[1], key).ordinal());
                    d.sites.put(key, s);
                    d.markDirty();
                    MDG.LOG.info("generated hill_plant at {} {}", c[0], c[1]);
                }
                touching.add(key);
            }
        }
    }

    private static int ground(World world, int x, int z) { return world.getTopSolidOrLiquidBlock(new BlockPos(x, 0, z)).getY() - 1; }

    private static int clampFoot(World world, int foot) { return Math.max(world.getSeaLevel() + 1, Math.min(com.jambonbeurre78.mdg.util.WorldHeights.topY(world) - HillPlantLayout.RISE - 24, foot)); }

    /** the layout with pipeline heights: ground where it is loaded, else the foot */
    private static HillPlantLayout withPipe(World world, int cx, int cz, Rotation rot, int foot) {
        HillPlantLayout l = new HillPlantLayout(cx, cz, rot, foot, HillPlantLayout.RISE, new int[0]);
        int[] pipe = HillPlantLayout.pipeline(foot, l.rise, (dx, dz) -> {
            BlockPos w = l.world(dx, 0, dz);
            return world.isBlockLoaded(w) ? ground(world, w.getX(), w.getZ()) : foot;
        });
        return new HillPlantLayout(cx, cz, rot, foot, l.rise, pipe);
    }

    /** SiteGen#build: one chunk column (the population area of chunk cx, cz) */
    static void build(World world, NBTTagCompound s, int cx, int cz, SiteGen.Data d) {
        StructureBoundingBox clip = new StructureBoundingBox(cx * 16 + 8, com.jambonbeurre78.mdg.util.WorldHeights.minY(world), cz * 16 + 8, cx * 16 + 23, com.jambonbeurre78.mdg.util.WorldHeights.topY(world), cz * 16 + 23);
        if (!s.hasKey("Y")) {
            Rotation rot = Rotation.values()[s.getInteger("Rot") & 3];
            int sum = 0;
            for (int i = 0; i < 4; i++) sum += ground(world, cx * 16 + 8 + (i & 1) * 8, cz * 16 + 8 + (i >> 1) * 8);
            HillPlantLayout probe = new HillPlantLayout(s.getInteger("X"), s.getInteger("Z"), rot, 0, HillPlantLayout.RISE, new int[0]);
            int[] dd = probe.design(cx * 16 + 16, cz * 16 + 16);
            HillPlantData.Pad pad = HillPlantData.get().padAt(dd[0], dd[1]);
            int foot = clampFoot(world, sum / 4 - (pad == null ? 0 : probe.level(pad)));
            withPipe(world, s.getInteger("X"), s.getInteger("Z"), rot, foot).save(s);
            d.markDirty();
            MDG.LOG.info("hill_plant at {} {}: foot y {}, {}", s.getInteger("X"), s.getInteger("Z"), foot, rot);
        }
        HillPlantPiece piece = new HillPlantPiece(HillPlantLayout.load(s), com.jambonbeurre78.mdg.util.WorldHeights.topY(world));
        Multiblock.quietly(() -> piece.place(world, clip));
        if (!s.getBoolean("Wired")) {
            int[] w = piece.wire(world);
            int links = s.getInteger("Links") + w[0];
            s.setInteger("Links", links);
            if (w[1] > 0 && links >= w[1]) s.setBoolean("Wired", true);
            d.markDirty();
        }
        for (int fx = clip.minX >> 4; fx <= clip.maxX >> 4; fx++)
            for (int fz = clip.minZ >> 4; fz <= clip.maxZ >> 4; fz++) FastSet.finish(world, fx, fz);
    }

    /** /mdg locate hill_plant: the nearest accepted candidate (biome provider only) within maxRegions regions */
    @Nullable
    public static BlockPos locate(World world, BlockPos from, int maxRegions) {
        int spacing = Config.HILL_PLANT_SPACING;
        int rx0 = Math.floorDiv(from.getX() >> 4, spacing), rz0 = Math.floorDiv(from.getZ() >> 4, spacing);
        for (int r = 0; r <= maxRegions; r++) {
            BlockPos best = null;
            for (int rx = rx0 - r; rx <= rx0 + r; rx++) {
                for (int rz = rz0 - r; rz <= rz0 + r; rz++) {
                    if (Math.max(Math.abs(rx - rx0), Math.abs(rz - rz0)) != r) continue;
                    int[] c = candidate(world.getSeed(), rx, rz);
                    if (!accepts(world, c[0], c[1])) continue;
                    BlockPos p = new BlockPos(c[0], world.getSeaLevel(), c[1]);
                    if (best == null || from.distanceSq(p) < from.distanceSq(best)) best = p;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /**
     * /mdg dangling: the plant's own (1.21) block at p in a built hill plant, its sides turned to world directions
     * ("design x,y,z pad ..." in front), or null outside / nothing there
     */
    @Nullable
    public static String templateAt(World world, BlockPos p) {
        HillPlantData data = HillPlantData.get();
        for (NBTTagCompound s : SiteGen.data(world).sites.values()) {
            if (!s.getBoolean("Hill") || !s.hasKey("Y")) continue;
            HillPlantLayout l = HillPlantLayout.load(s);
            if (!HillPlantPiece.box(l, com.jambonbeurre78.mdg.util.WorldHeights.topY(world)).isVecInside(p)) continue;
            int[] d = l.design(p.getX(), p.getZ());
            for (HillPlantData.Group g : data.groups.values()) {
                int ry = p.getY() - l.level(g.pad);
                for (int i = 0; i + 3 < g.blocks.length; i += 4)
                    if (g.blocks[i] == d[0] && g.blocks[i + 1] == ry && g.blocks[i + 2] == d[1]) {
                        String raw = data.rawPalette.get(g.blocks[i + 3]);
                        int b = raw.indexOf('[');
                        if (b >= 0) {      // design sides -> world sides
                            StringBuilder o = new StringBuilder(raw.substring(0, b + 1));
                            for (String kv : raw.substring(b + 1, raw.length() - 1).split(",")) {
                                int eq = kv.indexOf('=');
                                EnumFacing f = eq > 0 ? EnumFacing.byName(kv.substring(0, eq)) : null;
                                if (o.charAt(o.length() - 1) != '[') o.append(',');
                                o.append(f == null || f.getAxis().isVertical() ? kv : l.rotation.rotate(f).getName() + kv.substring(eq));
                            }
                            raw = o.append(']').toString();
                        }
                        return "hill " + d[0] + "," + ry + "," + d[1] + "@" + g.pad.name + " " + raw;
                    }
            }
            return "hill " + d[0] + ",?," + d[1] + " (none)";
        }
        return null;
    }

    /** /mdg spawn hill_plant: the whole plant at once, in front of the player, uphill away from them (loads chunks: for testing) */
    public static int spawnNow(WorldServer world, BlockPos at, EnumFacing facing) {
        if (facing.getAxis().isVertical()) facing = EnumFacing.NORTH;
        Rotation rot = Multiblock.rotation(facing);
        BlockPos c = at.offset(facing, HALF);
        HillPlantLayout probe = new HillPlantLayout(c.getX(), c.getZ(), rot, 0, HillPlantLayout.RISE, new int[0]);
        int[][] fit = HillPlantData.get().fitFoot;
        int[] fh = new int[fit.length];
        for (int i = 0; i < fit.length; i++) {
            BlockPos w = probe.world(fit[i][0], 0, fit[i][1]);
            fh[i] = ground(world, w.getX(), w.getZ());
        }
        Arrays.sort(fh);
        int foot = Math.max(2, Math.min(com.jambonbeurre78.mdg.util.WorldHeights.topY(world) - HillPlantLayout.RISE - 24, fh[fh.length / 2]));
        HillPlantPiece piece = new HillPlantPiece(withPipe(world, c.getX(), c.getZ(), rot, foot), com.jambonbeurre78.mdg.util.WorldHeights.topY(world));
        StructureBoundingBox box = piece.box;
        int[] n = {0};
        Multiblock.quietly(() -> n[0] = piece.place(world, box));
        piece.wire(world);
        NBTTagCompound s = piece.layout.save(new NBTTagCompound());      // noted (no chunk lists it), so /mdg dangling finds its plan
        long key = 5L << 59 ^ c.toLong();
        s.setLong("K", key);
        s.setBoolean("Hill", true);
        SiteGen.data(world).sites.put(key, s);
        SiteGen.data(world).markDirty();
        for (int x = box.minX >> 4; x <= box.maxX >> 4; x++)
            for (int z = box.minZ >> 4; z <= box.maxZ >> 4; z++) FastSet.finish(world, x, z);
        return n[0];
    }
}
