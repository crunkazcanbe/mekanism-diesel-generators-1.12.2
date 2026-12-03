package com.jambonbeurre78.mdg.deco;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * Pipe support: a slim steel post that holds a fluid line up (a foot plate on the lowest one). The generated sites put
 * them under the template's lines that nothing held (Sites.supports); a line on top draws its saddle down onto it.
 * New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public class PipeSupportBlock extends Block {
    public static final PropertyBool BASE = PropertyBool.create("base");
    /** a 4-leg lattice tower section (posts taller than 16 blocks: over deep ground, basins and the sea) */
    public static final PropertyBool LATTICE = PropertyBool.create("lattice");
    private static final AxisAlignedBB BOX = new AxisAlignedBB(6 / 16d, 0, 6 / 16d, 10 / 16d, 1, 10 / 16d),
            LATTICE_BOX = new AxisAlignedBB(3 / 16d, 0, 3 / 16d, 13 / 16d, 1, 13 / 16d);

    public PipeSupportBlock() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "pipe_support");
        setTranslationKey(MDG.MODID + ".pipe_support");
        setHardness(3f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 0);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(blockState.getBaseState().withProperty(BASE, true).withProperty(LATTICE, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BASE, LATTICE); }

    @Override
    public int getMetaFromState(IBlockState state) { return (state.getValue(BASE) ? 1 : 0) | (state.getValue(LATTICE) ? 2 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(BASE, (meta & 1) != 0).withProperty(LATTICE, (meta & 2) != 0); }

    /** the foot plate only where the post stands on something other than another post or a line (a hanger rod's lower end) */
    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        Block below = world.getBlockState(pos.down()).getBlock();
        return state.withProperty(BASE, below != this && !(below instanceof com.jambonbeurre78.mdg.pipe.ConnectorBlock));
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return state.getValue(LATTICE) ? LATTICE_BOX : BOX; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return face.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER : BlockFaceShape.UNDEFINED;
    }
}
