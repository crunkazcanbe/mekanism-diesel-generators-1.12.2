package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * HV wire: click a connector, then another (up to 64 blocks away, also from the ground) to string a wire; again on a
 * wired pair to take it down. Click two pylons (any block of them, or sneak) to string every conductor between them.
 * Modified for the 1.12.2 port: the first end is kept in the stack NBT. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class HvWireItem extends Item {
    public static final int MAX_WIRES_PER_CONNECTOR = 12;
    public static final double REACH = 64;

    public HvWireItem() {
        setRegistryName(MDG.MODID, "hv_wire");
        setTranslationKey(MDG.MODID + ".hv_wire");
        setCreativeTab(ModTab.INSTANCE);
    }

    @Nullable
    private static BlockPos from(ItemStack s, World world) {
        NBTTagCompound t = s.getTagCompound();
        return t != null && t.hasKey("From") && t.getInteger("Dim") == world.provider.getDimension() ? BlockPos.fromLong(t.getLong("From")) : null;
    }

    private static void setFrom(ItemStack s, @Nullable BlockPos p, World world) {
        if (p == null) {
            if (s.hasTagCompound()) {
                s.getTagCompound().removeTag("From");
                s.getTagCompound().removeTag("Dim");
            }
            return;
        }
        if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
        s.getTagCompound().setLong("From", p.toLong());
        s.getTagCompound().setInteger("Dim", world.provider.getDimension());
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
        if (world.isRemote) return EnumActionResult.SUCCESS;
        return click(world, player, player.getHeldItem(hand), pos);
    }

    public EnumActionResult click(World world, @Nullable EntityPlayer player, ItemStack stack, BlockPos pos) {
        IBlockState st = world.getBlockState(pos);
        BlockPos first = from(stack, world);
        HvPylons pylons = HvPylons.get(world);
        boolean firstIsPylon = first != null && world.isBlockLoaded(first) && !HvConnectorBlock.linkable(world.getBlockState(first)) && pylons.at(world, first) != null;
        boolean connector = HvConnectorBlock.linkable(st);
        boolean creative = player == null || player.capabilities.isCreativeMode;
        if (firstIsPylon || first == null && (!connector || player != null && player.isSneaking())) {
            HvPylons.Pylon here = pylons.at(world, pos);
            if (here == null) return EnumActionResult.PASS;
            if (!firstIsPylon) {
                setFrom(stack, pos, world);
                say(player, "pylon_first");
                return EnumActionResult.SUCCESS;
            }
            setFrom(stack, null, world);
            HvPylons.Pylon a = pylons.at(world, first);
            if (a.origin.equals(here.origin)) {
                say(player, "forget");
                return EnumActionResult.SUCCESS;
            }
            HvPylonWiring.Result r = HvPylonWiring.string(world, a, here, creative ? Integer.MAX_VALUE : stack.getCount());
            if (!creative) stack.shrink(r.strung);
            tell(player, r);
            return EnumActionResult.SUCCESS;
        }
        if (!connector) return EnumActionResult.PASS;
        if (first == null || first.equals(pos)) {
            if (first != null) {
                setFrom(stack, null, world);
                say(player, "forget");
            } else {
                setFrom(stack, pos, world);
                say(player, "first");
            }
            return EnumActionResult.SUCCESS;
        }
        setFrom(stack, null, world);
        if (!world.isBlockLoaded(first) || !HvConnectorBlock.linkable(world.getBlockState(first))) {
            say(player, "lost");
            return EnumActionResult.SUCCESS;
        }
        HvLines lines = HvLines.get(world);
        if (lines.linked(first, pos)) {
            lines.unlink(first, pos);
            if (player != null && !creative) player.inventory.addItemStackToInventory(new ItemStack(this));
            say(player, "removed");
            return EnumActionResult.SUCCESS;
        }
        double span = HvLine.span(first, world.getBlockState(first), pos, st);
        int limit = HvLine.maxSpan(world, first, world.getBlockState(first), pos, st);
        if (span > limit) {
            if (player != null) player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.hv_wire.far", Math.round(span), limit), true);
            return EnumActionResult.SUCCESS;
        }
        if (lines.degree(first) >= MAX_WIRES_PER_CONNECTOR || lines.degree(pos) >= MAX_WIRES_PER_CONNECTOR) {
            say(player, "full");
            return EnumActionResult.SUCCESS;
        }
        if (lines.link(first, pos)) {
            if (!creative) stack.shrink(1);
            say(player, "done");
        }
        return EnumActionResult.SUCCESS;
    }

    /** right-click in the air: reach far (64 blocks) to the connector looked at; sneak forgets the first end */
    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!world.isRemote && (!player.isSneaking() || from(stack, world) == null)) {
            Vec3d eye = player.getPositionEyes(1f), end = eye.add(player.getLook(1f).scale(REACH));
            RayTraceResult hit = world.rayTraceBlocks(eye, end, false, true, false);
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK && click(world, player, stack, hit.getBlockPos()) == EnumActionResult.SUCCESS)
                return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (player.isSneaking() && from(stack, world) != null) {
            if (!world.isRemote) {
                setFrom(stack, null, world);
                say(player, "forget");
            }
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        return new ActionResult<>(EnumActionResult.PASS, stack);
    }

    private static void say(@Nullable EntityPlayer p, String key) {
        if (p != null) p.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.hv_wire." + key), true);
    }

    private static void tell(@Nullable EntityPlayer p, HvPylonWiring.Result r) {
        if (p == null) return;
        String k = "message.mekanismdieselgenerators.hv_wire.";
        ITextComponent m = new TextComponentTranslation(k + (r.strung > 0 ? "pylon_done" : "pylon_none"), r.strung);
        if (r.tooFar > 0) m.appendSibling(new TextComponentString(" | ")).appendSibling(new TextComponentTranslation(k + "pylon_far", r.tooFar, Config.HV_MAX_SPAN, Config.HV_MAX_SPAN_XL));
        if (r.already > 0) m.appendSibling(new TextComponentString(" | ")).appendSibling(new TextComponentTranslation(k + "pylon_already", r.already));
        if (r.noWire > 0) m.appendSibling(new TextComponentString(" | ")).appendSibling(new TextComponentTranslation(k + "pylon_nowire", r.noWire));
        if (r.mismatch()) m.appendSibling(new TextComponentString(" | ")).appendSibling(new TextComponentTranslation(k + "pylon_mismatch", r.phasesA, r.phasesB));
        p.sendStatusMessage(m, true);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
        tip.add(TextFormatting.GRAY + I18n.format("tooltip.mekanismdieselgenerators.hv_wire.1"));
        tip.add(TextFormatting.GRAY + I18n.format("tooltip.mekanismdieselgenerators.hv_wire.2", Config.HV_MAX_SPAN, Config.HV_MAX_SPAN_XL));
    }
}
