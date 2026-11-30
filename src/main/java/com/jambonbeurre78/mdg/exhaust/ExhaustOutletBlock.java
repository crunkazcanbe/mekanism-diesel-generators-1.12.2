package com.jambonbeurre78.mdg.exhaust;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Wall outlet: an exhaust that leaves sideways through a wall; outside when nothing is above the block in front.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ExhaustOutletBlock extends BlockHorizontal implements ExhaustConnectable {
    private static final AxisAlignedBB[] SHAPES = {ExhaustPipeBlock.box(1, 1, 0, 15, 15, 14), ExhaustPipeBlock.box(2, 1, 1, 16, 15, 15),
            ExhaustPipeBlock.box(1, 1, 2, 15, 15, 16), ExhaustPipeBlock.box(0, 1, 1, 14, 15, 15)};  // S W N E (horizontal index)

    public ExhaustOutletBlock() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "exhaust_outlet");
        setTranslationKey(MDG.MODID + ".exhaust_outlet");
        setHardness(3f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 0);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta)); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing out = face.getAxis().isHorizontal() ? face : placer.getHorizontalFacing().getOpposite();
        if (!ExhaustConnectable.canConnect(world, pos, out.getOpposite())) {
            for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) {
                if (ExhaustConnectable.canConnect(world, pos, d)) {
                    out = d.getOpposite();
                    break;
                }
            }
        }
        return getDefaultState().withProperty(FACING, out);
    }

    @Override
    public boolean connectsExhaust(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

    public static boolean outside(World world, BlockPos pos, IBlockState state) {
        BlockPos front = pos.offset(state.getValue(FACING));
        return world.getHeight(front.getX(), front.getZ()) <= front.getY();
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return SHAPES[state.getValue(FACING).getHorizontalIndex()]; }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rot) { return state.withProperty(FACING, rot.rotate(state.getValue(FACING))); }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirror) { return state.withRotation(mirror.toRotation(state.getValue(FACING))); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public net.minecraft.util.BlockRenderLayer getRenderLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
}
