package com.jambonbeurre78.mdg.pipe;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.WrenchHandler;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Shared base of the fluid pipes and power cables (upstream 1.5.0): connects to its own kind and to anything with the
 * right capability; a wrench click on an arm closes / reopens that side; right-click shows the network status.
 * Modified for the 1.12.2 port: the shape (sides, core, glass) lives in the tile and reaches the model through the
 * extended state (no listed properties, see LazyMultipartModel). Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public abstract class ConnectorBlock extends Block {
    public static final IUnlistedProperty<String> PARTS = new IUnlistedProperty<String>() {
        @Override public String getName() { return "parts"; }
        @Override public boolean isValid(String v) { return v != null; }
        @Override public Class<String> getType() { return String.class; }
        @Override public String valueToString(String v) { return v; }
    };
    public final int px;
    private final AxisAlignedBB centre;
    private final AxisAlignedBB[] arm = new AxisAlignedBB[6];

    protected ConnectorBlock(String name, int px, Material mat, SoundType sound) {
        super(mat);
        this.px = px;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(1.5f);
        setResistance(6f);
        setSoundType(sound);
        setCreativeTab(ModTab.INSTANCE);
        double lo = (16 - px) / 32.0, hi = lo + px / 16.0;
        this.centre = new AxisAlignedBB(lo, lo, lo, hi, hi, hi);
        this.arm[EnumFacing.DOWN.getIndex()] = new AxisAlignedBB(lo, 0, lo, hi, lo, hi);
        this.arm[EnumFacing.UP.getIndex()] = new AxisAlignedBB(lo, hi, lo, hi, 1, hi);
        this.arm[EnumFacing.NORTH.getIndex()] = new AxisAlignedBB(lo, lo, 0, hi, hi, lo);
        this.arm[EnumFacing.SOUTH.getIndex()] = new AxisAlignedBB(lo, lo, hi, hi, hi, 1);
        this.arm[EnumFacing.WEST.getIndex()] = new AxisAlignedBB(0, lo, lo, lo, hi, hi);
        this.arm[EnumFacing.EAST.getIndex()] = new AxisAlignedBB(hi, lo, lo, 1, hi, hi);
    }

    /** "pipe" / "cable": the side value for a neighbour of our own kind */
    protected abstract String linkName();

    /** the side value a drawn-only blind flange is drawn as (an arm of our own kind) */
    public String armName() { return linkName(); }

    /** the neighbour on side d offers our capability (pipe: fluid handler, cable: energy) */
    protected abstract boolean port(World world, BlockPos n, EnumFacing towardUs);

    protected abstract boolean sameKind(Block b);

    protected abstract void invalidate(World world);

    protected abstract net.minecraft.util.text.ITextComponent status(World world, BlockPos pos);

    @Override
    protected BlockStateContainer createBlockState() {
        return new ExtendedBlockState(this, new net.minecraft.block.properties.IProperty[0], new IUnlistedProperty[]{PARTS});
    }

    @Override
    public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return state instanceof IExtendedBlockState && te instanceof ConnectorTile
                ? ((IExtendedBlockState) state).withProperty(PARTS, ((ConnectorTile) te).partsKey()) : state;
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    /** side value for d: "none", linkName() or "port" */
    String sideFor(World world, BlockPos pos, EnumFacing d) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof ConnectorTile && ((ConnectorTile) te).closed(d)) return "none";
        BlockPos n = pos.offset(d);
        if (!world.isBlockLoaded(n)) return "none";
        if (sameKind(world.getBlockState(n).getBlock())) {
            TileEntity nt = world.getTileEntity(n);
            if (te instanceof ConnectorTile && ((ConnectorTile) te).apart(d)) return "none";
            return nt instanceof ConnectorTile && (((ConnectorTile) nt).closed(d.getOpposite()) || ((ConnectorTile) nt).apart(d.getOpposite())) ? "none" : linkName();
        }
        if (port(world, n, d.getOpposite())) return "port";
        // a site template's line that runs into a wall / deck / tank shell: its end goes in, as the original draws it
        return te instanceof ConnectorTile && ((ConnectorTile) te).stub(d) && world.getBlockState(n).isSideSolid(world, n, d.getOpposite()) ? "port" : "none";
    }

    /** recompute the sides; true if they changed */
    public boolean reshape(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof ConnectorTile) || world.isRemote) return false;
        String[] s = new String[6];
        for (EnumFacing d : EnumFacing.values()) s[d.getIndex()] = sideFor(world, pos, d);
        looks(world, pos, s);
        ConnectorTile c = (ConnectorTile) te;
        boolean sup = c.setSupport(support(world, pos, s));
        if (!c.setSides(s)) {
            if (sup) c.sync();
            return false;
        }
        invalidate(world);
        return true;
    }

    /** 1.12.2 port (site building, before the tile has shaped itself): the sides as reshape would set them */
    public String[] sidesNow(World world, BlockPos pos) {
        String[] s = new String[6];
        for (EnumFacing d : EnumFacing.values()) s[d.getIndex()] = sideFor(world, pos, d);
        looks(world, pos, s);
        return s;
    }

    /** a side that joins something for real (fluid / power / items go through it) */
    public static boolean real(String v) { return !"none".equals(v) && !BLIND.equals(v) && !CAP.equals(v) && !SLEEVE.equals(v); }

    /** drawn only: two lines of the same kind kept apart (template / wrench) where one runs into the other get a blind flange pair */
    public static final String BLIND = "blind";
    /** drawn only: the open end of a dead-end line gets a blind flange cap */
    public static final String CAP = "cap";
    /** drawn only: a line that comes down onto a floor / deck / casing it does not join runs into it through a floor sleeve (collar flange) */
    public static final String SLEEVE = "sleeve";

    /**
     * 1.12.2 port, looks only (networks never pass "blind" / "cap"): a run that stops against a line of its own kind it is
     * kept apart from draws its arm with a blind flange (the other side does the same), and the open end of a dead-end
     * line draws a cap, so no line stops short in the air.
     */
    void looks(World world, BlockPos pos, String[] s) {
        int real = 0;
        for (String v : s) if (real(v)) real++;
        for (EnumFacing d : EnumFacing.values()) {
            if (!"none".equals(s[d.getIndex()])) continue;
            BlockPos n = pos.offset(d);
            if (!world.isBlockLoaded(n) || !sameKind(world.getBlockState(n).getBlock())) continue;
            TileEntity nt = world.getTileEntity(n);
            boolean mine = real == 0 || real(s[d.getOpposite().getIndex()]);
            boolean theirs = nt instanceof ConnectorTile && real(((ConnectorTile) nt).side(d));
            if (mine || theirs) s[d.getIndex()] = BLIND;
        }
        boolean sideways = false;
        for (EnumFacing d : EnumFacing.HORIZONTALS) sideways |= real(s[d.getIndex()]);
        if (!sideways && real(s[EnumFacing.UP.getIndex()]) && "none".equals(s[EnumFacing.DOWN.getIndex()])) {
            BlockPos b = pos.down();
            if (world.isBlockLoaded(b) && !sameKind(world.getBlockState(b).getBlock()) && world.getBlockState(b).isSideSolid(world, b, EnumFacing.UP)) {
                s[EnumFacing.DOWN.getIndex()] = SLEEVE;
                return;
            }
        }
        if (real != 1) return;
        for (EnumFacing d : EnumFacing.values())
            if (real(s[d.getIndex()])) {
                if ("none".equals(s[d.getOpposite().getIndex()])) s[d.getOpposite().getIndex()] = CAP;
                return;
            }
    }

    /**
     * 1.12.2 port, looks only: what holds this line up, as "dir:px" (the support reaches px pixels past the cell's own
     * face toward dir), "" when nothing does. Below first (a saddle down onto the block / line under it), then a wall
     * beside a horizontal run (a clamp), then a hanger to what is above.
     */
    public String support(World world, BlockPos pos, String[] s) {
        boolean vertical = !"none".equals(s[EnumFacing.UP.getIndex()]) && !CAP.equals(s[EnumFacing.UP.getIndex()])
                || !"none".equals(s[EnumFacing.DOWN.getIndex()]) && !CAP.equals(s[EnumFacing.DOWN.getIndex()]);
        if (!vertical || "none".equals(s[EnumFacing.DOWN.getIndex()])) {      // also the foot of a riser (elbow / tee / end) on a floor or post: a base shoe
            BlockPos b = pos.down();
            if (world.isBlockLoaded(b)) {
                IBlockState bs = world.getBlockState(b);
                if (!bs.getBlock().isAir(bs, world, b) && !bs.getMaterial().isLiquid() && !bs.getMaterial().isReplaceable()) {
                    AxisAlignedBB bb = bs.getBoundingBox(world, b);
                    if (bb != null && bb.minX <= 0.5 && bb.maxX >= 0.5 && bb.minZ <= 0.5 && bb.maxZ >= 0.5 && bb.maxY > 0.05)
                        return "down:" + Math.round((1 - Math.min(1, bb.maxY)) * 16);
                }
            }
        }
        for (EnumFacing d : EnumFacing.HORIZONTALS) {
            if (!"none".equals(s[d.getIndex()])) continue;
            String back = s[d.getOpposite().getIndex()];
            if (!vertical && !"none".equals(back) && !CAP.equals(back)) continue;      // runs toward the wall: no clamp
            BlockPos n = pos.offset(d);
            if (world.isBlockLoaded(n) && world.getBlockState(n).isSideSolid(world, n, d.getOpposite()) && !sameKind(world.getBlockState(n).getBlock()))
                return d.getName() + ":0";
        }
        if (!vertical && "none".equals(s[EnumFacing.UP.getIndex()])) {
            BlockPos u = pos.up();
            if (world.isBlockLoaded(u) && (world.getBlockState(u).isSideSolid(world, u, EnumFacing.DOWN) && !sameKind(world.getBlockState(u).getBlock())
                    || world.getBlockState(u).getBlock() instanceof com.jambonbeurre78.mdg.deco.PipeSupportBlock))      // a hanger rod down from the deck
                return "up:0";
        }
        return "";
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) { reshape(world, pos); }

    @Override
    public void onNeighborChange(IBlockAccess world, BlockPos pos, BlockPos neighbor) {
        if (world instanceof World && !((World) world).isRemote) ((World) world).scheduleUpdate(pos, this, 1);
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, java.util.Random rand) { reshape(world, pos); }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            world.scheduleUpdate(pos, this, 1);
            invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        invalidate(world);
    }

    /** which arm a hit is on (the centre: the clicked face), as the original */
    public static EnumFacing clickedSide(BlockPos pos, Vec3d hit, EnumFacing face) {
        double rx = hit.x - pos.getX() - 0.5, ry = hit.y - pos.getY() - 0.5, rz = hit.z - pos.getZ() - 0.5;
        double ax = Math.abs(rx), ay = Math.abs(ry), az = Math.abs(rz), m = Math.max(ax, Math.max(ay, az));
        if (m < 0.19) return face;
        if (m == ax) return rx > 0 ? EnumFacing.EAST : EnumFacing.WEST;
        if (m == ay) return ry > 0 ? EnumFacing.UP : EnumFacing.DOWN;
        return rz > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing face, float hx, float hy, float hz) {
        if (world.isRemote) return true;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof ConnectorTile)) return false;
        if (WrenchHandler.isWrench(player.getHeldItem(hand))) {
            if (player.isSneaking() && wrenchSneak(world, pos, player)) return true;
            EnumFacing d = clickedSide(pos, new Vec3d(pos.getX() + hx, pos.getY() + hy, pos.getZ() + hz), face);
            boolean closed = ((ConnectorTile) te).toggle(d);
            reshape(world, pos);
            BlockPos n = pos.offset(d);
            if (sameKind(world.getBlockState(n).getBlock())) ((ConnectorBlock) world.getBlockState(n).getBlock()).reshape(world, n);
            invalidate(world);
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.pipe." + (closed ? "off" : "auto"),
                    new TextComponentTranslation("direction.mekanismdieselgenerators." + d.getName())), true);
            return true;
        }
        if (useItem(world, pos, player, hand)) return true;
        player.sendStatusMessage(status(world, pos), true);
        return true;
    }

    protected boolean wrenchSneak(World world, BlockPos pos, EntityPlayer player) { return false; }

    protected boolean useItem(World world, BlockPos pos, EntityPlayer player, EnumHand hand) { return false; }

    // ---- shape

    private AxisAlignedBB[] boxes(IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        java.util.List<AxisAlignedBB> l = new java.util.ArrayList<>();
        l.add(this.centre);
        if (te instanceof ConnectorTile) for (EnumFacing d : EnumFacing.values()) if (((ConnectorTile) te).connected(d)) l.add(this.arm[d.getIndex()]);
        return l.toArray(new AxisAlignedBB[0]);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        AxisAlignedBB u = null;
        for (AxisAlignedBB b : boxes(world, pos)) u = u == null ? b : u.union(b);
        return u;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity entity, boolean actual) {
        for (AxisAlignedBB b : boxes(world, pos)) addCollisionBoxToList(pos, box, out, b);
    }

    @Nullable
    @Override
    public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        RayTraceResult best = null;
        for (AxisAlignedBB b : boxes(world, pos)) {
            RayTraceResult r = rayTrace(pos, start, end, b);
            if (r != null && (best == null || r.hitVec.squareDistanceTo(start) < best.hitVec.squareDistanceTo(start))) best = r;
        }
        return best;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }
}
