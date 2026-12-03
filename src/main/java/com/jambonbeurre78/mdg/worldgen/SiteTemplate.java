package com.jambonbeurre78.mdg.worldgen;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.lights.LightTile;
import com.jambonbeurre78.mdg.util.StateParse;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * One 40-block tile of the offshore platform / refinery site, read straight from the original's structure NBT
 * (data/.../structure/*.nbt, saved on 1.21): palette entries go through StateParse, so Create / Create Deco / Chipped
 * blocks become vanilla stand-ins; block entity data is kept only for our lights (always on / channel).
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public final class SiteTemplate {
    private static final Map<String, SiteTemplate> CACHE = new HashMap<>();
    public final int sx, sy, sz;
    private final IBlockState[] palette;
    /** the template's own (1.21) palette entries, for /mdg palette */
    public final String[] raw;
    /** pipes: the sides the template shows unconnected (bit = EnumFacing index) */
    private final int[] apart, pulls, stubs;
    /** Mekanism blocks, whose facing lives in their tile (generators, energy cube: their output side): the template's facing, else null */
    private final net.minecraft.util.EnumFacing[] tileFacing;
    /** x, y, z, palette index per block; light data by block index */
    private final int[] blocks;
    private final Map<Integer, NBTTagCompound> lights = new HashMap<>();

    private SiteTemplate(NBTTagCompound tag) {
        NBTTagList size = tag.getTagList("size", 3);
        sx = size.getIntAt(0);
        sy = size.getIntAt(1);
        sz = size.getIntAt(2);
        NBTTagList pal = tag.getTagList("palette", 10);
        palette = new IBlockState[pal.tagCount()];
        raw = new String[pal.tagCount()];
        apart = new int[pal.tagCount()];
        pulls = new int[pal.tagCount()];
        stubs = new int[pal.tagCount()];
        tileFacing = new net.minecraft.util.EnumFacing[pal.tagCount()];
        for (int i = 0; i < pal.tagCount(); i++) {
            NBTTagCompound p = pal.getCompoundTagAt(i);
            StringBuilder s = new StringBuilder(p.getString("Name"));
            if (p.hasKey("Properties")) {
                NBTTagCompound pr = p.getCompoundTag("Properties");
                StringBuilder b = new StringBuilder();
                for (String k : pr.getKeySet()) {
                    if (k.equals("waterlogged")) continue;
                    if (b.length() > 0) b.append(',');
                    b.append(k).append('=').append(pr.getString(k));
                }
                if (b.length() > 0) s.append('[').append(b).append(']');
            }
            raw[i] = s.toString();
            palette[i] = StateParse.parse(raw[i]);
            if (palette[i].getBlock() instanceof com.jambonbeurre78.mdg.pipe.FluidPipeBlock && p.hasKey("Properties"))      // cables may join: shared power does no harm, and some of the original's feeds ran through blocks not ported
                for (net.minecraft.util.EnumFacing d : net.minecraft.util.EnumFacing.values())
                    if ("none".equals(p.getCompoundTag("Properties").getString(d.getName()))) apart[i] |= 1 << d.getIndex();
            if (palette[i].getBlock() instanceof com.jambonbeurre78.mdg.pipe.ConnectorBlock && p.hasKey("Properties"))      // sides drawn into a block
                for (net.minecraft.util.EnumFacing d : net.minecraft.util.EnumFacing.values()) {
                    String v = p.getCompoundTag("Properties").getString(d.getName());
                    if (v.equals("port") || v.equals("pull")) stubs[i] |= 1 << d.getIndex();
                }
            if (p.hasKey("Properties") && p.getCompoundTag("Properties").hasKey("facing") && palette[i].getBlock().hasTileEntity(palette[i])
                    && palette[i].getBlock().getRegistryName() != null && palette[i].getBlock().getRegistryName().getNamespace().startsWith("mekanism"))
                tileFacing[i] = net.minecraft.util.EnumFacing.byName(p.getCompoundTag("Properties").getString("facing"));
            if (palette[i].getBlock() instanceof com.jambonbeurre78.mdg.pipe.ItemTubeBlock && p.hasKey("Properties"))      // item tubes: the sides that pull from an inventory
                for (net.minecraft.util.EnumFacing d : net.minecraft.util.EnumFacing.values())
                    if ("pull".equals(p.getCompoundTag("Properties").getString(d.getName()))) pulls[i] |= 1 << d.getIndex();
        }
        NBTTagList bl = tag.getTagList("blocks", 10);
        blocks = new int[bl.tagCount() * 4];
        for (int i = 0; i < bl.tagCount(); i++) {
            NBTTagCompound b = bl.getCompoundTagAt(i);
            NBTTagList pos = b.getTagList("pos", 3);
            blocks[i * 4] = pos.getIntAt(0);
            blocks[i * 4 + 1] = pos.getIntAt(1);
            blocks[i * 4 + 2] = pos.getIntAt(2);
            blocks[i * 4 + 3] = b.getInteger("state");
            if (b.hasKey("nbt") && b.getCompoundTag("nbt").getString("id").endsWith(":light")) lights.put(i, b.getCompoundTag("nbt"));
        }
    }

    /** Mekanism keeps a generator's / cube's facing in its tile (its output side): setFacing(EnumFacing), when there is one */
    private static void setTileFacing(@Nullable TileEntity te, net.minecraft.util.EnumFacing f) {
        if (te == null) return;
        try {
            te.getClass().getMethod("setFacing", net.minecraft.util.EnumFacing.class).invoke(te, f);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    @Nullable
    public static synchronized SiteTemplate get(String name) {
        if (CACHE.containsKey(name)) return CACHE.get(name);
        SiteTemplate t = null;
        try (InputStream in = SiteTemplate.class.getResourceAsStream("/data/" + MDG.MODID + "/structure/" + name + ".nbt")) {
            if (in != null) t = new SiteTemplate(CompressedStreamTools.readCompressed(in));
        } catch (Exception e) {
            MDG.LOG.error("site template {} not loaded", name, e);
        }
        CACHE.put(name, t);
        return t;
    }

    private Map<Long, Integer> index;

    /** the template's own (1.21) block at a tile-local position, null if the template has none there (/mdg dangling) */
    @Nullable
    public synchronized String rawAt(int x, int y, int z) {
        if (index == null) {
            index = new HashMap<>();
            for (int i = 0; i < blocks.length / 4; i++) index.put((long) blocks[i * 4] << 32 | (long) blocks[i * 4 + 1] << 16 | blocks[i * 4 + 2], blocks[i * 4 + 3]);
        }
        Integer k = index.get((long) x << 32 | (long) y << 16 | z);
        return k == null ? null : raw[k];
    }

    public StructureBoundingBox box(BlockPos at) { return new StructureBoundingBox(at.getX(), at.getY(), at.getZ(), at.getX() + sx - 1, at.getY() + sy - 1, at.getZ() + sz - 1); }

    /** place the blocks of this tile at 'at' that lie inside clip; returns the count */
    public int place(World world, BlockPos at, StructureBoundingBox clip) {
        if (!clip.intersectsWith(box(at))) return 0;
        int n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < blocks.length / 4; i++) {
            int x = at.getX() + blocks[i * 4], y = at.getY() + blocks[i * 4 + 1], z = at.getZ() + blocks[i * 4 + 2];
            if (x < clip.minX || x > clip.maxX || z < clip.minZ || z > clip.maxZ || y < clip.minY || y > clip.maxY || !com.jambonbeurre78.mdg.util.WorldHeights.inside(world, y)) continue;
            p.setPos(x, y, z);
            FastSet.set(world, p, palette[blocks[i * 4 + 3]]);
            if (apart[blocks[i * 4 + 3]] != 0) {
                TileEntity te = world.getTileEntity(p);
                if (te instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile) ((com.jambonbeurre78.mdg.pipe.ConnectorTile) te).setApart(apart[blocks[i * 4 + 3]]);
            }
            if (stubs[blocks[i * 4 + 3]] != 0) {
                TileEntity te = world.getTileEntity(p);
                if (te instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile) ((com.jambonbeurre78.mdg.pipe.ConnectorTile) te).setStub(stubs[blocks[i * 4 + 3]]);
            }
            if (tileFacing[blocks[i * 4 + 3]] != null) setTileFacing(world.getTileEntity(p), tileFacing[blocks[i * 4 + 3]]);
            if (pulls[blocks[i * 4 + 3]] != 0) {
                TileEntity te = world.getTileEntity(p);
                if (te instanceof com.jambonbeurre78.mdg.pipe.ItemTubeTile) ((com.jambonbeurre78.mdg.pipe.ItemTubeTile) te).setPulls(pulls[blocks[i * 4 + 3]]);
            }
            NBTTagCompound l = lights.get(i);
            if (l != null) {
                TileEntity te = world.getTileEntity(p);
                if (te instanceof LightTile) {
                    if (l.getBoolean("SelfLit")) ((LightTile) te).setAlwaysOn(true);
                    else if (l.getInteger("Channel") > 0) ((LightTile) te).setChannel(l.getInteger("Channel"));
                    else ((LightTile) te).setAlwaysOn(true);
                }
            }
            n++;
        }
        return n;
    }
}
