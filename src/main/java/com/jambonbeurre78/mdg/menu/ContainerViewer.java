package com.jambonbeurre78.mdg.menu;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import java.util.function.IntConsumer;

/** Player inventory only, for screens that show a tile synced by its own packets (refinery units, cabinets).
 *  Button clicks arrive through enchantItem (vanilla's container button packet). 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class ContainerViewer extends Container {
    public final TileEntity be;
    public final int panelHeight;
    private final Runnable onClose;
    private final IntConsumer onButton;

    public ContainerViewer(InventoryPlayer inv, TileEntity be, int panelHeight, Runnable onOpen, Runnable onClose, IntConsumer onButton) {
        this.be = be;
        this.panelHeight = panelHeight;
        this.onClose = onClose;
        this.onButton = onButton;
        int top = panelHeight + 14;
        if (panelHeight >= 0) for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col + row * 9 + 9, 19 + col * 18, top + row * 18));
        if (panelHeight >= 0) for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col, 19 + col * 18, top + 58));
        if (!be.getWorld().isRemote) onOpen.run();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) { return !be.isInvalid() && player.getDistanceSq(be.getPos()) < 16 * 16; }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        onButton.accept(id);
        return true;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!be.getWorld().isRemote) onClose.run();
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index >= inventorySlots.size()) return ItemStack.EMPTY;
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack(), before = stack.copy();
        if (index < 27 ? !mergeItemStack(stack, 27, 36, false) : !mergeItemStack(stack, 0, 27, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.onSlotChanged();
        return before;
    }
}
