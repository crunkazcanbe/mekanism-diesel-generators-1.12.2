package com.jambonbeurre78.mdg.lights;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.*;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Industrial lights (upstream 1.5.0): neon tube, cage lamp, floodlight, bulkhead light, area lamp. Redstone, always on,
 * or a wireless channel (right-click cycles, sneak goes back); /mdg light; OpenComputers. Lit lamps drop invisible light
 * sources ahead of them so a big area is lit.
 * Modified for the 1.12.2 port: lit in the tile (getActualState / getLightValue). Based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public abstract class LightBlock extends Block {
    public static final PropertyBool LIT = PropertyBool.create("lit");
    private final Map<IBlockState, AxisAlignedBB> shapes = new ConcurrentHashMap<>();

    protected LightBlock(String name) {
        super(Material.IRON);
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(1.5f);
        setResistance(6f);
        setSoundType(SoundType.GLASS);
        setCreativeTab(ModTab.INSTANCE);
    }

    protected abstract double[] boxes(IBlockState state);

    public abstract List<BlockPos> boostCells(World world, BlockPos pos, IBlockState state);

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return state.withProperty(LIT, te instanceof LightTile && ((LightTile) te).lit());
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof LightTile && ((LightTile) te).lit() ? 15 : 0;
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new LightTile(); }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof LightTile) ((LightTile) te).dropBoost();
        super.breakBlock(world, pos, state);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof LightTile) ((LightTile) te).refresh();
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) world.scheduleUpdate(pos, this, 1);
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, java.util.Random rand) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof LightTile)) return;
        LightTile l = (LightTile) te;
        l.refresh();
        if (l.command() >= 0 && l.supervised()) world.scheduleUpdate(pos, this, 20);
    }

    /** a remote (OpenComputers / control desk) holds the light for some ticks, then it falls back to its own mode */
    public static void supervise(World world, BlockPos pos, int ticks, boolean on) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof LightTile)) return;
        ((LightTile) te).supervise(ticks);
        ((LightTile) te).setCommand(on);
        world.scheduleUpdate(pos, world.getBlockState(pos).getBlock(), ticks + 1);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (world.isRemote) return true;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof LightTile)) return false;
        ((LightTile) te).cycleMode(player.isSneaking() ? -1 : 1);
        world.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.4f, 1.6f);
        player.sendStatusMessage(describe(world, (LightTile) te), true);
        return true;
    }

    public static ITextComponent describe(World world, LightTile be) {
        String k = "message.mekanismdieselgenerators.light.";
        if (be.alwaysOn()) return new TextComponentTranslation(k + "always_on");
        if (be.channel() == 0) return new TextComponentTranslation(k + "redstone");
        return new TextComponentTranslation(k + "channel", be.channel(), new TextComponentTranslation(k + (LightChannels.isOn(world, be.channel()) ? "on" : "off")));
    }

    // ---- shape

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return this.shapes.computeIfAbsent(state.withProperty(LIT, false), s -> union(boxes(s)));
    }

    private static AxisAlignedBB union(double[] b) {
        double x0 = 16, y0 = 16, z0 = 16, x1 = 0, y1 = 0, z1 = 0;
        for (int i = 0; i + 5 < b.length; i += 6) {
            x0 = Math.min(x0, b[i]); y0 = Math.min(y0, b[i + 1]); z0 = Math.min(z0, b[i + 2]);
            x1 = Math.max(x1, b[i + 3]); y1 = Math.max(y1, b[i + 4]); z1 = Math.max(z1, b[i + 5]);
        }
        return new AxisAlignedBB(x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16);
    }

    /** boxes in pixels, rotated about the block centre (x first, then y), as the original */
    protected static double[] turned(int xRot, int yRot, double... boxes) {
        double[] out = new double[boxes.length];
        for (int i = 0; i + 5 < boxes.length; i += 6) {
            double[] a = rot(new double[]{boxes[i] - 8, boxes[i + 1] - 8, boxes[i + 2] - 8}, xRot, yRot);
            double[] b = rot(new double[]{boxes[i + 3] - 8, boxes[i + 4] - 8, boxes[i + 5] - 8}, xRot, yRot);
            for (int k = 0; k < 3; k++) {
                out[i + k] = Math.min(a[k], b[k]) + 8;
                out[i + 3 + k] = Math.max(a[k], b[k]) + 8;
            }
        }
        return out;
    }

    private static double[] rot(double[] p, int xRot, int yRot) {
        double x = p[0], y = p[1], z = p[2];
        for (int k = 0; k < xRot / 90; k++) {
            double nz = -y;
            y = z;
            z = nz;
        }
        for (int k = 0; k < yRot / 90; k++) {
            double nx = -z, nz = x;
            x = nx;
            z = nz;
        }
        return new double[]{x, y, z};
    }

    protected static int[] rotationFor(EnumFacing dir) {
        switch (dir) {
            case DOWN: return new int[]{180, 0};
            case NORTH: return new int[]{90, 0};
            case EAST: return new int[]{90, 90};
            case SOUTH: return new int[]{90, 180};
            case WEST: return new int[]{90, 270};
            default: return new int[]{0, 0};
        }
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }

    // ---- the kinds

    /** neon tube, cage lamp, bulkhead light: mounted on any face */
    public static class Mounted extends LightBlock {
        public static final PropertyDirection FACING = PropertyDirection.create("facing");
        protected final double[] floor;

        public Mounted(String name, double... floor) {
            super(name);
            this.floor = floor;
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byIndex(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return getDefaultState().withProperty(FACING, face);
        }

        @Override
        protected double[] boxes(IBlockState state) {
            int[] r = rotationFor(state.getValue(FACING));
            return turned(r[0], r[1], this.floor);
        }

        @Override
        public List<BlockPos> boostCells(World world, BlockPos pos, IBlockState state) {
            EnumFacing d = state.getValue(FACING);
            List<BlockPos> l = new ArrayList<>();
            l.add(pos.offset(d, 4));
            l.add(pos.offset(d, 8));
            return l;
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    }

    /** neon tube: also turned 90 degrees on its face */
    public static class Neon extends Mounted {
        public static final PropertyBool ROTATED = PropertyBool.create("rotated");

        public Neon(String name, double... floor) {
            super(name, floor);
            setDefaultState(getDefaultState().withProperty(ROTATED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT, ROTATED); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return super.getStateFromMeta(meta).withProperty(ROTATED, (meta & 8) != 0); }

        @Override
        public int getMetaFromState(IBlockState state) { return super.getMetaFromState(state) | (state.getValue(ROTATED) ? 8 : 0); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            boolean rotated = face.getAxis().isVertical() ? placer.getHorizontalFacing().getAxis() == EnumFacing.Axis.Z : placer.isSneaking();
            return getDefaultState().withProperty(FACING, face).withProperty(ROTATED, rotated);
        }

        @Override
        protected double[] boxes(IBlockState state) {
            double[] b = this.floor.clone();
            if (state.getValue(ROTATED)) {
                for (int i = 0; i + 5 < b.length; i += 6) {
                    double x0 = b[i], x1 = b[i + 3];
                    b[i] = b[i + 2];
                    b[i + 3] = b[i + 5];
                    b[i + 2] = x0;
                    b[i + 5] = x1;
                }
            }
            int[] r = rotationFor(state.getValue(FACING));
            return turned(r[0], r[1], b);
        }
    }

    public enum AttachFace implements IStringSerializable {
        FLOOR, WALL, CEILING;

        @Override
        public String getName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    /** floodlight: on the floor, a wall or the ceiling, aimed horizontally; lights a long cone ahead */
    public static class Flood extends LightBlock {
        public static final PropertyEnum<AttachFace> FACE = PropertyEnum.create("face", AttachFace.class);
        public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

        public Flood(String name) {
            super(name);
            setDefaultState(this.blockState.getBaseState().withProperty(FACE, AttachFace.FLOOR).withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACE, FACING, LIT); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(FACE, AttachFace.values()[Math.min(2, meta >> 2)]);
        }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex() | state.getValue(FACE).ordinal() << 2; }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            if (face == EnumFacing.UP) return getDefaultState().withProperty(FACE, AttachFace.FLOOR).withProperty(FACING, placer.getHorizontalFacing());
            if (face == EnumFacing.DOWN) return getDefaultState().withProperty(FACE, AttachFace.CEILING).withProperty(FACING, placer.getHorizontalFacing());
            return getDefaultState().withProperty(FACE, AttachFace.WALL).withProperty(FACING, face);
        }

        @Override
        protected double[] boxes(IBlockState state) {
            EnumFacing f = state.getValue(FACING);
            int y = f == EnumFacing.EAST ? 90 : f == EnumFacing.SOUTH ? 180 : f == EnumFacing.WEST ? 270 : 0;
            switch (state.getValue(FACE)) {
                case CEILING: return turned(0, y, 2, 3, 3, 14, 16, 13);
                case WALL: return turned(0, y, 2, 2, 2, 14, 14, 16);
                default: return turned(0, y, 2, 0, 3, 14, 13, 13);
            }
        }

        @Override
        public List<BlockPos> boostCells(World world, BlockPos pos, IBlockState state) {
            EnumFacing d = state.getValue(FACING), side = d.rotateY();
            List<BlockPos> out = new ArrayList<>();
            for (int k = 8; k <= 32; k += 8) {
                BlockPos c = pos.offset(d, k).down(k / 8);
                out.add(c);
                if (k >= 16) {
                    out.add(c.offset(side, 4));
                    out.add(c.offset(side, -4));
                }
            }
            return out;
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    }

    /** area lamp: hangs over a yard, lights a wide circle below */
    public static class Area extends LightBlock {
        public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

        public Area(String name) {
            super(name);
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
        }

        @Override
        protected double[] boxes(IBlockState state) { return turned(0, 0, 6, 0, 6, 10, 4, 10, 1, 2, 1, 15, 9, 15); }

        @Override
        public List<BlockPos> boostCells(World world, BlockPos pos, IBlockState state) {
            List<BlockPos> out = new ArrayList<>();
            out.add(pos.down(4));
            for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) out.add(pos.offset(d, 3).down(4));
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                out.add(pos.add((int) Math.round(7 * Math.cos(a)), -3, (int) Math.round(7 * Math.sin(a))));
            }
            return out;
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    }

    /** the invisible light a lit lamp drops ahead of it: no shape, replaceable, light 15 */
    public static class Source extends Block {
        public Source() {
            super(Material.AIR);
            setRegistryName(MDG.MODID, "light_source");
            setTranslationKey(MDG.MODID + ".light_source");
            setLightLevel(1f);
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.INVISIBLE; }

        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return NULL_AABB; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public boolean canCollideCheck(IBlockState state, boolean hitIfLiquid) { return false; }

        @Override
        public boolean isReplaceable(IBlockAccess world, BlockPos pos) { return true; }

        @Override
        public boolean isAir(IBlockState state, IBlockAccess world, BlockPos pos) { return true; }

        @Override
        public net.minecraft.item.Item getItemDropped(IBlockState state, java.util.Random rand, int fortune) { return net.minecraft.init.Items.AIR; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }
    }
}
