package com.jambonbeurre78.mdg.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.*;
import com.jambonbeurre78.mdg.lights.LightBlock;
import com.jambonbeurre78.mdg.lights.LightTile;
import com.jambonbeurre78.mdg.process.TileRefineryUnit;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * The two generated sites of upstream 1.5.0, placed one chunk-sized box at a time (world generation) or whole
 * (/mdg spawn): the offshore oil platform (105 x 116 x 48, grey or red, 22 machines, V16 genset, gas turbine) and the
 * refinery site (320 x 91 x 284, ~190 machines). Every machine is placed formed, controllers prefilled (gensets fuelled
 * with water and a full starter, process units with their feed and a full battery, product tanks part full, lamps on)
 * so it can be started where it stands.
 * Modified for the 1.12.2 port: own tile reader (SiteTemplate), clip boxes instead of structure pieces; machines with
 * a Create drive (W22 motors, pumps) need Create (wave 5); without it shaft units run from their battery / FE.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class Sites {
    private Sites() {}

    public enum Kind {
        OFFSHORE("offshore_platform", 105, 116, 48), OFFSHORE_RED("offshore_platform_red", 105, 116, 48), REFINERY("refinery_site", 320, 91, 284);

        public final String prefix;
        public final int sx, sy, sz;

        Kind(String prefix, int sx, int sy, int sz) {
            this.prefix = prefix;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
        }

        public boolean offshore() { return this != REFINERY; }
    }

    public static final int TILE = 40, REFINERY_UNDER = 17, OFFSHORE_SEA_Y = 34;
    /** platform: on top of the flare boom's red / white stack (upstream's template ends it in a bare black block) */
    public static final BlockPos FLARE_TIP = new BlockPos(101, 108, 8);

    /** a machine of a site: type, origin (local), facing */
    public static final class Slot {
        final String key;
        final MachineType type;
        final BlockPos origin;
        final EnumFacing facing;

        Slot(String key, MachineType type, BlockPos origin, EnumFacing facing) {
            this.key = key;
            this.type = type;
            this.origin = origin;
            this.facing = facing;
        }
    }

    private static final Map<Kind, List<Slot>> SLOTS = new EnumMap<>(Kind.class);

    private static JsonObject json(String path) {
        try (InputStream in = Sites.class.getResourceAsStream("/data/" + MDG.MODID + "/" + path)) {
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static BlockPos pos(JsonArray a) { return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()); }

    @Nullable
    static MachineType offshoreType(String key) {
        String k = key.equals("v16") ? key : key.replaceAll("[0-9]+$", "");
        switch (k) {
            case "topdrive": return MachineType.OFS_TOPDRIVE;
            case "drawworks": return MachineType.OFS_DRAWWORKS;
            case "mudpump": return MachineType.OFS_MUD_PUMP;
            case "mudsys": return MachineType.OFS_MUD_SYSTEM;
            case "bop": return MachineType.OFS_BOP;
            case "accum": return MachineType.OFS_ACCUMULATOR;
            case "tree": return MachineType.OFS_XMAS_TREE;
            case "manifold": return MachineType.OFS_MANIFOLD;
            case "hpsep": return MachineType.OFS_HP_SEPARATOR;
            case "lpsep": return MachineType.OFS_LP_SEPARATOR;
            case "testsep": return MachineType.OFS_TEST_SEPARATOR;
            case "centri": return MachineType.OFS_CENTRIFUGE;
            case "metering": return MachineType.OFS_METERING;
            case "pig": return MachineType.OFS_PIG_LAUNCHER;
            case "comptrain": return MachineType.OFS_COMPRESSOR_TRAIN;
            case "glycol": return MachineType.OFS_GLYCOL;
            case "deaer": return MachineType.OFS_DEAERATOR;
            case "lift": return MachineType.OFS_LIFT_PUMP;
            case "inj": return MachineType.OFS_INJECTION_PUMP;
            case "hydro": return MachineType.OFS_HYDROCYCLONES;
            case "ro": return MachineType.OFS_FRESH_WATER;
            case "kodrum": return MachineType.OFS_KO_DRUM;
            case "turb": return MachineType.TURBINE;
            case "v16": return MachineType.GENSET;
            default: return null;
        }
    }

    /** cells of the original's end-suction pumps (refinery machines, platform extras) and their shaft side: the pump with Create, else a plain pipe keeps the line whole */
    private static final Map<Kind, List<BlockPos>> PUMP_CELLS = new EnumMap<>(Kind.class);
    private static final Map<Kind, List<EnumFacing>> PUMP_SHAFTS = new EnumMap<>(Kind.class);
    /** the original's 3 x 3 x 2 machines on a W22 (shaft pumps, air compressors): id, origin, shaft side[, "fire": driven by a TDI, not a W22] */
    private static final Map<Kind, List<Object[]>> AUX = new EnumMap<>(Kind.class);
    /** the refinery's fuel machines (oil blenders): block, origin, facing */
    private static final Map<Kind, List<Object[]>> FUEL = new EnumMap<>(Kind.class);

    // ---- upstream AuxMachine geometry: cells x (across), y, z (towards the shaft) of a 3 x 3 x 2 machine, the drive on (1, 1, 1)

    /** a model side turned for a machine whose shaft faces 'shaft' (the model's shaft faces south) */
    public static EnumFacing auxTurn(EnumFacing model, EnumFacing shaft) {
        if (model.getAxis() == EnumFacing.Axis.Y) return model;
        int n = shaft == EnumFacing.WEST ? 1 : shaft == EnumFacing.NORTH ? 2 : shaft == EnumFacing.EAST ? 3 : 0;
        for (int i = 0; i < n; i++) model = model.rotateY();
        return model;
    }

    public static BlockPos auxCell(BlockPos origin, int x, int y, int z, EnumFacing shaft) {
        EnumFacing east = auxTurn(EnumFacing.EAST, shaft), south = auxTurn(EnumFacing.SOUTH, shaft);
        return origin.add(east.getXOffset() * x + south.getXOffset() * z, y, east.getZOffset() * x + south.getZOffset() * z);
    }

    /**
     * the pipe beside 'cell' (on side 'towardPipe') meets a port of a shaft pump / air compressor: the one block on the
     * drive cell draws the whole 3 x 3 x 2 machine, its inlet / outlet sit on outer cells that hold no block
     */
    public static boolean auxPort(World world, BlockPos cell, EnumFacing towardPipe) {
        if (!world.isAirBlock(cell)) return false;
        for (EnumFacing shaft : EnumFacing.Plane.HORIZONTAL)
            for (int[] q : AUX_PORTS) {
                if (auxTurn(EnumFacing.byIndex(q[3]), shaft) != towardPipe) continue;
                BlockPos origin = cell.subtract(auxCell(BlockPos.ORIGIN, q[0], q[1], q[2], shaft));
                BlockPos drive = auxCell(origin, 1, 1, 1, shaft);
                if (!world.isBlockLoaded(drive)) continue;
                IBlockState s = world.getBlockState(drive);
                if (s.getBlock().getRegistryName() == null || !MDG.MODID.equals(s.getBlock().getRegistryName().getNamespace())) continue;
                String id = s.getBlock().getRegistryName().getPath();
                if ((q[4] == 0 ? "shaft_pump" : "air_compressor").equals(id) && s.getBlock().getMetaFromState(s) == shaft.getIndex()) return true;
            }
        return false;
    }

    /** x, y, z, model side (EnumFacing index), machine (0 shaft pump, 1 air compressor): the ports of the 3 x 3 x 2 machines (AuxPumpTile, AirCompressorTile) */
    private static final int[][] AUX_PORTS = {{1, 1, 0, 2, 0}, {2, 2, 0, 5, 0}, {2, 1, 0, 5, 1}};

    public static BlockPos auxOrigin(BlockPos drive, EnumFacing shaft) {
        BlockPos d = auxCell(BlockPos.ORIGIN, 1, 1, 1, shaft);
        return drive.subtract(d);
    }

    public static synchronized List<Slot> slots(Kind kind) {
        List<Slot> l = SLOTS.get(kind);
        if (l != null) return l;
        l = new ArrayList<>();
        List<BlockPos> pumps = new ArrayList<>();
        List<EnumFacing> shafts = new ArrayList<>();
        List<Object[]> aux = new ArrayList<>(), fuel = new ArrayList<>();
        PUMP_CELLS.put(kind, pumps);
        PUMP_SHAFTS.put(kind, shafts);
        AUX.put(kind, aux);
        FUEL.put(kind, fuel);
        if (kind.offshore()) {
            for (JsonElement e : json("offshore/pipes.json").getAsJsonArray("extras")) {
                JsonObject o = e.getAsJsonObject();
                if (!o.get("id").getAsString().equals("end_suction_pump")) continue;
                pumps.add(pos(o.getAsJsonArray("origin")));
                shafts.add(EnumFacing.byName(o.get("facing").getAsString()));
            }
            for (JsonElement e : json("offshore/platform.json").getAsJsonArray("machines")) {
                JsonObject o = e.getAsJsonObject();
                String key = o.get("key").getAsString();
                if (key.startsWith("expump") || key.matches("air[0-9]+")) {      // rotation 0 on the platform: shaft to the south
                    aux.add(new Object[]{key.startsWith("expump") ? "shaft_pump" : "air_compressor", pos(o.getAsJsonArray("pos")), EnumFacing.SOUTH});
                    continue;
                }
                if (key.matches("fire[0-9]+")) {      // upstream OffshoreCreate.auxMachine: diesel firewater pump = shaft pump driven by a TDI (bigMotor)
                    BlockPos p = pos(o.getAsJsonArray("pos"));
                    aux.add(new Object[]{"shaft_pump", p, EnumFacing.SOUTH, "fire"});
                    BlockPos tdi = bigMotor(MachineType.TDI, auxCell(p, 1, 1, 1, EnumFacing.SOUTH), EnumFacing.SOUTH);
                    if (tdi != null) l.add(new Slot(key, MachineType.TDI, tdi, EnumFacing.NORTH));
                    continue;
                }
                MachineType t = offshoreType(key);
                if (t == null || !t.formable()) continue;
                JsonArray sz = o.getAsJsonArray("size");
                int rot = o.get("rotation").getAsInt() & 3, sx = sz.get(0).getAsInt(), szz = sz.get(2).getAsInt();
                if (key.startsWith("pig")) rot = (rot + 2) & 3;      // our pig launcher's ports are the other way round from the platform plan (metering -> launcher -> export line)
                BlockPos p = pos(o.getAsJsonArray("pos"));
                EnumFacing f = rot == 1 ? EnumFacing.EAST : rot == 2 ? EnumFacing.SOUTH : rot == 3 ? EnumFacing.WEST : EnumFacing.NORTH;
                BlockPos origin = rot == 1 ? p.add(szz - 1, 0, 0) : rot == 2 ? p.add(sx - 1, 0, szz - 1) : rot == 3 ? p.add(0, 0, sx - 1) : p;
                l.add(new Slot(o.get("key").getAsString(), t, origin, f));
            }
        } else {
            for (JsonElement e : json("refinery/site.json").getAsJsonArray("machines")) {
                JsonObject o = e.getAsJsonObject();
                String id = o.get("id").getAsString();
                if (id.equals("shaft_pump") || id.equals("air_compressor")) {
                    aux.add(new Object[]{id, pos(o.getAsJsonArray("origin")), EnumFacing.byName(o.get("facing").getAsString())});
                    continue;
                }
                if (id.equals("end_suction_pump")) {
                    pumps.add(pos(o.getAsJsonArray("origin")));
                    shafts.add(EnumFacing.byName(o.get("facing").getAsString()));
                    continue;
                }
                net.minecraft.block.Block fb = Block(id);
                if (fb instanceof com.jambonbeurre78.mdg.machines.BlockFuelMachine) {      // upstream addSlot: fuel machines (oil blenders) whole, all cells
                    fuel.add(new Object[]{fb, pos(o.getAsJsonArray("origin")), EnumFacing.byName(o.get("facing").getAsString())});
                    continue;
                }
                MachineType t = id.equals("loading_arm") ? MachineType.LOADING_ARM : MachineType.byId(id);
                if (t == null || !t.formable()) continue;
                l.add(new Slot(id, t, pos(o.getAsJsonArray("origin")), EnumFacing.byName(o.get("facing").getAsString())));
            }
        }
        if (kind.offshore() && MachineType.MOTOR_M.formable())      // upstream OffshoreCreate.motors: the injection pumps' drive is an M motor
            for (Slot s : new ArrayList<>(l)) {
                if (s.type != MachineType.OFS_INJECTION_PUMP) continue;
                for (Object[] k : drivesOf(s)) {
                    BlockPos m = bigMotor(MachineType.MOTOR_M, (BlockPos) k[0], (EnumFacing) k[1]);
                    if (m != null) l.add(new Slot(s.key + "_motor", MachineType.MOTOR_M, m, ((EnumFacing) k[1]).getOpposite()));
                }
            }
        SLOTS.put(kind, l);
        return l;
    }

    /** upstream OffshoreCreate.motors: each drive end ('K') of a unit, the side its motor goes on and the motor's length (local site coords) */
    private static List<Object[]> drivesOf(Slot s) {
        MachineData data = MachineData.get(s.type);
        List<Object[]> out = new ArrayList<>();
        for (MachineData.Cell c : data.cells) {
            if (c.symbol != 'K') continue;
            EnumFacing ls = s.type.driveSide();
            BlockPos next = c.local.offset(ls);
            for (MachineData.Cell o : data.cells) if (o.local.equals(next)) { ls = ls.getOpposite(); break; }
            int w = 0, h = 0, d = 0;
            for (MachineData.Cell o : data.cells) {
                w = Math.max(w, o.local.getX() + 1);
                h = Math.max(h, o.local.getY() + 1);
                d = Math.max(d, o.local.getZ() + 1);
            }
            int len = 0;
            for (int k = 1; k <= 3; k++) {      // the motor is as long as the unit is deep behind its drive end (none: 3)
                BlockPos q = c.local.offset(ls, k);
                if (q.getX() < 0 || q.getY() < 0 || q.getZ() < 0 || q.getX() >= w || q.getY() >= h || q.getZ() >= d) break;
                len = k;
            }
            out.add(new Object[]{Multiblock.toWorld(s.origin, s.facing, c.local), Multiblock.toWorld(s.facing, ls), len == 0 ? 3 : len});
        }
        return out;
    }

    /** upstream OffshoreCreate.bigMotor: origin of a formed engine / motor whose drive end ('K') sits beside 'drive' on 'side', facing back at it */
    @Nullable
    private static BlockPos bigMotor(MachineType type, BlockPos drive, EnumFacing side) {
        for (MachineData.Cell c : MachineData.get(type).cells)
            if (c.symbol == 'K') return drive.offset(side).subtract(Multiblock.toWorld(BlockPos.ORIGIN, side.getOpposite(), c.local));
        return null;
    }

    /** templates of a site: name -> local offset */
    public static Map<String, BlockPos> tiles(Kind kind) {
        Map<String, BlockPos> m = new LinkedHashMap<>();
        int nx = (kind.sx + TILE - 1) / TILE, ny = (kind.sy + TILE - 1) / TILE, nz = (kind.sz + TILE - 1) / TILE;
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < ny; j++)
                for (int k = 0; k < nz; k++) {
                    String name = kind.prefix + "_" + i + "_" + j + "_" + k;
                    if (SiteTemplate.get(name) != null) m.put(name, new BlockPos(i * TILE, j * TILE - (kind == Kind.REFINERY ? REFINERY_UNDER : 0), k * TILE));
                }
        return m;
    }

    /** the template's own (1.21) block at a site-local position, null outside / nothing there (/mdg dangling) */
    @Nullable
    public static String templateAt(Kind kind, BlockPos local) {
        int ty = local.getY() + (kind == Kind.REFINERY ? REFINERY_UNDER : 0);
        if (local.getX() < 0 || local.getZ() < 0 || ty < 0) return null;
        SiteTemplate t = SiteTemplate.get(kind.prefix + "_" + local.getX() / TILE + "_" + ty / TILE + "_" + local.getZ() / TILE);
        return t == null ? null : t.rawAt(local.getX() % TILE, ty % TILE, local.getZ() % TILE);
    }

    /** the origin (min corner) of a site whose middle is at x, z: sea-based for the platform, ground for the refinery */
    public static BlockPos origin(Kind kind, World world, int cx, int cz, int ground) {
        if (kind.offshore()) return new BlockPos(cx - kind.sx / 2, world.getSeaLevel() - OFFSHORE_SEA_Y, cz - kind.sz / 2);
        return new BlockPos(cx - kind.sx / 2, ground, cz - kind.sz / 2);
    }

    public static StructureBoundingBox box(Kind kind, BlockPos origin) {
        int under = kind == Kind.REFINERY ? REFINERY_UNDER : 0, m = kind == Kind.REFINERY ? SKIRT : 0;
        return new StructureBoundingBox(origin.getX() - m, origin.getY() - under, origin.getZ() - m, origin.getX() + kind.sx - 1 + m, origin.getY() + kind.sy - 1, origin.getZ() + kind.sz - 1 + m);
    }

    /** everything of the site inside clip (a chunk column for world generation, the whole box for /mdg spawn) */
    public static int place(World world, Kind kind, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        if (kind == Kind.REFINERY) n += ground(world, kind, origin, clip);
        for (Map.Entry<String, BlockPos> t : tiles(kind).entrySet()) {
            SiteTemplate st = SiteTemplate.get(t.getKey());
            if (st != null) n += st.place(world, origin.add(t.getValue()), clip);
        }
        n += machines(world, kind, origin, clip);
        n += drives(world, kind, origin, clip);
        if (kind == Kind.REFINERY) {
            for (BlockPos c : dockCables()) {      // upstream RefineryDocks: the loading arms' motor feeds come out (the arms have no motors)
                BlockPos p = origin.add(c);
                if (clip.isVecInside(p)) FastSet.set(world, p, Blocks.AIR.getDefaultState());
            }
            n += powerLinks(world, origin, clip);
            // 1.12.2 port: the cable bus ran into the 7 x 7 base of upstream's large wind generator (Mekanism More Machines); our stand-in is
            // Mekanism's wind generator on its centre cell (287, 1, 168, output side south): a cable from the bus's three ports to it
            if (net.minecraft.block.Block.getBlockFromName("mekanismgenerators:generator") != null)
                for (int[] c : new int[][]{{286, 1, 171}, {287, 1, 171}, {288, 1, 171}, {287, 1, 170}, {287, 1, 169}}) {
                    BlockPos p = origin.add(c[0], c[1], c[2]);
                    if (clip.isVecInside(p) && world.isAirBlock(p)) {
                        FastSet.set(world, p, Block("power_cable_platinum_16x").getDefaultState());
                        n++;
                    }
                }
            n += isomerisationFeed(world, origin, clip);
            n += w50GasLine(world, origin, clip);
            n += alkylationFeed(world, origin, clip);
            n += keroseneFeed(world, origin, clip);
            // the Claus units' sulfur tube and the granulator's tube end one cell apart diagonally (214,3 / 215,4): one tube joins them
            n += pipeCell(world, origin.add(214, 3, 147), "item_tube", clip, EnumFacing.UP);
            n += pipeCell(world, origin.add(214, 4, 147), "item_tube", clip, EnumFacing.DOWN, EnumFacing.EAST);
            n += pipeCell(world, origin.add(215, 4, 147), "item_tube", clip, EnumFacing.WEST);
        } else n += platformLinks(world, origin, clip);
        if (kind.offshore()) {
            n += legs(world, kind, origin, clip);
            lamps(world, origin, clip);
            BlockPos tip = origin.add(FLARE_TIP);
            if (clip.isVecInside(tip) && world.isAirBlock(tip)) {
                FastSet.set(world, tip, Block("flare_tip").getDefaultState());
                n++;
            }
        }
        n += supports(world, kind, origin, clip);
        java.util.Set<BlockPos> clear = keepClear(kind);
        n += brace(world, clip, q -> clear.contains(q.subtract(origin)), kind.offshore());
        return n;
    }

    /**
     * 1.12.2 port: once a chunk column of a site is built, every horizontal fluid line cell in it that nothing holds
     * (ConnectorBlock.support: nothing under, beside or over it) gets a support every 4 cells along its run (x / z a
     * multiple of 4; its neighbours on the run when that one can't): a hanger rod up to the deck / beam / line above
     * (first choice on the rigs), else a post down to the first footing through air, plants and water (a pile into a
     * basin or the sea bed), a lattice tower when taller than 16. Only into air / water / plant cells, never into
     * blocked (machine) cells, so no machine, walkway block or line is touched. Returns the blocks placed.
     */
    public static int brace(World world, StructureBoundingBox clip, java.util.function.Predicate<BlockPos> blocked, boolean hangFirst) {
        Map<BlockPos, boolean[]> loose = new HashMap<>();       // unheld horizontal cells -> {joined west, east, north, south}
        for (int cx = clip.minX >> 4; cx <= clip.maxX >> 4; cx++)
            for (int cz = clip.minZ >> 4; cz <= clip.maxZ >> 4; cz++) {
                if (!world.isBlockLoaded(new BlockPos(cx << 4, 64, cz << 4))) continue;
                for (BlockPos p : new ArrayList<>(world.getChunk(cx, cz).getTileEntityMap().keySet())) {
                    if (!clip.isVecInside(p)) continue;
                    net.minecraft.block.Block b = world.getBlockState(p).getBlock();
                    if (!(b instanceof com.jambonbeurre78.mdg.pipe.FluidPipeBlock)) continue;
                    com.jambonbeurre78.mdg.pipe.ConnectorBlock cb = (com.jambonbeurre78.mdg.pipe.ConnectorBlock) b;
                    String[] sd = cb.sidesNow(world, p);
                    if (com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[1]) && "none".equals(sd[0]) && !com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[2])
                            && !com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[3]) && !com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[4]) && !com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[5])) {
                        // a riser that ends in the air over the floor: a post under it (a floor / deck right under it gets a sleeve instead)
                        int k = reach(world, p, EnumFacing.DOWN, 16, clip, blocked);
                        IBlockState post = Block("pipe_support").getDefaultState();
                        for (int i = 1; i <= k; i++) FastSet.set(world, p.down(i), post);
                        continue;
                    }
                    if (com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[1]) && "none".equals(sd[0]) && cb.support(world, p, sd).isEmpty()) {
                        // the foot of a riser that turns sideways just over the floor / a railing: a short dummy leg under the bend
                        int k = reach(world, p, EnumFacing.DOWN, 3, clip, blocked);
                        if (k <= 2) for (int i = 1; i <= k; i++) FastSet.set(world, p.down(i), Block("pipe_support").getDefaultState());
                        continue;
                    }
                    if (com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[0]) || com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[1])) continue;
                    boolean port = false;
                    for (String v : sd) port |= "port".equals(v);
                    if (port || !cb.support(world, p, sd).isEmpty()) continue;
                    loose.put(p, new boolean[]{com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[4]), com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[5]),
                            com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[2]), com.jambonbeurre78.mdg.pipe.ConnectorBlock.real(sd[3])});
                }
            }
        // every run of loose cells along x / z: a pick on each multiple of 4, then more until every cell is within 2 of a
        // pick or of a held / vertical cell the run ends on (a cell outside this column counts as nothing: the other
        // column does its own side)
        Set<BlockPos> picks = new LinkedHashSet<>();
        for (EnumFacing d : new EnumFacing[]{EnumFacing.EAST, EnumFacing.SOUTH}) {
            int back = d == EnumFacing.EAST ? 0 : 2, fwd = back + 1;
            for (Map.Entry<BlockPos, boolean[]> e : loose.entrySet()) {
                boolean[] a = e.getValue();
                if (!a[back] && !a[fwd]) continue;
                BlockPos prev = e.getKey().offset(d.getOpposite());
                if (a[back] && loose.containsKey(prev) && loose.get(prev)[fwd]) continue;      // not the run's first cell
                List<BlockPos> run = new ArrayList<>();
                for (BlockPos q = e.getKey(); ; q = q.offset(d)) {
                    run.add(q);
                    BlockPos nx = q.offset(d);
                    if (!loose.get(q)[fwd] || !loose.containsKey(nx) || !loose.get(nx)[back]) break;
                }
                boolean headHeld = a[back] && clip.isVecInside(prev);
                BlockPos last = run.get(run.size() - 1);
                boolean tailHeld = loose.get(last)[fwd] && clip.isVecInside(last.offset(d));
                int n = run.size(), lastPick = -99;
                boolean[] mine = new boolean[n];
                for (int i = 0; i < n; i++) {
                    BlockPos q = run.get(i);
                    if (Math.floorMod(d == EnumFacing.EAST ? q.getX() : q.getZ(), 4) == 0) mine[i] = true;
                }
                for (int i = 0; i < n; i++) {
                    if (mine[i]) lastPick = i;
                    boolean near = i - lastPick <= 2 || headHeld && i <= 1 || tailHeld && i >= n - 2;
                    for (int j = i + 1; j <= Math.min(n - 1, i + 2) && !near; j++) near = mine[j];
                    if (!near) {
                        int j = Math.min(n - 1, i + 2);
                        mine[j] = true;
                    }
                }
                for (int i = 0; i < n; i++) if (mine[i]) picks.add(run.get(i));
            }
        }
        for (Map.Entry<BlockPos, boolean[]> e : loose.entrySet()) {
            boolean[] a = e.getValue();
            if (!a[0] && !a[1] && !a[2] && !a[3]) picks.add(e.getKey());       // a lone cell
        }
        int n = 0;
        Set<BlockPos> done = new HashSet<>();
        for (BlockPos p : picks) {
            if (done.contains(p)) continue;
            int k = anchor(world, p, clip, blocked, hangFirst);
            if (k > 0) { n += k; done.add(p); continue; }
            boolean[] a = loose.get(p);
            EnumFacing[] side = {EnumFacing.WEST, EnumFacing.EAST, EnumFacing.NORTH, EnumFacing.SOUTH};
            for (int i = 0; i < 4; i++) {
                if (!a[i] || !loose.containsKey(p.offset(side[i])) || done.contains(p.offset(side[i]))) continue;
                if ((k = anchor(world, p.offset(side[i]), clip, blocked, hangFirst)) > 0) { n += k; done.add(p.offset(side[i])); break; }
            }
        }
        return n;
    }

    /** one support for the line cell at p (see brace); the blocks placed, 0 when nothing fits */
    private static int anchor(World world, BlockPos p, StructureBoundingBox clip, java.util.function.Predicate<BlockPos> blocked, boolean hangFirst) {
        int up = reach(world, p, EnumFacing.UP, 16, clip, blocked), down = reach(world, p, EnumFacing.DOWN, 96, clip, blocked);
        EnumFacing d;
        if (hangFirst) d = up > 0 ? EnumFacing.UP : down > 0 ? EnumFacing.DOWN : null;
        else d = down > 0 && down <= 16 ? EnumFacing.DOWN : up > 0 ? EnumFacing.UP : down > 0 ? EnumFacing.DOWN : null;
        if (d == null) return 0;
        int len = d == EnumFacing.UP ? up : down;
        net.minecraft.block.Block post = Block("pipe_support");
        IBlockState s = post.getDefaultState().withProperty(com.jambonbeurre78.mdg.deco.PipeSupportBlock.LATTICE, d == EnumFacing.DOWN && len > 16);
        for (int i = 1; i <= len; i++) FastSet.set(world, p.offset(d, i), s);
        return len;
    }

    /** cells from p toward d to the first footing / ceiling (a block whose shape covers the cell's middle, or a post), 0 when there is none within max */
    private static int reach(World world, BlockPos p, EnumFacing d, int max, StructureBoundingBox clip, java.util.function.Predicate<BlockPos> blocked) {
        for (int i = 1; i <= max; i++) {
            BlockPos q = p.offset(d, i);
            if (!clip.isVecInside(q) || !com.jambonbeurre78.mdg.util.WorldHeights.inside(world, q.getY())) return 0;
            IBlockState s = world.getBlockState(q);
            net.minecraft.block.Block b = s.getBlock();
            if (b instanceof com.jambonbeurre78.mdg.deco.PipeSupportBlock) return i - 1;
            boolean through = s.getMaterial() == Material.AIR || s.getMaterial().isLiquid()
                    || s.getMaterial().isReplaceable() && !(b instanceof com.jambonbeurre78.mdg.pipe.ConnectorBlock) || b == Block("light_source")
                    || d == EnumFacing.DOWN && b instanceof net.minecraft.block.BlockTrapDoor && s.getValue(net.minecraft.block.BlockTrapDoor.OPEN);   // a catwalk railing: the post is its stanchion
            if (through) {
                if (blocked.test(q)) return 0;
                continue;
            }
            if (i == 1) return 0;
            net.minecraft.util.math.AxisAlignedBB bb = s.getBoundingBox(world, q);
            return bb != null && bb.minX <= 0.5 && bb.maxX >= 0.5 && bb.minZ <= 0.5 && bb.maxZ >= 0.5 ? i - 1 : 0;
        }
        return 0;
    }

    private static final Map<Kind, int[][]> SUPPORTS = new java.util.EnumMap<>(Kind.class);

    /**
     * 1.12.2 port: posts under the template's fluid lines that nothing holds up (they looked like they float), from
     * tools/pipe_supports.py: {x, yTop, yBottom, z} site-local, slim steel pipe support posts, only into air.
     */
    static int supports(World world, Kind kind, BlockPos origin, StructureBoundingBox clip) {
        int[][] posts;
        synchronized (SUPPORTS) {
            posts = SUPPORTS.computeIfAbsent(kind, k -> {
                try (java.io.Reader r = new java.io.InputStreamReader(Sites.class.getResourceAsStream("/data/" + com.jambonbeurre78.mdg.MDG.MODID + "/structure/" + k.prefix + "_supports.json"), java.nio.charset.StandardCharsets.UTF_8)) {
                    return new com.google.gson.Gson().fromJson(r, int[][].class);
                } catch (Exception e) {
                    return new int[0][];
                }
            });
        }
        IBlockState post = Block("pipe_support").getDefaultState();
        java.util.Set<BlockPos> clear = keepClear(kind);
        int n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        posts:
        for (int[] c : posts) {
            for (int y = c[2]; y <= c[1]; y++) if (clear.contains(new BlockPos(c[0], y, c[3]))) continue posts;
            for (int y = c[2]; y <= c[1]; y++) {
                p.setPos(origin.getX() + c[0], origin.getY() + y, origin.getZ() + c[3]);
                if (!clip.isVecInside(p) || !world.isAirBlock(p)) continue;
                FastSet.set(world, p, post);
                n++;
            }
        }
        return n;
    }

    private static final Map<Kind, java.util.Set<BlockPos>> KEEP_CLEAR = new EnumMap<>(Kind.class);

    /** site-local cells the machines placed by code take or draw into (their open cells too): no support post goes there */
    static synchronized java.util.Set<BlockPos> keepClear(Kind kind) {
        java.util.Set<BlockPos> out = KEEP_CLEAR.get(kind);
        if (out != null) return out;
        out = new java.util.HashSet<>();
        for (Slot s : slots(kind))
            for (MachineData.Cell c : MachineData.get(s.type).cells) out.add(Multiblock.toWorld(s.origin, s.facing, c.local));
        for (Object[] a : AUX.get(kind))
            for (int x = 0; x < 3; x++)
                for (int y = 0; y < 3; y++)
                    for (int z = 0; z < 2; z++) out.add(auxCell((BlockPos) a[1], x, y, z, (EnumFacing) a[2]));
        out.addAll(PUMP_CELLS.get(kind));
        for (Object[] f : FUEL.get(kind)) {
            BlockPos o = (BlockPos) f[1];
            for (BlockPos q : BlockPos.getAllInBox(o.add(-1, 0, -1), o.add(1, 2, 1))) out.add(q.toImmutable());
        }
        for (int[] d : driveCells(kind)) {
            BlockPos m = new BlockPos(d[0], d[1], d[2]);
            out.add(m);
            if (d[3] >= 0) for (int k = 1; k <= Math.max(1, d[4]); k++) out.add(m.offset(EnumFacing.byIndex(d[3]).getOpposite(), k));
        }
        KEEP_CLEAR.put(kind, out);
        return out;
    }

    /** refinery: flatten the footprint (clear natural blocks above the ground line, fill hollows below it) */
    /** the refinery's earthworks reach this far out of its footprint, sloping 1:1 back to the land */
    public static final int SKIRT = 24;

    private static int ground(World world, Kind kind, BlockPos origin, StructureBoundingBox clip) {
        int n = 0, gy = origin.getY();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int ox0 = origin.getX(), ox1 = origin.getX() + kind.sx - 1, oz0 = origin.getZ(), oz1 = origin.getZ() + kind.sz - 1;
        for (int x = Math.max(clip.minX, ox0 - SKIRT); x <= Math.min(clip.maxX, ox1 + SKIRT); x++) {
            for (int z = Math.max(clip.minZ, oz0 - SKIRT); z <= Math.min(clip.maxZ, oz1 + SKIRT); z++) {
                int d = Math.max(Math.max(ox0 - x, x - ox1), Math.max(oz0 - z, z - oz1));     // 0 inside, 1..SKIRT outside
                d = Math.max(0, d);
                if (d > SKIRT) continue;
                int cutFrom = gy + 1 + d, fillTo = gy - d;
                // cut: everything above the (sloped) ground line, except under the site's own height inside it
                for (int y = cutFrom; y < Math.min(com.jambonbeurre78.mdg.util.WorldHeights.topY(world), gy + 64); y++) {
                    p.setPos(x, y, z);
                    IBlockState s = world.getBlockState(p);
                    if (s.getMaterial() == Material.AIR) continue;
                    if (d > 0 && s.getMaterial().isLiquid()) continue;
                    FastSet.set(world, p, Blocks.AIR.getDefaultState());
                    n++;
                }
                if (d > 0) {      // the cut face gets a grass top
                    p.setPos(x, cutFrom - 1, z);
                    if (world.getBlockState(p).getBlock() == Blocks.DIRT) FastSet.set(world, p, Blocks.GRASS.getDefaultState());
                }
                // fill: from the (sloped) ground line down to the land
                for (int y = fillTo; y > Math.max(1, fillTo - 48); y--) {
                    p.setPos(x, y, z);
                    Material m = world.getBlockState(p).getMaterial();
                    if (!(m == Material.AIR || m.isLiquid() || m.isReplaceable() || m == Material.LEAVES || m == Material.WOOD || m == Material.PLANTS)) break;
                    FastSet.set(world, p, y == fillTo ? Blocks.GRASS.getDefaultState() : Blocks.DIRT.getDefaultState());
                    n++;
                }
            }
        }
        return n;
    }

    /** upstream RefinerySiteMachines.ISOM_PUMP: the isomerisation feed pump, turned round so it pushes into the unit's line */
    public static final BlockPos ISOM_PUMP = new BlockPos(155, 11, 124);

    /**
     * a pipe (or item tube) cell of upstream's site edits: an empty cell gets 'block', an existing pipe keeps its own; either way the
     * sides in 'open' join the neighbours there, the new cell's other sides stay apart from parallel runs
     */
    private static int pipeCell(World world, BlockPos p, String block, StructureBoundingBox clip, EnumFacing... open) {
        if (!clip.isVecInside(p)) return 0;
        boolean placed = false;
        if (world.isAirBlock(p)) {
            net.minecraft.block.Block b = Block(block);
            if (b == null || b == Blocks.AIR) return 0;
            FastSet.set(world, p, b.getDefaultState());
            placed = true;
        }
        TileEntity te = world.getTileEntity(p);
        if (!(te instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile) || !(world.getBlockState(p).getBlock() instanceof com.jambonbeurre78.mdg.pipe.ConnectorBlock)) return 0;
        com.jambonbeurre78.mdg.pipe.ConnectorTile c = (com.jambonbeurre78.mdg.pipe.ConnectorTile) te;
        int apart = 0;
        if (placed) apart = 63;
        else for (EnumFacing d : EnumFacing.values()) if (c.apart(d)) apart |= 1 << d.getIndex();
        for (EnumFacing d : open) {
            apart &= ~(1 << d.getIndex());
            c.setClosed(d, false);
        }
        c.setApart(apart);
        return 1;
    }

    /** upstream isomerisationFeed: the light naphtha line joined to the isomerisation unit, its pump reversed */
    private static int isomerisationFeed(World world, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        n += pipeCell(world, origin.add(185, 11, 123), "tiny_steel_fluid_pipe", clip, EnumFacing.EAST, EnumFacing.SOUTH);
        n += pipeCell(world, origin.add(185, 11, 124), "tiny_steel_fluid_pipe", clip, EnumFacing.NORTH, EnumFacing.SOUTH);
        for (Object[] e : new Object[][]{{origin.add(186, 11, 123), EnumFacing.WEST}, {origin.add(185, 11, 125), EnumFacing.NORTH}}) {
            BlockPos p = (BlockPos) e[0];
            if (clip.isVecInside(p) && world.getBlockState(p).getBlock() instanceof com.jambonbeurre78.mdg.pipe.FluidPipeBlock)
                n += pipeCell(world, p, "tiny_steel_fluid_pipe", clip, (EnumFacing) e[1]);
        }
        BlockPos pump = origin.add(ISOM_PUMP);
        if (clip.isVecInside(pump) && net.minecraftforge.fml.common.Loader.isModLoaded("create") && com.jambonbeurre78.mdg.compat.create.AuxPumpTile.reverse(world, pump)) n++;
        return n;
    }

    /** upstream w50GasLine: the gas header down to the first W50's gas port (that W50 takes only the gas nobody else wants) */
    private static int w50GasLine(World world, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        BlockPos head = origin.add(271, 15, 122);
        if (clip.isVecInside(head) && world.getBlockState(head).getBlock() instanceof com.jambonbeurre78.mdg.pipe.FluidPipeBlock)
            n += pipeCell(world, head, "normal_steel_fluid_pipe", clip, EnumFacing.DOWN);
        for (int y = 14; y >= 2; y--) n += pipeCell(world, origin.add(271, y, 122), "normal_steel_fluid_pipe", clip, EnumFacing.UP, EnumFacing.DOWN);
        n += pipeCell(world, origin.add(271, 1, 122), "normal_steel_fluid_pipe", clip, EnumFacing.UP, EnumFacing.EAST);
        n += pipeCell(world, origin.add(272, 1, 122), "normal_steel_fluid_pipe", clip, EnumFacing.WEST, EnumFacing.EAST);
        return n;
    }

    /**
     * 1.12.2 port (not upstream: its pipes.json lists the alkylation unit's feeds as unconnected): the gas plant's
     * propane and butane lines and the alkylation unit's two feed lines all end as stubs at the west end of the main
     * rack (x 116); one jumper each joins propane -> olefins and butane -> isobutane
     */
    private static int alkylationFeed(World world, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        n += pipeCell(world, origin.add(116, 7, 133), "tiny_steel_fluid_pipe", clip, EnumFacing.UP);          // propane stub
        n += pipeCell(world, origin.add(116, 8, 133), "tiny_steel_fluid_pipe", clip, EnumFacing.UP, EnumFacing.DOWN);
        n += pipeCell(world, origin.add(116, 9, 133), "tiny_steel_fluid_pipe", clip, EnumFacing.DOWN);        // olefin feed stub
        n += pipeCell(world, origin.add(116, 8, 130), "tiny_steel_fluid_pipe", clip, EnumFacing.NORTH);       // butane stub
        n += pipeCell(world, origin.add(116, 8, 129), "tiny_steel_fluid_pipe", clip, EnumFacing.NORTH, EnumFacing.SOUTH);
        n += pipeCell(world, origin.add(116, 8, 128), "tiny_steel_fluid_pipe", clip, EnumFacing.SOUTH);       // isobutane feed stub
        return n;
    }

    /**
     * 1.12.2 port (not upstream: its pipes.json lists the kerosene hydrotreater's feed as unconnected): a tiny line from
     * the kerosene / jet header (net14, at 252,2,102 beside the unit's own jet pump) round the unit's north side to its
     * feed port on the west face (241,1,101)
     */
    private static int keroseneFeed(World world, BlockPos origin, StructureBoundingBox clip) {
        String p = "tiny_steel_fluid_pipe";
        int n = pipeCell(world, origin.add(252, 2, 102), p, clip, EnumFacing.DOWN);
        n += pipeCell(world, origin.add(252, 1, 102), p, clip, EnumFacing.UP, EnumFacing.NORTH);
        for (int z = 101; z >= 100; z--) n += pipeCell(world, origin.add(252, 1, z), p, clip, EnumFacing.SOUTH, EnumFacing.NORTH);
        n += pipeCell(world, origin.add(252, 1, 99), p, clip, EnumFacing.SOUTH, EnumFacing.WEST);
        for (int x = 251; x >= 241; x--) n += pipeCell(world, origin.add(x, 1, 99), p, clip, EnumFacing.EAST, EnumFacing.WEST);
        n += pipeCell(world, origin.add(240, 1, 99), p, clip, EnumFacing.EAST, EnumFacing.SOUTH);
        n += pipeCell(world, origin.add(240, 1, 100), p, clip, EnumFacing.NORTH, EnumFacing.SOUTH);
        n += pipeCell(world, origin.add(240, 1, 101), p, clip, EnumFacing.NORTH);      // its east side meets the feed port on its own
        return n;
    }

    private static List<BlockPos> dockCables;

    /** upstream RefineryDocks.band: every template cable reached from a loading arm's motor (above it), inside the docks band */
    private static synchronized List<BlockPos> dockCables() {
        if (dockCables != null) return dockCables;
        Set<BlockPos> out = new LinkedHashSet<>();
        for (JsonElement e : json("refinery/site.json").getAsJsonArray("machines")) {
            JsonObject o = e.getAsJsonObject();
            if (!o.get("id").getAsString().equals("loading_arm") || !o.has("motors")) continue;
            for (JsonElement m : o.getAsJsonArray("motors")) {
                ArrayDeque<BlockPos> todo = new ArrayDeque<>();
                todo.add(pos(m.getAsJsonObject().getAsJsonArray("pos")).up());
                while (!todo.isEmpty()) {
                    BlockPos p = todo.poll();
                    if (p.getY() < 0 || p.getY() > 12 || p.getZ() < 244 || p.getZ() > 266 || p.getX() > 199) continue;
                    String raw = templateAt(Kind.REFINERY, p);
                    if (raw == null || !raw.startsWith(MDG.MODID + ":power_cable") || !out.add(p)) continue;
                    for (EnumFacing d : EnumFacing.values()) todo.add(p.offset(d));
                }
            }
        }
        return dockCables = new ArrayList<>(out);
    }

    private static List<Object[]> powerLinks;

    /** upstream RefineryPowerLinks: the cables that close the gaps between the original's buried runs and some motors / tower ports */
    private static synchronized List<Object[]> links() {
        if (powerLinks == null) {
            powerLinks = new ArrayList<>();
            for (JsonElement e : json("refinery/power_links.json").getAsJsonArray("cells")) {
                JsonArray a = e.getAsJsonArray();
                IBlockState st = com.jambonbeurre78.mdg.util.StateParse.parse(a.get(3).getAsString());
                if (st.getBlock() != Blocks.AIR) powerLinks.add(new Object[]{pos(a), st});
            }
        }
        return powerLinks;
    }

    private static int powerLinks(World world, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        for (Object[] l : links()) {
            BlockPos p = origin.add((BlockPos) l[0]);
            if (!clip.isVecInside(p)) continue;
            FastSet.set(world, p, (IBlockState) l[1]);
            n++;
        }
        return n;
    }

    /** platform cells the original's motor ports left one cell short of the unit (1.12.2 port: units take FE on their solid cells) */
    private static final int[][] PLATFORM_LINKS = {{37, 55, 23}};      // water injection pump 1: its feed ends over an open cell; pump 2 has this cable

    private static int platformLinks(World world, BlockPos origin, StructureBoundingBox clip) {
        net.minecraft.block.Block cable = Block("power_cable_platinum_16x");
        int n = 0;
        for (int[] c : PLATFORM_LINKS) {
            BlockPos p = origin.add(c[0], c[1], c[2]);
            if (cable == null || !clip.isVecInside(p) || !world.isAirBlock(p)) continue;
            FastSet.set(world, p, cable.getDefaultState());
            n++;
        }
        return n;
    }

    /** platform legs reach down to the sea floor */
    private static int legs(World world, Kind kind, BlockPos origin, StructureBoundingBox clip) {
        int n = 0, y0 = origin.getY();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = Math.max(clip.minX, origin.getX()); x <= Math.min(clip.maxX, origin.getX() + kind.sx - 1); x++) {
            for (int z = Math.max(clip.minZ, origin.getZ()); z <= Math.min(clip.maxZ, origin.getZ() + kind.sz - 1); z++) {
                IBlockState leg = world.getBlockState(p.setPos(x, y0, z));
                if (leg.getMaterial() == Material.AIR || leg.getMaterial().isLiquid()) continue;
                for (int y = y0 - 1; y > com.jambonbeurre78.mdg.util.WorldHeights.minY(world); y--) {      // down to the sea bed (Caves & Cliffs Backport oceans go below 0)
                    IBlockState s = world.getBlockState(p.setPos(x, y, z));
                    if (!s.getMaterial().isLiquid() && !s.getMaterial().isReplaceable() && s.getMaterial() != Material.AIR) break;
                    FastSet.set(world, p, leg);
                    n++;
                }
            }
        }
        return n;
    }

    private static void lamps(World world, BlockPos origin, StructureBoundingBox clip) {
        for (JsonElement e : json("offshore/lamps.json").getAsJsonArray("lamps")) {
            JsonArray a = e.getAsJsonArray();
            BlockPos p = origin.add(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
            if (!clip.isVecInside(p) || !world.isAirBlock(p) || world.isAirBlock(p.down())) continue;
            EnumFacing f = EnumFacing.byName(a.get(4).getAsString());
            if (f == null || f.getAxis().isVertical()) f = EnumFacing.NORTH;
            IBlockState st = a.get(3).getAsString().equals("floodlight")
                    ? Block("floodlight").getDefaultState().withProperty(LightBlock.Flood.FACING, f)
                    : Block("area_lamp").getDefaultState().withProperty(LightBlock.Area.FACING, f);
            FastSet.set(world, p, st);
            TileEntity te = world.getTileEntity(p);
            if (te instanceof LightTile) ((LightTile) te).setAlwaysOn(true);
        }
    }

    private static net.minecraft.block.Block Block(String name) { return net.minecraft.block.Block.getBlockFromName(MDG.MODID + ":" + name); }

    /** the formed machines (cells inside clip), then the controllers inside clip get their prefill */
    private static int machines(World world, Kind kind, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        int tank = 0;
        for (Slot s : slots(kind)) {
            MachineData data = MachineData.get(s.type);
            BlockPos o = origin.add(s.origin);
            boolean storage = s.type == MachineType.STORAGE_TANK && s.origin.getX() < 120;      // upstream: only the tank farm counts, the piped tanks get their own fluid
            int myTank = storage ? tank++ : 0;
            for (MachineData.Cell c : data.cells) {
                BlockPos p = Multiblock.toWorld(o, s.facing, c.local);
                if (!clip.isVecInside(p) || !com.jambonbeurre78.mdg.util.WorldHeights.inside(world, p.getY())) continue;
                if (c.airCell()) {      // the original's open cells: cleared, but the template's pipes / cables running through them stay
                    if (!(world.getBlockState(p).getBlock() instanceof com.jambonbeurre78.mdg.pipe.ConnectorBlock)) FastSet.set(world, p, Blocks.AIR.getDefaultState());
                    continue;
                }
                IBlockState formed = Multiblock.formedState(s.type, c, s.facing);
                TileFormedPart.PENDING.set(c.index);
                try {
                    FastSet.set(world, p, formed);
                } finally {
                    TileFormedPart.PENDING.remove();
                }
                n++;
            }
            BlockPos ctrl = Multiblock.toWorld(o, s.facing, data.controller);
            if (clip.isVecInside(ctrl)) {
                prefill(world, kind, s, ctrl, myTank);
                TileEntity te = world.getTileEntity(ctrl);
                if (s.type == MachineType.OFS_KO_DRUM && te instanceof TileRefineryUnit) ((TileRefineryUnit) te).setFlareTip(origin.add(FLARE_TIP));
            }
        }
        for (Object[] f : FUEL.get(kind)) {      // oil blenders: every cell, then the machine stocked like /mdg fuel
            com.jambonbeurre78.mdg.machines.BlockFuelMachine b = (com.jambonbeurre78.mdg.machines.BlockFuelMachine) f[0];
            BlockPos main = origin.add((BlockPos) f[1]);
            EnumFacing facing = (EnumFacing) f[2];
            for (int i = 0; i < b.cells().size(); i++) {
                BlockPos p = b.cellPos(main, facing, i);
                if (!clip.isVecInside(p)) continue;
                TileFormedPart.PENDING.set(i);
                try {
                    FastSet.set(world, p, b.getDefaultState().withProperty(com.jambonbeurre78.mdg.machines.BlockFuelMachine.FACING, facing));
                } finally {
                    TileFormedPart.PENDING.remove();
                }
                n++;
            }
            if (clip.isVecInside(main) && world.getTileEntity(main) instanceof com.jambonbeurre78.mdg.machines.TileFuelMachine)
                ((com.jambonbeurre78.mdg.machines.TileFuelMachine) world.getTileEntity(main)).demoFill();
        }
        {
            IBlockState pipe = Block(kind.offshore() ? "small_steel_fluid_pipe" : "normal_steel_fluid_pipe").getDefaultState();
            net.minecraft.block.Block pump = Block("end_suction_pump");
            boolean create = pump != null && pump != Blocks.AIR && net.minecraftforge.fml.common.Loader.isModLoaded("create");
            List<BlockPos> cells = PUMP_CELLS.get(kind);
            for (int i = 0; i < cells.size(); i++) {
                BlockPos p = origin.add(cells.get(i));
                EnumFacing f = PUMP_SHAFTS.get(kind).get(i);
                if (!clip.isVecInside(p) || !world.isAirBlock(p)) continue;
                FastSet.set(world, p, create && f != null ? pump.getStateFromMeta(f.getIndex()) : pipe);
            }
            for (Object[] a : AUX.get(kind)) {
                EnumFacing shaft = (EnumFacing) a[2];
                BlockPos o = origin.add((BlockPos) a[1]);
                net.minecraft.block.Block b = Block((String) a[0]);
                if (create && b != null && b != Blocks.AIR) {
                    BlockPos drive = auxCell(o, 1, 1, 1, shaft);
                    if (clip.isVecInside(drive)) FastSet.set(world, drive, b.getStateFromMeta(shaft.getIndex()));
                    if (kind.offshore() && a.length < 4)      // upstream: the platform's W22 behind it stands on three steel blocks
                        for (int z = 1; z <= 3; z++) {
                            BlockPos s = drive.offset(shaft, z).down();
                            if (clip.isVecInside(s) && world.isAirBlock(s)) FastSet.set(world, s, Block("offshore_steel_block").getDefaultState());
                        }
                } else if (a[0].equals("shaft_pump")) {
                    // no Create: pipes from the inlet cell to the outlet cell, open only along that path and to the two outer pipes
                    BlockPos[] path = {auxCell(o, 1, 1, 0, shaft), auxCell(o, 2, 1, 0, shaft), auxCell(o, 2, 2, 0, shaft)};
                    EnumFacing in = auxTurn(EnumFacing.NORTH, shaft), out = auxTurn(EnumFacing.EAST, shaft);
                    for (int k = 0; k < path.length; k++) {
                        if (!clip.isVecInside(path[k]) || !world.isAirBlock(path[k])) continue;
                        int open = 0;
                        for (EnumFacing d : EnumFacing.values()) {
                            BlockPos nb = path[k].offset(d);
                            if (k > 0 && nb.equals(path[k - 1]) || k < path.length - 1 && nb.equals(path[k + 1]) || k == 0 && d == in || k == path.length - 1 && d == out) open |= 1 << d.getIndex();
                        }
                        FastSet.set(world, path[k], pipe);
                        TileEntity te = world.getTileEntity(path[k]);
                        if (te instanceof com.jambonbeurre78.mdg.pipe.ConnectorTile) ((com.jambonbeurre78.mdg.pipe.ConnectorTile) te).setApart(~open & 63);
                    }
                }
            }
        }
        return n;
    }

    /** where the original put W22 motors on the units' shafts: local body cell, shaft facing (null: towards the unit), size */
    private static final Map<Kind, List<int[]>> DRIVES = new EnumMap<>(Kind.class);

    private static List<Object[]> slotsAndAux(Kind kind) {
        slots(kind);
        return AUX.get(kind);
    }

    private static synchronized List<int[]> driveCells(Kind kind) {
        List<int[]> l = DRIVES.get(kind);
        if (l != null) return l;
        l = new ArrayList<>();
        if (kind.offshore()) {
            // upstream OffshoreCreate: the W22 behind each 3 x 3 x 2 machine (3 long; fire pumps have their TDI instead) ...
            for (Object[] a : slotsAndAux(kind)) {
                if (a.length > 3) continue;
                EnumFacing shaft = (EnumFacing) a[2];
                BlockPos m = auxCell((BlockPos) a[1], 1, 1, 1, shaft).offset(shaft);
                l.add(new int[]{m.getX(), m.getY(), m.getZ(), shaft.getOpposite().getIndex(), 3});
            }
            for (JsonElement e : json("offshore/pipes.json").getAsJsonArray("extras"))      // ... the transfer pumps' ...
                for (JsonElement m : e.getAsJsonObject().getAsJsonArray("motors")) {
                    JsonObject mo = m.getAsJsonObject();
                    BlockPos p = pos(mo.getAsJsonArray("pos"));
                    EnumFacing f = EnumFacing.byName(mo.get("facing").getAsString());
                    l.add(new int[]{p.getX(), p.getY(), p.getZ(), f == null ? -1 : f.getIndex(), Math.max(1, Math.min(3, mo.get("n").getAsInt()))});
                }
            for (Slot s : slots(kind)) {      // ... and each shaft-driven unit's, on its drive end (the injection pumps' M motors are slots of their own)
                if (!s.type.shaftInput() || s.type == MachineType.OFS_INJECTION_PUMP && MachineType.MOTOR_M.formable()) continue;
                for (Object[] k : drivesOf(s)) {
                    BlockPos m = ((BlockPos) k[0]).offset((EnumFacing) k[1]);
                    l.add(new int[]{m.getX(), m.getY(), m.getZ(), ((EnumFacing) k[1]).getOpposite().getIndex(), (Integer) k[2]});
                }
            }
        } else {
            for (JsonElement e : json("refinery/site.json").getAsJsonArray("machines")) {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("motors") || o.get("id").getAsString().equals("loading_arm")) continue;
                for (JsonElement m : o.getAsJsonArray("motors")) {
                    JsonObject mo = m.getAsJsonObject();
                    BlockPos p = pos(mo.getAsJsonArray("pos"));
                    EnumFacing f = EnumFacing.byName(mo.get("facing").getAsString());
                    l.add(new int[]{p.getX(), p.getY(), p.getZ(), f == null ? -1 : f.getIndex(), Math.max(1, Math.min(3, mo.get("n").getAsInt()))});
                }
            }
        }
        DRIVES.put(kind, l);
        return l;
    }

    /**
     * 1.12.2 port: the units' drives. With Create, a W22 motor on the drive end (fed by the site's cables, as the
     * original); without it, a power cable in the motor's place, so the site's cables feed the drive end with FE.
     */
    private static int drives(World world, Kind kind, BlockPos origin, StructureBoundingBox clip) {
        int n = 0;
        net.minecraft.block.Block cable = net.minecraft.block.Block.getBlockFromName(MDG.MODID + ":power_cable_platinum_4x");
        for (int[] d : driveCells(kind)) {
            BlockPos p = origin.add(d[0], d[1], d[2]);
            EnumFacing f = d[3] >= 0 ? EnumFacing.byIndex(d[3]) : null;
            // the body behind the motor may lie in the next chunk column: placed on that pass, as long as the template leaves the motor's cell free
            String atMotor = templateAt(kind, new BlockPos(d[0], d[1], d[2]));
            if (cable != null && f != null && (atMotor == null || atMotor.equals("minecraft:air")))
                for (int k = 1, need = bodyNeed(kind, new BlockPos(d[0], d[1], d[2]), f.getOpposite(), d[4]); k <= need; k++) {
                    BlockPos b = p.offset(f.getOpposite(), k);
                    if (clip.isVecInside(b) && world.getBlockState(b).getBlock().isReplaceable(world, b)) FastSet.set(world, b, cable.getDefaultState());
                }
            if (!clip.isVecInside(p) || !world.getBlockState(p).getBlock().isReplaceable(world, p)) continue;
            if (f == null && d[3] == -1) for (EnumFacing g : EnumFacing.values()) {      // the body cell on the drive end gets the motor, the rest cables
                net.minecraft.block.Block b = world.getBlockState(p.offset(g)).getBlock();
                if (b.getRegistryName() != null && b.getRegistryName().getPath().endsWith("_drive_end")) f = g;
            }
            net.minecraft.block.Block motor = net.minecraft.block.Block.getBlockFromName(MDG.MODID + ":small_motor_" + Math.max(1, Math.min(3, d[4])));   // the original's size
            if (motor != null && f != null && net.minecraftforge.fml.common.Loader.isModLoaded("create")) {
                FastSet.set(world, p, motor.getStateFromMeta(f.getIndex()));
                TileEntity te = world.getTileEntity(p);
                if (te != null && te.hasCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY, f.getOpposite()))
                    te.getCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY, f.getOpposite()).receiveEnergy(Integer.MAX_VALUE, false);
            } else if (cable != null) {
                FastSet.set(world, p, cable.getDefaultState());
            }
            n++;
        }
        return n;
    }

    /** how many body cells behind a motor (along 'back', local site coords) a template cable / power link touches: the cables we put there stop at the last one */
    private static int bodyNeed(Kind kind, BlockPos motor, EnumFacing back, int len) {
        int need = 0;
        for (int k = 1; k < len; k++) {
            BlockPos b = motor.offset(back, k);
            for (EnumFacing g : EnumFacing.values()) {
                if (g == back.getOpposite()) continue;      // towards the motor / the body cell before
                if (g == back && k < len - 1) continue;      // the next body cell
                if (feedAt(kind, b.offset(g))) need = k;
            }
        }
        return need;
    }

    private static boolean feedAt(Kind kind, BlockPos local) {
        String raw = templateAt(kind, local);
        if (raw != null && raw.startsWith(MDG.MODID + ":power_cable")) return true;
        if (kind == Kind.REFINERY) {
            for (Object[] l : links()) if (l[0].equals(local)) return true;
        } else for (int[] c : PLATFORM_LINKS) if (c[0] == local.getX() && c[1] == local.getY() && c[2] == local.getZ()) return true;
        return false;
    }

    /** upstream storeFluid: the tank farm in turn, the piped tanks by place (diesel day tank, empty slops, heavy fuel, gasoline) */
    @Nullable
    private static Fluid storeFluid(BlockPos o, int farmIndex) {
        String name;
        if (o.getX() == 240 && o.getZ() == 164) name = "diesel";
        else if (o.getX() == 300 && o.getZ() == 100) return null;
        else if (o.getX() == 154 && o.getZ() == 120) name = "heavy_fuel";
        else if (o.getZ() == 158) name = "gasoline";
        else {
            String[] farm = {"crude_oil", "crude_oil", "crude_oil", "diesel", "diesel", "kerosene", "gasoline", "heavy_fuel", "naphtha"};
            name = farm[farmIndex % farm.length];
        }
        return FluidRegistry.getFluid(name);
    }

    private static void prefill(World world, Kind kind, Slot s, BlockPos ctrl, int tankIndex) {
        TileEntity te = world.getTileEntity(ctrl);
        if (te instanceof TileGensetController) {
            TileGensetController g = (TileGensetController) te;
            g.sizeTanks();
            String fuel = s.type == MachineType.TURBINE ? "compressed_gas" : s.type == MachineType.HELI ? "kerosene" : s.type == MachineType.PETROL8 ? "gasoline" : "diesel";
            Fluid f = FluidRegistry.getFluid(fuel);
            if (f == null || !g.isFuelFluid(f)) f = FluidRegistry.getFluid("diesel");
            if (f != null) g.fuelPort.fill(new FluidStack(f, g.fuelTank().getCapacity()), true);
            g.coldPort.fill(new FluidStack(FluidRegistry.WATER, g.coldTank().getCapacity()), true);
            if (s.type == MachineType.W50 && kind == Kind.REFINERY && s.origin.getX() == 273) {
                g.setGasSurplusOnly(true);      // upstream: the first W50 sits on the gas header and burns only the gas the furnaces and units leave
            } else if (s.type == MachineType.W50) {
                Fluid gas = FluidRegistry.getFluid("methane");
                if (gas != null) g.gasPort.fill(new FluidStack(gas, g.gasTank().getCapacity()), true);
            }
            g.fillStarter();
            g.setManual(!(kind.offshore() && (s.type == MachineType.GENSET || s.type == MachineType.TDI)));      // the fire pumps' TDIs too      // runs where it stands and follows the load (upstream: dispatched); the platform's V16 is its emergency set: standby
        } else if (te instanceof TileRefineryUnit) {
            TileRefineryUnit u = (TileRefineryUnit) te;
            if (s.type == MachineType.STORAGE_TANK) {
                Fluid f = storeFluid(s.origin, tankIndex);
                u.demoFill(null);
                if (f != null) {
                    int cap = u.tanks()[0].getCapacity();
                    u.tanks()[0].fill(new FluidStack(f, "crude_oil".equals(f.getName()) ? cap : (int) (cap * 0.15)), true);
                }
            } else {
                u.demoFill(null);
            }
            if (s.type == MachineType.OFS_ACCUMULATOR) {
                Fluid h = FluidRegistry.getFluid("hydraulic_fluid");
                if (h != null) u.tanks()[0].fill(new FluidStack(h, u.tanks()[0].getCapacity()), true);
            }
            u.siteMode(true, s.type == MachineType.OFS_PIG_LAUNCHER || !kind.equals(Kind.REFINERY) && s.type == MachineType.OFS_XMAS_TREE);
        } else if (te instanceof TileProcessController) {
            if (s.type == MachineType.COOLTOWER) ((TileProcessController) te).setMakeUp(true);
            else ((TileProcessController) te).demoFill();      // motors: cooling water and a charged buffer, as /mdg fuel
        }
    }

    public static ChunkPos chunkOf(BlockPos p) { return new ChunkPos(p); }
}
