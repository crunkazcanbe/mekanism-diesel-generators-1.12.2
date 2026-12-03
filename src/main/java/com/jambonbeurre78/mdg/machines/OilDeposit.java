package com.jambonbeurre78.mdg.machines;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

import java.util.Random;

/**
 * Oil under the ground (upstream 1.5.0 geography): each biome family is a basin with an abundance (share of the land
 * that has oil) and a quality; a smooth 4x4-chunk field picks the oil fields, a per-chunk jitter the richness inside.
 * Deserts are the richest, then badlands, deep ocean, ocean, swamps, snowy / taiga, savanna / plains, beaches, rivers,
 * jungle, forest; none under mountains, hills or mushroom islands.
 * Modified for the 1.12.2 port: biome tags -> BiomeDictionary types, so modded / OTG biomes (BOP, Biome Bundle, Dregora)
 * count by their registered types. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class OilDeposit {
    static final int FIELD = 4;
    public static final float[] NONE = {0, 0}, DESERT = {1, 1};

    private OilDeposit() {}

    private static boolean is(Biome b, Type t) { return BiomeDictionary.hasType(b, t); }

    /** {abundance, quality} */
    public static float[] basin(Biome b) {
        if (is(b, Type.MUSHROOM) || is(b, Type.MOUNTAIN) || is(b, Type.HILLS) && !is(b, Type.MESA)) return NONE;
        if (is(b, Type.SANDY) && is(b, Type.DRY) && !is(b, Type.BEACH) || is(b, Type.WASTELAND) && is(b, Type.DRY)) return DESERT;
        if (is(b, Type.MESA)) return new float[]{0.7f, 0.9f};
        if (is(b, Type.OCEAN) && b.getBaseHeight() <= -1.5f) return new float[]{0.55f, 1f};
        if (is(b, Type.OCEAN)) return new float[]{0.45f, 0.85f};
        if (is(b, Type.SWAMP)) return new float[]{0.5f, 0.8f};
        if (is(b, Type.SNOWY) || is(b, Type.CONIFEROUS)) return new float[]{0.35f, 0.75f};
        if (is(b, Type.SAVANNA) || is(b, Type.PLAINS)) return new float[]{0.35f, 0.7f};
        if (is(b, Type.BEACH)) return new float[]{0.3f, 0.7f};
        if (is(b, Type.RIVER)) return new float[]{0.15f, 0.6f};
        if (is(b, Type.JUNGLE)) return new float[]{0.2f, 0.6f};
        return is(b, Type.FOREST) ? new float[]{0.1f, 0.5f} : new float[]{0.15f, 0.5f};
    }

    public static float richness(World world, BlockPos pos) {
        if (world.provider.getDimension() != 0) return 0;
        BlockPos at = new BlockPos(pos.getX(), Math.max(pos.getY(), world.getSeaLevel()), pos.getZ());
        return richness(world.getSeed(), new ChunkPos(pos), basin(world.getBiome(at)));
    }

    /** a site's share of the desert-quality oil field (the refinery site placement uses it) */
    public static float share(World world, ChunkPos c) { return richness(world.getSeed(), c, DESERT); }

    public static float richness(long seed, ChunkPos c, float[] b) {
        if (b[0] <= 0) return 0;
        float t = 1 - b[0], n = field(seed, c.x, c.z);
        if (n < t) return 0;
        float f = t >= 1 ? 0 : (n - t) / (1 - t), r = chunkJitter(seed, c);
        return MathHelper.clamp(b[1] * (0.15f + 0.85f * (0.6f * f + 0.4f * r * r)), 0.15f, 1f);
    }

    static float field(long seed, int cx, int cz) {
        int gx = Math.floorDiv(cx, FIELD), gz = Math.floorDiv(cz, FIELD);
        float fx = smooth((Math.floorMod(cx, FIELD) + 0.5f) / FIELD), fz = smooth((Math.floorMod(cz, FIELD) + 0.5f) / FIELD);
        float a = lerp(fx, cell(seed, gx, gz), cell(seed, gx + 1, gz)), b = lerp(fx, cell(seed, gx, gz + 1), cell(seed, gx + 1, gz + 1));
        return lerp(fz, a, b);
    }

    private static float lerp(float t, float a, float b) { return a + t * (b - a); }

    private static float smooth(float x) { return x * x * (3 - 2 * x); }

    private static float cell(long seed, int gx, int gz) { return new Random(seed ^ gx * 73428767L + gz * 912931L ^ 18213470L).nextFloat(); }

    private static float chunkJitter(long seed, ChunkPos c) { return new Random(seed ^ c.x * 341873128712L + c.z * 132897987541L ^ 25214903917L).nextFloat(); }
}
