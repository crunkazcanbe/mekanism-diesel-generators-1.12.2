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
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Exhaust pipe (plain or insulated): joins every neighbour that takes exhaust on that side.
 * Modified for the 1.12.2 port: connections are the actual state; based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class ExhaustPipeBlock extends Block implements ExhaustConnectable {
    public static final PropertyBool[] PROPS = new PropertyBool[6];
    static {
        for (EnumFacing d : EnumFacing.VALUES) PROPS[d.getIndex()] = PropertyBool.create(d.getName());
    }
    private static final AxisAlignedBB CORE = box(3, 3, 3, 13, 13, 13);
    private static final AxisAlignedBB[] ARM = {box(2, 0, 2, 14, 3, 14), box(2, 13, 2, 14, 16, 14), box(2, 2, 0, 14, 14, 3),
            box(2, 2, 13, 14, 14, 16), box(0, 2, 2, 3, 14, 14), box(13, 2, 2, 16, 14, 14)};    // D U N S W E

    static AxisAlignedBB box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new AxisAlignedBB(x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16);
    }

    public ExhaustPipeBlock(String name, boolean insulated) {
        super(Material.IRON);
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(3f);
        setResistance(6f);
        setSoundType(insulated ? SoundType.CLOTH : SoundType.METAL);
        setHarvestLevel("pickaxe", 0);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PROPS); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        for (EnumFacing d : EnumFacing.VALUES) state = state.withProperty(PROPS[d.getIndex()], ExhaustConnectable.canConnect(world, pos, d));
        return state;
    }

    @Override
    public boolean connectsExhaust(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) { return true; }

    public static int connections(IBlockAccess world, BlockPos pos) {
        int n = 0;
        for (EnumFacing d : EnumFacing.VALUES) if (ExhaustConnectable.canConnect(world, pos, d)) n++;
        return n;
    }

    public static boolean isStraight(IBlockAccess world, BlockPos pos) {
        if (connections(world, pos) != 2) return false;
        for (EnumFacing.Axis a : EnumFacing.Axis.values()) {
            EnumFacing p = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a);
            if (ExhaustConnectable.canConnect(world, pos, p) && ExhaustConnectable.canConnect(world, pos, p.getOpposite())) return true;
        }
        return false;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity e, boolean actual) {
        addCollisionBoxToList(pos, box, out, CORE);
        for (EnumFacing d : EnumFacing.VALUES) if (ExhaustConnectable.canConnect(world, pos, d)) addCollisionBoxToList(pos, box, out, ARM[d.getIndex()]);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        AxisAlignedBB b = CORE;
        for (EnumFacing d : EnumFacing.VALUES) if (ExhaustConnectable.canConnect(world, pos, d)) b = b.union(ARM[d.getIndex()]);
        return b;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public net.minecraft.util.BlockRenderLayer getRenderLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
}
