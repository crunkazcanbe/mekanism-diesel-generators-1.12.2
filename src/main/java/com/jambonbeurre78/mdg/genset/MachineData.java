package com.jambonbeurre78.mdg.genset;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * A machine's layout, read from data/mekanismdieselgenerators/machines/&lt;id&gt;.json on the classpath: cells (local
 * position, construction symbol, module, index, has a model), the controller, the exhaust outlet, ports, radiator fans
 * and per-cell collision / ladder boxes.
 * Modified for the 1.12.2 port: records -> classes, VoxelShape -> lists of AxisAlignedBB per facing.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class MachineData {
    public static final char AIR = '_';
    public final MachineType type;
    public final List<Cell> cells;
    public final List<Fan> fans;
    public final BlockPos controller;
    @Nullable
    public final BlockPos outlet;
    public final List<Port> ports;
    public final double cx, cy, cz;
    /** controller category ("power", "process", ...; upstream 1.5.0), or null */
    @Nullable
    public final String category;
    private final Map<String, Cell[]> byModule = new HashMap<>();
    private final Map<String, BlockPos> modulePos = new HashMap<>();
    private final Map<Cell, List<AxisAlignedBB>[]> shapes = new HashMap<>();
    private final Map<Cell, List<AxisAlignedBB>[]> ladders = new HashMap<>();
    private final Map<BlockPos, Cell> byLocal = new HashMap<>();
    private static final Map<MachineType, MachineData> CACHE = new EnumMap<>(MachineType.class);

    private MachineData(MachineType type, JsonObject json) {
        this.type = type;
        JsonObject modules = json.getAsJsonObject("modules");
        for (MachineType.ModuleDef def : type.modules) {
            JsonObject m = modules.getAsJsonObject(def.name());
            if (m == null) throw new IllegalStateException(type.id() + ": missing module " + def.name());
            JsonArray size = m.getAsJsonArray("size");
            if (size.get(0).getAsInt() != def.sx() || size.get(1).getAsInt() != def.sy() || size.get(2).getAsInt() != def.sz())
                throw new IllegalStateException(type.id() + ": size mismatch for module " + def.name());
            if (m.has("count") ? m.get("count").getAsInt() != def.cells() : def.cells() > 0)
                throw new IllegalStateException(type.id() + ": cell count mismatch for module " + def.name());
            this.modulePos.put(def.name(), pos(m.getAsJsonArray("pos")));
            this.byModule.put(def.name(), new Cell[def.cellCount()]);
        }
        List<Cell> list = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("cells")) {
            JsonArray a = e.getAsJsonArray();
            Cell c = new Cell(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()),
                    a.get(3).getAsString().charAt(0), a.get(4).getAsString(), a.get(5).getAsInt(), a.get(6).getAsBoolean());
            list.add(c);
            this.byModule.get(c.module)[c.index] = c;
            this.byLocal.put(c.local, c);
        }
        this.cells = Collections.unmodifiableList(list);
        this.controller = pos(json.getAsJsonArray("controller"));
        this.category = json.has("category") && !json.get("category").isJsonNull() ? json.get("category").getAsString() : null;
        this.outlet = json.get("outlet").isJsonNull() ? null : pos(json.getAsJsonArray("outlet"));
        List<Port> ports = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("ports")) {
            JsonObject p = e.getAsJsonObject();
            ports.add(new Port(PortKind.valueOf(p.get("kind").getAsString().toUpperCase(Locale.ROOT)),
                    pos(p.getAsJsonArray("pos")), EnumFacing.byName(p.get("face").getAsString())));
        }
        if (type.shaftOutput() && ports.stream().noneMatch(p -> p.kind == PortKind.FE))
            for (Cell c : list) if (c.symbol == 'K') ports.add(new Port(PortKind.FE, c.local, type.driveSide()));   // 1.12.2: FE out where the shaft would be
        this.ports = Collections.unmodifiableList(ports);
        List<Fan> fans = new ArrayList<>();
        if (json.has("fans")) {
            for (JsonElement e : json.getAsJsonArray("fans")) {
                JsonObject f = e.getAsJsonObject();
                JsonArray p = f.getAsJsonArray("pos");
                JsonArray rgb = f.getAsJsonArray("rgb");
                fans.add(new Fan(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble(),
                        EnumFacing.Axis.byName(f.get("axis").getAsString()), f.get("r").getAsDouble(), f.get("w").getAsDouble(),
                        f.get("hub").getAsDouble(), rgb.get(0).getAsInt() << 16 | rgb.get(1).getAsInt() << 8 | rgb.get(2).getAsInt()));
            }
        }
        this.fans = Collections.unmodifiableList(fans);
        if (json.has("shapes")) {
            readShapes(json.getAsJsonArray("shapes"), list, this.shapes);
            if (json.has("ladders")) readShapes(json.getAsJsonArray("ladders"), list, this.ladders);
        }
        JsonArray c = json.getAsJsonArray("center");
        this.cx = c.get(0).getAsDouble();
        this.cy = c.get(1).getAsDouble();
        this.cz = c.get(2).getAsDouble();
    }

    @SuppressWarnings("unchecked")
    private static void readShapes(JsonArray all, List<Cell> cells, Map<Cell, List<AxisAlignedBB>[]> into) {
        for (int i = 0; i < all.size() && i < cells.size(); i++) {
            if (all.get(i).isJsonNull()) continue;
            List<int[]> boxes = new ArrayList<>();
            for (JsonElement b : all.get(i).getAsJsonArray()) {
                JsonArray a = b.getAsJsonArray();
                int[] box = new int[6];
                for (int k = 0; k < 6; k++) box[k] = a.get(k).getAsInt();
                boxes.add(box);
            }
            List<AxisAlignedBB>[] byFacing = new List[4];
            for (EnumFacing f : EnumFacing.HORIZONTALS) byFacing[f.getHorizontalIndex()] = shape(boxes, f);
            into.put(cells.get(i), byFacing);
        }
    }

    /** boxes given in north-facing pixels, turned to {@code facing}, in block units */
    public static List<AxisAlignedBB> shape(List<int[]> boxes, EnumFacing facing) {
        List<AxisAlignedBB> out = new ArrayList<>();
        for (int[] b : boxes) {
            double x0 = b[0], z0 = b[2], x1 = b[3], z1 = b[5];
            double[] r;
            switch (facing) {
                case EAST: r = new double[]{16 - z1, x0, 16 - z0, x1}; break;
                case SOUTH: r = new double[]{16 - x1, 16 - z1, 16 - x0, 16 - z0}; break;
                case WEST: r = new double[]{z0, 16 - x1, z1, 16 - x0}; break;
                default: r = new double[]{x0, z0, x1, z1};
            }
            out.add(new AxisAlignedBB(r[0] / 16, b[1] / 16.0, r[1] / 16, r[2] / 16, b[4] / 16.0, r[3] / 16));
        }
        return Collections.unmodifiableList(out);
    }

    @Nullable
    public List<AxisAlignedBB> shape(Cell cell, EnumFacing facing) {
        List<AxisAlignedBB>[] s = this.shapes.get(cell);
        return s == null ? null : s[facing.getHorizontalIndex()];
    }

    @Nullable
    public List<AxisAlignedBB> ladder(Cell cell, EnumFacing facing) {
        List<AxisAlignedBB>[] s = this.ladders.get(cell);
        return s == null ? null : s[facing.getHorizontalIndex()];
    }

    private static BlockPos pos(JsonArray a) {
        return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    public static synchronized MachineData get(MachineType type) {
        return CACHE.computeIfAbsent(type, t -> {
            String path = "/data/mekanismdieselgenerators/machines/" + t.id() + ".json";
            try (InputStream in = MachineData.class.getResourceAsStream(path)) {
                if (in == null) throw new IllegalStateException("missing " + path);
                return new MachineData(t, new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (IOException e) {
                throw new IllegalStateException("cannot read " + path, e);
            }
        });
    }

    @Nullable
    public Cell cell(String module, int index) {
        Cell[] arr = this.byModule.get(module);
        return arr != null && index >= 0 && index < arr.length ? arr[index] : null;
    }

    @Nullable
    public Cell cellAt(BlockPos local) { return this.byLocal.get(local); }

    public Cell firstSolid() {
        for (Cell c : this.cells) if (!c.airCell()) return c;
        throw new IllegalStateException(this.type.id() + ": no block");
    }

    public Cell lastSolid() {
        for (int i = this.cells.size() - 1; i >= 0; i--) if (!this.cells.get(i).airCell()) return this.cells.get(i);
        throw new IllegalStateException(this.type.id() + ": no block");
    }

    @Nullable
    public Port portAt(BlockPos local) {
        for (Port p : this.ports) if (p.local.equals(local)) return p;
        return null;
    }

    public static final class Cell {
        public final BlockPos local;
        public final char symbol;
        public final String module;
        public final int index;
        public final boolean hasModel;

        Cell(BlockPos local, char symbol, String module, int index, boolean hasModel) {
            this.local = local;
            this.symbol = symbol;
            this.module = module;
            this.index = index;
            this.hasModel = hasModel;
        }

        public BlockPos local() { return local; }
        public char symbol() { return symbol; }
        public String module() { return module; }
        public int index() { return index; }
        public boolean hasModel() { return hasModel; }
        public boolean airCell() { return this.symbol == AIR; }
    }

    public static final class Fan {
        public final double x, y, z, radius, width, hub;
        public final EnumFacing.Axis axis;
        public final int rgb;

        Fan(double x, double y, double z, EnumFacing.Axis axis, double radius, double width, double hub, int rgb) {
            this.x = x; this.y = y; this.z = z; this.axis = axis; this.radius = radius; this.width = width; this.hub = hub; this.rgb = rgb;
        }
    }

    public static final class Port {
        public final PortKind kind;
        public final BlockPos local;
        public final EnumFacing face;

        Port(PortKind kind, BlockPos local, EnumFacing face) {
            this.kind = kind;
            this.local = local;
            this.face = face;
        }

        public PortKind kind() { return kind; }
        public BlockPos local() { return local; }
        public EnumFacing face() { return face; }
    }

    /** HFO heavy fuel, NG gas (dual fuel), AIR starting air, OILOUT used oil out (upstream 1.5.0) */
    public enum PortKind { FUEL, FE, COLD, HOT, STEAM, ITEM, FLUID, FEIN, GASOUT, OIL, HFO, NG, AIR, OILOUT }
}
