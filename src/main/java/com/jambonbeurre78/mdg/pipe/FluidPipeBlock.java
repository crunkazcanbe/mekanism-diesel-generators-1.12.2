package com.jambonbeurre78.mdg.pipe;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Fluid pipes (upstream 1.5.0): 5 sizes x iron / copper / steel; a network moves Config pipeRate x size x metal share mB/t
 * from outlets to everything that takes the fluid. Steel pipes take a glass window on a straight run (shows the flow).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class FluidPipeBlock extends ConnectorBlock {
    public final float rate;
    public final boolean windowed;

    public FluidPipeBlock(String name, float rate, int px, boolean windowed) {
        super(name, px, Material.IRON, SoundType.METAL);
        this.rate = rate;
        this.windowed = windowed;
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    protected String linkName() { return "pipe"; }

    @Override
    protected boolean sameKind(Block b) { return b instanceof FluidPipeBlock; }

    @Override
    protected boolean port(World world, BlockPos n, EnumFacing towardUs) {
        TileEntity te = world.getTileEntity(n);
        return te != null && !(te instanceof FluidPipeTile) && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, towardUs)
                || te == null && com.jambonbeurre78.mdg.worldgen.Sites.auxPort(world, n, towardUs);
    }

    @Override
    protected void invalidate(World world) { FluidPipeNetwork.invalidate(world); }

    @Override
    protected ITextComponent status(World world, BlockPos pos) { return FluidPipeNetwork.status(world, pos); }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new FluidPipeTile(); }

    @Override
    protected boolean wrenchSneak(World world, BlockPos pos, EntityPlayer player) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof FluidPipeTile) || !((FluidPipeTile) te).hasGlass()) return false;
        ItemStack g = ((FluidPipeTile) te).takeGlass();
        if (!player.inventory.addItemStackToInventory(g)) player.dropItem(g, false);
        return true;
    }

    @Override
    protected boolean useItem(World world, BlockPos pos, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        TileEntity te = world.getTileEntity(pos);
        if (!this.windowed || stack.isEmpty() || !(te instanceof FluidPipeTile)) return false;
        FluidPipeTile t = (FluidPipeTile) te;
        if (t.hasGlass() || "node".equals(t.core()) || !isGlass(stack)) return false;
        ItemStack one = stack.copy();
        one.setCount(1);
        t.setGlass(one);
        if (!player.capabilities.isCreativeMode) stack.shrink(1);
        return true;
    }

    private static boolean isGlass(ItemStack s) {
        for (int id : OreDictionary.getOreIDs(s)) {
            String n = OreDictionary.getOreName(id);
            if (n.equals("blockGlass") || n.equals("paneGlass")) return true;
        }
        return false;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof FluidPipeTile && ((FluidPipeTile) te).hasGlass())
            net.minecraft.inventory.InventoryHelper.spawnItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, ((FluidPipeTile) te).takeGlass());
        super.breakBlock(world, pos, state);
    }
}
