package com.jambonbeurre78.mdg.cooling;

import com.jambonbeurre78.mdg.GuiHandler;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

/**
 * The cooling tower's blocks: concrete casing, louver, fill (packing), the valve (input / output, toggled with the
 * wrench) and the controller (right-click: screen, sneak: status; it re-checks the shell every 5 s).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class TowerBlocks {
    private TowerBlocks() {}

    public static Block plain(String name, boolean fill) {
        Block b = new Block(fill ? Material.WOOD : Material.ROCK) {};
        b.setRegistryName(MDG.MODID, name).setTranslationKey(MDG.MODID + "." + name).setHardness(fill ? 1.5f : 3.5f).setResistance(fill ? 3f : 12f)
                .setCreativeTab(ModTab.INSTANCE);
        if (!fill) b.setHarvestLevel("pickaxe", 0);
        return b;
    }

    public static class Valve extends Block {
        public static final PropertyBool OUTPUT = PropertyBool.create("output");

        public Valve() {
            super(Material.ROCK);
            setRegistryName(MDG.MODID, "cooling_tower_valve");
            setTranslationKey(MDG.MODID + ".cooling_tower_valve");
            setHardness(3.5f);
            setResistance(12f);
            setHarvestLevel("pickaxe", 0);
            setCreativeTab(ModTab.INSTANCE);
            setDefaultState(this.blockState.getBaseState().withProperty(OUTPUT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, OUTPUT); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(OUTPUT, (meta & 1) != 0); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(OUTPUT) ? 1 : 0; }

        @Override
        public boolean hasTileEntity(IBlockState state) { return true; }

        @Override
        public TileEntity createTileEntity(World world, IBlockState state) { return new TileTowerValve(); }

        /** a bucket or tank item pours into an input valve / fills from an output valve */
        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (net.minecraftforge.fluids.FluidUtil.getFluidHandler(player.getHeldItem(hand)) == null) return false;
            if (!world.isRemote) net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, world, pos, side);
            return true;
        }

        public static void toggleMode(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            boolean out = !state.getValue(OUTPUT);
            world.setBlockState(pos, state.withProperty(OUTPUT, out), 3);
            player.sendStatusMessage(new TextComponentTranslation(out ? "message.mekanismdieselgenerators.valve_output" : "message.mekanismdieselgenerators.valve_input"), true);
        }
    }

    public static class Controller extends Block {
        public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
        public static final PropertyBool ACTIVE = PropertyBool.create("active");

        public Controller() {
            super(Material.ROCK);
            setRegistryName(MDG.MODID, "cooling_tower_controller");
            setTranslationKey(MDG.MODID + ".cooling_tower_controller");
            setHardness(3.5f);
            setResistance(12f);
            setSoundType(SoundType.STONE);
            setHarvestLevel("pickaxe", 0);
            setCreativeTab(ModTab.INSTANCE);
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(ACTIVE, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ACTIVE); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(ACTIVE, (meta & 4) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex() | (state.getValue(ACTIVE) ? 4 : 0); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public boolean hasTileEntity(IBlockState state) { return true; }

        @Override
        public TileEntity createTileEntity(World world, IBlockState state) { return new TileTowerController(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (world.isRemote) return true;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof TileTowerController)) return true;
            TileTowerController be = (TileTowerController) te;
            be.validate(null);
            if (player.isSneaking()) for (ITextComponent line : be.statusLines()) player.sendMessage(line);
            else player.openGui(MDG.instance, GuiHandler.TOWER, world, pos.getX(), pos.getY(), pos.getZ());
            return true;
        }
    }
}
