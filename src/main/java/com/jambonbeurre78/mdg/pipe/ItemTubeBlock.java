package com.jambonbeurre78.mdg.pipe;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;

/**
 * Item tube: carries stacks between inventories. A side against an inventory delivers into it; sneak + wrench on that
 * side makes it pull from it instead (8 items every half second). Stacks travel at 4 ticks per block to the next
 * inventory that takes them, round robin, never back into the one they came from.
 * 1.12.2 port of upstream itemtube/ItemTubeBlock on the pipe framework (no filters or Create item blowers, items in
 * transit are not drawn); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ItemTubeBlock extends ConnectorBlock {
    public ItemTubeBlock() {
        super("item_tube", 6, Material.IRON, SoundType.METAL);
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    protected String linkName() { return "tube"; }

    @Override
    protected boolean sameKind(Block b) { return b instanceof ItemTubeBlock; }

    @Override
    protected boolean port(World world, BlockPos n, EnumFacing towardUs) {
        TileEntity te = world.getTileEntity(n);
        return te != null && !(te instanceof ItemTubeTile) && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, towardUs);
    }

    @Override
    String sideFor(World world, BlockPos pos, EnumFacing d) {
        String s = super.sideFor(world, pos, d);
        TileEntity te = world.getTileEntity(pos);
        return "port".equals(s) && te instanceof ItemTubeTile && ((ItemTubeTile) te).pulls(d) ? "pull" : s;
    }

    @Override
    protected void invalidate(World world) {}

    @Override
    protected ITextComponent status(World world, BlockPos pos) {
        int[] n = ItemTubeTile.lineStats(world, pos);
        return new TextComponentTranslation("message.mekanismdieselgenerators.item_tube.status", n[0], n[1], n[2],
                new TextComponentTranslation("message.mekanismdieselgenerators.item_tube.slow"));
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new ItemTubeTile(); }

    /** sneak + wrench on an inventory side: deliver <-> pull */
    @Override
    protected boolean wrenchSneak(World world, BlockPos pos, EntityPlayer player) {
        TileEntity te = world.getTileEntity(pos);
        RayTraceResult hit = player.rayTrace(6, 1);
        if (!(te instanceof ItemTubeTile) || hit == null || !pos.equals(hit.getBlockPos())) return false;
        EnumFacing d = clickedSide(pos, hit.hitVec, hit.sideHit);
        if (!port(world, pos.offset(d), d.getOpposite())) return false;
        boolean pull = ((ItemTubeTile) te).togglePull(d);
        reshape(world, pos);
        player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.item_tube." + (pull ? "pull" : "normal"),
                new TextComponentTranslation("direction.mekanismdieselgenerators." + d.getName())), true);
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof ItemTubeTile) ((ItemTubeTile) te).dropAll();
        super.breakBlock(world, pos, state);
    }
}
