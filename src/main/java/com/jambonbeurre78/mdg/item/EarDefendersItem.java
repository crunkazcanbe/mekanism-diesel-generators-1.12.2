package com.jambonbeurre78.mdg.item;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Ear defenders: a helmet that turns engine noise down to a fifth.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class EarDefendersItem extends ItemArmor {
    public static final float MUFFLE = 0.2f;
    public static final ArmorMaterial MATERIAL = EnumHelper.addArmorMaterial("MDG_EAR_DEFENDERS", MDG.MODID + ":ear_defenders", 12,
            new int[]{0, 0, 0, 1}, 8, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0f);

    public EarDefendersItem() {
        super(MATERIAL, 0, EntityEquipmentSlot.HEAD);
        setRegistryName(MDG.MODID, "ear_defenders");
        setTranslationKey(MDG.MODID + ".ear_defenders");
        setCreativeTab(ModTab.INSTANCE);
    }

    public static boolean worn(@Nullable EntityLivingBase e) {
        return e != null && e.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() instanceof EarDefendersItem;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
        tip.add(TextFormatting.GRAY + I18n.format("item.mekanismdieselgenerators.ear_defenders.tooltip.name"));
    }
}
