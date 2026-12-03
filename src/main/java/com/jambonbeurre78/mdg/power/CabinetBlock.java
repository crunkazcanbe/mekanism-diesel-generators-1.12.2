package com.jambonbeurre78.mdg.power;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.WrenchHandler;
import com.jambonbeurre78.mdg.pipe.ConnectorBlock;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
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
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Switchgear (upstream 1.5.0), two blocks tall: distribution cabinet (MCC, up to 4 feeders with breakers), switchboard
 * incomer (main breaker), bus tie, and the gateway cabinet (looks only). Cabinets side by side share a bus.
 * Front click on a feeder's breaker: open / reset; elsewhere: status; on an incomer / tie: close / open / reset.
 * Wrench: cycle the paint; sneak + wrench: feeder count (MCC).
 * Modified for the 1.12.2 port: facing + half in metadata; lamps, switch and paint live in the tile and reach the
 * original's multipart model through the extended state (LazyMultipartModel). Based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class CabinetBlock extends Block {
    public enum Kind { FEEDER, INCOMER, TIE, GATEWAY }

    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyBool UPPER = PropertyBool.create("upper");
    public final Kind kind;

    public CabinetBlock(String name, Kind kind) {
        super(Material.IRON);
        this.kind = kind;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(3f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(UPPER, false));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new ExtendedBlockState(this, new net.minecraft.block.properties.IProperty[]{FACING, UPPER}, new IUnlistedProperty[]{ConnectorBlock.PARTS});
    }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(UPPER, (meta & 4) != 0); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(UPPER) ? 4 : 0); }

    public static BlockPos lowerPos(IBlockState s, BlockPos pos) { return s.getValue(UPPER) ? pos.down() : pos; }

    @Override
    public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
        if (!(state instanceof IExtendedBlockState)) return state;
        TileEntity te = world.getTileEntity(lowerPos(state, pos));
        PowerCabinetTile c = te instanceof PowerCabinetTile ? (PowerCabinetTile) te : null;
        boolean up = state.getValue(UPPER);
        int a = c == null ? 1 : c.lamp(up ? 0 : 2), b = c == null ? 1 : c.lamp(up ? 1 : 3);
        String key = "facing=" + state.getValue(FACING).getName() + ",half=" + (up ? "upper" : "lower") + ",lamp_a=" + a + ",lamp_b=" + b
                + ",closed=" + (c == null || c.closed()) + ",skin=" + (c == null ? 0 : c.skin());
        return ((IExtendedBlockState) state).withProperty(ConnectorBlock.PARTS, key);
    }

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos pos) {
        return super.canPlaceBlockAt(world, pos) && pos.getY() < 255 && world.getBlockState(pos.up()).getBlock().isReplaceable(world, pos.up());
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        world.setBlockState(pos.up(), state.withProperty(UPPER, true), 3);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        BlockPos other = state.getValue(UPPER) ? pos.down() : pos.up();
        IBlockState o = world.getBlockState(other);
        if (o.getBlock() != this || o.getValue(UPPER) == state.getValue(UPPER)) world.setBlockToAir(pos);
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return state.getValue(UPPER) ? net.minecraft.init.Items.AIR : Item.getItemFromBlock(this); }

    @Override
    public boolean hasTileEntity(IBlockState state) { return this.kind != Kind.GATEWAY; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return this.kind == Kind.GATEWAY ? null : new PowerCabinetTile(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing face, float hx, float hy, float hz) {
        BlockPos lp = lowerPos(state, pos);
        TileEntity te = world.getTileEntity(lp);
        if (!(te instanceof PowerCabinetTile)) return false;
        if (world.isRemote) return true;
        PowerCabinetTile c = (PowerCabinetTile) te;
        if (WrenchHandler.isWrench(player.getHeldItem(hand))) {
            if (player.isSneaking() && this.kind == Kind.FEEDER) {
                c.setCount(c.count() % 4 + 1);
                player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.feeder_count", c.count()), true);
            } else {
                c.setSkin((c.skin() + 1) % 3);
                world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.3f, 1.8f);
            }
            return true;
        }
        double y = (state.getValue(UPPER) ? 16 : 0) + hy * 16;
        boolean front = face == c.facing();
        boolean quick = this.kind == Kind.GATEWAY || player.isSneaking() || front && (this.kind != Kind.FEEDER || y >= 4 && y < 28);
        if (quick) player.sendStatusMessage(c.use(face, y, player.isSneaking()), true);
        else player.openGui(com.jambonbeurre78.mdg.MDG.instance, com.jambonbeurre78.mdg.GuiHandler.CABINET, world, lp.getX(), lp.getY(), lp.getZ());
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) world.neighborChanged(pos.offset(d), this, pos);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.SOLID; }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
        String k = "tooltip.mekanismdieselgenerators.cabinet." + this.kind.name().toLowerCase(Locale.ROOT);
        int lines = this.kind == Kind.FEEDER ? 3 : this.kind == Kind.GATEWAY ? 1 : 2;
        for (int i = 1; i <= lines; i++) tip.add(TextFormatting.GRAY + I18n.format(k + "." + i));
    }
}
