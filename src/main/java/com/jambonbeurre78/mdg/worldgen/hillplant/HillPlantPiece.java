package com.jambonbeurre78.mdg.worldgen.hillplant;

import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.genset.TileFormedPart;
import com.jambonbeurre78.mdg.genset.TileProcessController;
import com.jambonbeurre78.mdg.process.TileRefineryUnit;
import net.minecraftforge.fluids.FluidRegistry;
import com.jambonbeurre78.mdg.hv.HvLine;
import com.jambonbeurre78.mdg.hv.HvPylons;
import com.jambonbeurre78.mdg.hv.HvTemplate;
import com.jambonbeurre78.mdg.lights.LightTile;
import com.jambonbeurre78.mdg.pipe.ConnectorBlock;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import com.jambonbeurre78.mdg.worldgen.FastSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStone;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;

/**
 * Builds a hill plant, clipped to a box (one chunk column during world generation, the whole box for /mdg spawn):
 * terraces and earthworks (cut slopes, retaining walls, road), the carve boxes, the content blocks, the formed
 * machines, the HV switchyard (step-up transformer + XL tower) and the pipeline down to the inlet.
 * Modified for the 1.12.2 port: writes through FastSet (no light / neighbour update per block, see SiteGen); pipes and
 * cables are placed plain (their tile shapes them), so the original's pipe / cable side rotation is not needed;
 * machines are formed like Sites does (no Create drive: machines that need one are left out); vanilla 1.12 stand-ins
 * for 1.13+ blocks (andesite slab, andesite wall); not a structure piece.
 * 1.12.2 port of upstream hillplant/HillPlantPiece; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class HillPlantPiece {
    private static final IBlockState AIR = Blocks.AIR.getDefaultState(), STONE = Blocks.STONE.getDefaultState(),
            POLISHED_ANDESITE = Blocks.STONE.getDefaultState().withProperty(BlockStone.VARIANT, BlockStone.EnumType.ANDESITE_SMOOTH),
            STONE_BRICKS = Blocks.STONEBRICK.getDefaultState(), SLAB = Blocks.STONE_SLAB.getDefaultState(), POST = Blocks.COBBLESTONE_WALL.getDefaultState();
    /** a box nothing is inside: HvTemplate.place with it only computes the connectors */
    private static final StructureBoundingBox NOWHERE = new StructureBoundingBox(0, 0, 0, -1, -1, -1);

    public final HillPlantLayout layout;
    public final StructureBoundingBox box;
    private int placed;
    /** the world's highest buildable y (255 vanilla, 319 with Caves & Cliffs Backport) */
    private final int top;

    public HillPlantPiece(HillPlantLayout layout, int top) {
        this.layout = layout;
        this.top = top;
        this.box = box(layout, top);
    }

    /** everything the plant may touch: footprint + earthworks margin, foot - 48 up to the chimney top */
    public static StructureBoundingBox box(HillPlantLayout l, int top) {
        HillPlantData data = HillPlantData.get();
        int m = HillPlantLayout.MARGIN;
        BlockPos a = l.world(-m, 0, -m), b = l.world(data.sizeX - 1 + m, 0, data.sizeZ - 1 + m);
        return new StructureBoundingBox(Math.min(a.getX(), b.getX()), Math.max(0, l.foot - 48), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.min(top, l.foot + l.rise + data.chimneyTop - data.top + 2), Math.max(a.getZ(), b.getZ()));
    }

    /** the part inside in (x / z); returns the number of blocks written */
    public int place(World world, StructureBoundingBox in) {
        StructureBoundingBox clip = new StructureBoundingBox(Math.max(in.minX, box.minX), box.minY, Math.max(in.minZ, box.minZ),
                Math.min(in.maxX, box.maxX), box.maxY, Math.min(in.maxZ, box.maxZ));
        if (clip.maxX < clip.minX || clip.maxZ < clip.minZ) return 0;
        placed = 0;
        ground(world, clip);
        carve(world, clip);
        content(world, clip);
        machines(world, clip);
        supports(world, clip);
        switchyard(world, clip);
        pipeline(world, clip);
        java.util.Set<BlockPos> mc = machineCells;
        placed += com.jambonbeurre78.mdg.worldgen.Sites.brace(world, clip, q -> mc != null && mc.contains(q), false);
        return placed;
    }

    private void set(World world, BlockPos p, IBlockState s) {
        FastSet.set(world, p, s);
        placed++;
    }

    private static boolean air(IBlockState s) { return s.getMaterial() == Material.AIR; }

    private static boolean soil(IBlockState s) {
        Material m = s.getMaterial();
        return m != Material.AIR && !m.isLiquid() && !m.isReplaceable() && m != Material.LEAVES && m != Material.WOOD && m.blocksMovement();
    }

    private static boolean dirt(IBlockState s) {
        Block b = s.getBlock();
        return b == Blocks.DIRT || b == Blocks.GRASS || b == Blocks.MYCELIUM;
    }

    static IBlockState wall(int y, int top) { return y == top || Math.floorMod(y, 5) == 0 ? POLISHED_ANDESITE : STONE_BRICKS; }

    private boolean inside(StructureBoundingBox in, BlockPos at) {
        return at.getX() >= in.minX && at.getX() <= in.maxX && at.getZ() >= in.minZ && at.getZ() <= in.maxZ && at.getY() >= box.minY && at.getY() <= top;
    }

    // ---- terraces and earthworks

    private void ground(World world, StructureBoundingBox in) {
        HillPlantLayout.Plan plan = layout.plan();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int top = Math.min(box.maxY, this.top), bottom = Math.max(box.minY, 1), foot = layout.foot;
        for (int x = in.minX; x <= in.maxX; x++) {
            for (int z = in.minZ; z <= in.maxZ; z++) {
                int[] d = layout.design(x, z);
                int c = plan.index(d[0], d[1]);
                if (c < 0) continue;
                boolean pad = plan.pad(c);
                if (!pad && plan.limit[c] == Integer.MAX_VALUE && plan.wallBase[c] == Integer.MAX_VALUE) continue;
                int h = bottom - 1, high = bottom - 1;
                for (int y = top; y >= bottom; y--) {
                    IBlockState s = world.getBlockState(p.setPos(x, y, z));
                    if (air(s)) continue;
                    if (high < bottom) high = y;
                    if (soil(s)) {
                        h = y;
                        break;
                    }
                }
                if (h < bottom) continue;
                IBlockState surface = world.getBlockState(p.setPos(x, h, z));
                int f = foot + plan.finalRel(c, h - foot);
                if (pad) {
                    for (int y = Math.min(top, Math.max(high, h)); y > f; y--)
                        if (!air(world.getBlockState(p.setPos(x, y, z)))) set(world, p, AIR);
                    boolean edge = plan.padEdge(d[0], d[1]);
                    for (int y = h + 1; y < f; y++) set(world, p.setPos(x, y, z), edge ? wall(y, f) : STONE);
                    int k = plan.kind[c];
                    IBlockState t = (k & 7) == 2 ? POLISHED_ANDESITE : (k & 7) == 3 ? Blocks.GRASS.getDefaultState() : Blocks.GRAVEL.getDefaultState();
                    if (f < h && (k & 7) != 3) set(world, p.setPos(x, f - 1, z), edge ? wall(f - 1, f) : STONE);
                    else if (f > h && (k & 7) == 0 && !edge) set(world, p.setPos(x, f - 1, z), STONE);
                    set(world, p.setPos(x, f, z), t);
                    if ((k & 8) != 0) set(world, p.setPos(x, f + 1, z), SLAB);
                } else {
                    if (f < h) {
                        IBlockState exposed = world.getBlockState(p.setPos(x, f, z));
                        for (int y = Math.min(top, Math.max(high, h)); y > f; y--)
                            if (!air(world.getBlockState(p.setPos(x, y, z)))) set(world, p, AIR);
                        IBlockState tx = dirt(exposed) ? (dirt(surface) ? Blocks.GRASS.getDefaultState() : surface) : soil(exposed) ? exposed : STONE;
                        set(world, p.setPos(x, f, z), tx);
                    }
                    if (plan.wallBase[c] != Integer.MAX_VALUE) {
                        int wb = foot + plan.wallBase[c];
                        if (f > wb) {
                            for (int y = wb + 1; y <= f; y++) set(world, p.setPos(x, y, z), wall(y, f));
                            IBlockState above = world.getBlockState(p.setPos(x, f + 1, z));
                            if (!air(above) && !soil(above) && !above.getMaterial().isLiquid() && above.getMaterial() != Material.WOOD) set(world, p, AIR);
                        }
                    }
                }
            }
        }
    }

    private void carve(World world, StructureBoundingBox in) {
        HillPlantData data = HillPlantData.get();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int[] c : data.carve) {
            HillPlantData.Pad pad = data.padAt((c[0] + c[3]) / 2, (c[2] + c[5]) / 2);
            if (pad == null) continue;
            int off = layout.level(pad) - pad.y;
            for (int dx = c[0]; dx <= c[3]; dx++) {
                for (int dz = c[2]; dz <= c[5]; dz++) {
                    BlockPos w = layout.world(dx, 0, dz);
                    if (!inside(in, w)) continue;
                    for (int y = c[1]; y <= c[4]; y++)
                        if (!air(world.getBlockState(p.setPos(w.getX(), y + off, w.getZ())))) set(world, p, AIR);
                }
            }
        }
    }

    // ---- content

    /** world y of a content block; the chimney top is shortened (from chimney_shrink_from) when it would pass the build limit */
    int contentY(HillPlantData.Pad pad, int dx, int ry, int dz, int cut) {
        HillPlantData data = HillPlantData.get();
        int y = pad.y + ry;
        if (cut > 0 && y > data.chimneyShrinkFrom) {
            int ex = dx - data.chimney[0], ez = dz - data.chimney[1];
            if (ex * ex + ez * ez <= 169) {
                if (y <= data.chimneyShrinkFrom + cut) return Integer.MIN_VALUE;
                return layout.level(pad) + ry - cut;
            }
        }
        return layout.level(pad) + ry;
    }

    int chimneyCut() {
        HillPlantData data = HillPlantData.get();
        return Math.max(0, layout.foot + layout.rise + data.chimneyTop - data.top - top);
    }

    private void content(World world, StructureBoundingBox in) {
        HillPlantData data = HillPlantData.get();
        int cut = chimneyCut();
        for (HillPlantData.Group g : data.groups.values()) {
            int[] b = g.blocks;
            for (int i = 0; i + 3 < b.length; i += 4) {
                int y = contentY(g.pad, b[i], b[i + 1], b[i + 2], cut);
                if (y == Integer.MIN_VALUE) continue;
                BlockPos at = layout.world(b[i], y, b[i + 2]);
                if (!inside(in, at)) continue;
                IBlockState s = data.palette.get(b[i + 3]);
                if (air(s)) continue;
                if (!(s.getBlock() instanceof ConnectorBlock)) s = s.withRotation(layout.rotation);      // pipes / cables: the tile shapes them
                set(world, at, s);
                TileEntity te = world.getTileEntity(at);
                if (te instanceof LightTile) ((LightTile) te).setAlwaysOn(true);
            }
        }
    }

    private static int[][][] posts;
    private java.util.Set<BlockPos> machineCells;

    /**
     * 1.12.2 port: posts under the plant's fluid lines that nothing holds up (tools/pipe_supports.py,
     * hill_plant/supports.json: per pad group {x, yTop, yBottom, z} in design coordinates), only into air and never
     * inside a machine's cells.
     */
    private void supports(World world, StructureBoundingBox in) {
        HillPlantData data = HillPlantData.get();
        if (posts == null) {
            try (java.io.Reader r = new java.io.InputStreamReader(HillPlantPiece.class.getResourceAsStream("/data/" + com.jambonbeurre78.mdg.MDG.MODID + "/hill_plant/supports.json"), java.nio.charset.StandardCharsets.UTF_8)) {
                com.google.gson.JsonObject o = new com.google.gson.JsonParser().parse(r).getAsJsonObject();
                int[][][] p = new int[data.groups.size()][][];
                int i = 0;
                for (String g : data.groups.keySet()) p[i++] = o.has(g) ? new com.google.gson.Gson().fromJson(o.get(g), int[][].class) : new int[0][];
                posts = p;
            } catch (Exception e) {
                posts = new int[0][][];
            }
        }
        if (machineCells == null) {
            machineCells = new java.util.HashSet<>();
            for (HillPlantData.Placement m : data.machines) {
                MachineType type = MachineType.byId(m.id);
                if (type == null || !type.formable()) continue;
                BlockPos o = layout.world(m.x, layout.level(m.pad) + m.y, m.z);
                for (MachineData.Cell c : MachineData.get(type).cells) machineCells.add(Multiblock.toWorld(o, layout.rotation.rotate(m.facing), c.local));
            }
        }
        IBlockState post = Block.getBlockFromName(com.jambonbeurre78.mdg.MDG.MODID + ":pipe_support").getDefaultState();
        int cut = chimneyCut(), gi = 0;
        for (HillPlantData.Group g : data.groups.values()) {
            if (gi >= posts.length) break;
            column:
            for (int[] c : posts[gi++]) {
                java.util.List<BlockPos> at = new java.util.ArrayList<>();
                for (int y = c[2]; y <= c[1]; y++) {
                    int wy = contentY(g.pad, c[0], y, c[3], cut);
                    if (wy == Integer.MIN_VALUE) continue column;
                    BlockPos p = layout.world(c[0], wy, c[3]);
                    if (machineCells.contains(p)) continue column;
                    at.add(p);
                }
                for (BlockPos p : at) if (inside(in, p) && air(world.getBlockState(p))) set(world, p, post);
            }
        }
    }

    private void machines(World world, StructureBoundingBox in) {
        HillPlantData data = HillPlantData.get();
        for (HillPlantData.Placement m : data.machines) {
            MachineType type = MachineType.byId(m.id);
            if (type == null || !type.formable()) continue;
            BlockPos o = layout.world(m.x, layout.level(m.pad) + m.y, m.z);
            EnumFacing facing = layout.rotation.rotate(m.facing);
            for (MachineData.Cell c : MachineData.get(type).cells) {
                BlockPos p = Multiblock.toWorld(o, facing, c.local);
                if (!inside(in, p)) continue;
                if (c.airCell()) {
                    set(world, p, AIR);
                    continue;
                }
                IBlockState formed = Multiblock.formedState(type, c, facing);
                TileFormedPart.PENDING.set(c.index);
                try {
                    set(world, p, formed);
                } finally {
                    TileFormedPart.PENDING.remove();
                }
            }
            BlockPos ctrl = Multiblock.toWorld(o, facing, MachineData.get(type).controller);
            if (inside(in, ctrl)) prefill(world, type, ctrl);
        }
    }

    /** 1.12.2 port: ready to run like the other generated sites (inputs and batteries full, fuel tanks of heavy fuel, boilers on station supply, towers make up their water) */
    private static void prefill(World world, MachineType type, BlockPos ctrl) {
        TileEntity te = world.getTileEntity(ctrl);
        if (te instanceof TileRefineryUnit) {
            TileRefineryUnit u = (TileRefineryUnit) te;
            u.demoFill(type == MachineType.STORAGE_TANK ? FluidRegistry.getFluid("heavy_fuel") : null);
            u.siteMode(false, type == MachineType.STEAM_BOILER);      // no dumping: steam backs up and the boilers follow the turbines
        } else if (te instanceof TileProcessController && type == MachineType.COOLTOWER) {
            ((TileProcessController) te).demoFill();
            ((TileProcessController) te).setMakeUp(true);
        }
    }

    // ---- HV switchyard

    /** an HV template of the plant: name, world origin, heading */
    public static final class HvAt {
        public final String template;
        public final BlockPos origin;
        public final EnumFacing heading;

        HvAt(String template, BlockPos origin, EnumFacing heading) {
            this.template = template;
            this.origin = origin;
            this.heading = heading;
        }
    }

    HvAt hvAt(HillPlantData.Placement h) {
        return new HvAt(h.id, layout.world(h.x, layout.level(h.pad) + h.y, h.z), layout.rotation.rotate(h.facing));
    }

    private void switchyard(World world, StructureBoundingBox in) {
        HillPlantData data = HillPlantData.get();
        if (data.hvTransformer == null || data.hvPylon == null) return;
        HvAt tr = hvAt(data.hvTransformer), py = hvAt(data.hvPylon);
        HvTemplate tt = HvTemplate.get(tr.template), pt = HvTemplate.get(py.template);
        if (tt == null || pt == null) return;
        StructureBoundingBox clip = new StructureBoundingBox(in.minX, box.minY, in.minZ, in.maxX, top, in.maxZ);
        tt.place(world, tr.origin, HvTemplate.turn(tr.heading), ModBlocks.hvTerminal(true, true).getDefaultState(), clip);
        pt.place(world, py.origin, HvTemplate.turn(py.heading), null, clip);
        if (clip.isVecInside(tr.origin)) HvPylons.get(world).register(tr.template, tr.origin, tr.heading);
        if (clip.isVecInside(py.origin)) HvPylons.get(world).register(py.template, py.origin, py.heading);
    }

    /**
     * string the transformer's bushings to the XL tower (both must be built); returns {new links, links wanted}.
     * World generation calls it after every chunk until all are strung.
     */
    public int[] wire(World world) {
        HillPlantData data = HillPlantData.get();
        if (data.hvTransformer == null || data.hvPylon == null) return new int[]{0, 0};
        HvAt tr = hvAt(data.hvTransformer), py = hvAt(data.hvPylon);
        HvTemplate tt = HvTemplate.get(tr.template), pt = HvTemplate.get(py.template);
        if (tt == null || pt == null) return new int[]{0, 0};
        HvTemplate.Placed a = tt.place(world, tr.origin, HvTemplate.turn(tr.heading), ModBlocks.hvTerminal(true, true).getDefaultState(), NOWHERE);
        HvTemplate.Placed b = pt.place(world, py.origin, HvTemplate.turn(py.heading), null, NOWHERE);
        return new int[]{HvLine.stringBushings(world, a, b, py.heading), Math.min(a.bushings.size(), b.connectors.size())};
    }

    // ---- pipeline

    private void pipeline(World world, StructureBoundingBox in) {
        IBlockState pipe = HillPlantData.standIn(HillPlantData.get().pipeBlock);
        if (air(pipe)) return;
        IBlockState girder = HillPlantData.standIn("create:metal_girder[axis=z]").withRotation(layout.rotation);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (HillPlantLayout.PipeCell pc : layout.pipeCells()) {
            BlockPos at = layout.world(pc.dx, pc.y, pc.dz);
            if (!inside(in, at)) continue;
            switch (pc.type) {
                case 0:
                    set(world, at, pipe);
                    break;
                case 2:
                    if (world.getBlockState(at).getBlock().isReplaceable(world, at)) set(world, at, girder);
                    break;
                default:
                    int y = at.getY();
                    for (int n = 0; n < 64 && y > 0; n++, y--) {
                        IBlockState s = world.getBlockState(p.setPos(at.getX(), y, at.getZ()));
                        if (soil(s) && s.getBlock() != Blocks.COBBLESTONE_WALL) break;
                        set(world, p, POST);
                    }
            }
        }
    }
}
