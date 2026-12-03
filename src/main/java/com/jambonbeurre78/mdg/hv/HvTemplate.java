package com.jambonbeurre78.mdg.hv;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import com.jambonbeurre78.mdg.util.StateParse;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * A pylon / transformer yard template (data/.../hv_templates/*.json): palette, blocks, named connectors, bushings.
 * Placed rotated toward the line heading; foundation blocks (y = -1, polished andesite) are extended down to the
 * ground; "@terminal" is the transformer block.
 * Modified for the 1.12.2 port: palette entries parsed by StateParse (Create Deco -> vanilla / offshore steel), 1.12 HV
 * connector blocks. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HvTemplate {
    public static final String SMALL = "small_distribution_pole", MEDIUM = "medium_lattice_tower", LARGE = "large_hv_tower", XL = "xl_hv_tower",
            STEP_UP = "step_up_transformer", STEP_DOWN = "step_down_transformer", LARGE_CORNER = "large_hv_tower_corner", XL_CORNER = "xl_hv_tower_corner";
    private static final Map<String, HvTemplate> CACHE = new HashMap<>();
    public final String name;
    public final int[] size;
    final List<String> palette = new ArrayList<>();
    final List<int[]> blocks = new ArrayList<>();
    public final Map<String, int[]> connectors = new LinkedHashMap<>();
    public final List<int[]> bushings = new ArrayList<>();

    public static final class Placed {
        public final HvTemplate template;
        public final BlockPos origin;
        public final Rotation rot;
        public final Map<String, BlockPos> connectors;
        public final List<BlockPos> bushings;
        @Nullable
        public final BlockPos terminal;

        Placed(HvTemplate t, BlockPos origin, Rotation rot, Map<String, BlockPos> connectors, List<BlockPos> bushings, @Nullable BlockPos terminal) {
            this.template = t;
            this.origin = origin;
            this.rot = rot;
            this.connectors = connectors;
            this.bushings = bushings;
            this.terminal = terminal;
        }
    }

    public enum Problem { NOT_LOADED, BLOCKED }

    private HvTemplate(String name, JsonObject o) {
        this.name = name;
        JsonArray s = o.getAsJsonArray("size");
        this.size = new int[]{s.get(0).getAsInt(), s.get(1).getAsInt(), s.get(2).getAsInt()};
        for (JsonElement e : o.getAsJsonArray("palette")) this.palette.add(e.getAsString());
        for (JsonElement e : o.getAsJsonArray("blocks")) {
            JsonArray a = e.getAsJsonArray();
            this.blocks.add(new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()});
        }
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("connectors").entrySet()) {
            JsonArray a = e.getValue().getAsJsonArray();
            this.connectors.put(e.getKey(), new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()});
        }
        for (JsonElement e : o.getAsJsonArray("bushings")) {
            JsonArray a = e.getAsJsonArray();
            this.bushings.add(new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()});
        }
    }

    @Nullable
    public static synchronized HvTemplate get(String name) {
        HvTemplate t = CACHE.get(name);
        if (t != null) return t;
        try (InputStream in = HvTemplate.class.getResourceAsStream("/data/" + MDG.MODID + "/hv_templates/" + name + ".json");
             Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            t = new HvTemplate(name, new JsonParser().parse(r).getAsJsonObject());
        } catch (Exception e) {
            MDG.LOG.error("HV template {} not loaded", name, e);
            return null;
        }
        CACHE.put(name, t);
        return t;
    }

    /** the original faces east; rotate toward the heading */
    public static Rotation turn(EnumFacing heading) {
        switch (heading) {
            case SOUTH: return Rotation.CLOCKWISE_90;
            case WEST: return Rotation.CLOCKWISE_180;
            case NORTH: return Rotation.COUNTERCLOCKWISE_90;
            default: return Rotation.NONE;
        }
    }

    public static BlockPos at(BlockPos origin, Rotation rot, int[] p) { return origin.add(new BlockPos(p[0], p[1], p[2]).rotate(rot)); }

    private IBlockState state(int i, Rotation rot, @Nullable IBlockState terminal) {
        String s = this.palette.get(i);
        if (s.equals("@terminal")) return terminal == null ? Blocks.AIR.getDefaultState() : terminal;
        if (s.startsWith(MDG.MODID + ":hv_line_connector")) {
            HvConnectorBlock.Kind k = HvConnectorBlock.Kind.PIN;
            EnumFacing.Axis axis = s.contains("axis=x") ? EnumFacing.Axis.X : EnumFacing.Axis.Z;
            int ki = s.indexOf("kind=");
            if (ki >= 0) {
                String kn = s.substring(ki + 5).replaceAll("[],].*", "");
                k = HvConnectorBlock.Kind.valueOf(kn.toUpperCase(Locale.ROOT));
            }
            return ModBlocks.hvConnector(k).with(k, axis).withRotation(rot);
        }
        return StateParse.parse(s).withRotation(rot);
    }

    @Nullable
    public Problem check(World world, BlockPos origin, Rotation rot) {
        for (int[] b : this.blocks) {
            BlockPos p = at(origin, rot, b);
            if (!world.isBlockLoaded(p) || !com.jambonbeurre78.mdg.util.WorldHeights.inside(world, p.getY())) return Problem.NOT_LOADED;
            if (b[1] >= 0 && !world.getBlockState(p).getBlock().isReplaceable(world, p)) return Problem.BLOCKED;
        }
        return null;
    }

    public StructureBoundingBox bounds(BlockPos origin, Rotation rot) {
        StructureBoundingBox box = null;
        for (int[] b : this.blocks) {
            BlockPos p = at(origin, rot, b);
            StructureBoundingBox one = new StructureBoundingBox(p, p);
            if (box == null) box = one;
            else box.expandTo(one);
        }
        return box;
    }

    public Placed place(World world, BlockPos origin, Rotation rot, @Nullable IBlockState terminal) { return place(world, origin, rot, terminal, null); }

    /** place it (only the part inside clip, when given: world generation fills one chunk at a time) */
    public Placed place(World world, BlockPos origin, Rotation rot, @Nullable IBlockState terminal, @Nullable StructureBoundingBox clip) {
        BlockPos term = null;
        for (int[] b : this.blocks) {
            BlockPos p = at(origin, rot, b);
            IBlockState st = state(b[3], rot, terminal);
            boolean isTerm = this.palette.get(b[3]).equals("@terminal");
            if (clip != null && !clip.isVecInside(p)) {
                if (isTerm && st.getBlock() != Blocks.AIR) term = p;
                continue;
            }
            if (b[1] == -1 && this.palette.get(b[3]).equals("minecraft:polished_andesite")) {
                BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
                for (int y = p.getY() - 1; y > 0 && y > p.getY() - 64; y--) {
                    q.setPos(p.getX(), y, p.getZ());
                    IBlockState below = world.getBlockState(q);
                    Material m = below.getMaterial();
                    if (!m.isReplaceable() && !m.isLiquid() && m != Material.AIR && m != Material.LEAVES && m != Material.WOOD) break;
                    world.setBlockState(q, st, 2);
                }
            }
            if (isTerm) {
                if (st.getBlock() == Blocks.AIR) continue;
                term = p;
            }
            world.setBlockState(p, st, 2);
        }
        Map<String, BlockPos> conn = new LinkedHashMap<>();
        for (Map.Entry<String, int[]> e : this.connectors.entrySet()) conn.put(e.getKey(), at(origin, rot, e.getValue()));
        List<BlockPos> bush = new ArrayList<>();
        for (int[] bx : this.bushings) bush.add(at(origin, rot, bx));
        if (term != null && (clip == null || clip.isVecInside(term))) {
            TileEntity te = world.getTileEntity(term);
            if (te instanceof HvTransformerTile) ((HvTransformerTile) te).setBushings(bush);
        }
        return new Placed(this, origin, rot, conn, bush, term);
    }

    public int reach() { return Math.max(this.size[0], this.size[2]) / 2 + 1; }
}
