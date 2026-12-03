package com.jambonbeurre78.mdg.worldgen;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Site building straight into the chunk sections: no light update, neighbour update or packet per block (a site chunk
 * column took 100-500 ms through World#setBlockState). Tiles are created as World#setBlockState would; when a chunk is
 * done its light is redone by vanilla's deferred relight and it is sent to the players again.
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class FastSet {
    private FastSet() {}

    public static void set(World world, BlockPos pos, IBlockState state) {
        if (!com.jambonbeurre78.mdg.util.WorldHeights.inside(world, pos.getY())) return;
        Chunk c = world.getChunk(pos);
        ExtendedBlockStorage[] arr = c.getBlockStorageArray();
        int sy = com.jambonbeurre78.mdg.util.WorldHeights.slot(arr.length, pos.getY());      // Caves & Cliffs Backport: 24 sections, the low ones last
        if (sy < 0) return;
        IBlockState old = c.getBlockState(pos);
        if (old == state) return;
        if (old.getBlock().hasTileEntity(old)) world.removeTileEntity(pos);
        if (arr[sy] == Chunk.NULL_BLOCK_STORAGE) {
            if (state.getBlock() == Blocks.AIR) return;
            arr[sy] = new ExtendedBlockStorage(pos.getY() >> 4 << 4, world.provider.hasSkyLight());
        }
        arr[sy].set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
        if (state.getBlock().hasTileEntity(state)) {
            TileEntity te = state.getBlock().createTileEntity(world, state);
            if (te != null) world.setTileEntity(pos, te);
        }
        c.markDirty();
    }

    /** after a batch: relight later (vanilla deferred relight) and resend the chunk to its watchers */
    public static void finish(World world, int cx, int cz) {
        if (!world.isBlockLoaded(new BlockPos(cx << 4, 64, cz << 4))) return;
        Chunk c = world.getChunk(cx, cz);
        c.generateSkylightMap();
        c.setLightPopulated(false);
        c.markDirty();
        if (world instanceof WorldServer) {
            PlayerChunkMapEntry e = ((WorldServer) world).getPlayerChunkMap().getEntry(cx, cz);
            if (e != null && e.isSentToPlayers()) e.sendPacket(new SPacketChunkData(c, 65535));
        }
    }
}
