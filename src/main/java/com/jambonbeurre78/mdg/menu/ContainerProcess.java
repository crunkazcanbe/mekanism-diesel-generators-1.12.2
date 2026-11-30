package com.jambonbeurre78.mdg.menu;

import com.jambonbeurre78.mdg.genset.TileProcessController;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Digester / packaged cooling tower container: shift-click compostables into the digester. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class ContainerProcess extends Container {
    public static final int PANEL_HEIGHT = 112;
    public final TileProcessController be;

    public ContainerProcess(InventoryPlayer inv, TileProcessController be) {
        this.be = be;
        int top = PANEL_HEIGHT + 14;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col + row * 9 + 9, 19 + col * 18, top + row * 18));
        for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col, 19 + col * 18, top + 58));
        if (!be.getWorld().isRemote) be.addViewer();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) { return !be.isInvalid() && player.getDistanceSq(be.getPos()) < 16 * 16; }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!be.getWorld().isRemote) be.removeViewer();
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack(), before = stack.copy();
        if (TileProcessController.compostChance(stack) > 0) {
            ItemStack left = be.items().insertItem(0, stack.copy(), false);
            slot.putStack(left);
            return left.getCount() == before.getCount() ? ItemStack.EMPTY : before;
        }
        if (index < 27 ? !mergeItemStack(stack, 27, 36, false) : !mergeItemStack(stack, 0, 27, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.onSlotChanged();
        return before;
    }
}
