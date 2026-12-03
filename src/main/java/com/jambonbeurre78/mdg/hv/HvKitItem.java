package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Pylon and transformer-yard kits: right-click the ground to build one facing your way.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class HvKitItem extends Item {
    private final String template;
    private final int up;
    private final boolean large;

    public HvKitItem(String name, String template, int up, boolean large) {
        this.template = template;
        this.up = up;
        this.large = large;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setMaxStackSize(1);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos clicked, EnumHand hand, EnumFacing face, float hx, float hy, float hz) {
        if (world.isRemote) return EnumActionResult.SUCCESS;
        HvTemplate t = HvTemplate.get(this.template);
        if (t == null) return EnumActionResult.FAIL;
        BlockPos origin = world.getBlockState(clicked).getBlock().isReplaceable(world, clicked) ? clicked : clicked.offset(face.getAxis().isVertical() ? EnumFacing.UP : face);
        EnumFacing heading = player.getHorizontalFacing();
        HvTemplate.Problem p = t.check(world, origin, HvTemplate.turn(heading));
        if (p != null) {
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.hv_kit." + p.name().toLowerCase(Locale.ROOT)), true);
            return EnumActionResult.FAIL;
        }
        if (this.up < 0) HvLine.placePylon(world, this.template, origin, heading);
        else HvLine.placeTransformer(world, this.up == 1, this.large, origin, heading);
        if (!player.capabilities.isCreativeMode) player.getHeldItem(hand).shrink(1);
        world.playSound(null, origin, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.8f, 0.7f);
        return EnumActionResult.SUCCESS;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
        tip.add(TextFormatting.GRAY + I18n.format("tooltip.mekanismdieselgenerators.hv_kit"));
        String size;
        switch (this.template) {
            case HvTemplate.SMALL: size = "1 x 11 x 5"; break;
            case HvTemplate.MEDIUM: size = "3 x 22 x 11"; break;
            case HvTemplate.LARGE: size = "7 x 42 x 25"; break;
            case HvTemplate.XL: size = "9 x 58 x 27"; break;
            case HvTemplate.STEP_UP: size = "15 x 10 x 13"; break;
            default: size = "11 x 8 x 11";
        }
        tip.add(TextFormatting.DARK_GRAY + I18n.format("tooltip.mekanismdieselgenerators.hv_kit.size", size));
    }
}
