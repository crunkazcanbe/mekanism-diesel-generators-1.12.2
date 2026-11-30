package com.jambonbeurre78.mdg.menu;

import com.jambonbeurre78.mdg.genset.TileGensetController;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * The engine screen's container: the player's inventory, the buttons (start / stop, redstone mode, auto throttle,
 * throttle 0..100 %) and shift-click of engine oil / spare parts straight into the engine.
 * Modified for the 1.12.2 port (buttons through Container.enchantItem); based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class ContainerGenset extends Container {
    public static final int PANEL_HEIGHT = 220;
    public static final int BUTTON_POWER = 0, BUTTON_REDSTONE = 1, BUTTON_AUTO = 2, THROTTLE_BASE = 100;
    public final TileGensetController be;

    public ContainerGenset(InventoryPlayer inv, TileGensetController be) {
        this.be = be;
        int top = PANEL_HEIGHT + 14;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col + row * 9 + 9, 19 + col * 18, top + row * 18));
        for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col, 19 + col * 18, top + 58));
        if (!be.getWorld().isRemote) be.addViewer();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !be.isInvalid() && player.getDistanceSq(be.getPos().getX() + 0.5, be.getPos().getY() + 0.5, be.getPos().getZ() + 0.5) < 24 * 24;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!be.getWorld().isRemote) be.removeViewer();
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (id == BUTTON_POWER) be.setManual(!be.manualOn());
        else if (id == BUTTON_REDSTONE) be.cycleRedstone();
        else if (id == BUTTON_AUTO) be.setThrottle(be.throttle() < 0 ? Math.max(0, (int) Math.round(be.load() * 100)) : -1);
        else if (id >= THROTTLE_BASE && id <= THROTTLE_BASE + 100) be.setThrottle(id - THROTTLE_BASE);
        else return false;
        return true;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = this.inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack();
        ItemStack before = stack.copy();
        if (!be.getWorld().isRemote && be.maintenance().accepts(stack)) {
            while (!stack.isEmpty() && be.service(stack)) stack.shrink(1);
        } else if (index < 27) {
            if (!mergeItemStack(stack, 27, 36, false)) return ItemStack.EMPTY;
        } else if (!mergeItemStack(stack, 0, 27, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.onSlotChanged();
        return stack.getCount() == before.getCount() ? ItemStack.EMPTY : before;
    }
}
