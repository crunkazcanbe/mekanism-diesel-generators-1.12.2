package com.jambonbeurre78.mdg.exhaust;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * Exhaust stack: where the fumes leave. Takes pipes on its sides and bottom; open to the sky = no fumes.
 * Modified for the 1.12.2 port: the smoke level travels with the engine's data instead of a block state;
 * based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ExhaustStackBlock extends Block implements ExhaustConnectable {
    public static final int PUFFS = 7;
    private static final EnumFacing[] SIDES = {EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST, EnumFacing.DOWN};
    private static final PropertyBool[] PROPS = new PropertyBool[SIDES.length];
    static {
        for (int i = 0; i < SIDES.length; i++) PROPS[i] = PropertyBool.create(SIDES[i].getName());
    }
    private static final AxisAlignedBB SHAPE = ExhaustPipeBlock.box(1, 0, 1, 15, 14, 15);

    /** smoke level 0..7: 0 off, 1..6 with load, 7 a black puff while accelerating */
    public static int smokeFor(boolean running, double load, boolean accelerating) {
        if (!running) return 0;
        return accelerating ? PUFFS : 1 + (int) Math.round(Math.max(0, Math.min(1, load)) * 5);
    }

    public ExhaustStackBlock() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "exhaust_stack");
        setTranslationKey(MDG.MODID + ".exhaust_stack");
        setHardness(3f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 0);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PROPS); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        for (int i = 0; i < SIDES.length; i++) state = state.withProperty(PROPS[i], ExhaustConnectable.canConnect(world, pos, SIDES[i]));
        return state;
    }

    @Override
    public boolean connectsExhaust(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) { return side != EnumFacing.UP; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return SHAPE; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public net.minecraft.util.BlockRenderLayer getRenderLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
}
