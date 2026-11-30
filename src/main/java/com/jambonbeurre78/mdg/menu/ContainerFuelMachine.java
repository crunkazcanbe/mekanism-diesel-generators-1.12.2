package com.jambonbeurre78.mdg.menu;

import com.jambonbeurre78.mdg.machines.FuelSpec;
import com.jambonbeurre78.mdg.machines.TileFuelMachine;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Fuel machine container: player inventory, the input / output item slots and the two upgrade slots (shown when the
 * upgrades panel is open); buttons cycle a port's mode (id 10 + 2 x port + back).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class ContainerFuelMachine extends Container {
    public static final int PANEL_HEIGHT = 112, BUTTON_PORT = 10, UPGRADE_X = 30, UPGRADE_Y = 40, UPGRADE_STEP = 64;
    public final TileFuelMachine be;
    public boolean upgradesShown;

    public ContainerFuelMachine(InventoryPlayer inv, TileFuelMachine be) {
        this.be = be;
        int top = PANEL_HEIGHT + 14;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col + row * 9 + 9, 19 + col * 18, top + row * 18));
        for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(inv, col, 19 + col * 18, top + 58));
        FuelSpec spec = be.spec();
        IItemHandler items = be.itemHandler();
        if (spec.itemIn != null) addSlotToContainer(new SlotItemHandler(items, 0, itemInX(spec) + 1, 19) {
            @Override
            public boolean isEnabled() { return !upgradesShown; }
        });
        if (spec.itemOut != null) addSlotToContainer(new SlotItemHandler(items, 1, itemOutX(spec) + 1, 19) {
            @Override
            public boolean isItemValid(ItemStack stack) { return false; }

            @Override
            public boolean isEnabled() { return !upgradesShown; }
        });
        for (int i = 0; i < 2; i++) addSlotToContainer(new SlotItemHandler(be.upgradeHandler(), i, UPGRADE_X + 1 + i * UPGRADE_STEP, UPGRADE_Y + 1) {
            @Override
            public boolean isEnabled() { return upgradesShown; }
        });
        if (!be.getWorld().isRemote) be.addViewer();
    }

    public static int itemInX(FuelSpec spec) { return 8 + 20 * spec.fluidIns.size(); }

    public static int itemOutX(FuelSpec spec) { return 158 - 20 * spec.fluidOuts.size(); }

    @Override
    public boolean canInteractWith(EntityPlayer player) { return !be.isInvalid() && player.getDistanceSq(be.getPos()) < 24 * 24; }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!be.getWorld().isRemote) be.removeViewer();
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (id < BUTTON_PORT) return false;
        int port = (id - BUTTON_PORT) / 2;
        if (port >= be.spec().ports.size()) return false;
        be.cyclePort(port, (id - BUTTON_PORT) % 2 == 1);
        return true;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack(), before = stack.copy();
        if (index >= 36) {                                   // machine slot -> player
            if (!mergeItemStack(stack, 0, 36, false)) return ItemStack.EMPTY;
        } else {
            ItemStack left = stack.copy();
            for (int i = 0; i < 2 && left.getCount() == stack.getCount(); i++)
                if (TileFuelMachine.isUpgrade(i, left)) left = be.upgradeHandler().insertItem(i, left, false);
            if (left.getCount() == stack.getCount()) left = be.insertFromPlayer(left);
            if (left.getCount() != stack.getCount()) {
                slot.putStack(left);
                return before;
            }
            if (index < 27 ? !mergeItemStack(stack, 27, 36, false) : !mergeItemStack(stack, 0, 27, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.onSlotChanged();
        return before;
    }
}
