package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The genset wrench: right-click a construction block to assemble the machine it belongs to.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class WrenchItem extends Item {
    public WrenchItem() {
        setRegistryName(MDG.MODID, "genset_wrench");
        setTranslationKey(MDG.MODID + ".genset_wrench");
        setMaxStackSize(1);
        setCreativeTab(ModTab.INSTANCE);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(I18n.format("item.mekanismdieselgenerators.genset_wrench.tooltip.name"));
    }
}
