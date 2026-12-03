package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.util.interfaces.IRotate;

/**
 * Base of our blocks on a Create shaft (Create Legacy+, optional): a facing; the shaft is on the facing side.
 * Only loaded when the mod "create" is present. New in the 1.12.2 port (Apache-2.0); based on Mekanism Diesel Generators by JambonBeurre78.
 */
public abstract class KineticBlock extends Block implements IRotate {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    private final boolean horizontal;

    protected KineticBlock(String name, boolean horizontal, boolean inTab) {
        super(Material.IRON);
        this.horizontal = horizontal;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(3f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        setHarvestLevel("pickaxe", 0);      // after the default state: harvest levels are stored per state meta (DOWN has none for drive ends)
        if (inTab) setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byIndex(meta & 7)); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing f = horizontal ? placer.getHorizontalFacing() : EnumFacing.getDirectionFromEntityLiving(pos, placer).getOpposite();
        return getDefaultState().withProperty(FACING, f);
    }

    /** the world side the shaft leaves from */
    public EnumFacing shaftSide(IBlockState state) { return state.getValue(FACING); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == shaftSide(state); }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return shaftSide(state).getAxis(); }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }
}
