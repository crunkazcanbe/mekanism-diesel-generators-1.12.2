package com.jambonbeurre78.mdg.hv;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Where the pylons and transformer yards are (template, origin, heading), so a wire click on any block of a pylon
 * strings the whole pylon to the next one.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HvPylons extends WorldSavedData {
    private static final String NAME = "mdg_hv_pylons";
    private final Map<BlockPos, Pylon> byOrigin = new HashMap<>();
    private final Map<Long, List<Pylon>> byChunk = new HashMap<>();

    public static final class Pylon {
        public final String template;
        public final BlockPos origin;
        public final EnumFacing heading;

        Pylon(String template, BlockPos origin, EnumFacing heading) {
            this.template = template;
            this.origin = origin;
            this.heading = heading;
        }

        public boolean transformer() { return template.equals(HvTemplate.STEP_UP) || template.equals(HvTemplate.STEP_DOWN); }
    }

    public HvPylons(String name) { super(name); }

    public static HvPylons get(World world) {
        HvPylons h = (HvPylons) world.getPerWorldStorage().getOrLoadData(HvPylons.class, NAME);
        if (h == null) {
            h = new HvPylons(NAME);
            world.getPerWorldStorage().setData(NAME, h);
        }
        return h;
    }

    public int count() { return byOrigin.size(); }

    public void register(String template, BlockPos origin, EnumFacing heading) {
        if (byOrigin.containsKey(origin)) return;
        HvTemplate t = HvTemplate.get(template);
        if (t == null) return;
        Pylon p = new Pylon(template, origin.toImmutable(), heading);
        byOrigin.put(p.origin, p);
        StructureBoundingBox box = t.bounds(origin, HvTemplate.turn(heading));
        for (int cx = box.minX >> 4; cx <= box.maxX >> 4; cx++)
            for (int cz = box.minZ >> 4; cz <= box.maxZ >> 4; cz++)
                byChunk.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> new ArrayList<>()).add(p);
        markDirty();
    }

    @Nullable
    public Pylon byOrigin(BlockPos origin) { return byOrigin.get(origin); }

    @Nullable
    public Pylon at(World world, BlockPos pos) {
        List<Pylon> l = byChunk.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        if (l == null) return null;
        Pylon best = null;
        for (Pylon p : l) {
            HvTemplate t = HvTemplate.get(p.template);
            if (t != null && t.bounds(p.origin, HvTemplate.turn(p.heading)).isVecInside(pos) && !world.isAirBlock(pos)
                    && (best == null || p.origin.distanceSq(pos) < best.origin.distanceSq(pos))) best = p;
        }
        return best;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList l = new NBTTagList();
        for (Pylon p : byOrigin.values()) {
            NBTTagCompound c = new NBTTagCompound();
            c.setString("T", p.template);
            c.setLong("O", p.origin.toLong());
            c.setInteger("H", p.heading.getIndex());
            l.appendTag(c);
        }
        tag.setTag("Pylons", l);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        NBTTagList l = tag.getTagList("Pylons", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            register(c.getString("T"), BlockPos.fromLong(c.getLong("O")), EnumFacing.byIndex(c.getInteger("H")));
        }
    }
}
