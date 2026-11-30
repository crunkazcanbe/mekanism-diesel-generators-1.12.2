package com.jambonbeurre78.mdg.registry;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;

/** Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public final class ModTab extends CreativeTabs {
    public static final ModTab INSTANCE = new ModTab();

    private ModTab() { super(MDG.MODID); }

    @Override
    public ItemStack createIcon() { return new ItemStack(ModItems.WRENCH); }
}
