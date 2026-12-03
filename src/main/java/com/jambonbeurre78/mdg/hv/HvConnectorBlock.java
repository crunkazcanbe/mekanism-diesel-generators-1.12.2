package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModItems;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.Locale;

/**
 * HV line connectors (upstream 1.5.0): insulators (pin, hanging string, earth) and transformer bushings. Wires run
 * between connectors (HvLines); the attach height is where the wire meets the block.
 * Modified for the 1.12.2 port: two blocks (1.12 has 16 metadata values; 9 kinds x 2 axes do not fit), both drawn
 * from the original hv_line_connector blockstate. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class HvConnectorBlock extends Block {
    public enum Kind implements IStringSerializable {
        PIN(14.5, 5, 15), HANG_TOP(0, 5, 16), HANG_MID(0, 5, 16), HANG_BOT(3.5, 5, 16), EARTH(12, 5, 14),
        BUSHING_BASE(0, 3, 16), BUSHING_MID(0, 3, 16), BUSHING_TOP(14, 3, 16), BUSHING_LV(0, 3, 14);

        public final double attach;
        final AxisAlignedBB shape;

        Kind(double attach, int inset, int height) {
            this.attach = attach;
            this.shape = new AxisAlignedBB(inset / 16.0, 0, inset / 16.0, (16 - inset) / 16.0, height / 16.0, (16 - inset) / 16.0);
        }

        public boolean linkable() { return attach > 0; }

        public boolean bushing() { return ordinal() >= BUSHING_BASE.ordinal(); }

        @Override
        public String getName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class, EnumFacing.Axis.X, EnumFacing.Axis.Z);
    private static final ThreadLocal<PropertyEnum<Kind>> PREP = new ThreadLocal<>();
    public final PropertyEnum<Kind> kind;
    private final Kind[] kinds;

    public HvConnectorBlock(String name, Kind... kinds) {
        super(prep(kinds));
        PREP.remove();
        this.kinds = kinds;
        this.kind = (PropertyEnum<Kind>) getBlockState().getProperty("kind");
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(2f);
        setResistance(6f);
        setSoundType(SoundType.GLASS);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(getBlockState().getBaseState().withProperty(this.kind, kinds[0]).withProperty(AXIS, EnumFacing.Axis.Z));
    }

    private static Material prep(Kind[] kinds) {
        PREP.set(PropertyEnum.create("kind", Kind.class, Arrays.asList(kinds)));
        return Material.ROCK;
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PREP.get(), AXIS); }

    public boolean has(Kind k) { return Arrays.asList(this.kinds).contains(k); }

    public IBlockState with(Kind k, EnumFacing.Axis axis) { return getDefaultState().withProperty(this.kind, k).withProperty(AXIS, axis == EnumFacing.Axis.X ? EnumFacing.Axis.X : EnumFacing.Axis.Z); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        int k = Math.min(this.kinds.length - 1, meta >> 1);
        return getDefaultState().withProperty(this.kind, this.kinds[k]).withProperty(AXIS, (meta & 1) == 0 ? EnumFacing.Axis.X : EnumFacing.Axis.Z);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return Arrays.asList(this.kinds).indexOf(state.getValue(this.kind)) << 1 | (state.getValue(AXIS) == EnumFacing.Axis.X ? 0 : 1);
    }

    @Override
    public int damageDropped(IBlockState state) { return 0; }

    public static Kind kindOf(IBlockState s) { return s.getBlock() instanceof HvConnectorBlock ? s.getValue(((HvConnectorBlock) s.getBlock()).kind) : null; }

    public static Vec3d attach(BlockPos pos, IBlockState state) {
        Kind k = kindOf(state);
        double y = k != null ? k.attach / 16.0 : 0.5;
        return new Vec3d(pos.getX() + 0.5, pos.getY() + y, pos.getZ() + 0.5);
    }

    public static boolean linkable(IBlockState state) {
        Kind k = kindOf(state);
        return k != null && k.linkable();
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return state.getValue(this.kind).shape; }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rot) {
        return rot == Rotation.CLOCKWISE_90 || rot == Rotation.COUNTERCLOCKWISE_90
                ? state.withProperty(AXIS, state.getValue(AXIS) == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X) : state;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            int n = HvLines.get(world).removeAll(pos);
            if (n > 0) spawnAsEntity(world, pos, new ItemStack(ModItems.HV_WIRE, n));
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public net.minecraft.util.BlockRenderLayer getRenderLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }
}
