package com.jambonbeurre78.mdg.machines;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;

import java.util.Random;

/**
 * Oil under the ground: only in Overworld deserts and badlands, a richness of 15..100 % fixed per chunk by the seed.
 * Modified for the 1.12.2 port (BiomeDictionary SANDY + DRY / MESA); based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public final class OilDeposit {
    private OilDeposit() {}

    public static float richness(World world, BlockPos pos) {
        if (world.provider.getDimension() != 0) return 0;
        Biome b = world.getBiome(pos);
        boolean desert = BiomeDictionary.hasType(b, BiomeDictionary.Type.SANDY) && BiomeDictionary.hasType(b, BiomeDictionary.Type.DRY)
                || BiomeDictionary.hasType(b, BiomeDictionary.Type.MESA);
        if (!desert) return 0;
        ChunkPos c = new ChunkPos(pos);
        long seed = world.getSeed() ^ c.x * 341873128712L + c.z * 132897987541L ^ 25214903917L;
        float r = new Random(seed).nextFloat();
        return 0.15f + 0.85f * r * r;
    }
}
