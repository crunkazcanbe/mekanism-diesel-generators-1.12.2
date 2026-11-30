package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Random;

/**
 * Portable petrol genset: placed like a bed (two blocks), fuel in on the main block's side, FE out of the other end;
 * keeps its fuel when picked up. Right-click: status, sneak: on / off.
 * Modified for the 1.12.2 port (part in meta, fuel in the item's NBT); based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class BlockPortableGenset extends Block {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    /** true = the aux (energy) end; the blockstate file calls it part=main / part=aux */
    public static final net.minecraft.block.properties.PropertyEnum<Part> PART = net.minecraft.block.properties.PropertyEnum.create("part", Part.class);
    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0, 0, 0, 1, 14 / 16.0, 1);

    public enum Part implements IStringSerializable {
        MAIN, AUX;

        @Override
        public String getName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public BlockPortableGenset() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "portable_genset");
        setTranslationKey(MDG.MODID + ".portable_genset");
        setHardness(3.5f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(PART, Part.MAIN));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, PART); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(PART, (meta & 4) != 0 ? Part.AUX : Part.MAIN);
    }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex() | (state.getValue(PART) == Part.AUX ? 4 : 0); }

    public static EnumFacing toOther(IBlockState state) {
        EnumFacing d = com.jambonbeurre78.mdg.genset.Multiblock.toWorld(state.getValue(FACING), EnumFacing.SOUTH);
        return state.getValue(PART) == Part.MAIN ? d : d.getOpposite();
    }

    public static BlockPos mainPos(IBlockState state, BlockPos pos) { return state.getValue(PART) == Part.MAIN ? pos : pos.offset(toOther(state)); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote) return;
        world.setBlockState(pos.offset(toOther(state)), state.withProperty(PART, Part.AUX), 3);
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TilePortableGenset && stack.hasTagCompound() && stack.getTagCompound().hasKey("Fuel"))
            ((TilePortableGenset) te).loadFuel(FluidStack.loadFluidStackFromNBT(stack.getTagCompound().getCompoundTag("Fuel")));
    }

    /** the other half gone: this one goes too */
    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        IBlockState other = world.getBlockState(pos.offset(toOther(state)));
        if (other.getBlock() != this || other.getValue(PART) == state.getValue(PART) || other.getValue(FACING) != state.getValue(FACING))
            world.setBlockToAir(pos);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return state.getValue(PART) == Part.MAIN ? new TilePortableGenset() : new TilePortableGenset.Aux(); }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Items.AIR(); }

    /** the main half drops the genset with its fuel (the aux half drops nothing: the main one goes with it) */
    @Override
    public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity te, ItemStack tool) {
        player.addStat(net.minecraft.stats.StatList.getBlockStats(this));
        if (state.getValue(PART) == Part.MAIN) spawnAsEntity(world, pos, stackWithFuel(te));
    }

    @Override
    public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
        if (state.getValue(PART) == Part.AUX && !world.isRemote && !player.capabilities.isCreativeMode) {
            BlockPos m = mainPos(state, pos);
            IBlockState ms = world.getBlockState(m);
            if (ms.getBlock() == this) {
                spawnAsEntity(world, m, stackWithFuel(world.getTileEntity(m)));
                world.setBlockToAir(m);
            }
        }
        return super.removedByPlayer(state, world, pos, player, willHarvest);
    }

    private ItemStack stackWithFuel(@Nullable TileEntity te) {
        ItemStack stack = new ItemStack(this);
        if (te instanceof TilePortableGenset) {
            FluidStack fuel = ((TilePortableGenset) te).fuelContent();
            if (fuel != null && fuel.amount > 0) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setTag("Fuel", fuel.writeToNBT(new NBTTagCompound()));
                stack.setTagCompound(tag);
            }
        }
        return stack;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) { return new ItemStack(this); }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return SHAPE; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) { return EnumPushReaction.DESTROY; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        TileEntity te = world.getTileEntity(mainPos(state, pos));
        if (!(te instanceof TilePortableGenset)) return false;
        TilePortableGenset be = (TilePortableGenset) te;
        ItemStack held = player.getHeldItem(hand);
        if (!held.isEmpty() && net.minecraftforge.fluids.FluidUtil.getFluidHandler(held) != null) {
            if (!world.isRemote) net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, be.fuelTank());
            return true;
        }
        if (!world.isRemote) {
            if (player.isSneaking()) be.toggle();
            for (ITextComponent line : be.statusLines()) player.sendStatusMessage(line, false);
        }
        return true;
    }

    private static final class Items {
        static Item AIR() { return net.minecraft.init.Items.AIR; }
    }

    /** the item: room for both halves, and the fuel it carries */
    public static class ItemPortable extends ItemBlock {
        public ItemPortable(BlockPortableGenset b) {
            super(b);
            setRegistryName(b.getRegistryName());
            setMaxStackSize(1);
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, IBlockState newState) {
            BlockPos aux = pos.offset(toOther(newState));
            if (!world.getBlockState(aux).getBlock().isReplaceable(world, aux)) return false;
            return super.placeBlockAt(stack, player, world, pos, side, hx, hy, hz, newState);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
            FluidStack fuel = stack.hasTagCompound() ? FluidStack.loadFluidStackFromNBT(stack.getTagCompound().getCompoundTag("Fuel")) : null;
            tip.add(net.minecraft.util.text.TextFormatting.GRAY + (fuel != null && fuel.amount > 0
                    ? I18n.format("tooltip.mekanismdieselgenerators.portable.fuel", fuel.getLocalizedName(), fuel.amount, TilePortableGenset.TANK)
                    : I18n.format("tooltip.mekanismdieselgenerators.portable.empty")));
        }
    }
}
