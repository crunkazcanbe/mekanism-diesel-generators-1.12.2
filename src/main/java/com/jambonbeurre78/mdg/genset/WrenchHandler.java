package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Any wrench forms a machine, flips a cooling tower valve between input and output, or re-checks a tower: ours, Mekanism's configurator, or anything named like a wrench (the original's
 * #wrenches tag: ours + Create's + #forge:tools/wrench).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class WrenchHandler {
    private WrenchHandler() {}

    public static boolean isWrench(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof WrenchItem) return true;
        ResourceLocation id = stack.getItem().getRegistryName();
        return id != null && (id.getPath().contains("wrench") || id.toString().equals("mekanism:configurator"));
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!isWrench(event.getItemStack())) return;
        World world = event.getWorld();
        IBlockState state = world.getBlockState(event.getPos());
        if (state.getBlock() instanceof ConstructionBlock) {
            if (!world.isRemote) Multiblock.tryForm(world, event.getPos(), event.getEntityPlayer());
        } else if (state.getBlock() instanceof com.jambonbeurre78.mdg.cooling.TowerBlocks.Valve) {
            if (!world.isRemote) com.jambonbeurre78.mdg.cooling.TowerBlocks.Valve.toggleMode(world, event.getPos(), state, event.getEntityPlayer());
        } else if (world.getTileEntity(event.getPos()) instanceof com.jambonbeurre78.mdg.cooling.TileTowerController) {
            if (!world.isRemote) ((com.jambonbeurre78.mdg.cooling.TileTowerController) world.getTileEntity(event.getPos())).validate(event.getEntityPlayer());
        } else {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }
}
