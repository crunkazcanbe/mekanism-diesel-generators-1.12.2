package com.jambonbeurre78.mdg.item;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.List;

/** Engine Room Handbook (the original ships a GuideME book): opens the 1.12 handbook screen with the original pages. */
public class GuideItem extends Item {
    public GuideItem() {
        setRegistryName(MDG.MODID, "guide");
        setTranslationKey(MDG.MODID + ".guide");
        setMaxStackSize(1);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
        if (w.isRemote) com.jambonbeurre78.mdg.client.gui.GuiHandbook.open(); // client-only class, only touched on the client
        return new ActionResult<>(EnumActionResult.SUCCESS, p.getHeldItem(hand));
    }

    @Override
    public void addInformation(ItemStack st, @Nullable World w, List<String> l, ITooltipFlag f) {
        l.add(TextFormatting.GRAY + net.minecraft.util.text.translation.I18n.translateToLocal("item.mekanismdieselgenerators.guide.tooltip.name"));
    }
}
