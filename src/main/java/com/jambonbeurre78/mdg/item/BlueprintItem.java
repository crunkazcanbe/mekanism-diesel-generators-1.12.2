package com.jambonbeurre78.mdg.item;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.*;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Machine blueprint: sneak + right-click in the air picks the machine; right-click a spot projects it there (a ghost of
 * every construction block, red frames on what is in the way); right-click again builds it from your inventory, a few
 * blocks a tick, and forms it when complete. Sneak + right-click a block clears it.
 * Modified for the 1.12.2 port (Create-driven machines left out); based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class BlueprintItem extends Item {
    private static final String MACHINE = "MdgBlueprint", ANCHOR = "MdgAnchor";

    public BlueprintItem() {
        setRegistryName(MDG.MODID, "machine_blueprint");
        setTranslationKey(MDG.MODID + ".machine_blueprint");
        setMaxStackSize(1);
        setCreativeTab(ModTab.INSTANCE);
    }

    public static final class Anchor {
        public final BlockPos origin;
        public final EnumFacing facing;

        public Anchor(BlockPos origin, EnumFacing facing) {
            this.origin = origin;
            this.facing = facing;
        }
    }

    public enum Step { DONE, PLACED, MISSING, BLOCKED }

    public static MachineType machine(ItemStack stack) {
        MachineType t = stack.hasTagCompound() && stack.getTagCompound().hasKey(MACHINE) ? MachineType.byId(stack.getTagCompound().getString(MACHINE)) : null;
        return t != null && t.formable() ? t : MachineType.GENSET6;
    }

    private static NBTTagCompound tag(ItemStack stack) {
        if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
        return stack.getTagCompound();
    }

    public static void setMachine(ItemStack stack, MachineType type) { tag(stack).setString(MACHINE, type.id()); }

    public static void setAnchor(ItemStack stack, Anchor a) {
        NBTTagCompound t = NBTUtil.createPosTag(a.origin);
        t.setString("facing", a.facing.getName());
        tag(stack).setTag(ANCHOR, t);
    }

    public static void clearAnchor(ItemStack stack) {
        if (stack.hasTagCompound()) stack.getTagCompound().removeTag(ANCHOR);
    }

    @Nullable
    public static Anchor anchor(ItemStack stack) {
        if (!stack.hasTagCompound() || !stack.getTagCompound().hasKey(ANCHOR)) return null;
        NBTTagCompound t = stack.getTagCompound().getCompoundTag(ANCHOR);
        EnumFacing d = EnumFacing.byName(t.getString("facing"));
        return new Anchor(NBTUtil.getPosFromTag(t), d == null ? EnumFacing.NORTH : d);
    }

    /** the machine centred on the clicked spot, its front toward the player */
    public static Anchor place(MachineType type, BlockPos base, EnumFacing look) {
        MachineData data = MachineData.get(type);
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        for (MachineData.Cell c : data.cells) {
            minX = Math.min(minX, c.local.getX());
            maxX = Math.max(maxX, c.local.getX());
        }
        EnumFacing facing = look.getOpposite();
        BlockPos origin = base.subtract(new BlockPos((minX + maxX) / 2, 0, 0).rotate(Multiblock.rotation(facing)));
        return new Anchor(origin, facing);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!player.isSneaking()) {
            if (anchor(stack) == null) return new ActionResult<>(EnumActionResult.PASS, stack);
            if (!world.isRemote) startBuild(player, hand);
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (!world.isRemote) {
            MachineType[] all = MachineType.values();
            MachineType t = machine(stack);
            do {
                t = all[(t.ordinal() + 1) % all.length];
            } while (!t.formable());
            setMachine(stack, t);
            clearAnchor(stack);
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.machine",
                    new TextComponentTranslation("machine.mekanismdieselgenerators." + t.id())), true);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (world.isRemote) return EnumActionResult.SUCCESS;
        ItemStack stack = player.getHeldItem(hand);
        if (player.isSneaking()) {
            clearAnchor(stack);
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.cleared"), true);
            return EnumActionResult.SUCCESS;
        }
        if (anchor(stack) != null) {
            startBuild(player, hand);
            return EnumActionResult.SUCCESS;
        }
        MachineType type = machine(stack);
        BlockPos base = world.getBlockState(pos).getBlock().isReplaceable(world, pos) ? pos : pos.offset(side);
        setAnchor(stack, place(type, base, player.getHorizontalFacing()));
        player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.placed",
                new TextComponentTranslation("machine.mekanismdieselgenerators." + type.id())), true);
        return EnumActionResult.SUCCESS;
    }

    public static void startBuild(EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        Anchor anchor = anchor(stack);
        if (!(stack.getItem() instanceof BlueprintItem) || anchor == null) {
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.none"), true);
            return;
        }
        if (player.getDistanceSq(anchor.origin) > 24 * 24) {
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.far"), true);
            return;
        }
        BlueprintBuilder.start(player, machine(stack), anchor, hand);
    }

    /** bottom layer first, so nothing floats */
    public static List<MachineData.Cell> cellsInOrder(MachineType type) {
        List<MachineData.Cell> cells = new ArrayList<>(MachineData.get(type).cells);
        cells.sort(Comparator.comparingInt(c -> c.local.getY()));
        return cells;
    }

    public static Step placeCell(World world, EntityPlayer player, Anchor anchor, MachineData.Cell c) {
        BlockPos pos = Multiblock.toWorld(anchor.origin, anchor.facing, c.local);
        IBlockState now = world.getBlockState(pos);
        if (now.getBlock() instanceof FormedPartBlock) return Step.DONE;
        boolean replaceable = now.getBlock().isReplaceable(world, pos);
        if (c.airCell()) {
            if (now.getBlock().isAir(now, world, pos)) return Step.DONE;
            return replaceable && mayEdit(world, player, pos, Blocks.AIR.getDefaultState()) ? Step.DONE : Step.BLOCKED;
        }
        if (now.getBlock() instanceof ConstructionBlock && ((ConstructionBlock) now.getBlock()).symbol == c.symbol) return Step.DONE;
        if (!replaceable) return Step.BLOCKED;
        Block want = ModBlocks.construction(c.symbol);
        boolean creative = player.capabilities.isCreativeMode;
        if (!creative && !take(player, want)) return Step.MISSING;
        if (mayEdit(world, player, pos, want.getDefaultState())) return Step.PLACED;
        if (!creative) player.inventory.addItemStackToInventory(new ItemStack(want));
        return Step.BLOCKED;
    }

    public static void finish(World world, EntityPlayer player, MachineType type, Anchor anchor, @Nullable ItemStack blueprint, int placed, Map<Character, Integer> missing, int blocked) {
        boolean formed = missing.isEmpty() && blocked == 0 && Multiblock.formAt(world, type, anchor.origin, anchor.facing, player);
        if (formed && blueprint != null) clearAnchor(blueprint);
        if (formed) return;
        ITextComponent msg = new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.built", placed);
        if (!missing.isEmpty()) {
            ITextComponent m = new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.missing");
            m.getStyle().setColor(TextFormatting.RED);
            msg.appendText(" ").appendSibling(m);
            boolean first = true;
            for (Map.Entry<Character, Integer> e : missing.entrySet()) {
                msg.appendText((first ? " " : ", ") + e.getValue() + " x ").appendSibling(new TextComponentTranslation(ModBlocks.construction(e.getKey()).getTranslationKey() + ".name"));
                first = false;
            }
        }
        if (blocked > 0) {
            ITextComponent b = new TextComponentTranslation("message.mekanismdieselgenerators.blueprint.blocked", blocked);
            b.getStyle().setColor(TextFormatting.GOLD);
            msg.appendText(" ").appendSibling(b);
        }
        player.sendMessage(msg);
    }

    private static boolean take(EntityPlayer player, Block block) {
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack s = player.inventory.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() instanceof ItemBlock && ((ItemBlock) s.getItem()).getBlock() == block) {
                s.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** place as the player would: respects spawn protection and block-place events (claims, protection mods) */
    private static boolean mayEdit(World world, EntityPlayer player, BlockPos pos, IBlockState state) {
        if (!world.isBlockModifiable(player, pos)) return false;
        if (player instanceof EntityPlayerMP && world.getMinecraftServer() != null && world.getMinecraftServer().isBlockProtected(world, pos, player)) return false;
        BlockSnapshot snap = new BlockSnapshot(world, pos, world.getBlockState(pos));
        world.setBlockState(pos, state, 3);
        if (state.getBlock() != Blocks.AIR && ForgeEventFactory.onPlayerBlockPlace(player, snap, EnumFacing.UP, EnumHand.MAIN_HAND).isCanceled()) {
            snap.restore(true, false);
            return false;
        }
        return true;
    }

    public static Map<Character, Integer> billOfMaterials(MachineType type) {
        Map<Character, Integer> bom = new TreeMap<>();
        for (MachineData.Cell c : MachineData.get(type).cells) if (!c.airCell()) bom.merge(c.symbol, 1, Integer::sum);
        return bom;
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(getTranslationKey() + ".name",
                net.minecraft.util.text.translation.I18n.translateToLocal("machine.mekanismdieselgenerators." + machine(stack).id()));
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
        tip.add(TextFormatting.GRAY + I18n.format("item.mekanismdieselgenerators.machine_blueprint.tooltip.name"));
        tip.add(TextFormatting.DARK_GRAY + I18n.format("item.mekanismdieselgenerators.machine_blueprint.cycle.name"));
        for (Map.Entry<Character, Integer> e : billOfMaterials(machine(stack)).entrySet())
            tip.add(TextFormatting.BLUE + "" + e.getValue() + " x " + I18n.format(ModBlocks.construction(e.getKey()).getTranslationKey() + ".name"));
    }
}
