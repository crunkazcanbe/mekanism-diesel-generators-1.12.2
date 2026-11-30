package com.jambonbeurre78.mdg.exhaust;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * In-line exhaust parts on one axis: the wall bulkhead (lets a pipe through a wall) and the silencer (quieter engine,
 * a little back-pressure). Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ExhaustInlineBlock extends BlockRotatedPillar implements ExhaustConnectable {
    public enum Kind { BULKHEAD, SILENCER }

    private static final AxisAlignedBB SIL_X = ExhaustPipeBlock.box(0, 1, 1, 16, 15, 15), SIL_Y = ExhaustPipeBlock.box(1, 0, 1, 15, 16, 15),
            SIL_Z = ExhaustPipeBlock.box(1, 1, 0, 15, 15, 16);
    public final Kind kind;

    public ExhaustInlineBlock(Kind kind) {
        super(Material.IRON);
        this.kind = kind;
        String name = kind == Kind.BULKHEAD ? "exhaust_bulkhead" : "exhaust_silencer";
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(kind == Kind.BULKHEAD ? 4f : 3f);
        setResistance(kind == Kind.BULKHEAD ? 8f : 6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 0);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    public boolean connectsExhaust(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(AXIS); }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        if (kind == Kind.BULKHEAD) return FULL_BLOCK_AABB;
        switch (state.getValue(AXIS)) {
            case X: return SIL_X;
            case Y: return SIL_Y;
            default: return SIL_Z;
        }
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return kind == Kind.BULKHEAD; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
        return kind == Kind.BULKHEAD ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @Override
    public net.minecraft.util.BlockRenderLayer getRenderLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
}
