package com.jambonbeurre78.mdg.worldgen.hillplant;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.util.StateParse;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * The hill plant's design (data/.../hill_plant/plant.json): terraces (pads), the content blocks per pad, road,
 * pipeline, chimney, carve boxes, machines and the HV switchyard. Palette entries are 1.21 block states: they go
 * through StateParse, then plant.json's own "fallback" map, then a few stand-ins for Create / 1.13+ blocks; anything
 * still unknown is left out (air, logged).
 * Modified: no terrain fit data (the 1.21 structure fit is not ported, see worldgen/HillPlantGen).
 * 1.12.2 port of upstream hillplant/HillPlantData; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HillPlantData {
    public static final class Pad {
        public final String name;
        public final int x0, x1, z0, z1, y;
        public final double t;

        Pad(String name, int x0, int x1, int z0, int z1, int y, double t) {
            this.name = name;
            this.x0 = x0;
            this.x1 = x1;
            this.z0 = z0;
            this.z1 = z1;
            this.y = y;
            this.t = t;
        }

        public boolean contains(int x, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; }
    }

    /** content of a pad: flat x, y, z, palette index quads (y relative to the pad's level) */
    public static final class Group {
        public final Pad pad;
        public final int[] blocks;

        Group(Pad pad, int[] blocks) {
            this.pad = pad;
            this.blocks = blocks;
        }
    }

    /** a machine (id, origin, facing) or an HV template (template, origin, heading); y relative to its pad */
    public static final class Placement {
        public final String id;
        public final int x, y, z;
        public final EnumFacing facing;
        public final Pad pad;

        Placement(String id, int[] a, EnumFacing facing, Pad pad) {
            this.id = id;
            this.x = a[0];
            this.y = a[1];
            this.z = a[2];
            this.facing = facing;
            this.pad = pad;
        }
    }

    /** blocks that neither StateParse nor plant.json's fallback map turn into a 1.12 block */
    private static final Map<String, String> STAND_INS = new HashMap<>();

    static {
        STAND_INS.put("minecraft:stone_brick_slab", "minecraft:stone_slab[variant=stone_brick]");
        STAND_INS.put("minecraft:polished_deepslate", "minecraft:concrete[color=gray]");
        STAND_INS.put("create:metal_girder", "minecraft:iron_bars");
        STAND_INS.put("create:polished_cut_calcite", "minecraft:quartz_block");
        STAND_INS.put("create:framed_glass_pane", "minecraft:glass_pane");
        STAND_INS.put("create:weathered_iron_block", "minecraft:iron_block");
        STAND_INS.put("create:andesite_casing", "minecraft:stone[variant=smooth_andesite]");
        STAND_INS.put("create:brass_casing", "minecraft:stained_hardened_clay[color=yellow]");
    }

    public final int sizeX, sizeZ, valley, top, fixedRise, refX, refZ, chimneyTop, chimneyShrinkFrom;
    public final List<Pad> pads = new ArrayList<>();
    public final Map<String, Group> groups = new LinkedHashMap<>();
    public final List<IBlockState> palette = new ArrayList<>();
    /** the plant's own (1.21) palette entries (/mdg dangling) */
    public final List<String> rawPalette = new ArrayList<>();
    public final int[] roadT, roadKind, chimney;
    public final int pipeZ, pipeX0, pipeX1, stationZ, clearance, manifold, supports;
    public final String pipePad, pipeBlock;
    public final int[][] fitFoot;
    public final List<int[]> carve = new ArrayList<>();
    public final List<Placement> machines = new ArrayList<>();
    public Placement hvTransformer, hvPylon;

    private static HillPlantData data;

    public static synchronized HillPlantData get() {
        if (data != null) return data;
        try (InputStream in = HillPlantData.class.getResourceAsStream("/data/" + MDG.MODID + "/hill_plant/plant.json")) {
            data = new HillPlantData(new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception e) {
            throw new IllegalStateException("hill_plant/plant.json", e);
        }
        return data;
    }

    private static int[] ints(JsonArray a) {
        int[] o = new int[a.size()];
        for (int i = 0; i < o.length; i++) o[i] = a.get(i).getAsInt();
        return o;
    }

    private HillPlantData(JsonObject root) {
        JsonArray size = root.getAsJsonArray("size");
        sizeX = size.get(0).getAsInt();
        sizeZ = size.get(1).getAsInt();
        valley = root.get("valley").getAsInt();
        top = root.get("top").getAsInt();
        for (JsonElement e : root.getAsJsonArray("pads")) {
            JsonObject o = e.getAsJsonObject();
            pads.add(new Pad(o.get("name").getAsString(), o.get("x0").getAsInt(), o.get("x1").getAsInt(), o.get("z0").getAsInt(),
                    o.get("z1").getAsInt(), o.get("y").getAsInt(), o.get("t").getAsDouble()));
        }
        JsonObject fb = root.has("fallback") ? root.getAsJsonObject("fallback") : new JsonObject();
        int unknown = 0;
        for (JsonElement e : root.getAsJsonArray("palette")) {
            String id = e.getAsString();
            rawPalette.add(id);
            IBlockState s = standIn(id);
            if (s.getBlock() == Blocks.AIR && fb.has(id)) s = standIn(fb.get(id).getAsString());
            if (s.getBlock() == Blocks.AIR) {
                unknown++;
                MDG.LOG.warn("hill plant: no 1.12 block for {} (left out)", id);
            }
            palette.add(s);
        }
        if (unknown > 0) MDG.LOG.warn("hill plant: {} of {} palette entries left out", unknown, palette.size());
        JsonObject g = root.getAsJsonObject("groups");
        for (Pad p : pads) groups.put(p.name, new Group(p, g.has(p.name) ? ints(g.getAsJsonArray(p.name)) : new int[0]));
        roadT = new int[sizeX * sizeZ];
        roadKind = new int[sizeX * sizeZ];
        Arrays.fill(roadT, -1);
        int[] r = ints(root.getAsJsonArray("road"));
        for (int i = 0; i + 3 < r.length; i += 4) {
            int x = r[i], z = r[i + 1];
            if (x >= 0 && z >= 0 && x < sizeX && z < sizeZ) {
                roadT[x + z * sizeX] = r[i + 2];
                roadKind[x + z * sizeX] = r[i + 3];
            }
        }
        JsonObject pl = root.getAsJsonObject("pipeline");
        pipeZ = pl.get("z").getAsInt();
        pipeX0 = pl.get("x0").getAsInt();
        pipeX1 = pl.get("x1").getAsInt();
        stationZ = pl.get("station_z").getAsInt();
        clearance = pl.get("clearance").getAsInt();
        manifold = pl.get("manifold").getAsInt();
        supports = pl.get("supports").getAsInt();
        pipePad = pl.has("pad") ? pl.get("pad").getAsString() : "T3";
        pipeBlock = pl.has("pipe") ? pl.get("pipe").getAsString() : MDG.MODID + ":large_steel_fluid_pipe";
        chimney = ints(root.getAsJsonArray("chimney"));
        fixedRise = root.has("fixed_rise") ? root.get("fixed_rise").getAsInt() : 0;
        int[] ref = root.has("ref") ? ints(root.getAsJsonArray("ref")) : new int[]{60, 45};
        refX = ref[0];
        refZ = ref[1];
        chimneyTop = root.has("chimney_top") ? root.get("chimney_top").getAsInt() : top + 104;
        chimneyShrinkFrom = root.has("chimney_shrink_from") ? root.get("chimney_shrink_from").getAsInt() : Integer.MAX_VALUE;
        JsonArray foot = root.getAsJsonObject("fit").getAsJsonArray("foot");
        fitFoot = new int[foot.size()][];
        for (int i = 0; i < fitFoot.length; i++) fitFoot[i] = ints(foot.get(i).getAsJsonArray());
        if (root.has("carve")) for (JsonElement e : root.getAsJsonArray("carve")) carve.add(ints(e.getAsJsonArray()));
        if (root.has("hv")) {
            JsonObject hv = root.getAsJsonObject("hv");
            hvTransformer = placement(hv.getAsJsonObject("transformer"), "template", "heading");
            hvPylon = placement(hv.getAsJsonObject("pylon"), "template", "heading");
        }
        if (root.has("machines")) for (JsonElement e : root.getAsJsonArray("machines")) machines.add(placement(e.getAsJsonObject(), "id", "facing"));
    }

    private Placement placement(JsonObject o, String idKey, String dirKey) {
        EnumFacing f = EnumFacing.byName(o.get(dirKey).getAsString());
        return new Placement(o.get(idKey).getAsString(), ints(o.getAsJsonArray("origin")), f == null ? EnumFacing.NORTH : f, pad(o.get("pad").getAsString()));
    }

    /** a 1.21 state string -> 1.12 state (StateParse, then our stand-ins); air when there is none */
    public static IBlockState standIn(String id) {
        IBlockState s = StateParse.parse(id);
        if (s.getBlock() != Blocks.AIR) return s;
        int b = id.indexOf('[');
        String to = STAND_INS.get(b < 0 ? id : id.substring(0, b));
        return to == null ? s : StateParse.parse(to);
    }

    public Pad pad(String name) {
        for (Pad p : pads) if (p.name.equals(name)) return p;
        throw new IllegalArgumentException(name);
    }

    public Pad padAt(int x, int z) {
        for (Pad p : pads) if (p.contains(x, z)) return p;
        return null;
    }
}
